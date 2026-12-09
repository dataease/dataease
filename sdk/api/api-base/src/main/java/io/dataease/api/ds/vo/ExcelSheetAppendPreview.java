package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class ExcelSheetAppendPreview {
    private String sheetName;
    /** 目标表展示名（已有数据源表名），用于本地 Excel 追加时区分目标表与来源 Sheet */
    private String targetSheetName;
    /** MATCHED / MISSING_SHEET / AMBIGUOUS_HEADER / INVALID */
    private String status;
    private List<String> sourceColumns;
    private List<String> targetFields;
    /** 目标字段展示类型：字段名 -> 类型（如 文本、文本（32）、数值、时间） */
    private Map<String, String> targetFieldTypes;
    private List<ExcelFieldMapping> mappings;
    private List<String> missingFields;
    private List<String> newColumns;
    private List<String> duplicateColumns;
    /** 目标表主键字段（TableField.primaryKey = true） */
    private List<String> primaryKeys;
    private int estimatedRows;
    private int skipRows;
    private int errorRows;
    private List<ExcelAppendError> errors;
    /** 预览用样例数据（与 sourceColumns 对齐，最多 9 行） */
    private List<String[]> data;
}
