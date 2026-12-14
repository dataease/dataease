package io.dataease.visualization.server;

import com.fasterxml.jackson.core.Base64Variants;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.visualization.StaticResourceApi;
import io.dataease.api.visualization.request.StaticResourceRequest;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;
import io.dataease.result.ResultCode;
import io.dataease.result.ResultMessage;
import io.dataease.utils.FileUtils;
import io.dataease.utils.ImageContentGuard;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.LogUtil;
import io.dataease.utils.StaticResourceUtils;
import io.dataease.visualization.manage.ImageImportValidation;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@RestController
@RequestMapping("/staticResource")
public class StaticResourceServer implements StaticResourceApi {

    @Value("${dataease.path.static-resource:/opt/dataease3.0/data/static-resource/}")
    private String staticDir;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public void upload(String fileId, MultipartFile file) {
        Assert.notNull(file, "Multipart file must not be null");
        try {
            StaticResourceUtils.validateResourceId(fileId);
            if (fileId.startsWith("de-material-") || fileId.contains(".material-tmp")) throw new IOException("Reserved material filename");
            String originName = file.getOriginalFilename();
            FileUtils.validateUploadFilename(originName);
            String newFileName = fileId + originName.substring(originName.lastIndexOf('.'));
            byte[] content;
            try (InputStream input = file.getInputStream()) {
                content = input.readNBytes(ImageContentGuard.maxBytes() + 1);
            }
            StaticResourceContentGuard.validate(newFileName, content);
            Path basePath = Paths.get(staticDir).toAbsolutePath().normalize();
            // create dir is absent
            FileUtils.createIfAbsent(basePath);
            Path uploadPath = StaticResourceUtils.resolveResourcePath(basePath, newFileName);
            Files.write(uploadPath, content, java.nio.file.StandardOpenOption.CREATE_NEW,
                    LinkOption.NOFOLLOW_LINKS);
        } catch (IOException e) {
            LogUtil.error("文件上传失败", e);
            DEException.throwException(invalidResourceMessage());
        } catch (Exception e) {
            DEException.throwException(invalidResourceMessage());
        }
    }

    private static final int MAX_IMPORT_WARNINGS = 20;

    public List<String> saveTemplateImages(String staticResource, String snapshotName, String snapshot) {
        String label = Translator.get("i18n_import_preview");
        byte[] preview = validateStaticImage(label, snapshotName, snapshot);
        List<String> warnings = saveAttachments(staticResource);
        writeImage(label, snapshotName, preview);
        return warnings;
    }

    public void saveFilesToServe(String staticResource) {
        saveAttachments(staticResource);
    }

    private List<String> saveAttachments(String staticResource) {
        if (StringUtils.isEmpty(staticResource)) {
            return List.of();
        }
        Map<String, Object> resources = JsonUtil.parseObject(staticResource, new TypeReference<>() { });
        if (resources == null) {
            throw ImageImportValidation.staticResourceError("i18n_import_static_manifest");
        }
        // Check all references before writing any files. Never show a raw URL or its query string.
        List<Attachment> attachments = new ArrayList<>();
        for (var entry : resources.entrySet()) {
            int index = attachments.size() + 1;
            String fileName;
            try {
                fileName = StaticResourceUtils.getResourceFileName(entry.getKey());
            } catch (IOException e) {
                throw ImageImportValidation.staticResourceError("i18n_import_static_reference", index);
            }
            String label = Translator.get("i18n_import_static_label", index, StringUtils.abbreviateMiddle(fileName, "...", 100));
            if (entry.getValue() != null && !(entry.getValue() instanceof String)) {
                throw ImageImportValidation.staticResourceError("i18n_import_image_base64", label);
            }
            attachments.add(new Attachment(fileName, label, (String) entry.getValue()));
        }
        // Older templates can contain missing or damaged optional images. Keep importing valid ones.
        List<String> warnings = new ArrayList<>();
        int skipped = 0;
        for (Attachment image : attachments) {
            byte[] content;
            try {
                content = validateStaticImage(image.label(), image.fileName(), image.content());
            } catch (DEException e) {
                skipped++;
                if (warnings.size() < MAX_IMPORT_WARNINGS) {
                    warnings.add(e.getMessage());
                    LogUtil.warn("Skip invalid template static resource: {}", e.getMessage());
                }
                continue;
            }
            writeImage(image.label(), image.fileName(), content);
        }
        if (skipped > warnings.size()) {
            warnings.add(Translator.get("i18n_import_more_skipped", skipped - warnings.size()));
        }
        return warnings;
    }

    private record Attachment(String fileName, String label, String content) { }

    public void saveSingleFileToServe(String fileName, String content) {
        String label = Translator.get("i18n_import_preview");
        writeImage(label, fileName, validateStaticImage(label, fileName, content));
    }

    private byte[] validateStaticImage(String label, String fileName, String encoded) {
        try {
            byte[] content = ImageImportValidation.decode(label, encoded);
            ImageImportValidation.validate(label, fileName, content, false);
            return content;
        } catch (DEException e) {
            throw e.setCode(ResultCode.SYSTEM_INNER_ERROR.code());
        }
    }

    private void writeImage(String label, String fileName, byte[] decoded) {
        try {
            FileUtils.validateUploadFilename(fileName);
            if (fileName.startsWith("de-material-")) throw new IOException("Reserved material filename");
            Path basePath = Paths.get(staticDir).toAbsolutePath().normalize();
            FileUtils.createIfAbsent(basePath);
            Path uploadPath = StaticResourceUtils.resolveResourcePath(basePath, fileName);
            if (!Files.exists(uploadPath, LinkOption.NOFOLLOW_LINKS)) {
                Files.write(uploadPath, decoded, java.nio.file.StandardOpenOption.CREATE_NEW,
                        LinkOption.NOFOLLOW_LINKS);
            }
        } catch (Exception e) {
            throw DEException.of(ErrorCategory.INTERNAL, "i18n_import_image_write", label).causedBy(e);
        }
    }

    @Override
    public void findResourceAsBase64(StaticResourceRequest resourceRequest,
                                     HttpServletResponse response) throws IOException {
        // Validate all references before writing; only file names are retained, never file contents.
        Map<String, String> resourceFiles = new LinkedHashMap<>();
        if (CollectionUtils.isNotEmpty(resourceRequest.getResourcePathList())) {
            for (String path : resourceRequest.getResourcePathList()) {
                resourceFiles.computeIfAbsent(path, this::extractFileName);
            }
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        try (JsonGenerator generator = objectMapper.getFactory().createGenerator(response.getOutputStream())) {
            generator.disable(JsonGenerator.Feature.AUTO_CLOSE_JSON_CONTENT);
            generator.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            generator.disable(JsonGenerator.Feature.FLUSH_PASSED_TO_STREAM);
            // Writing directly bypasses ResultResponseBodyAdvice; keep its existing response envelope.
            ResultMessage result = ResultMessage.success();
            generator.writeStartObject();
            generator.writeNumberField("code", result.getCode());
            generator.writeObjectField("msg", result.getMsg());
            generator.writeObjectFieldStart("data");
            for (Map.Entry<String, String> resource : resourceFiles.entrySet()) {
                try (InputStream input = StaticResourceUtils.openImgFile(resource.getValue())) {
                    generator.writeFieldName(resource.getKey());
                    if (input == null) {
                        generator.writeNull();
                    } else {
                        generator.writeBinary(Base64Variants.MIME_NO_LINEFEEDS, input, -1);
                    }
                }
            }
            generator.writeEndObject();
            generator.writeEndObject();
        } catch (IOException e) {
            if (!response.isCommitted()) {
                response.resetBuffer();
            }
            throw e;
        }
    }

    private String invalidResourceMessage() {
        return Translator.get("i18n_static_resource_invalid", ImageContentGuard.maxFileSizeMb());
    }

    private String extractFileName(String path) {
        try {
            return StaticResourceUtils.getResourceFileName(path);
        } catch (IOException e) {
            DEException.throwException(invalidResourceMessage());
            return null;
        }
    }

    public static FileType getFileType(InputStream is) throws IOException {
        byte[] src = new byte[28];
        is.read(src, 0, 28);
        StringBuilder stringBuilder = new StringBuilder("");
        if (src == null || src.length <= 0) {
            return null;
        }
        for (int i = 0; i < src.length; i++) {
            int v = src[i] & 0xFF;
            String hv = Integer.toHexString(v).toUpperCase();
            if (hv.length() < 2) {
                stringBuilder.append(0);
            }
            stringBuilder.append(hv);
        }
        FileType[] fileTypes = FileType.values();
        for (FileType fileType : fileTypes) {
            if (stringBuilder.toString().startsWith(fileType.getValue())) {
                return fileType;
            }
        }
        return null;
    }

    public static String getImageType(InputStream fileInputStream) {
        byte[] b = new byte[10];
        int l = -1;
        try {
            l = fileInputStream.read(b);
            fileInputStream.close();
        } catch (Exception e) {
            return null;
        }
        if (l == 10) {
            byte b0 = b[0];
            byte b1 = b[1];
            byte b2 = b[2];
            byte b3 = b[3];
            byte b6 = b[6];
            byte b7 = b[7];
            byte b8 = b[8];
            byte b9 = b[9];
            if (b0 == (byte) 'G' && b1 == (byte) 'I' && b2 == (byte) 'F') {
                return "gif";
            } else if (b1 == (byte) 'P' && b2 == (byte) 'N' && b3 == (byte) 'G') {
                return "png";
            } else if (b6 == (byte) 'J' && b7 == (byte) 'F' && b8 == (byte) 'I' && b9 == (byte) 'F') {
                return "jpg";
            } else {
                return null;
            }
        } else {
            return null;
        }
    }
}
