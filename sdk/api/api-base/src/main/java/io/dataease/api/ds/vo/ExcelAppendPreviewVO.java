package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendPreviewVO {
    private String fileFingerprint;
    private List<ExcelSheetAppendPreview> sheets;
}
