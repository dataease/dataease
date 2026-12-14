package io.dataease.visualization.server;

import com.fasterxml.jackson.core.Base64Variants;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.visualization.StaticResourceApi;
import io.dataease.api.visualization.request.StaticResourceRequest;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.result.ResultMessage;
import io.dataease.utils.FileUtils;
import io.dataease.utils.ImageContentGuard;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.LogUtil;
import io.dataease.utils.StaticResourceUtils;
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

    public void saveFilesToServe(String staticResource) {
        if (StringUtils.isNotEmpty(staticResource)) {
            Map<String, String> resource = JsonUtil.parse(staticResource, Map.class);
            for (Map.Entry<String, String> entry : resource.entrySet()) {
                String path = entry.getKey();
                String fileName = extractFileName(path);
                saveSingleFileToServe(fileName, entry.getValue(), true);
            }
        }
    }

    public void saveSingleFileToServe(String fileName, String content) {
        saveSingleFileToServe(fileName, content, false);
    }

    private void saveSingleFileToServe(String fileName, String content, boolean skipInvalidImage) {
        try {
            FileUtils.validateUploadFilename(fileName);
            if (fileName.startsWith("de-material-")) throw new IOException("Reserved material filename");
            byte[] decoded;
            try {
                if (content == null || content.length() > ImageContentGuard.maxEncodedLength()) {
                    throw new IOException("Invalid static resource size");
                }
                decoded = Base64.getDecoder().decode(content);
                StaticResourceContentGuard.validate(fileName, decoded);
            } catch (Exception e) {
                if (!skipInvalidImage) {
                    throw e;
                }
                LogUtil.warn("Skip invalid template static resource: {}", fileName);
                LogUtil.warn(e);
                return;
            }
            Path basePath = Paths.get(staticDir).toAbsolutePath().normalize();
            FileUtils.createIfAbsent(basePath);
            Path uploadPath = StaticResourceUtils.resolveResourcePath(basePath, fileName);
            if (!Files.exists(uploadPath, LinkOption.NOFOLLOW_LINKS)) {
                Files.write(uploadPath, decoded, java.nio.file.StandardOpenOption.CREATE_NEW,
                        LinkOption.NOFOLLOW_LINKS);
            }
        } catch (Exception e) {
            LogUtil.error("template static resource save error", e);
            DEException.throwException(invalidResourceMessage());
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
