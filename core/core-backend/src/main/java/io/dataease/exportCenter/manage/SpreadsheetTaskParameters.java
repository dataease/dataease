package io.dataease.exportCenter.manage;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.model.ExportTaskDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.IPUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.util.HexFormat;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.WRITE;

/** 身份仅从提交线程记录；重新执行沿用原快照与工作空间。 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record SpreadsheetTaskParameters(String resourceName, Long organizationId, Long proxyId, String clientIp,
                                 String requestSha256, byte[] compressedRequest) {
    static final String TYPE = "spreadsheet";
    private static final int BUFFER_SIZE = 64 * 1024;

    static Path requestFile(String exportRoot, String taskId) throws IOException {
        // 仅使用服务端生成的任务 ID，文件名和路径不接受请求参数指定。
        if (!StringUtils.isNumeric(taskId)) {
            throw new IOException("Invalid spreadsheet export task ID");
        }
        return Path.of(exportRoot).toAbsolutePath().normalize().resolve(taskId).resolve("request.json.gz");
    }

    static String freezeToFile(ObjectMapper mapper, String name, SpreadsheetExportRequest request, Path file) throws IOException {
        var digest = DigestUtils.getSha256Digest();
        // 和导出结果一样，先写同目录临时文件，完整关闭压缩流后再发布。
        Path partial = Files.createTempFile(file.getParent(), "request-", ".part");
        try {
            try (var output = Files.newOutputStream(partial, WRITE, NOFOLLOW_LINKS)) {
                writeRequest(mapper, request, new DigestOutputStream(output, digest));
            }
            Files.move(partial, file);
        } finally {
            Files.deleteIfExists(partial);
        }
        // 共享目录中的文件必须与本次提交的快照一致，数据库只保存摘要和任务元数据。
        return encode(mapper, name, HexFormat.of().formatHex(digest.digest()), null);
    }

    /** 保留旧版内嵌参数的构造入口，供已有兼容性工具使用。 */
    @Deprecated
    static String freeze(ObjectMapper mapper, String name, SpreadsheetExportRequest request) throws IOException {
        var bytes = new ByteArrayOutputStream();
        writeRequest(mapper, request, bytes);
        return encode(mapper, name, null, bytes.toByteArray());
    }

    private static void writeRequest(ObjectMapper mapper, SpreadsheetExportRequest request, OutputStream output) throws IOException {
        try (var compressed = new GZIPOutputStream(output, BUFFER_SIZE)) {
            mapper.writeValue(compressed, request);
        }
    }

    private static String encode(ObjectMapper mapper, String name, String digest, byte[] compressedRequest) throws IOException {
        var params = new SpreadsheetTaskParameters(name, V3UserUtil.getUser().getOid(),
                V3UserUtil.getProxy().getProxyOid(), IPUtils.get(), digest, compressedRequest);
        return mapper.writeValueAsString(params);
    }

    SpreadsheetExportRequest request(ObjectMapper mapper, String exportRoot, String taskId) throws IOException {
        // 历史任务仍从数据库恢复，重试时不依赖新目录或当前工作簿内容。
        if (compressedRequest != null) {
            return readRequest(mapper, new ByteArrayInputStream(compressedRequest));
        }
        Path file = requestFile(exportRoot, taskId);
        if (requestSha256 == null || Files.isSymbolicLink(file.getParent()) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            throw new IOException("Spreadsheet export snapshot unavailable");
        }
        var digest = DigestUtils.getSha256Digest();
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            var request = readRequest(mapper, new DigestInputStream(input, digest));
            if (!requestSha256.equals(HexFormat.of().formatHex(digest.digest()))) {
                throw new IOException("Spreadsheet export snapshot checksum mismatch");
            }
            return request;
        }
    }

    private static SpreadsheetExportRequest readRequest(ObjectMapper mapper, InputStream input) throws IOException {
        try (var compressed = new GZIPInputStream(input, BUFFER_SIZE)) {
            // 读到流末尾，确保 GZIP 尾部校验完成。
            return mapper.readerFor(SpreadsheetExportRequest.class)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(compressed);
        }
    }

    static void describe(CoreExportTask task, ExportTaskDTO dto, ObjectMapper mapper) {
        if (TYPE.equals(task.getExportFromType())) {
            // 列表和通知只需要资源名称，避免发送工作簿和筛选值。
            dto.setParams(null);
            try (var parser = mapper.createParser(task.getParams())) {
                while (parser.nextToken() != null) {
                    if ("resourceName".equals(parser.currentName())) {
                        dto.setExportFromName(parser.nextTextValue());
                        return;
                    }
                }
            } catch (IOException ignored) {
                // 旧任务参数异常时，列表仍可展示任务和失败原因。
            }
        }
    }
}
