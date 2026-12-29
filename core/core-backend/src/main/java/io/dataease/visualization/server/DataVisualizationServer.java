package io.dataease.visualization.server;
import io.dataease.ai.scene.visualization.VisualizationLinkageEdits;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.LockedResourceManageCheck;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.utils.LogUtil;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.querydsl.core.types.Projections;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.auth.vo.PermissionValVO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.result.ResultCode;
import io.dataease.api.report.bo.DatasetPermissionTemplate;
import io.dataease.api.template.dto.TemplateManageFileDTO;
import io.dataease.api.template.dto.VisualizationTemplateExtendDataDTO;
import io.dataease.api.visualization.DataVisualizationApi;
import io.dataease.api.visualization.dto.VisualizationViewTableDTO;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.api.visualization.request.VisualizationAppExportRequest;
import io.dataease.api.visualization.request.VisualizationWorkbranchQueryRequest;
import io.dataease.api.visualization.vo.*;
import io.dataease.auth.DeLinkPermit;
import io.dataease.chart.dao.auto.mapper.CoreChartViewRepository;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.commons.constants.DataVisualizationConstants;
import io.dataease.commons.constants.OptConstants;
import io.dataease.commons.utils.EntityConverter;
import io.dataease.constant.CommonConstants;
import io.dataease.constant.LogOT;
import io.dataease.dao.auto.entity.*;
import io.dataease.dao.auto.repo.CoreDatasetTableFieldRepository;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.dataset.dao.auto.mapper.CoreDatasetGroupRepository;
import io.dataease.dataset.dao.auto.mapper.CoreDatasetTableRepository;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.dataset.utils.DatasetUtils;
import io.dataease.datasource.dao.auto.entity.QCoreDatasourceTask;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.resource.RootFolderCreatePermissionManage;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.chart.manage.ChartConfigConverter;
import io.dataease.i18n.Translator;
import io.dataease.license.config.XpackInteract;
import io.dataease.license.manage.CoreLicManage;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.log.DeLog;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.model.ResourceDeleteRequest;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.result.PageResult;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.system.manage.CoreUserManage;
import io.dataease.template.dao.auto.entity.VisualizationTemplate;
import io.dataease.template.dao.auto.entity.VisualizationTemplateExtendData;
import io.dataease.template.dao.auto.mapper.VisualizationTemplateExtendDataRepository;
import io.dataease.template.dao.auto.mapper.VisualizationTemplateRepository;
import io.dataease.template.manage.TemplateCenterManage;
import io.dataease.utils.*;
import io.dataease.visualization.dao.auto.entity.*;
import io.dataease.visualization.dao.auto.mapper.*;
import io.dataease.visualization.manage.*;
import io.dataease.visualization.utils.VisualizationUtils;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;


@RestController
@RequestMapping("/dataVisualization")
public class DataVisualizationServer implements DataVisualizationApi {
    @Resource
    private ResourceMoveGuard resourceMoveGuard;
    @Resource
    private LockedResourceManageCheck lockedResourceManageCheck;

    @Resource
    private CoreResourceMoveStore resourceMoveStore;

    @Resource
    private RootFolderCreatePermissionManage rootFolderCreatePermissionManage;

    private BusiResourceEnum destinationType(String type) {
        if ("dashboard".equals(type)) return BusiResourceEnum.PANEL;
        if ("dataV".equals(type)) return BusiResourceEnum.SCREEN;
        throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
    }
    @Autowired
    private ImportedImageManage importedImages;
    @Resource
    private JPAQueryFactory queryFactory;
    @Resource
    private CoreChartViewRepository coreChartViewRepository;
    @Resource
    private DataVisualizationInfoRepository dataVisualizationInfoRepository;

    @Resource
    private PerBusiResourceRepository perBusiResourceRepository;

    @Resource
    private ChartViewManege chartViewManege;

    @Resource
    private CoreVisualizationManage coreVisualizationManage;

    @Resource
    private VisualizationDraftManage visualizationDraftManage;

    @Resource
    private VisualizationLinkageEdits visualizationLinkageEdits;

    @Resource
    private VisualizationPublishValidator publishValidator;

    @Resource
    private ChartDataManage chartDataManage;

    @Resource
    private VisualizationTemplateRepository visualizationTemplateRepository;

    @Resource
    private TemplateCenterManage templateCenterManage;

    @Resource
    private StaticResourceServer staticResourceServer;

    @Resource
    private VisualizationTemplateExtendDataRepository templateExtendDataRepository;

    @Resource
    private CoreOptRecentManage coreOptRecentManage;

    @Resource
    private VisualizationWatermarkRepository visualizationWatermarkRepository;

    @Resource
    private DatasetGroupManage datasetGroupManage;

    @Resource
    private CoreDatasetGroupRepository coreDatasetGroupRepository;

    @Resource
    private CoreDatasetTableRepository coreDatasetTableRepository;

    @Resource
    private CoreDatasetTableFieldRepository coreDatasetTableFieldRepository;

    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;

    @Resource
    private CoreBusiManage coreBusiManage;

    @Resource
    private CoreLicManage coreLicManage;

    @Resource
    private CoreUserManage coreUserManage;
    @Resource
    private CorePermissionManage corePermissionManage;
    @Resource
    private DatasourceServer datasourceServer;

    @Resource
    private SnapshotDataVisualizationInfoRepository snapshotDataVisualizationInfoRepository;
    @Resource
    @Autowired
    private VisualizationLinkJumpRepository visualizationLinkJumpRepository;
    @Autowired
    private VisualizationLinkageRepository visualizationLinkageRepository;

    @Override
    public DataVisualizationVO findCopyResource(Long dvId, String busiFlag) {
        DataVisualizationInfo resource = requireVisualizationDraftAccess(dvId);
        if (!Objects.equals(resource.getPid(), -1L)) {
            denyVisualizationRead();
        }
        DataVisualizationVO result = Objects.requireNonNull(CommonBeanFactory.proxy(this.getClass())).findById(new DataVisualizationBaseRequest(dvId, resource.getType(), CommonConstants.RESOURCE_TABLE.SNAPSHOT, DataVisualizationConstants.QUERY_SOURCE.MAIN_EDIT));
        if (result != null && result.getPid() == -1) {
            return result;
        } else {
            return null;
        }
    }

    @DeLinkPermit("#p0.id")
    @DeLog(id = "#p0.id", ot = LogOT.READ, stExp = "#p0.busiFlag")
    @Override
    @XpackInteract(value = "dataVisualizationServer", original = true)
    public DataVisualizationVO findById(DataVisualizationBaseRequest request) {
        Long dvId = request.getId();
        String busiFlag = request.getBusiFlag();
        String resourceTable = StringUtils.defaultIfBlank(request.getResourceTable(), CommonConstants.RESOURCE_TABLE.CORE)
                .trim().toLowerCase(Locale.ROOT);
        if (!CommonConstants.RESOURCE_TABLE.CORE.equals(resourceTable)
                && !CommonConstants.RESOURCE_TABLE.SNAPSHOT.equals(resourceTable)) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        request.setResourceTable(resourceTable);
        if (CommonConstants.RESOURCE_TABLE.SNAPSHOT.equals(resourceTable)
                || DataVisualizationConstants.QUERY_SOURCE.MAIN_EDIT.equals(request.getSource())) {
            // Authorize before reading drafts or recovering a snapshot, regardless of the claimed source.
            DataVisualizationInfo resource = requireVisualizationDraftAccess(dvId);
            busiFlag = resource.getType();
            request.setBusiFlag(busiFlag);
        }
        if (DataVisualizationConstants.QUERY_SOURCE.MAIN_EDIT.equals(request.getSource())) {
            visualizationDraftManage.initializeSnapshot(dvId);
        }
        DataVisualizationVO result = coreVisualizationManage.findDvInfo(dvId, busiFlag, resourceTable);
        if (result != null) {
            if (CommonConstants.RESOURCE_TABLE.CORE.equals(resourceTable)
                    && !Objects.equals(result.getStatus(), CommonConstants.DV_STATUS.PUBLISHED)
                    && !Objects.equals(result.getStatus(), CommonConstants.DV_STATUS.SAVED_UNPUBLISHED)) {
                throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_resource_not_published");
            }
            // get creator
            String userName = null;
            if (StringUtils.isNotEmpty(result.getCreateBy())) {
                userName = coreUserManage.getUserName(Long.valueOf(result.getCreateBy()));
            }
            if (StringUtils.isNotBlank(userName)) {
                result.setCreatorName(userName);
            }
            //获取图表信息
            List<ChartViewDTO> chartViewDTOS = chartViewManege.listForCanvas(dvId, resourceTable);
            if (!CollectionUtils.isEmpty(chartViewDTOS)) {
                Set<Long> viewIds = VisualizationUtils.canvasViewIds(result.getComponentData());
                Map<Long, ChartViewDTO> viewInfo = chartViewDTOS.stream()
                        .filter(item -> viewIds.contains(item.getId()))
                        .collect(Collectors.toMap(ChartViewDTO::getId, chartView -> chartView));
                result.setCanvasViewInfo(viewInfo);
            }
            VisualizationWatermark watermark = visualizationWatermarkRepository.findById("system_default").orElse(null);
            VisualizationWatermarkVO watermarkVO = new VisualizationWatermarkVO();
            BeanUtils.copyBean(watermarkVO, watermark);
            result.setWatermarkInfo(watermarkVO);

            if (DataVisualizationConstants.QUERY_SOURCE.REPORT.equals(request.getSource()) && request.getTaskId() != null) {
                //获取定时报告过自定义过滤组件信息

                List<VisualizationReportFilterVO> filterVOS = coreVisualizationManage.queryReportFilter(dvId, request.getTaskId());
                if (!CollectionUtils.isEmpty(filterVOS)) {
                    Map<Long, VisualizationReportFilterVO> reportFilterInfo = filterVOS.stream().collect(Collectors.toMap(VisualizationReportFilterVO::getFilterId, filterVo -> filterVo));
                    result.setReportFilterInfo(reportFilterInfo);
                }
            }
            if (ObjectUtils.isNotEmpty(request.getShowWatermark()) && !request.getShowWatermark()) {
                VisualizationWatermarkVO watermarkInfo = result.getWatermarkInfo();
                String settingContent = null;
                if (ObjectUtils.isNotEmpty(watermarkInfo) && StringUtils.isNotBlank(settingContent = watermarkInfo.getSettingContent())) {
                    Map map = JsonUtil.parse(settingContent, Map.class);
                    map.put("enable", false);
                    settingContent = JsonUtil.toJSONString(map).toString();
                    watermarkInfo.setSettingContent(settingContent);
                    result.setWatermarkInfo(watermarkInfo);
                }
            }
            result.setWeight(9);
            return result;
        } else {
            DEException.throwException(Translator.get("i18n_resource_not_exists"));
        }
        return null;
    }

    @Override
    public VisualizationNameVO findResourceName(DataVisualizationBaseRequest request) {
        DataVisualizationInfo resource = requireVisualizationPermission(request.getId(), AuthEnum.READ);
        // Always use the published resource identity, never the caller-selected snapshot.
        return new VisualizationNameVO(resource.getId(), resource.getName());
    }

    private DataVisualizationInfo requireVisualizationPermission(Long id, AuthEnum permission) {
        DataVisualizationInfo resource = requireVisualizationResource(id);
        checkVisualizationPermission(resource, permission, visualizationAuth(resource));
        return resource;
    }

    private DataVisualizationInfo requireVisualizationResource(Long id) {
        if (id == null || id <= 0 || V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            denyVisualizationRead();
        }
        DataVisualizationInfo resource = dataVisualizationInfoRepository.findById(id).orElse(null);
        if (resource == null || Boolean.TRUE.equals(resource.getDeleteFlag())
                || !("dashboard".equals(resource.getType()) || "dataV".equals(resource.getType()))) {
            denyVisualizationRead();
        }
        return resource;
    }

    private InteractiveAuthApi visualizationAuth(DataVisualizationInfo resource) {
        // XPack permission beans can be present in community mode, but require a valid license.
        if (!LicenseUtil.licenseValid()) {
            if (!Objects.equals(V3UserUtil.getUid(), 1L) || V3UserUtil.getProxy().isProxy()
                    || !DataVisualizationConstants.NODE_TYPE.LEAF.equals(resource.getNodeType())
                    || perBusiResourceRepository.existsById(resource.getId())) {
                denyVisualizationRead();
            }
            return null;
        }
        InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
        if (auth == null) {
            denyVisualizationRead();
        }
        return auth;
    }

    private void checkVisualizationPermission(DataVisualizationInfo resource, AuthEnum permission, InteractiveAuthApi auth) {
        if (auth != null) {
            // Resolve the permission category from stored metadata, not request.busiFlag.
            auth.checkAuth(new BusiPerCheckDTO(resource.getId(), "dashboard".equals(resource.getType())
                    ? BusiResourceEnum.PANEL : BusiResourceEnum.SCREEN, permission));
        }
    }

    public DataVisualizationInfo requirePublishedVisualizationRead(Long id) {
        DataVisualizationInfo resource = requireVisualizationPermission(id, AuthEnum.READ);
        if (!"leaf".equals(resource.getNodeType()) || !Objects.equals(resource.getStatus(), CommonConstants.DV_STATUS.PUBLISHED)
                && !Objects.equals(resource.getStatus(), CommonConstants.DV_STATUS.SAVED_UNPUBLISHED)) {
            denyVisualizationRead();
        }
        return resource;
    }

    public DataVisualizationInfo requireVisualizationDraftAccess(Long id) {
        DataVisualizationInfo resource = requireVisualizationResource(id);
        InteractiveAuthApi auth = visualizationAuth(resource);
        if (Objects.equals(resource.getPid(), -1L)) {
            // Temporary copies are not registered in the permission tree; only their creator may open them.
            if (!Objects.equals(resource.getCreateBy(), String.valueOf(V3UserUtil.getUid()))
                    || V3UserUtil.getUser() == null
                    || !Objects.equals(resource.getOrgId(), V3UserUtil.getUser().getOid())) {
                denyVisualizationRead();
            }
        } else {
            if (auth != null) {
                PermissionValVO permission = auth.queryAuth(id);
                if (permission == null || permission.getWeight() < AuthEnum.MANAGE.getWeight()) {
                    denyVisualizationRead();
                }
            }
            checkVisualizationPermission(resource, AuthEnum.MANAGE, auth);
        }
        return resource;
    }

    private void denyVisualizationRead() {
        DEException.throwException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
    }

    @Override
    public DataVisualizationVO findNameById(DataVisualizationBaseRequest request) {
        return coreVisualizationManage.findDvInfo(request.getId(), request.getBusiFlag(), request.getResourceTable());
    }

    public void checkSaveDestination(DataVisualizationBaseRequest request) {
        rootFolderCreatePermissionManage.check(request.getPid(), destinationType(request.getType()));
        if (request.getAppData() != null) {
            rootFolderCreatePermissionManage.check(request.getDatasetFolderPid(),
                    BusiResourceEnum.DATASET);
        }
    }

    @DeLog(id = "#p0.id", pid = "#p0.pid", ot = LogOT.CREATE, stExp = "#p0.type")
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public String saveCanvas(DataVisualizationBaseRequest request) throws Exception {
        var resourceType = destinationType(request.getType());
        Long expectedCanvasOrg = resourceMoveStore.checkCreationDestination(resourceType, request.getPid());
        Long expectedDatasetOrg = request.getAppData() == null ? null
                : resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASET, request.getDatasetFolderPid());
        /*
         * 发布兼容逻辑
         * saveCanvas 为初次保存 包括 模板 应用 普通创建 所有变更操作都走snapshot表
         * 1.如果是文件夹直接保存在主表中，如果是仪表板（数据大屏），主表和镜像表各保存一份 主表仅作为权限和预览控制此时主表状态为‘未发布’
         * 2.编辑检查：如果存在未发布的仪表板snapshot，则默认加载snapshot进行编辑所有操作均为snapshot操作
         * 3.发布（重新发布）：将snapshot表中的所有数据复制到主表中，同时变更主表状态为‘已发布’
         * 4.如果对已发布的仪表板编辑并存在已保存的镜像，此时仪表板状态为‘已保存未发布’
         */
        boolean isAppSave = false;
        Long time = System.currentTimeMillis();
        // 如果是应用 则新进行应用校验 数据集名称和 数据源名称校验
        VisualizationExport2AppVO appData = request.getAppData();
        Map<Long, Long> dsGroupIdMap = new HashMap<>();
        List<DatasetGroupInfoDTO> newDsGroupInfo = new ArrayList<>();
        Map<Long, Long> dsTableIdMap = new HashMap<>();
        Map<Long, Long> dsTableFieldsIdMap = new HashMap<>();
        List<CoreDatasetTableField> dsTableFieldsList = new ArrayList();
        Map<Long, Long> datasourceIdMap = new HashMap<>();
        Map<Long, Map<String, String>> dsTableNamesMap = new HashMap<>();
        List<Long> newDatasourceId = new ArrayList<>();
        List<Long> excelDatasourceId = new ArrayList<>();
        Map<Long, Long> linkageIdMap = new HashMap<>();
        Map<Long, Long> linkageFieldIdMap = new HashMap<>();
        Map<Long, Long> linkJumpIdMap = new HashMap<>();
        Map<Long, Long> linkJumpInfoIdMap = new HashMap<>();
        Map<String, String> excelTableNamesMap = new HashMap<>();
        if (appData != null) {
            isAppSave = true;
            try {
                List<AppCoreDatasourceVO> appCoreDatasourceVO = appData.getDatasourceInfo();

                //  app 数据源 excel 表名映射
                appCoreDatasourceVO.forEach(datasourceOld -> {
                    newDatasourceId.add(datasourceOld.getSystemDatasourceId());
                    // Excel 数据表明映射
                    if (StringUtils.isNotEmpty(datasourceOld.getConfiguration())) {
                        if (datasourceOld.getType().equals(DatasourceConfiguration.DatasourceType.API.name())) {
                            DEException.throwException(Translator.get("i18n_app_error_no_api"));
                        } else if (datasourceOld.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name()) || datasourceOld.getType().equals(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
                            dsTableNamesMap.put(datasourceOld.getId(), ExcelUtils.getTableNamesMap(datasourceOld.getType(), datasourceOld.getConfiguration()));
                        } else if (datasourceOld.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
                            dsTableNamesMap.put(datasourceOld.getId(), (Map<String, String>) datasourceServer.invokeMethod(datasourceOld.getType(), "getTableNamesMap", String.class, datasourceOld.getConfiguration()));
                        }
                    }
                });

                List<CoreDatasource> systemDatasource = coreDatasourceRepository.findAllById(newDatasourceId);
                systemDatasource.forEach(datasourceNew -> {
                    // Excel 数据表明映射
                    if (StringUtils.isNotEmpty(datasourceNew.getConfiguration())) {
                        if (datasourceNew.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name()) || datasourceNew.getType().equals(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
                            dsTableNamesMap.put(datasourceNew.getId(), ExcelUtils.getTableNamesMap(datasourceNew.getType(), datasourceNew.getConfiguration()));
                        } else if (datasourceNew.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
                            dsTableNamesMap.put(datasourceNew.getId(), (Map<String, String>) datasourceServer.invokeMethod(datasourceNew.getType(), "getTableNamesMap", String.class, datasourceNew.getConfiguration()));
                        }
                    }
                });
                datasourceIdMap.putAll(appData.getDatasourceInfo().stream().collect(Collectors.toMap(AppCoreDatasourceVO::getId, AppCoreDatasourceVO::getSystemDatasourceId)));
                Long datasetFolderPid = request.getDatasetFolderPid();
                String datasetFolderName = request.getDatasetFolderName();
                //新建数据集分组
                DatasetGroupInfoDTO datasetFolderNewRequest = new DatasetGroupInfoDTO();
                datasetFolderNewRequest.setName(datasetFolderName);
                datasetFolderNewRequest.setNodeType("folder");
                datasetFolderNewRequest.setPid(datasetFolderPid);
                resourceMoveGuard.lock();
                if (!Objects.equals(expectedDatasetOrg,
                        resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASET, datasetFolderPid))) {
                    throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
                }
                DatasetGroupInfoDTO datasetFolderNew = datasetGroupManage.save(datasetFolderNewRequest, false, false);
                Long datasetFolderNewId = datasetFolderNew.getId();
                //新建数据集
                appData.getDatasetGroupsInfo().forEach(appDatasetGroup -> {
                    if ("dataset".equals(appDatasetGroup.getNodeType())) {
                        Long oldId = appDatasetGroup.getId();
                        Long newId = IDUtils.snowID();
                        DatasetGroupInfoDTO datasetNewRequest = new DatasetGroupInfoDTO();
                        BeanUtils.copyBean(datasetNewRequest, appDatasetGroup);
                        datasetNewRequest.setId(newId);
                        datasetNewRequest.setCreateBy(V3UserUtil.getUid() + "");
                        datasetNewRequest.setUpdateBy(V3UserUtil.getUid() + "");
                        datasetNewRequest.setCreateTime(time);
                        datasetNewRequest.setLastUpdateTime(time);
                        datasetNewRequest.setPid(datasetFolderNewId);
                        try {
                            newDsGroupInfo.add(datasetNewRequest);
                            dsGroupIdMap.put(oldId, newId);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }

                });
                // 新建数据集表
                appData.getDatasetTablesInfo().forEach(appCoreDatasetTableVO -> {
                    Long oldId = appCoreDatasetTableVO.getId();
                    Long newId = IDUtils.snowID();
                    CoreDatasetTable datasetTable = new CoreDatasetTable();
                    BeanUtils.copyBean(datasetTable, appCoreDatasetTableVO);
                    datasetTable.setDatasetGroupId(dsGroupIdMap.get(datasetTable.getDatasetGroupId()));
                    datasetTable.setId(newId);
                    datasetTable.setDatasourceId(datasourceIdMap.get(datasetTable.getDatasourceId()));
                    coreDatasetTableRepository.saveAndFlush(datasetTable);
                    dsTableIdMap.put(oldId, newId);

                });
                // 新建数据字段
                appData.getDatasetTableFieldsInfo().forEach(appDsTableFields -> {
                    Long oldId = appDsTableFields.getId();
                    Long newId = IDUtils.snowID();
                    CoreDatasetTableField dsDsField = new CoreDatasetTableField();
                    BeanUtils.copyBean(dsDsField, appDsTableFields);
                    dsDsField.setDatasetGroupId(dsGroupIdMap.get(dsDsField.getDatasetGroupId()));
                    dsDsField.setDatasetTableId(dsTableIdMap.get(dsDsField.getDatasetTableId()));
                    dsDsField.setDatasourceId(datasourceIdMap.get(dsDsField.getDatasourceId()));
                    dsDsField.setId(newId);
                    dsTableFieldsList.add(dsDsField);
                    dsTableFieldsIdMap.put(oldId, newId);
                });

                // dsTableFields 中存在计算字段在OriginName中 也需要替换
                dsTableFieldsList.forEach(dsTableFields -> {
                    dsTableFieldsIdMap.forEach((key, value) -> {
                        dsTableFields.setOriginName(dsTableFields.getOriginName().replaceAll(key.toString(), value.toString()));
                    });
                    coreDatasetTableFieldRepository.saveAndFlush(dsTableFields);
                });

                // All imported datasets share this newly created folder and the same structure lock.
                resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASET, datasetFolderNewId);
                List<String> dsGroupNameSave = new ArrayList<>();
                // 持久化数据集
                newDsGroupInfo.forEach(dsGroup -> {
                    dsTableIdMap.forEach((key, value) -> {
                        dsGroup.setInfo(dsGroup.getInfo().replaceAll(key.toString(), value.toString()));
                    });

                    dsTableFieldsIdMap.forEach((key, value) -> {
                        dsGroup.setInfo(dsGroup.getInfo().replaceAll(key.toString(), value.toString()));
                    });

                    datasourceIdMap.forEach((key, value) -> {
                        dsGroup.setInfo(dsGroup.getInfo().replaceAll(key.toString(), value.toString()));
                        //表名映射更新
                        Map<String, String> appDsTableNamesMap = dsTableNamesMap.get(key);
                        Map<String, String> systemDsTableNamesMap = dsTableNamesMap.get(value);
                        if (MapUtils.isNotEmpty(appDsTableNamesMap)) {
                            appDsTableNamesMap.forEach((keyName, valueName) -> {
                                // 检查是否都只有一个元素
                                boolean bothHaveSingleEntry = appDsTableNamesMap.size() == 1 &&
                                        systemDsTableNamesMap != null &&
                                        systemDsTableNamesMap.size() == 1;
                                if (bothHaveSingleEntry) {
                                    // 直接使用 systemDsTableNamesMap 的第一个值
                                    String firstSystemValue = systemDsTableNamesMap.values().iterator().next();
                                    dsGroup.setInfo(dsGroup.getInfo().replaceAll(valueName, firstSystemValue));
                                    excelTableNamesMap.put(valueName, firstSystemValue);
                                } else if (MapUtils.isNotEmpty(systemDsTableNamesMap) &&
                                        StringUtils.isNotEmpty(systemDsTableNamesMap.get(keyName))) {
                                    dsGroup.setInfo(dsGroup.getInfo().replaceAll(valueName, systemDsTableNamesMap.get(keyName)));
                                } else {
                                    dsGroup.setInfo(dsGroup.getInfo().replaceAll(valueName, "excel_can_not_find"));
                                }
                            });
                        }

                    });
                    if (dsGroupNameSave.contains(dsGroup.getName())) {
                        dsGroup.setName(dsGroup.getName() + "-" + UUID.randomUUID().toString());
                    }
                    dsGroupNameSave.add(dsGroup.getName());
                    if (dsGroup.getIsCross() == null) {
                        if (dsGroup.getUnion() == null) {
                            dsGroup.setUnion(JsonUtil.parseList(dsGroup.getInfo(), new TypeReference<>() {
                            }));
                        }
                        datasetGroupManage.mergeDatasetCrossDefault(dsGroup);
                    }
                    datasetGroupManage.innerSave(dsGroup);
                });

            } catch (Exception e) {
                LogUtil.error(e);
                DEException.throwException(e);
            }
            // 更换主数据内容
            AtomicReference<String> componentDataStr = new AtomicReference<>(request.getComponentData());
            dsGroupIdMap.forEach((key, value) -> {
                componentDataStr.set(componentDataStr.get().replaceAll(key.toString(), value.toString()));
            });
            dsTableIdMap.forEach((key, value) -> {
                componentDataStr.set(componentDataStr.get().replaceAll(key.toString(), value.toString()));
            });

            dsTableFieldsIdMap.forEach((key, value) -> {
                componentDataStr.set(componentDataStr.get().replaceAll(key.toString(), value.toString()));
            });

            datasourceIdMap.forEach((key, value) -> {
                componentDataStr.set(componentDataStr.get().replaceAll(key.toString(), value.toString()));
                //表名映射更新
                Map<String, String> appDsTableNamesMap = dsTableNamesMap.get(key);
                Map<String, String> systemDsTableNamesMap = dsTableNamesMap.get(value);
                if (MapUtils.isNotEmpty(appDsTableNamesMap) && MapUtils.isNotEmpty(systemDsTableNamesMap)) {
                    appDsTableNamesMap.forEach((keyName, valueName) -> {
                        if (StringUtils.isNotEmpty(systemDsTableNamesMap.get(keyName))) {
                            componentDataStr.set(componentDataStr.get().replaceAll(key.toString(), value.toString()));
                        }
                    });
                }

            });
            request.setComponentData(componentDataStr.get());
        }
        DataVisualizationInfo visualizationInfo = new DataVisualizationInfo();
        BeanUtils.copyBean(visualizationInfo, request);
        visualizationInfo.setNodeType(request.getNodeType() == null ? DataVisualizationConstants.NODE_TYPE.LEAF : request.getNodeType());
        if (request.getSelfWatermarkStatus() != null && request.getSelfWatermarkStatus()) {
            visualizationInfo.setSelfWatermarkStatus(true);
        } else {
            visualizationInfo.setSelfWatermarkStatus(false);
        }
        resourceMoveGuard.lock();
        Long destinationOrg = resourceMoveStore.checkCreationDestination(resourceType, request.getPid());
        if (!Objects.equals(destinationOrg, expectedCanvasOrg)) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        visualizationInfo.setOrgId(destinationOrg);
        if (DataVisualizationConstants.RESOURCE_OPT_TYPE.COPY.equals(request.getOptType())) {
            requireOwnedProvisional(visualizationDraftManage.lock(request.getId()));
            // 复制更新 新建权限插入
            dataVisualizationInfoRepository.deleteById(request.getId());
            snapshotDataVisualizationInfoRepository.deleteById(request.getId());
            visualizationInfo.setNodeType(DataVisualizationConstants.NODE_TYPE.LEAF);
        } else if (request.getId() != null && dataVisualizationInfoRepository.existsById(request.getId())) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        // 文件夹走默认发布 非文件夹默认未发布
        visualizationInfo.setStatus(DataVisualizationConstants.NODE_TYPE.FOLDER.equals(visualizationInfo.getNodeType()) ? CommonConstants.DV_STATUS.PUBLISHED : CommonConstants.DV_STATUS.UNPUBLISHED);
        Long newDvId = coreVisualizationManage.innerSave(visualizationInfo);
        request.setId(newDvId);
        // 还原ID信息
        Map<Long, ChartViewDTO> canvasViews = request.getCanvasViewInfo();
        if (isAppSave) {
            Map<Long, String> canvasViewsStr = VisualizationUtils.viewTransToStr(canvasViews);
            canvasViewsStr.forEach((viewId, viewInfoStr) -> {
                AtomicReference<String> mutableViewInfoStr = new AtomicReference<>(viewInfoStr);
                datasourceIdMap.forEach((key, value) -> {
                    mutableViewInfoStr.set(mutableViewInfoStr.get().replaceAll(key.toString(), value.toString()));
                });
                dsTableIdMap.forEach((key, value) -> {
                    mutableViewInfoStr.set(mutableViewInfoStr.get().replaceAll(key.toString(), value.toString()));
                });
                dsTableFieldsIdMap.forEach((key, value) -> {
                    mutableViewInfoStr.set(mutableViewInfoStr.get().replaceAll(key.toString(), value.toString()));
                });
                dsGroupIdMap.forEach((key, value) -> {
                    mutableViewInfoStr.set(mutableViewInfoStr.get().replaceAll(key.toString(), value.toString()));
                });
                canvasViewsStr.put(viewId, mutableViewInfoStr.get());
            });
            canvasViews = VisualizationUtils.viewTransToObj(canvasViewsStr);
            canvasViews.forEach((key, viewInfo) -> {
                viewInfo.setDataFrom("dataset");
                if (viewInfo.getTableId() == null) {
                    viewInfo.setTableId(viewInfo.getSourceTableId());
                }
            });
            Map<Long, Long> viewIdMap = appData.getViewIdMap();
            // visualization_linkage
            appData.getLinkages().forEach(visualizationLinkageVO -> {
                Long oldId = visualizationLinkageVO.getId();
                Long newId = IDUtils.snowID();
                VisualizationLinkage visualizationLinkage = new VisualizationLinkage();
                BeanUtils.copyBean(visualizationLinkage, visualizationLinkageVO);
                visualizationLinkage.setDvId(newDvId);
                visualizationLinkage.setId(newId);
                visualizationLinkage.setSourceViewId(viewIdMap.get(visualizationLinkage.getSourceViewId()));
                linkageIdMap.put(oldId, newId);
            });

            // visualization_linkage_field
            appData.getLinkageFields().forEach(visualizationLinkageFieldVO -> {
                Long oldId = visualizationLinkageFieldVO.getId();
                Long newId = IDUtils.snowID();
                VisualizationLinkageField visualizationLinkageField = new VisualizationLinkageField();
                BeanUtils.copyBean(visualizationLinkageField, visualizationLinkageFieldVO);
                visualizationLinkageField.setId(newId);
                visualizationLinkageField.setLinkageId(linkageIdMap.get(visualizationLinkageField.getLinkageId()));
                visualizationLinkageField.setSourceField(dsTableFieldsIdMap.get(visualizationLinkageField.getSourceField()));
                visualizationLinkageField.setTargetField(dsTableFieldsIdMap.get(visualizationLinkageField.getTargetField()));
                linkageFieldIdMap.put(oldId, newId);
            });

            // visualization_link_jump
            appData.getLinkJumps().forEach(visualizationLinkJumpVO -> {
                Long oldId = visualizationLinkJumpVO.getId();
                Long newId = IDUtils.snowID();
                VisualizationLinkJump visualizationLinkJump = new VisualizationLinkJump();
                BeanUtils.copyBean(visualizationLinkJump, visualizationLinkJumpVO);
                visualizationLinkJump.setId(newId);
                visualizationLinkJump.setSourceDvId(newDvId);
                visualizationLinkJump.setSourceViewId(viewIdMap.get(visualizationLinkJump.getSourceViewId()));
                linkJumpIdMap.put(oldId, newId);
            });

            appData.getLinkJumpInfos().forEach(visualizationLinkJumpInfoVO -> {
                Long oldId = visualizationLinkJumpInfoVO.getId();
                Long newId = IDUtils.snowID();
                VisualizationLinkJumpInfo visualizationLinkJumpInfo = new VisualizationLinkJumpInfo();
                BeanUtils.copyBean(visualizationLinkJumpInfo, visualizationLinkJumpInfoVO);
                visualizationLinkJumpInfo.setId(newId);
                visualizationLinkJumpInfo.setLinkJumpId(linkJumpIdMap.get(visualizationLinkJumpInfo.getLinkJumpId()));
                linkJumpInfoIdMap.put(oldId, newId);
            });

            // visualization_link_jump_target_view_info
            appData.getLinkJumpTargetInfos().forEach(visualizationLinkJumpTargetViewInfoVO -> {
                Long oldId = visualizationLinkJumpTargetViewInfoVO.getTargetId();
                Long newId = IDUtils.snowID();
                VisualizationLinkJumpTargetViewInfo visualizationLinkJumpTargetViewInfo = new VisualizationLinkJumpTargetViewInfo();
                BeanUtils.copyBean(visualizationLinkJumpTargetViewInfo, visualizationLinkJumpTargetViewInfoVO);
                visualizationLinkJumpTargetViewInfo.setTargetId(newId);
                visualizationLinkJumpTargetViewInfo.setLinkJumpInfoId(linkJumpInfoIdMap.get(visualizationLinkJumpTargetViewInfoVO.getLinkJumpInfoId()));
                try{
                    visualizationLinkJumpTargetViewInfoVO.setTargetFieldId(String.valueOf(dsTableFieldsIdMap.get(Long.valueOf(visualizationLinkJumpTargetViewInfoVO.getTargetFieldId()))));
                }catch (Exception e){
                    LogUtil.warn(e);
                }
            });
        }
        //保存图表信息
        saveCanvasCharts(request, VisualizationUtils.canvasViewIds(request.getComponentData()), canvasViews);
        return newDvId.toString();
    }

    @Override
    public String appCanvasNameCheck(DataVisualizationBaseRequest request) throws Exception {
        Long datasetFolderPid = request.getDatasetFolderPid();
        String datasetFolderName = request.getDatasetFolderName();
        Specification<CoreDatasetGroup> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("pid"), datasetFolderPid));
            predicates.add(cb.equal(root.get("name"), datasetFolderName));
            predicates.add(cb.equal(root.get("nodeType"), DataVisualizationConstants.NODE_TYPE.FOLDER));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        if (coreDatasetGroupRepository.exists(spec)) {
            return "repeat";
        } else {
            return "success";
        }
    }

    @Override
    public String checkCanvasChange(DataVisualizationBaseRequest request) {
        Long dvId = request.getId();
        if (dvId == null) {
            DEException.throwException("ID can not be null");
        }
        // 内容ID校验
        Specification<DataVisualizationInfo> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("id"), dvId));
            predicates.add(cb.equal(root.get("contentId"), request.getContentId()));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        if (!dataVisualizationInfoRepository.exists(spec)) {
            return "Repeat";
        }
        return "Success";
    }

    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, stExp = "#p0.type")
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DataVisualizationVO updateCanvas(DataVisualizationBaseRequest request) {
        resourceMoveGuard.lock();
        boolean contentOnly = canvasProjectionMatches(request);
        DataVisualizationInfo saved = visualizationDraftManage.lockAndCheck(request);
        if (request.getCanvasViewInfo() == null || request.getPid() == null) {
            throw io.dataease.exception.DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        if (Objects.equals(saved.getPid(), -1L)) {
            requireOwnedProvisional(saved);
        } else {
            lockedResourceManageCheck.check(saved.getId(), destinationType(saved.getType()), false);
            // Normalize before the business and permission-tree writes consume this request.
            request.setPid(saved.getPid());
        }
        if (!java.util.Objects.equals(saved.getPid(), request.getPid())) {
            if (!Objects.equals(saved.getPid(), -1L) || request.getPid() < 0) {
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
            resourceMoveStore.checkCreationDestination(destinationType(saved.getType()), request.getPid());
        }
        checkNameForWrite(request, saved);
        for (Map.Entry<Long, ChartViewDTO> ele : request.getCanvasViewInfo().entrySet()) {
            DatasetUtils.viewDecode(ele.getValue());
        }
        Long dvId = request.getId();
        Set<Long> viewIds = VisualizationUtils.canvasViewIds(request.getComponentData());
        DataVisualizationInfo visualizationInfo = new DataVisualizationInfo();
        BeanUtils.copyBean(visualizationInfo, request);
        if (request.getSelfWatermarkStatus() != null && request.getSelfWatermarkStatus()) {
            visualizationInfo.setSelfWatermarkStatus(true);
        } else {
            visualizationInfo.setSelfWatermarkStatus(false);
        }

        preserveBusinessMetadata(visualizationInfo, saved);
        visualizationInfo.setStatus(editedStatus(saved.getStatus()));
        boolean filing = Objects.equals(saved.getPid(), -1L) && !Objects.equals(saved.getPid(), request.getPid());
        if (filing) {
            if (LicenseUtil.licenseValid()) {
                coreVisualizationManage.registerProvisional(visualizationInfo);
                var registered = perBusiResourceRepository.findById(saved.getId()).orElseThrow(
                        () -> DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden"));
                if (!Objects.equals(registered.getPid(), request.getPid())
                        || !Objects.equals(registered.getRtId(), destinationType(saved.getType()).getFlag())) {
                    throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
                }
                visualizationInfo.setOrgId(registered.getOrgId());
            }
        }
        if (contentOnly) {
            coreVisualizationManage.saveDraftContent(visualizationInfo);
        } else {
            coreVisualizationManage.innerEdit(visualizationInfo);
        }
        if (filing && LicenseUtil.licenseValid() && visualizationInfo.getOrgId() == null) {
            // The generic non-null repository merge cannot clear a provisional workspace on a root filing.
            var resource = QDataVisualizationInfo.dataVisualizationInfo;
            var draft = QSnapshotDataVisualizationInfo.snapshotDataVisualizationInfo;
            queryFactory.update(resource).setNull(resource.orgId).where(resource.id.eq(dvId)).execute();
            queryFactory.update(draft).setNull(draft.orgId).where(draft.id.eq(dvId)).execute();
        }
        //保存图表信息
        saveCanvasCharts(request, viewIds, request.getCanvasViewInfo());
        return new DataVisualizationVO(visualizationInfo.getStatus());
    }

    private void saveCanvasCharts(DataVisualizationBaseRequest request, Set<Long> viewIds, Map<Long, ChartViewDTO> views) {
        Long canvas = request.getId();
        if (request.getCanvasLinkages() == null || request.getCanvasLinkages().isEmpty()) {
            chartDataManage.saveChartViewFromVisualization(viewIds, canvas, views);
            return;
        }
        if (views == null || request.getAppData() != null || "copy".equals(request.getOptType())
                || views.entrySet().stream().anyMatch(e -> e.getValue() == null || !Objects.equals(e.getKey(), e.getValue().getId())))
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        var active = new HashSet<>(viewIds);
        active.retainAll(views.keySet());
        visualizationLinkageEdits.saveWithCharts(canvas, active, request.getCanvasLinkages(),
                () -> chartDataManage.saveChartViewFromVisualization(viewIds, canvas, views));
    }

    private void preserveBusinessMetadata(DataVisualizationInfo edit, DataVisualizationInfo stored) {
        edit.setType(stored.getType());
        edit.setNodeType(stored.getNodeType());
        edit.setOrgId(stored.getOrgId());
        edit.setOrgRoot(stored.getOrgRoot());
        edit.setCreateBy(stored.getCreateBy());
        edit.setCreateTime(stored.getCreateTime());
        edit.setDeleteFlag(stored.getDeleteFlag());
        edit.setDeleteBy(stored.getDeleteBy());
        edit.setDeleteTime(stored.getDeleteTime());
    }

    private Integer editedStatus(Integer status) {
        if (Objects.equals(status, CommonConstants.DV_STATUS.PUBLISHED)) return CommonConstants.DV_STATUS.SAVED_UNPUBLISHED;
        return status;
    }

    private void requireOwnedProvisional(DataVisualizationInfo resource) {
        if (!Objects.equals(resource.getPid(), -1L)
                || !Objects.equals(resource.getCreateBy(), String.valueOf(V3UserUtil.getUid()))
                || perBusiResourceRepository.existsById(resource.getId())) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
    }

    // Content-only writes use the structure lock without advancing the permission revision.
    private boolean canvasProjectionMatches(DataVisualizationBaseRequest request) {
        if (request.getId() == null || request.getPid() == null || request.getPid() < 0 || request.getName() == null) return false;
        var v = QDataVisualizationInfo.dataVisualizationInfo;
        var info = queryFactory.select(v.pid, v.name, v.status, v.type).from(v).where(v.id.eq(request.getId())).fetchOne();
        if (info == null || !Objects.equals(info.get(v.pid), request.getPid()) || !Objects.equals(info.get(v.name), request.getName()))
            return false;
        if (!LicenseUtil.licenseValid()) return true;
        var per = QPerBusiResource.perBusiResource;
        Integer nextStatus = editedStatus(info.get(v.status));
        if (nextStatus == null) return false;
        return queryFactory.selectOne().from(per).where(per.id.eq(request.getId()), per.pid.eq(request.getPid()),
                per.rtId.eq(destinationType(info.get(v.type)).getFlag()), per.name.eq(request.getName()),
                per.extraFlag.eq(Boolean.TRUE.equals(request.getMobileLayout()) ? 1 : 0),
                per.extraFlag1.eq(nextStatus)).fetchFirst() != null;
    }

    @Override
    @Transactional
    public void updatePublishStatus(DataVisualizationBaseRequest request) {
        resourceMoveGuard.lock();
        if (request == null || request.getId() == null || StringUtils.isBlank(request.getName())
                || request.getStatus() == null || request.getStatus() < CommonConstants.DV_STATUS.UNPUBLISHED
                || request.getStatus() > CommonConstants.DV_STATUS.SAVED_UNPUBLISHED) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        visualizationDraftManage.lockAndCheck(request);
        Long dvId = request.getId();
        Integer status = request.getStatus();
        if (status == CommonConstants.DV_STATUS.PUBLISHED) {
            var draft = snapshotDataVisualizationInfoRepository.findSnapshotDvInfoEntity(dvId, null)
                    .orElseThrow(() -> DEException.of(ErrorCategory.NOT_FOUND, "i18n_error_not_found"));
            publishValidator.validate(draft);
        }

        DataVisualizationInfo visualizationInfo = new DataVisualizationInfo();
        visualizationInfo.setMobileLayout(request.getMobileLayout());
        visualizationInfo.setId(dvId);
        visualizationInfo.setName(request.getName());
        visualizationInfo.setStatus(status);
        coreVisualizationManage.innerEdit(visualizationInfo);
        if (status == CommonConstants.DV_STATUS.PUBLISHED) {
            Set<Long> activeViewIds = coreVisualizationManage.dvRestore(dvId);
            chartViewManege.publishThreshold(dvId, new ArrayList<>(activeViewIds));
        } else if (status == CommonConstants.DV_STATUS.UNPUBLISHED) {
            chartViewManege.publishThreshold(dvId, List.of());
        }
    }

    @Override
    @Transactional
    public void recoverToPublished(DataVisualizationBaseRequest request) {
        resourceMoveGuard.lock();
        DataVisualizationInfo current = visualizationDraftManage.lockAndCheck(request);
        if (!Objects.equals(current.getStatus(), CommonConstants.DV_STATUS.PUBLISHED)
                && !Objects.equals(current.getStatus(), CommonConstants.DV_STATUS.SAVED_UNPUBLISHED)) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_resource_not_published");
        }
        coreVisualizationManage.dvSnapshotRecover(current.getId());
        DataVisualizationInfo visualizationInfo = new DataVisualizationInfo();
        visualizationInfo.setId(current.getId());
        visualizationInfo.setName(current.getName());
        visualizationInfo.setContentId(UUID.randomUUID().toString());
        visualizationInfo.setStatus(CommonConstants.DV_STATUS.PUBLISHED);
        coreVisualizationManage.innerEdit(visualizationInfo);
    }

    /**
     * @Description: 更新基础信息；
     * 为什么单独接口：1.基础信息更新频繁数据且数据载量较小；2.防止出现更新过多信息的情况，造成图表的误删等操作
     */
    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, stExp = "#p0.type")
    @Override
    @Transactional
    public void updateBase(DataVisualizationBaseRequest request) {
        resourceMoveGuard.lock();
        if (Boolean.TRUE.equals(request.getOrgRoot())) {
            renameOrganizationFolder(request);
            return;
        }
        if (request.getId() != null) {
            DataVisualizationInfo saved = visualizationDraftManage.lock(request.getId());
            if (Objects.equals(saved.getPid(), -1L)) {
                requireOwnedProvisional(saved);
            } else {
                lockedResourceManageCheck.check(saved.getId(), destinationType(saved.getType()), false);
            }
            request.setPid(saved.getPid());
            checkNameForWrite(request, saved);
            DataVisualizationInfo info = BeanUtils.copyBean(new DataVisualizationInfo(), request);
            info.setPid(saved.getPid());
            preserveBusinessMetadata(info, saved);
            coreVisualizationManage.innerEdit(info);
        } else {
            DEException.throwException("Id can not be null");
        }
    }

    private void renameOrganizationFolder(DataVisualizationBaseRequest request) {
        lockedResourceManageCheck.check(request.getId(), destinationType(request.getType()), true);
        var folder = perBusiResourceRepository.findById(request.getId())
                .orElseThrow(() -> DEException.of(ErrorCategory.NOT_FOUND, "i18n_resource_not_exists"));
        if (Boolean.TRUE.equals(folder.getLeaf()) || StringUtils.isBlank(request.getName())) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        // Organization folders live in the resource registry and have no canvas or draft row.
        var rename = new DataVisualizationInfo();
        rename.setId(folder.getId());
        rename.setOrgRoot(true);
        rename.setName(request.getName().trim());
        rename.setStatus(folder.getExtraFlag1());
        rename.setMobileLayout(Objects.equals(folder.getExtraFlag(), 1));
        coreVisualizationManage.innerEdit(rename);
    }

    /**
     * @Description: 逻辑删除可视化信息；将delete_flag 置为0
     */
    @DeLog(id = "#p0.id", ot = LogOT.DELETE, stExp = "#p0.busiFlag")
    @Transactional
    @Override
    public void deleteLogic(ResourceDeleteRequest request) {
        coreVisualizationManage.delete(request.getId(), Boolean.TRUE.equals(request.getRootOrgNode()));
    }

    private void resourceTreeTypeAdaptor(List<BusiNodeVO> tree, String type) {
        if (!CollectionUtils.isEmpty(tree)) {
            tree.forEach(busiNodeVO -> {
                busiNodeVO.setType(type);
                resourceTreeTypeAdaptor(busiNodeVO.getChildren(), type);
            });
        }
    }

    @Override
    public List<BusiNodeVO> tree(BusiNodeRequest request) {
        if (StringUtils.isEmpty(request.getResourceTable())) {
            request.setResourceTable(CommonConstants.RESOURCE_TABLE.SNAPSHOT);
        }
        String busiFlag = request.getBusiFlag();
        if (busiFlag.equals("dashboard-dataV")) {
            BusiNodeRequest requestDv = new BusiNodeRequest();
            BeanUtils.copyBean(requestDv, request);
            requestDv.setBusiFlag("dashboard");
            List<BusiNodeVO> dashboardResult = coreVisualizationManage.tree(requestDv);
            requestDv.setBusiFlag("dataV");
            List<BusiNodeVO> dataVResult = coreVisualizationManage.tree(requestDv);
            List<BusiNodeVO> result = new ArrayList<>();
            if (!CollectionUtils.isEmpty(dashboardResult)) {
                resourceTreeTypeAdaptor(dashboardResult, "dashboard");
                BusiNodeVO dashboardResultParent = new BusiNodeVO();
                dashboardResultParent.setName(Translator.get("i18n_menu.panel"));
                dashboardResultParent.setId(-101L);
                if (dashboardResult.get(0).getId() == 0) {
                    dashboardResultParent.setChildren(dashboardResult.get(0).getChildren());
                } else {
                    dashboardResultParent.setChildren(dashboardResult);
                }
                result.add(dashboardResultParent);
            }
            if (!CollectionUtils.isEmpty(dataVResult)) {
                resourceTreeTypeAdaptor(dataVResult, "dataV");
                BusiNodeVO dataVResultParent = new BusiNodeVO();
                dataVResultParent.setName(Translator.get("i18n_menu.screen"));
                dataVResultParent.setId(-102L);
                if (dataVResult.get(0).getId() == 0) {
                    dataVResultParent.setChildren(dataVResult.get(0).getChildren());
                } else {
                    dataVResultParent.setChildren(dataVResult);
                }
                result.add(dataVResultParent);
            }
            return result;
        } else {
            return coreVisualizationManage.tree(request);
        }
    }

    @Override
    public Map<String, List<BusiNodeVO>> interactiveTree(Map<String, BusiNodeRequest> requestMap) {
        return coreBusiManage.interactiveTree(requestMap);
    }

    @DeLog(id = "#p0.id", pid = "#p0.pid", ot = LogOT.MODIFY, stExp = "#p0.type")
    @Override
    public void move(DataVisualizationBaseRequest request) {
        resourceMoveStore.move(destinationType(request.getType()), request.getId(), request.getPid(), request);
    }

    @Override
    public List<VisualizationResourceVO> findRecent(@RequestBody VisualizationWorkbranchQueryRequest request) {
        request.setQueryFrom("recent");
        PageResult<VisualizationResourceVO> result = coreVisualizationManage.query(1, 20, request);
        List<VisualizationResourceVO> resourceVOS = result.getRecords();
        if (!CollectionUtils.isEmpty(resourceVOS)) {
            resourceVOS.forEach(item -> {
                item.setCreator(StringUtils.equals(item.getCreator(), "1") ? Translator.get("i18n_sys_admin") : item.getCreator());
                item.setLastEditor(StringUtils.equals(item.getLastEditor(), "1") ? Translator.get("i18n_sys_admin") : item.getLastEditor());
            });
        }
        return resourceVOS;
    }

    /**
     * @Description: 复制仪表板
     * 复制步骤 1.复制基础可视化数据；2.复制图表数据；3.附加数据（包括联动信息，跳转信息，外部参数信息等仪表板附加信息）
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public String copy(DataVisualizationBaseRequest request) {
        resourceMoveGuard.lock();
        Long sourceDvId = request.getId();
        DataVisualizationInfo source = visualizationDraftManage.lock(sourceDvId);
        boolean fromDraft = CommonConstants.RESOURCE_TABLE.SNAPSHOT.equals(request.getResourceTable());
        if (fromDraft) requireVisualizationDraftAccess(sourceDvId);
        Long newDvId = IDUtils.snowID();
        DataVisualizationInfo target = BeanUtils.copyBean(new DataVisualizationInfo(), source);
        target.setId(newDvId);
        target.setPid(-1L);
        target.setName(request.getName());
        if (fromDraft) target.setStatus(CommonConstants.DV_STATUS.UNPUBLISHED);
        coreVisualizationManage.preInnerSave(target);
        coreVisualizationManage.copyResource(sourceDvId, newDvId, fromDraft);
        return String.valueOf(newDvId);
    }

    @Override
    public String findDvType(Long dvId) {
        DataVisualizationInfo dataVisualizationInfo = dataVisualizationInfoRepository.findById(dvId).orElse(null);
        if (dataVisualizationInfo == null) {
            DEException.throwException(Translator.get("i18n_resource_not_exists"));
        }
        return dataVisualizationInfo.getType();

    }

    @Override
    public String updateCheckVersion(Long dvId) {
        dataVisualizationInfoRepository.updateCheckVersionById(dvId, coreLicManage.getVersion());
        return "";
    }

    @Override
    public DataVisualizationVO decompression(DataVisualizationBaseRequest request) throws Exception {
        try {
            Long newDvId = IDUtils.snowID();
            String newFrom = request.getNewFrom();
            Map<Long,Long> viewIdsMap = new HashMap<>();
            String templateStyle = null;
            String templateData = null;
            String dynamicData = null;
            String staticResource = null;
            String appDataStr = null;
            String name = null;
            String dvType = null;
            Integer version = null;
            //内部模板新建
            if (DataVisualizationConstants.NEW_PANEL_FROM.NEW_INNER_TEMPLATE.equals(newFrom)) {
                VisualizationTemplate visualizationTemplate = visualizationTemplateRepository.findById(request.getTemplateId()).orElse(null);
                templateStyle = visualizationTemplate.getTemplateStyle();
                templateData = visualizationTemplate.getTemplateData();
                dynamicData = visualizationTemplate.getDynamicData();
                name = visualizationTemplate.getName();
                dvType = visualizationTemplate.getDvType();
                version = visualizationTemplate.getVersion();
                appDataStr = visualizationTemplate.getAppData();
                // 模板市场记录
                coreOptRecentManage.saveOpt(request.getTemplateId(), OptConstants.OPT_RESOURCE_TYPE.TEMPLATE, OptConstants.OPT_TYPE.NEW);
                VisualizationTemplate visualizationTemplateUpdate = new VisualizationTemplate();
                visualizationTemplateUpdate.setId(visualizationTemplate.getId());
                visualizationTemplateUpdate.setUseCount(visualizationTemplate.getUseCount() == null ? 0 : visualizationTemplate.getUseCount() + 1);
                visualizationTemplateRepository.saveAndFlush(visualizationTemplateUpdate);
            } else if (DataVisualizationConstants.NEW_PANEL_FROM.NEW_OUTER_TEMPLATE.equals(newFrom)) {
                templateStyle = request.getCanvasStyleData();
                templateData = request.getComponentData();
                dynamicData = request.getDynamicData();
                staticResource = request.getStaticResource();
                name = request.getName();
                dvType = request.getType();
                // Preserve the exported grid density. Only legacy files without a version or at v2 need rescaling.
                version = request.getVersion();
            } else if (DataVisualizationConstants.NEW_PANEL_FROM.NEW_MARKET_TEMPLATE.equals(newFrom)) {
                TemplateManageFileDTO templateFileInfo = templateCenterManage.getTemplateFromMarketV2(request.getResourceName());
                if (templateFileInfo == null) {
                    DEException.throwException("Can't find the template's info from market,please check");
                }
                if (templateFileInfo.getMaterialBundle() != null) {
                    importedImages.validatePreview(templateFileInfo.getMaterialBundle(),
                            templateFileInfo.getCanvasStyleData(), templateFileInfo.getComponentData());
                    request.setMaterialBundle(templateFileInfo.getMaterialBundle());
                }
                templateStyle = templateFileInfo.getCanvasStyleData();
                templateData = templateFileInfo.getComponentData();
                dynamicData = templateFileInfo.getDynamicData();
                staticResource = templateFileInfo.getStaticResource();
                name = templateFileInfo.getName();
                dvType = templateFileInfo.getDvType();
                version = templateFileInfo.getVersion();
                appDataStr = templateFileInfo.getAppData();
                // 模板市场记录
                coreOptRecentManage.saveOpt(request.getResourceName(), OptConstants.OPT_RESOURCE_TYPE.TEMPLATE, OptConstants.OPT_TYPE.NEW);
            }
            if (StringUtils.isNotEmpty(appDataStr) && appDataStr.length() > 10) {
                try {
                    VisualizationExport2AppVO appDataFormat = JsonUtil.parseObject(appDataStr, VisualizationExport2AppVO.class);
                    String dvInfo = appDataFormat.getVisualizationInfo();
                    VisualizationBaseInfoVO baseInfoVO = JsonUtil.parseObject(dvInfo, VisualizationBaseInfoVO.class);
                    Long sourceDvId = baseInfoVO.getId();
                    appDataStr = appDataStr.replaceAll(sourceDvId.toString(), newDvId.toString());
                } catch (Exception e) {
                    LogUtil.error(e);
                    appDataStr = null;
                }
            } else {
                appDataStr = null;
            }
            // 解析动态数据
            Map<String, String> dynamicDataMap = JsonUtil.parseObject(dynamicData, Map.class);
            List<ChartViewDTO> chartViews = new ArrayList<>();
            Map<Long, ChartViewDTO> canvasViewInfo = new HashMap<>();
            Map<Long, VisualizationTemplateExtendDataDTO> extendDataInfo = new HashMap<>();
            for (Map.Entry<String, String> entry : dynamicDataMap.entrySet()) {
                String originViewId = entry.getKey();
                ChartViewDTO chartView = ChartConfigConverter.fromTemplate(entry.getValue());
                String originViewData = ChartConfigConverter.toJson(chartView);
                Long newViewId = IDUtils.snowID();
                chartView.setId(newViewId);
                chartView.setSceneId(newDvId);
                chartView.setSourceTableId(chartView.getTableId());
                chartView.setTableId(null);

                chartView.setDataFrom(CommonConstants.VIEW_DATA_FROM.TEMPLATE);
                // 数据处理 1.替换viewId 2.加入模板view data数据
                VisualizationTemplateExtendDataDTO extendDataDTO = new VisualizationTemplateExtendDataDTO(newDvId, newViewId, originViewData);
                extendDataInfo.put(newViewId, extendDataDTO);
                templateData = templateData.replaceAll(originViewId, newViewId.toString());
                viewIdsMap.put(Long.valueOf(originViewId),newViewId);
                if (StringUtils.isNotEmpty(appDataStr)) {
                    chartView.setTableId(chartView.getSourceTableId());
                    appDataStr = appDataStr.replaceAll(originViewId, newViewId.toString());
                }
                canvasViewInfo.put(chartView.getId(), chartView);
                //插入模板数据 此处预先插入减少数据交互量
                VisualizationTemplateExtendData extendData = new VisualizationTemplateExtendData();
                templateExtendDataRepository.saveAndFlush(BeanUtils.copyBean(extendData, extendDataDTO));
            }
            request.setComponentData(templateData);
            request.setCanvasStyleData(templateStyle);
            //Store static resource into the server
            staticResourceServer.saveFilesToServe(staticResource);
            DataVisualizationVO result = new DataVisualizationVO(newDvId, name, dvType, version, templateStyle, templateData, appDataStr, canvasViewInfo, null,viewIdsMap);
            result.setMaterialBundle(request.getMaterialBundle());
            if (DataVisualizationConstants.NEW_PANEL_FROM.NEW_INNER_TEMPLATE.equals(newFrom)) {
                result.setMaterialSourceTemplateId(request.getTemplateId());
            }
            return result;
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            LogUtil.error(e);
            DEException.throwException("解析错误");
            return null;
        }

    }

    @Override
    public DataVisualizationVO decompressionLocalFile(MultipartFile file) {
        return null;
    }

    @Override
    public List<VisualizationViewTableDTO> detailList(Long dvId) {
        // This editor-only endpoint exposes draft charts and dataset field metadata.
        requireVisualizationPermission(dvId, AuthEnum.MANAGE);
        QSnapshotCoreChartView snapshotCoreChartView = QSnapshotCoreChartView.snapshotCoreChartView;
        QCoreDatasetTableField coreDatasetTableField = QCoreDatasetTableField.coreDatasetTableField;

        List<VisualizationViewTableDTO> result = queryFactory.select(
                        Projections.fields(VisualizationViewTableDTO.class,
                                snapshotCoreChartView.id,
                                snapshotCoreChartView.title,
                                snapshotCoreChartView.sceneId,
                                snapshotCoreChartView.tableId,
                                snapshotCoreChartView.type,
                                snapshotCoreChartView.render,
                                snapshotCoreChartView.sceneId.as("visualizationId"),
                                coreDatasetTableField.id.as("fieldId"),
                                coreDatasetTableField.originName,
                                coreDatasetTableField.name.as("fieldName"),
                                coreDatasetTableField.type.as("fieldType"),
                                coreDatasetTableField.deType))
                .from(snapshotCoreChartView)
                .join(coreDatasetTableField).on(snapshotCoreChartView.tableId.eq(coreDatasetTableField.datasetGroupId))
                .where(snapshotCoreChartView.sceneId.eq(dvId)
                        .and(snapshotCoreChartView.id.isNotNull())
                        .and(snapshotCoreChartView.type.ne("VQuery"))).fetch();


        List<VisualizationViewTableDTO> aggregatedResult = result.stream()
                .collect(Collectors.groupingBy(dto -> Arrays.asList(
                        dto.getId(),
                        dto.getTitle(),
                        dto.getSceneId(),
                        dto.getTableId(),
                        dto.getType(),
                        dto.getRender(),
                        dto.getVisualizationId()
                )))
                .entrySet().stream()
                .map(entry -> {
                    List<VisualizationViewTableDTO> group = entry.getValue();
                    VisualizationViewTableDTO first = group.get(0);

                    // 创建新的 DTO 对象
                    VisualizationViewTableDTO aggregatedDto = new VisualizationViewTableDTO();
                    aggregatedDto.setId(first.getId());
                    aggregatedDto.setTitle(first.getTitle());
                    aggregatedDto.setSceneId(first.getSceneId());
                    aggregatedDto.setTableId(first.getTableId());
                    aggregatedDto.setType(first.getType());
                    aggregatedDto.setRender(first.getRender());
                    aggregatedDto.setVisualizationId(first.getVisualizationId());

                    // 聚合字段信息
                    List<DatasetTableFieldDTO> tableFields = group.stream()
                            .map(dto -> {
                                DatasetTableFieldDTO fieldDto = new DatasetTableFieldDTO();
                                fieldDto.setId(dto.getFieldId());
                                fieldDto.setOriginName(dto.getOriginName());
                                fieldDto.setName(dto.getFieldName());
                                fieldDto.setType(dto.getFieldType());
                                fieldDto.setDeType(dto.getDeType());
                                return fieldDto;
                            })
                            .collect(Collectors.toList());

                    aggregatedDto.setTableFields(tableFields);
                    return aggregatedDto;
                })
                .collect(Collectors.toList());


        SnapshotDataVisualizationInfo dvInfo = snapshotDataVisualizationInfoRepository.findById(dvId).orElse(null);
        if (dvInfo != null && !CollectionUtils.isEmpty(result)) {
            Set<Long> activeChartIds = VisualizationUtils.activeChartIds(dvInfo.getComponentData());
            return aggregatedResult.stream().filter(item -> activeChartIds.contains(item.getId())).toList();
        } else {
            return aggregatedResult;

        }
    }

    @Override
    public VisualizationExport2AppVO export2AppCheck(VisualizationAppExportRequest appExportRequest) {
        List<Long> viewIds = appExportRequest.getViewIds();
        List<Long> dsIds = CollectionUtils.emptyIfNull(appExportRequest.getDsIds()).stream()
                .filter(Objects::nonNull)
                .toList();
        Long dvId = appExportRequest.getDvId();
        List<AppCoreChartViewVO> chartViewVOInfo = null;
        List<AppCoreDatasetGroupVO> datasetGroupVOInfo = null;
        List<AppCoreDatasetTableVO> datasetTableVOInfo = null;
        List<AppCoreDatasetTableFieldVO> datasetTableFieldVOInfo = null;
        List<AppCoreDatasourceVO> datasourceVOInfo = null;
        List<AppCoreDatasourceTaskVO> datasourceTaskVOInfo = null;

        // 校验仪表板/大屏管理权限
        requireVisualizationPermission(dvId, AuthEnum.MANAGE);
        // 校验请求数据集均具备 READ 权限
        if (CollectionUtils.isNotEmpty(dsIds)) {
            for (Long dsId : dsIds) {
                if (!corePermissionManage.checkAuth(new BusiPerCheckDTO(dsId, BusiResourceEnum.DATASET, AuthEnum.READ))) {
                    denyVisualizationRead();
                }
            }
        }

        //获取所有视图信息
        if (!CollectionUtils.isEmpty(viewIds)) {
            chartViewVOInfo = coreChartViewRepository.findAllById(viewIds).stream()
                    .filter(item -> Objects.equals(item.getSceneId(), dvId))
                    .map(item -> {
                        return BeanUtils.copyBean(new AppCoreChartViewVO(), item);
                    }).collect(Collectors.toList());
        }
        if (!CollectionUtils.isEmpty(dsIds)) {
            QCoreDatasetGroup coreDatasetGroup = QCoreDatasetGroup.coreDatasetGroup;
            datasetGroupVOInfo = EntityConverter.convertList(queryFactory.selectFrom(coreDatasetGroup).where(coreDatasetGroup.id.in(dsIds)).fetch(), AppCoreDatasetGroupVO.class);

            QCoreDatasetTable coreDatasetTable = QCoreDatasetTable.coreDatasetTable;
            datasetTableVOInfo = EntityConverter.convertList(queryFactory.selectFrom(coreDatasetTable).where(coreDatasetTable.datasetGroupId.in(dsIds)).fetch(), AppCoreDatasetTableVO.class);

            QCoreDatasetTableField coreDatasetTableField = QCoreDatasetTableField.coreDatasetTableField;
            datasetTableFieldVOInfo = EntityConverter.convertList(queryFactory.selectFrom(coreDatasetTableField)
                    .where(coreDatasetTableField.datasetGroupId.in(dsIds)).fetch(), AppCoreDatasetTableFieldVO.class);

            QCoreDatasourceTask coreDatasourceTask = QCoreDatasourceTask.coreDatasourceTask;
            QCoreDatasource coreDatasource = QCoreDatasource.coreDatasource;

            datasourceVOInfo = EntityConverter.convertList(queryFactory.selectFrom(coreDatasource)
                    .innerJoin(coreDatasetTable).on(coreDatasetTable.datasourceId.eq(coreDatasource.id))
                    .where(coreDatasetTable.datasetGroupId.in(dsIds)).fetch(), AppCoreDatasourceVO.class);

            if (CollectionUtils.isNotEmpty(datasourceVOInfo)) {
                datasourceVOInfo.forEach(this::maskDatasourceConfiguration);
            }

            datasourceTaskVOInfo = EntityConverter.convertList(queryFactory.selectFrom(coreDatasourceTask)
                    .innerJoin(coreDatasource).on(coreDatasourceTask.dsId.eq(coreDatasource.id))
                    .innerJoin(coreDatasetTable).on(coreDatasetTable.datasourceId.eq(coreDatasource.id))
                    .where(coreDatasetTable.datasetGroupId.in(dsIds))
                    .fetch(), AppCoreDatasourceTaskVO.class);


        }

        if (CollectionUtils.isEmpty(datasourceVOInfo)) {
            DEException.throwException("当前不存在数据源无法导出");
        } else if (datasourceVOInfo.stream().anyMatch(datasource -> DatasourceConfiguration.DatasourceType.API.name().equals(datasource.getType()))) {
            DEException.throwException(Translator.get("i18n_app_error_no_api"));
        }


        List<VisualizationLinkageVO> linkageVOInfo = visualizationLinkageRepository.findByDvId(dvId).stream().map(item -> {
            VisualizationLinkageVO linkageVO = BeanUtils.copyBean(new VisualizationLinkageVO(), item);
            return linkageVO;
        }).collect(Collectors.toList());

        QVisualizationLinkageField visualizationLinkageField = QVisualizationLinkageField.visualizationLinkageField;
        QVisualizationLinkage visualizationLinkage = QVisualizationLinkage.visualizationLinkage;

        List<VisualizationLinkageFieldVO> linkageFieldVOInfo = EntityConverter.convertList(queryFactory.selectFrom(visualizationLinkageField)
                .innerJoin(visualizationLinkage).on(visualizationLinkageField.linkageId.eq(visualizationLinkage.id))
                .where(visualizationLinkage.dvId.eq(dvId)).fetch(), VisualizationLinkageFieldVO.class);

        List<VisualizationLinkJumpVO> linkJumpVOInfo = visualizationLinkJumpRepository.findBySourceDvId(dvId).stream().map(item -> {
            VisualizationLinkJumpVO linkJumpVO = BeanUtils.copyBean(new VisualizationLinkJumpVO(), item);
            return linkJumpVO;
        }).collect(Collectors.toList());

        QVisualizationLinkJumpInfo visualizationLinkJumpInfo = QVisualizationLinkJumpInfo.visualizationLinkJumpInfo;
        QVisualizationLinkJump visualizationLinkJump = QVisualizationLinkJump.visualizationLinkJump;

        List<VisualizationLinkJumpInfoVO> linkJumpInfoVOInfo = EntityConverter.convertList(queryFactory.selectFrom(visualizationLinkJumpInfo)
                .innerJoin(visualizationLinkJump).on(visualizationLinkJumpInfo.linkJumpId.eq(visualizationLinkJump.id))
                .where(visualizationLinkJump.sourceDvId.eq(dvId)).fetch(), VisualizationLinkJumpInfoVO.class);

        QVisualizationLinkJumpTargetViewInfo visualizationLinkJumpTargetViewInfo = QVisualizationLinkJumpTargetViewInfo.visualizationLinkJumpTargetViewInfo;
        List<VisualizationLinkJumpTargetViewInfoVO> listJumpTargetViewInfoVO = EntityConverter.convertList(queryFactory.selectFrom(visualizationLinkJumpTargetViewInfo)
                .innerJoin(visualizationLinkJumpInfo).on(visualizationLinkJumpTargetViewInfo.linkJumpInfoId.eq(visualizationLinkJumpInfo.id))
                .innerJoin(visualizationLinkJump).on(visualizationLinkJump.id.eq(visualizationLinkJumpInfo.linkJumpId))
                .where(visualizationLinkJump.sourceDvId.eq(dvId))
                .fetch(), VisualizationLinkJumpTargetViewInfoVO.class);


        return new VisualizationExport2AppVO(chartViewVOInfo, datasetGroupVOInfo, datasetTableVOInfo, datasetTableFieldVOInfo, datasourceVOInfo, datasourceTaskVOInfo, linkJumpVOInfo, linkJumpInfoVOInfo, listJumpTargetViewInfoVO, linkageVOInfo, linkageFieldVOInfo);
    }

    private void maskDatasourceConfiguration(AppCoreDatasourceVO datasource) {
        if (datasource == null || StringUtils.isBlank(datasource.getConfiguration())) {
            return;
        }
        String type = datasource.getType();
        if (type == null || DatasourceConfiguration.DatasourceType.Excel.name().equals(type)
                || DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(type)
                || DatasourceConfiguration.DatasourceType.API.name().equals(type)) {
            return;
        }
        try {
            JsonNode configNode = JsonUtil.parseObject(datasource.getConfiguration(), JsonNode.class);
            datasource.setConfiguration(ConfigurationCredentials.mask(configNode).toString());
        } catch (Exception e) {
            LogUtil.error("Failed to mask datasource configuration for export2AppCheck", e);
            datasource.setConfiguration(null);
        }
    }


    @Override
    public void nameCheck(DataVisualizationBaseRequest request) {

        if (DataVisualizationConstants.RESOURCE_OPT_TYPE.MOVE.equals(request.getOpt()) || DataVisualizationConstants.RESOURCE_OPT_TYPE.RENAME.equals(request.getOpt()) || DataVisualizationConstants.RESOURCE_OPT_TYPE.EDIT.equals(request.getOpt()) || DataVisualizationConstants.RESOURCE_OPT_TYPE.COPY.equals(request.getOpt())) {
            if (request.getPid() == null || request.getId() != null
                    && (DataVisualizationConstants.RESOURCE_OPT_TYPE.RENAME.equals(request.getOpt())
                    || DataVisualizationConstants.RESOURCE_OPT_TYPE.EDIT.equals(request.getOpt()))) {
                if (request.getId() == null) {
                    DEException.throwException(ResultCode.PARAM_NOT_COMPLETE.code(), ResultCode.PARAM_NOT_COMPLETE.message());
                }
                DataVisualizationInfo result = dataVisualizationInfoRepository.findById(request.getId()).orElse(null);
                if (result == null) {
                    DEException.throwException(Translator.get("i18n_resource_not_exists"));
                }
                request.setPid(result.getPid());
            }
        }

        checkVisualizationName(request);
    }

    /** Called under the structure lock after the current directory and permissions are resolved. */
    private void checkNameForWrite(DataVisualizationBaseRequest request, DataVisualizationInfo saved) {
        DataVisualizationBaseRequest candidate = new DataVisualizationBaseRequest();
        candidate.setId(saved.getId());
        candidate.setPid(request.getPid());
        candidate.setName(request.getName() == null ? saved.getName() : request.getName());
        candidate.setType(saved.getType());
        candidate.setNodeType(saved.getNodeType());
        candidate.setOpt(DataVisualizationConstants.RESOURCE_OPT_TYPE.EDIT);
        // Do not resolve the directory again through the public preflight: a provisional
        // resource still has pid=-1 while its first filing targets a real directory.
        checkVisualizationName(candidate);
    }

    private void checkVisualizationName(DataVisualizationBaseRequest request) {
        Specification<DataVisualizationInfo> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("deleteFlag"), DataVisualizationConstants.DELETE_FLAG.AVAILABLE));
            predicates.add(cb.equal(root.get("pid"), request.getPid()));
            predicates.add(cb.notEqual(root.get("pid"), -1L));
            if (DataVisualizationConstants.RESOURCE_OPT_TYPE.MOVE.equals(request.getOpt()) || DataVisualizationConstants.RESOURCE_OPT_TYPE.RENAME.equals(request.getOpt()) || DataVisualizationConstants.RESOURCE_OPT_TYPE.EDIT.equals(request.getOpt())) {
                predicates.add(cb.notEqual(root.get("id"), request.getId()));
            }
            predicates.add(cb.equal(root.get("name"), request.getName().trim()));
            predicates.add(cb.equal(root.get("nodeType"), request.getNodeType()));
            predicates.add(cb.equal(root.get("type"), request.getType()));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<DataVisualizationInfo> existList = dataVisualizationInfoRepository.findAll(spec);
        if (CollectionUtils.isNotEmpty(existList) && existList.stream().anyMatch(item -> item.getName().equals(request.getName().trim()))) {
            DEException.throwException("当前名称已经存在");
        }
    }

    public String getAbsPath(Long id) {
        ChartViewDTO viewDTO = chartViewManege.findChartViewAround(String.valueOf(id));
        if (viewDTO == null) {
            return null;
        }
        if (viewDTO.getPid() == null) {
            return viewDTO.getTitle();
        }
        List<DataVisualizationInfo> parents = getParents(viewDTO.getPid());
        StringBuilder stringBuilder = new StringBuilder();
        parents.forEach(ele -> {
            if (ObjectUtils.isNotEmpty(ele)) {
                stringBuilder.append(ele.getName()).append("/");
            }
        });
        stringBuilder.append(viewDTO.getTitle());
        return stringBuilder.toString();
    }

    public List<DataVisualizationInfo> getParents(Long id) {
        List<DataVisualizationInfo> list = new ArrayList<>();
        DataVisualizationInfo dataVisualizationInfo = dataVisualizationInfoRepository.findById(id).orElse(null);
        list.add(dataVisualizationInfo);
        if (dataVisualizationInfo.getPid().equals(dataVisualizationInfo.getId())) {
            return list;
        }
        getParent(list, dataVisualizationInfo);
        Collections.reverse(list);
        return list;
    }

    public void getParent(List<DataVisualizationInfo> list, DataVisualizationInfo dataVisualizationInfo) {
        if (ObjectUtils.isNotEmpty(dataVisualizationInfo) && dataVisualizationInfo.getPid() != null && !dataVisualizationInfo.getPid().equals(dataVisualizationInfo.getId())) {
            DataVisualizationInfo d = dataVisualizationInfoRepository.findById(dataVisualizationInfo.getPid()).orElse(null);
            list.add(d);
            getParent(list, d);
        }
    }

    public List<Long> getEnabledViewIds(Long dvId, String resourceTable) {
        List<Long> result = new ArrayList<>();
        DataVisualizationVO dvInfo = coreVisualizationManage.findDvInfo(dvId, null, resourceTable);
        // 画布过滤只使用图表 ID，正式表和快照表都无需加载完整实体。
        List<Long> viewIds;
        if (resourceTable.equalsIgnoreCase("core")) {
            QCoreChartView coreChartView = QCoreChartView.coreChartView;
            viewIds = queryFactory
                    .select(coreChartView.id)
                    .from(coreChartView)
                    .where(coreChartView.sceneId.eq(dvId))
                    .fetch();
        } else {
            QSnapshotCoreChartView snapshotCoreChartView = QSnapshotCoreChartView.snapshotCoreChartView;
            viewIds = queryFactory
                    .select(snapshotCoreChartView.id)
                    .from(snapshotCoreChartView)
                    .where(snapshotCoreChartView.sceneId.eq(dvId))
                    .fetch();
        }

        if (CollectionUtils.isNotEmpty(viewIds) && dvInfo != null) {
            Set<Long> activeChartIds = VisualizationUtils.activeChartIds(dvInfo.getComponentData());
            result = viewIds.stream().filter(activeChartIds::contains).toList();
        }
        return result;
    }

    @Override
    public void exportLogApp(DataVisualizationBaseRequest request) throws Exception {

    }

    @Override
    public void exportLogTemplate(DataVisualizationBaseRequest request) throws Exception {

    }

    @Override
    public void exportLogPDF(DataVisualizationBaseRequest request) throws Exception {

    }

    @Override
    public void exportLogImg(DataVisualizationBaseRequest request) throws Exception {

    }

    @Resource
    private ResourcePermissionManage resourcePermissionManage;

    @Override
    public List<DatasetPermissionTemplate> queruDatasetPermissionTemplate(Long resourceId) {
        return resourcePermissionManage.queruDatasetPermissionTemplate(resourceId);
    }

    @Override
    public List<DatasetPermissionTemplate> queryDatasetPermissionTemplates(List<Long> datasetIds) {
        return resourcePermissionManage.queryDatasetPermissionTemplates(datasetIds);
    }
}
