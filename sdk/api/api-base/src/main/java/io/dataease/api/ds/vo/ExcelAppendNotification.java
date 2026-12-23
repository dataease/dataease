package io.dataease.api.ds.vo;

import lombok.Data;

@Data
public class ExcelAppendNotification {
    private Long datasourceId;
    private String tableName;
    private String fingerprint;
    /** PENDING / RESOLVED */
    private String status;
    private int count;
    private Long firstTime;
    private Long lastTime;
    private String message;
}
