package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSourceSheetValidate {
    /** 来源 Sheet 名 */
    private String sheetName;
    private List<ExcelSourceFieldValidate> fields;
}
