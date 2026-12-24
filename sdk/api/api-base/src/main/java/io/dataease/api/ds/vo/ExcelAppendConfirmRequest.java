package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendConfirmRequest {
    private Long datasourceId;
    /** 已上传/下载文件的路径，与 preview 请求中的 fileKey 一致。 */
    private String fileKey;
    /** 原始文件名，CSV 二次解析时用于恢复 excelLabel。 */
    private String fileName;
    /** 客户端可选的指纹，仅用于幂等/重复识别；服务端会以解析后的内容重新计算。 */
    private String fileFingerprint;
    /** 重复内容二次确认追加标记；true 表示忽略重复保护强制追加。 */
    private Boolean force;
    private ExcelDedupRule dedupRule;
    private List<ExcelSheetAppendConfirm> sheets;
}
