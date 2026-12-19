package io.dataease.api.dataset.union;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.dataease.resource.move.ResourceMoveOptions;
import io.dataease.api.chart.dto.DeSortField;
import io.dataease.api.dataset.dto.DatasetNodeDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import lombok.Data;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @Author Junjun
 */
@Data
public class DatasetGroupInfoDTO extends DatasetNodeDTO implements ResourceMoveOptions {
    private List<UnionDTO> union;// 关联数据集

    private List<DeSortField> sortFields;// 自定义排序（如仪表板查询组件）

    private Map<String, List> data;

    private List<DatasetTableFieldDTO> allFields;

    private String sql;

    private Long total;

    private String creator;

    private String updater;

    /** Optional target for the calculated-field editor's manual validation. */
    private Long previewFieldId;

    /** Only supplied on first save of a dataset edited with an assistant. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private UUID aiDatasetDraftId;

    private Boolean isCross;

    private Boolean keepUser;
    private Boolean keepRole;
    private Boolean cascade;
    private Long expectedTargetOrgId;
    private Long expectedSourcePid;
    private Long expectedSourceOrgId;
}
