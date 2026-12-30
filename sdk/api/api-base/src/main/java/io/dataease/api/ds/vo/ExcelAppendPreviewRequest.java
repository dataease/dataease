package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendPreviewRequest {
    private Long datasourceId;
    /** 本地上传文件返回的文件标识；远程追加时为下载后的临时文件标识。 */
    private String fileKey;
    /** 原始文件名，CSV 二次解析时用于恢复 excelLabel。 */
    private String fileName;
    private String fileFingerprint;
    private List<ExcelFieldMapping> confirmedMappings;
    /** 已保存的追加 Sheet 匹配（targetSheetName -> sheetName），用于名称不一致时恢复用户上次选择的来源 Sheet。 */
    private List<ExcelSheetAppendConfirm> confirmedSheets;
}
