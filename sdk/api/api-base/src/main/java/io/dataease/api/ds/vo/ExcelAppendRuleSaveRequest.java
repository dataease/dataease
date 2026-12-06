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
    /** 规则版本，保存时用于乐观并发校验；服务端保存后自增。 */
    private Integer version;
    /** 规则最近一次保存时间戳（毫秒）。 */
    private Long savedAt;
}
