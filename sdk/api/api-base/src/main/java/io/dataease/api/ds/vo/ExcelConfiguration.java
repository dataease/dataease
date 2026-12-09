package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelConfiguration {
    private String url;
    private Integer maxFileSizeMb;
    private Integer transferTimeoutSeconds;
    private List<ExcelSheetData> sheets;
    private String userName;
    private String passwd;
    private String domain;
    /** 远程 Excel 追加规则 JSON，仅追加模式使用。 */
    private String excelAppendRule;
}
