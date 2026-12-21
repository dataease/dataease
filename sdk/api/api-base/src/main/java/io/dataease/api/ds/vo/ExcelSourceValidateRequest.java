package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSourceValidateRequest {
    /** 已持久化的远程 Excel 文件路径（loadRemoteFile 返回的 path） */
    private String fileKey;
    private List<ExcelSourceSheetValidate> sheets;
}
