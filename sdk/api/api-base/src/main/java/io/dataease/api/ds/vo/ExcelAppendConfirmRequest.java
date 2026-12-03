package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendConfirmRequest {
    private Long datasourceId;
    /** 已上传/下载文件的路径，与 preview 请求中的 fileKey 一致。 */
    private String fileKey;
    private String fileFingerprint;
    private ExcelDedupRule dedupRule;
    private List<ExcelSheetAppendConfirm> sheets;
}
