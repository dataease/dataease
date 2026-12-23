package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelSheetAppendConfirm {
    /** 来源 Sheet 名（追加文件中的 sheet 名称） */
    private String sheetName;
    /** 目标表展示名（已有数据源表名）；为空时回退到按来源 Sheet 名称匹配目标表 */
    private String targetSheetName;
    private List<ExcelFieldMapping> mappings;
}
