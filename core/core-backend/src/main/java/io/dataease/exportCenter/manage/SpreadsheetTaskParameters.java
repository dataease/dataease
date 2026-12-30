package io.dataease.exportCenter.manage;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.spreadsheet.SpreadsheetExportSnapshot;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.model.ExportTaskDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.IPUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.output.CountingOutputStream;
import org.apache.commons.lang3.StringUtils;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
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
                                 String requestSha256, byte[] compressedRequest, WorkbookFile workbook) {
    static final String TYPE = "spreadsheet";
    private static final int BUFFER_SIZE = 64 * 1024;
    private static final String WORKBOOK_FILE = "workbook.json.gz";

    /** 摘要校验压缩文件，原始字节数用于一次性分配读取缓冲区并限制解压长度。 */
    record WorkbookFile(String sha256, int size) {}

    static Path requestFile(String exportRoot, String taskId) throws IOException {
        // 仅使用服务端生成的任务 ID，文件名和路径不接受请求参数指定。
        if (!StringUtils.isNumeric(taskId)) {
            throw new IOException("Invalid spreadsheet export task ID");
        }
        return Path.of(exportRoot).toAbsolutePath().normalize().resolve(taskId).resolve("request.json.gz");
    }

    static String freezeToFile(ObjectMapper mapper, String name, SpreadsheetExportRequest request, Path file) throws IOException {
        return mapper.writeValueAsString(context(name).saveFiles(mapper, request, file));
    }

    private static SpreadsheetTaskParameters context(String name) {
        return new SpreadsheetTaskParameters(name, V3UserUtil.getUser().getOid(),
                V3UserUtil.getProxy().getProxyOid(), IPUtils.get(), null, null, null);
    }

    SpreadsheetTaskParameters saveFiles(ObjectMapper mapper, SpreadsheetExportRequest request, Path file) throws IOException {
        var workbookDigest = DigestUtils.getSha256Digest();
        var requestDigest = DigestUtils.getSha256Digest();
        Path workbookFile = file.resolveSibling(WORKBOOK_FILE);
        Path partial = Files.createTempFile(file.getParent(), "workbook-", ".part");
        try {
            int size;
            // 直接分段编码工作簿，避免先创建整份 UTF-8 数组或把长字符串再次转义进请求 JSON。
            try (var output = Files.newOutputStream(partial, WRITE, NOFOLLOW_LINKS);
                 var gzip = new GZIPOutputStream(new DigestOutputStream(output, workbookDigest), BUFFER_SIZE);
                 var counted = new CountingOutputStream(gzip)) {
                try (var writer = new BufferedWriter(new OutputStreamWriter(counted, StandardCharsets.UTF_8.newEncoder()))) {
                    request.workbook().writeTo(writer);
                }
                size = counted.getCount();
            }
            Files.move(partial, workbookFile);
            partial = Files.createTempFile(file.getParent(), "request-", ".part");
            try (var output = Files.newOutputStream(partial, WRITE, NOFOLLOW_LINKS)) {
                writeRequest(mapper, request.withSheetData(null), new DigestOutputStream(output, requestDigest));
            }
            // 最后发布请求文件。事务回滚时由导出中心清理本次任务目录。
            Files.move(partial, file);
            var saved = new WorkbookFile(HexFormat.of().formatHex(workbookDigest.digest()), size);
            return new SpreadsheetTaskParameters(resourceName, organizationId, proxyId, clientIp,
                    HexFormat.of().formatHex(requestDigest.digest()), null, saved);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    /** 保留旧版内嵌参数的构造入口，供已有兼容性工具使用。 */
    @Deprecated
    static String freeze(ObjectMapper mapper, String name, SpreadsheetExportRequest request) throws IOException {
        var bytes = new ByteArrayOutputStream();
        writeRequest(mapper, request, bytes);
        var actor = context(name);
        return mapper.writeValueAsString(new SpreadsheetTaskParameters(name, actor.organizationId, actor.proxyId,
                actor.clientIp, null, bytes.toByteArray(), null));
    }

    private static void writeRequest(ObjectMapper mapper, SpreadsheetExportRequest request, OutputStream output) throws IOException {
        try (var compressed = new GZIPOutputStream(output, BUFFER_SIZE)) {
            mapper.writeValue(compressed, request);
        }
    }

    SpreadsheetExportSnapshot snapshot(ObjectMapper mapper, String exportRoot, String taskId) throws IOException {
        // 历史任务仍从数据库恢复，重试时不依赖新目录或当前工作簿内容。
        if (compressedRequest != null) {
            return new SpreadsheetExportSnapshot(readRequest(mapper, new ByteArrayInputStream(compressedRequest)), null);
        }
        Path file = requestFile(exportRoot, taskId);
        if (requestSha256 == null || Files.isSymbolicLink(file.getParent()) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            throw new IOException("Spreadsheet export snapshot unavailable");
        }
        var digest = DigestUtils.getSha256Digest();
        SpreadsheetExportRequest request;
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            request = readRequest(mapper, new DigestInputStream(input, digest));
            if (!requestSha256.equals(HexFormat.of().formatHex(digest.digest()))) {
                throw new IOException("Spreadsheet export snapshot checksum mismatch");
            }
        }
        // 只根据任务记录识别旧格式，不能因新文件丢失而降级读取旧快照。
        if (workbook == null) {
            if (request == null || request.sheetData() == null) {
                throw new IOException("Missing spreadsheet export data");
            }
            return new SpreadsheetExportSnapshot(request, null);
        }
        if (request == null || request.sheetData() != null) {
            throw new IOException("Invalid spreadsheet export metadata");
        }
        // sheetData 受提交时的字符串长度限制，每个 UTF-16 码元最多占用 3 个 UTF-8 字节。
        int maxChars = mapper.getFactory().streamReadConstraints().getMaxStringLength();
        if (maxChars > 0 && workbook.size() > 3L * maxChars) {
            throw new IOException("Spreadsheet workbook length exceeds limit");
        }
        return new SpreadsheetExportSnapshot(request, readWorkbook(file.resolveSibling(WORKBOOK_FILE)));
    }

    private byte[] readWorkbook(Path file) throws IOException {
        if (workbook.sha256() == null || workbook.size() <= 0 || !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
            throw new IOException("Spreadsheet workbook unavailable");
        }
        var digest = DigestUtils.getSha256Digest();
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS);
             var gzip = new GZIPInputStream(new DigestInputStream(input, digest), BUFFER_SIZE)) {
            byte[] data = new byte[workbook.size()];
            // 必须读到流末尾，确保长度、GZIP 尾部及整个文件的摘要一致。
            if (gzip.readNBytes(data, 0, data.length) != data.length || gzip.read() != -1
                    || !workbook.sha256().equals(HexFormat.of().formatHex(digest.digest()))) {
                throw new IOException("Spreadsheet workbook checksum mismatch");
            }
            return data;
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
