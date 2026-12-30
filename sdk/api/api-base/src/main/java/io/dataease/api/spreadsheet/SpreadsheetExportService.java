package io.dataease.api.spreadsheet;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;

import java.nio.file.Path;
import java.util.List;

/** 导出中心内部调用的扩展契约，不对外提供渲染或文件写入接口。 */
public interface SpreadsheetExportService {
    /** 从电子表格向上返回各级名称。旧版扩展或无法获取完整路径时返回空列表。 */
    default List<String> getExportPathNames(Long resourceId) {
        return List.of();
    }

    void writeWorkbook(Long resourceId, SpreadsheetExportRequest request, Path target, String callbackToken);

    /** 旧版扩展仍收到包含 sheetData 的完整请求。 */
    default void writeSnapshot(Long resourceId, SpreadsheetExportSnapshot snapshot, Path target, String callbackToken) {
        writeWorkbook(resourceId, snapshot.request(), target, callbackToken);
    }

    Object queryFrozenTable(Long resourceId, SpreadsheetExportRequest request, JsonNode query);
}
