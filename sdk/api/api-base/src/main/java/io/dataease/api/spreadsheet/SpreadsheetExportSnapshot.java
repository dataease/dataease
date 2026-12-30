package io.dataease.api.spreadsheet;

import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;

import java.nio.charset.StandardCharsets;

/** 导出中心内部快照。新任务的工作簿单独保存为 UTF-8，历史任务仍使用原请求中的字符串。 */
public record SpreadsheetExportSnapshot(SpreadsheetExportRequest options, byte[] workbookUtf8) {

    /** 仅在浏览器导出、取数回调或旧版扩展需要完整请求时还原字符串。 */
    public SpreadsheetExportRequest request() {
        if (workbookUtf8 == null) {
            return options;
        }
        return options.withSheetData(new String(workbookUtf8, StandardCharsets.UTF_8));
    }
}
