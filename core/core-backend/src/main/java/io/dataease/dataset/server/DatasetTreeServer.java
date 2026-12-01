package io.dataease.dataset.server;


import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.api.dataset.DatasetTreeApi;
import io.dataease.api.dataset.dto.DataSetExportRequest;
import io.dataease.api.dataset.dto.DatasetNodeDTO;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.dataset.vo.DataSetBarVO;
import io.dataease.constant.LogOT;
import io.dataease.constant.LogST;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.constant.XpackSettingConstants;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.exportCenter.manage.ExportCenterDownLoadManage;
import io.dataease.exportCenter.manage.ExportCenterManage;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.view.dto.*;
import io.dataease.log.DeLog;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.model.ResourceDeleteRequest;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.RootFolderCreatePermissionManage;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


import java.util.*;


@RestController
@RequestMapping("datasetTree")
public class DatasetTreeServer implements DatasetTreeApi {
    @Resource
    private CoreResourceMoveStore resourceMoveStore;

    @Resource
    private DatasetGroupManage datasetGroupManage;
    @Resource
    private io.dataease.dataset.dao.auto.mapper.CoreDatasetGroupRepository coreDatasetGroupRepository;
    @Resource
    private RootFolderCreatePermissionManage rootFolderCreatePermissionManage;
    @Resource
    private ExportCenterManage exportCenterManage;
    @Resource
    private ExportCenterDownLoadManage exportCenterDownLoadManage;


    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, st = LogST.DATASET)
    @Override
    public DatasetGroupInfoDTO save(DatasetGroupInfoDTO datasetNodeDTO) throws Exception {
        if (datasetNodeDTO.getId() == null) {
            rootFolderCreatePermissionManage.check(datasetNodeDTO.getPid(), BusiResourceEnum.DATASET);
        } else if (datasetNodeDTO.getPid() != null) {
            var saved = coreDatasetGroupRepository.findById(datasetNodeDTO.getId()).orElseThrow(() ->
                    io.dataease.exception.DEException.of(io.dataease.exception.ErrorCategory.NOT_FOUND,
                            "i18n_error_not_found"));
            if (!Objects.equals(saved.getPid(), datasetNodeDTO.getPid())) {
                rootFolderCreatePermissionManage.check(datasetNodeDTO.getPid(), BusiResourceEnum.DATASET);
            }
        }
        return datasetGroupManage.save(datasetNodeDTO, false, true);
    }

    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, st = LogST.DATASET)
    @Override
    public DatasetNodeDTO rename(DatasetGroupInfoDTO dto) throws Exception {
        if (Boolean.TRUE.equals(dto.getOrgRoot())) {
            datasetGroupManage.innerEdit(dto);
            return dto;
        }
        return datasetGroupManage.save(dto, true, false);
    }

    @DeLog(id = "#p0.id", pid = "#p0.pid", ot = LogOT.CREATE, st = LogST.DATASET)
    @Override
    public DatasetNodeDTO create(DatasetGroupInfoDTO dto) throws Exception {
        rootFolderCreatePermissionManage.check(dto.getPid(), BusiResourceEnum.DATASET);
        return datasetGroupManage.save(dto, false, true);
    }

    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, st = LogST.DATASET)
    @Override
    public DatasetNodeDTO move(DatasetGroupInfoDTO dto) throws Exception {
        resourceMoveStore.move(BusiResourceEnum.DATASET, dto.getId(), dto.getPid(), dto);
        return dto;
    }

    @Override
    public boolean perDelete(Long id) {
        return datasetGroupManage.perDelete(id);
    }

    @DeLog(id = "#p0.id", ot = LogOT.DELETE, st = LogST.DATASET)
    @Override
    public void delete(ResourceDeleteRequest request) {
        datasetGroupManage.delete(request.getId(), Boolean.TRUE.equals(request.getRootOrgNode()));
    }


    public List<BusiNodeVO> tree(BusiNodeRequest request) {
        return datasetGroupManage.tree(request);
    }

    @Override
    public DataSetBarVO barInfo(Long id) {
        return datasetGroupManage.queryBarInfo(id);
    }

    @Override
    public DatasetGroupInfoDTO get(Long id) throws Exception {
        return datasetGroupManage.getDatasetGroupInfoDTO(id, "preview");
    }

    @Override
    public DatasetGroupInfoDTO details(Long id) throws Exception {
        return datasetGroupManage.getDetail(id);
    }

    @Override
    public List<DatasetTableDTO> panelGetDsDetails(List<Long> ids) throws Exception {
        return datasetGroupManage.getDetail(ids);
    }

    @Override
    public List<SqlVariableDetails> getSqlParams(List<Long> ids) throws Exception {
        return datasetGroupManage.getSqlParams(ids);
    }

    @Override
    public List<DatasetTableDTO> detailWithPerm(List<Long> ids) throws Exception {
        return datasetGroupManage.getDetailWithPerm(ids);
    }

    @Override
    public void exportDataset(DataSetExportRequest request, HttpServletResponse response) throws Exception {
        boolean embeddedSyncExport = !StringUtils.equalsIgnoreCase(exportCenterManage.singleValue(XpackSettingConstants.EMBEDDED_EXPORT_MODE), "async");
        if (request.isDataEaseBi() && embeddedSyncExport) {
            exportCenterDownLoadManage.downloadDataset(request, response);
        } else {
            exportCenterManage.addTask(request.getId(), "dataset", request);
        }
    }

}
