package io.dataease.exportCenter.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.model.ExportTaskDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.IPUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** 身份仅从提交线程记录；重新执行沿用原快照与工作空间。 */
record SpreadsheetTaskParameters(String resourceName, Long organizationId, Long proxyId, String clientIp,
                                 byte[] compressedRequest) {
    static final String TYPE = "spreadsheet";

    static String freeze(ObjectMapper mapper, String name, SpreadsheetExportRequest request) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var compressed = new GZIPOutputStream(bytes)) {
            mapper.writeValue(compressed, request);
        }
        var params = new SpreadsheetTaskParameters(name, V3UserUtil.getUser().getOid(),
                V3UserUtil.getProxy().getProxyOid(), IPUtils.get(), bytes.toByteArray());
        String encoded = mapper.writeValueAsString(params);
        if (encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8).length >= 16777216) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_upload_size_exceeded");
        }
        return encoded;
    }

    SpreadsheetExportRequest request(ObjectMapper mapper) throws IOException {
        try (var compressed = new GZIPInputStream(new ByteArrayInputStream(compressedRequest))) {
            return mapper.readValue(compressed, SpreadsheetExportRequest.class);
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
