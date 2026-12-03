package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendPreviewRequest {
    private Long datasourceId;
    /** 本地上传文件返回的文件标识；远程追加时为下载后的临时文件标识。 */
    private String fileKey;
    private String fileFingerprint;
    private List<ExcelFieldMapping> confirmedMappings;
}
