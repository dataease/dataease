package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSheetAppendConfirm {
    private String sheetName;
    private List<ExcelFieldMapping> mappings;
}
