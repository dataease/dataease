package io.dataease.api.dataset.dto;

import lombok.Data;

/**
 * @Author Junjun
 */
@Data
public class PreviewSqlDTO {
    private String tableId;
    private String sql;
    private Long datasourceId;
    private String sqlVariableDetails;
    private Boolean isCross;
    /** Optional editor revision for a verifiable manual preview. */
    private Integer draftRevision;
    private String previewRunId;
}
