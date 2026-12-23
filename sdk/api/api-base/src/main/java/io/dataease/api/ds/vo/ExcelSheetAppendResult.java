package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSheetAppendResult {
    /** 来源 Sheet 名（追加文件中的 sheet 名称） */
    private String sheetName;
    /** 目标表展示名；同一来源 Sheet 追加到多个目标表时用于区分结果 */
    private String targetSheetName;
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
