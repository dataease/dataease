package io.dataease.api.spreadsheet.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Map;

/**
 * 提交时冻结的工作簿、工作表选择与每个数据区域的有效查询条件。
 */
public record SpreadsheetExportRequest(
    @NotBlank @Pattern(regexp = "edit|preview") String source,
    @NotEmpty List<@NotBlank String> sheetIds,
    @NotBlank @Size(max = 120) String fileName,
    boolean keepFormat,
    @NotNull Map<String, Filters> conditions,
    String locale, String timeZone,
    @JsonProperty("sheetData") SpreadsheetExportText workbook,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(implementation = String.class, description = "预览导出时传入的发布版本，仅用于提交时校验") Long publishedVersion) {

    // 保留原构造方法和字符串访问入口，兼容已有扩展与历史快照。
    public SpreadsheetExportRequest(String source, String sheetData, List<String> sheetIds, String fileName,
                                    boolean keepFormat, Map<String, Filters> conditions, String locale, String timeZone) {
        this(source, sheetIds, fileName, keepFormat, conditions, locale, timeZone, SpreadsheetExportText.of(sheetData));
    }

    /** 后台任务仅依赖已冻结的内容，后续重试不再校验当前发布版本。 */
    public SpreadsheetExportRequest(String source, List<String> sheetIds, String fileName, boolean keepFormat,
                                    Map<String, Filters> conditions, String locale, String timeZone, SpreadsheetExportText workbook) {
        this(source, sheetIds, fileName, keepFormat, conditions, locale, timeZone, workbook, null);
    }

    /** 新预览只传发布版本。编辑器和旧版预览仍须上传工作簿。 */
    @JsonIgnore
    @AssertTrue(message = "{jakarta.validation.constraints.NotBlank.message}")
    public boolean isWorkbookProvided() {
        return workbook != null || ("preview".equals(source) && publishedVersion != null);
    }

    @JsonProperty("sheetData")
    @Schema(implementation = String.class)
    public SpreadsheetExportText getSheetData() {
        return workbook;
    }

    public String sheetData() {
        return workbook == null ? null : workbook.text();
    }

    public SpreadsheetExportRequest withSheetData(String data) {
        return new SpreadsheetExportRequest(source, data, sheetIds, fileName, keepFormat, conditions, locale, timeZone);
    }

    public record Filters(List<ChartExtFilterDTO> queryFilter, List<ChartExtFilterDTO> outerParamsFilter,
                          List<ChartExtFilterDTO> linkageFilters) {
    }
}
