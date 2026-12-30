package io.dataease.dataset.server;

import io.dataease.ai.scene.sql.DatasetSqlPreviewEvidence;
import io.dataease.ai.tool.datasource.SqlOutputFieldProof;
import io.dataease.api.dataset.DatasetDataApi;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.api.dataset.dto.*;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @Author Junjun
 */
@RestController
@RequestMapping("datasetData")
public class DatasetDataServer implements DatasetDataApi {
    @Resource
    private DatasetDataManage datasetDataManage;
    @Resource
    private SqlOutputFieldProof sqlOutputProof;
    @Resource
    private DatasetSqlPreviewEvidence sqlPreviewEvidence;

    @Override
    public Map<String, Object> previewData(DatasetGroupInfoDTO datasetGroupInfoDTO) throws Exception {
        datasetDataManage.checkPreviewDataPermission(datasetGroupInfoDTO);
        return datasetDataManage.previewDataWithLimit(datasetGroupInfoDTO, 0, 100, false, true);
    }

    @Override
    public List<DatasetTableFieldDTO> tableField(DatasetTableDTO datasetTableDTO) throws Exception {
        return datasetDataManage.getTableFields(datasetTableDTO);
    }

    @Override
    public SqlOutputFields sqlOutputFields(DatasetTableDTO table) throws Exception {
        if (table == null || !"sql".equalsIgnoreCase(table.getType()) || table.getIsCross() == null) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        var scope = sqlOutputProof.capture(table);
        var fields = datasetDataManage.getTableFields(table);
        return new SqlOutputFields(fields, sqlOutputProof.issue(table, scope, fields));
    }

    @Override
    public Map<String, Object> previewSql(PreviewSqlDTO dto) throws Exception {
        var scope = dto == null || dto.getDraftRevision() == null ? null : sqlPreviewEvidence.capture(dto);
        if (scope == null) return datasetDataManage.previewSqlWithLog(dto);
        var preview = datasetDataManage.previewSqlWithLog(dto, failure -> {
            String evidence = sqlPreviewEvidence.issue(dto, scope, failure);
            return evidence == null ? null : Map.of("previewEvidence", evidence);
        });
        if (preview == null) return null;
        String evidence = sqlPreviewEvidence.issue(dto, scope, null);
        if (evidence == null) return preview;
        var response = new LinkedHashMap<>(preview);
        response.put("previewEvidence", evidence);
        return response;
    }

    // @Override
    public Map<String, Object> previewSqlCheck(PreviewSqlDTO dto) throws Exception {
        return datasetDataManage.previewSql(dto);
    }

    @Override
    public List<String> getFieldEnumDs(EnumObj map) throws Exception {
        try {
            return datasetDataManage.getFieldEnumDs(map);
        } catch (Exception e) {
            if (e instanceof DEException failure && failure.getCategory() == ErrorCategory.VALIDATION) {
                throw failure;
            }
            LogUtil.error(e);
            return null;
        }
    }

    @Override
    public List<String> getFieldEnum(MultFieldValuesRequest multFieldValuesRequest) {
        try {
            return datasetDataManage.getFieldEnum(multFieldValuesRequest, true);
        } catch (Exception e) {
            LogUtil.error(e);
            return null;
        }
    }

    @Override
    public List<Map<String, Object>> getFieldEnumObj(EnumValueRequest request) throws Exception {
        try {
            return datasetDataManage.getFieldEnumObj(request);
        } catch (Exception e) {
            LogUtil.error(e);
            return null;
        }
    }

    @Override
    public Long getDatasetTotal(DatasetGroupInfoDTO datasetGroupInfoDTO) throws Exception {
        return datasetDataManage.getDatasetCountWithWhere(datasetGroupInfoDTO.getId());
    }

    @Override
    public List<BaseTreeNodeDTO> getFieldValueTree(MultFieldValuesRequest multFieldValuesRequest) throws Exception {
        try {
            return datasetDataManage.getFieldValueTree(multFieldValuesRequest);
        } catch (Exception e) {
            LogUtil.error(e);
            return null;
        }
    }
}
