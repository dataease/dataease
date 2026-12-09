package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendBatchResult {
    private Long batchId;
    private String status;
    private String fileFingerprint;
    private List<ExcelSheetAppendResult> sheets;
    private Long createdAt;
}
