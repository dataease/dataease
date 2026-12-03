package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSheetAppendPreview {
    private String sheetName;
    /** MATCHED / MISSING_SHEET / AMBIGUOUS_HEADER / INVALID */
    private String status;
    private List<String> sourceColumns;
    private List<String> targetFields;
    private List<ExcelFieldMapping> mappings;
    private List<String> missingFields;
    private List<String> newColumns;
    private List<String> duplicateColumns;
    private int estimatedRows;
    private int skipRows;
    private int errorRows;
    private List<ExcelAppendError> errors;
}
