package io.dataease.api.spreadsheet;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;

import java.nio.file.Path;

/** 导出中心后台任务调用的扩展契约，不对外提供渲染或文件写入接口。 */
public interface SpreadsheetExportService {
    void writeWorkbook(Long resourceId, SpreadsheetExportRequest request, Path target, String callbackToken);

    Object queryFrozenTable(Long resourceId, SpreadsheetExportRequest request, JsonNode query);
}
