package io.dataease.api.ds.vo;

import lombok.Data;

import java.util.List;

@Data
public class ExcelAppendRuleSaveRequest {
    private Long datasourceId;
    /** 计划 cron，与现有数据源同步计划一致。 */
    private String cron;
    private ExcelDedupRule dedupRule;
    private List<ExcelSheetAppendConfirm> sheets;
}
