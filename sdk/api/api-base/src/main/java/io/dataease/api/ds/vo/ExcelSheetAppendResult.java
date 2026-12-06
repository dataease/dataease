package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSheetAppendResult {
    private String sheetName;
    /** SUCCESS / FAILED / DUPLICATE / EMPTY */
    private String status;
    private int readRows;
    private int blankRows;
    private int insertedRows;
    private int updatedRows;
    private int skippedRows;
    private int errorRows;
    private List<ExcelAppendError> errors;
}
