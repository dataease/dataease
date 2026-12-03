package io.dataease.api.spreadsheet.dto;

import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Map;

/**
 * 提交时冻结的工作簿、工作表选择与每个数据区域的有效查询条件。
 */
public record SpreadsheetExportRequest(
    @NotBlank @Pattern(regexp = "edit|preview")String source,
    @NotBlank String sheetData,
    @NotEmpty List<@NotBlank String> sheetIds,
    @NotBlank @Size(max = 120) String fileName,
    boolean keepFormat,
    @NotNull Map<String, Filters> conditions,
    String locale, String timeZone) {

    public record Filters(List<ChartExtFilterDTO> queryFilter, List<ChartExtFilterDTO> outerParamsFilter,
                          List<ChartExtFilterDTO> linkageFilters) {
    }
}
