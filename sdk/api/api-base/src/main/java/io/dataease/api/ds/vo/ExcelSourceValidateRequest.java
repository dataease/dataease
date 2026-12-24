package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSourceValidateRequest {
    /** 已持久化的远程 Excel 文件路径（loadRemoteFile 返回的 path） */
    private String fileKey;
    /** 原始文件名，CSV 二次解析时用于恢复 excelLabel；缺省时后端使用选中表名兜底。 */
    private String fileName;
    private List<ExcelSourceSheetValidate> sheets;
}
