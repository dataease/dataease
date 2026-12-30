package io.dataease.datasource.server;

import io.dataease.exception.ErrorCategory;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.DatasourceDeletePermissionProvider;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.resource.move.LockedResourceManageCheck;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.utils.LogUtil;


import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.ds.vo.*;
import io.dataease.api.permissions.relation.api.RelationApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.sync.datasource.api.SyncDatasourceImportProvider;
import io.dataease.commons.constants.TaskStatus;
import io.dataease.commons.utils.CronUtils;
import io.dataease.constant.LogOT;
import io.dataease.constant.LogST;
import io.dataease.constant.SQLConstants;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.manage.DatasetCacheManage;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.entity.CoreDsFinishPage;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceTaskLogRepository;
import io.dataease.datasource.dao.auto.repository.CoreDeEngineRepository;
import io.dataease.datasource.dao.auto.repository.CoreDsFinishPageRepository;
import io.dataease.datasource.dao.auto.repository.QrtzSchedulerStateRepository;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.DatabaseTimeManage;
import io.dataease.datasource.manage.DatasourceMetadataAccess;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.security.JdbcConfigurationSupport;
import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.datasource.manage.DatasourceScheduleManage;
import io.dataease.datasource.manage.DatasourceInvokeManage;
import io.dataease.datasource.manage.DatasetTableQueryManage;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.strategy.DatasourceWriteStrategy;
import io.dataease.datasource.strategy.DatasourceCreateReceipt;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.datasource.provider.ExcelFileGuard;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.datasource.type.Es;
import io.dataease.datasource.type.H2;
import io.dataease.datasource.type.Mysql;
import io.dataease.datasource.type.Oracle;
import io.dataease.datasource.type.Sqlserver;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.dto.PreviewDataRequest;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.plugin.PooledDatasourceProvider;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.Configuration;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.i18n.Translator;
import io.dataease.job.schedule.ScheduleManager;
import io.dataease.license.config.XpackInteract;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.log.DeLog;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.model.ResourceDeleteRequest;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.qrtz.dao.auto.repo.entity.QrtzSchedulerState;
import io.dataease.result.PageResult;
import io.dataease.result.ResultCode;
import io.dataease.system.dao.auto.entity.CoreSysSetting;
import io.dataease.system.manage.CoreUserManage;
import io.dataease.utils.*;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.persistence.criteria.Predicate;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.quartz.JobDataMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Timestamp;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.MANUAL;
import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.RIGHTNOW;


@RestController
@RequestMapping("/datasource")
public class DatasourceServer implements DatasourceApi {
    @Resource
    private ResourceMoveGuard resourceMoveGuard;
    @Resource
    private LockedResourceManageCheck lockedResourceManageCheck;
    @Resource
    private PerBusiResourceRepository perBusiResourceRepository;
    @Autowired
    private ObjectProvider<DatasourceDeletePermissionProvider> datasourceDeletePermissions;

    @Resource
    private CoreResourceMoveStore resourceMoveStore;

    @org.springframework.beans.factory.annotation.Autowired
    private io.dataease.datasource.manage.DatasourceSemanticSnapshot semanticSnapshot;

    private static final Pattern ORACLE_RECYCLE_BIN_TABLE_PATTERN = Pattern.compile("^BIN\\$.*\\$[0-9]+$", Pattern.CASE_INSENSITIVE);
    @Resource
    private EngineConfigManage engineConfigManage;
    @Resource
    private EngineManage engineManage;
    @Resource
    private DatasourceMetadataAccess datasourceMetadataAccess;
    @Resource
    private DatasourceTaskServer datasourceTaskServer;
    @Resource
    private CalciteProvider calciteProvider;
    @Resource
    private DatasourceSyncManage datasourceSyncManage;
    private static final ObjectMapper objectMapper = new ObjectMapper();
    @Resource
    private DataSourceManage dataSourceManage;
    @Resource
    private QrtzSchedulerStateRepository qrtzSchedulerStateRepository;
    @Resource
    private CoreDsFinishPageRepository coreDsFinishPageRepository;
    @Resource
    private DatasetDataManage datasetDataManage;
    @Resource
    private DatasourceScheduleManage datasourceScheduleManage;
    @Resource
    private DatasourceInvokeManage datasourceInvokeManage;
    @Resource
    private DatasetTableQueryManage datasetTableQueryManage;
    @Resource
    private DatasourceSaveOrchestrator datasourceSaveOrchestrator;
    @Resource
    private List<DatasourceWriteStrategy> datasourceWriteStrategies;
    @Resource
    private CoreUserManage coreUserManage;
    @Resource
    private DatasetSQLManage datasetSQLManage;
    @Autowired(required = false)
    private PluginManageApi pluginManage;
    @Autowired(required = false)
    private RelationApi relationManage;
    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Autowired
    private CoreDatasourceTaskLogRepository coreDatasourceTaskLogRepository;
    @Resource
    private CoreDeEngineRepository coreDeEngineRepository;
    @Resource
    private DatabaseTimeManage databaseTimeManage;
    @Resource
    private DatasetCacheManage datasetCacheManage;


    public enum UpdateType {
        all_scope, add_scope
    }

    public static final List<String> notFullDs = List.of("folder", "Excel", "API");

    private TypeReference<List<ApiDefinition>> listTypeReference = new TypeReference<List<ApiDefinition>>() {
    };
    @Resource
    private CommonThreadPool commonThreadPool;
    private boolean isUpdatingStatus = false;
    private static List<Long> syncDsIds = new ArrayList<>();

    @Autowired(required = false)
    private SyncDatasourceImportProvider syncDatasourceImportProvider;


    @Override
    public List<DatasourceDTO> query(String keyWord) {
        return null;
    }

    public boolean checkRepeat(@RequestBody BusiDsRequest dataSourceDTO) {
        boolean syncImport = dataSourceDTO != null && dataSourceDTO.getSyncSourceId() != null;
        if (syncImport) dataSourceDTO = syncImportRequest(dataSourceDTO);
        if (dataSourceDTO == null || StringUtils.isBlank(dataSourceDTO.getType())) {
            throw new DEException(ResultCode.PARAM_NOT_COMPLETE.code(), ResultCode.PARAM_NOT_COMPLETE.message());
        }
        if (Arrays.asList("folder", "es").contains(dataSourceDTO.getType()) || dataSourceDTO.getType().contains("API") || dataSourceDTO.getType().contains("Excel")) {
            return false;
        }
        BusiNodeRequest request = new BusiNodeRequest();
        request.setBusiFlag("datasource");
        List<BusiNodeVO> busiNodeVOS = dataSourceManage.tree(request);
        List<Long> ids = new ArrayList<>();
        filterDs(busiNodeVOS, ids, dataSourceDTO.getType(), dataSourceDTO.getId());

        if (CollectionUtils.isEmpty(ids)) {
            return false;
        }

        List<CoreDatasource> datasources = coreDatasourceRepository.findAllById(ids);
        if (CollectionUtils.isEmpty(datasources)) {
            return false;
        }
        if (!syncImport) {
            dataSourceDTO.setConfiguration(restoreConfiguration(dataSourceDTO.getConfiguration(),
                credentialSourceId(dataSourceDTO), dataSourceDTO.getType()));
        }
        DatasourceConfiguration configuration = JsonUtil.parseObject(dataSourceDTO.getConfiguration(), DatasourceConfiguration.class);
        boolean hasRepeat = false;
        for (CoreDatasource datasource : datasources) {
            if (notFullDs.stream().anyMatch(e -> datasource.getType().contains(e))) {
                continue;
            }
            if (StringUtils.isEmpty(datasource.getConfiguration())) {
                continue;
            }
            DatasourceConfiguration compare = JsonUtil.parseObject(datasource.getConfiguration(), DatasourceConfiguration.class);
            if (compare == null) {
                continue;
            }
            switch (dataSourceDTO.getType()) {
                case "sqlServer":
                case "db2":
                case "oracle":
                case "pg":
                case "kingbase":
                case "gaussdb":
                case "redshift":
                    if (configuration.getHost().equalsIgnoreCase(compare.getHost()) && Objects.equals(configuration.getPort(), compare.getPort()) && configuration.getDataBase().equalsIgnoreCase(compare.getDataBase()) && configuration.getSchema().equalsIgnoreCase(compare.getSchema())) {
                        hasRepeat = true;
                    } else {
                        hasRepeat = false;
                    }
                    break;
                default:
                    if (configuration.getHost().equalsIgnoreCase(compare.getHost()) && Objects.equals(configuration.getPort(), compare.getPort()) && configuration.getDataBase().equalsIgnoreCase(compare.getDataBase())) {
                        hasRepeat = true;
                    } else {
                        hasRepeat = false;
                    }
                    break;
            }
        }
        return hasRepeat;
    }

    @Override
    public List<Long> cronNextTimes(@RequestBody TaskDTO syncSetting) throws DEException {
        if (syncSetting == null || StringUtils.isBlank(syncSetting.getCron())) {
            return Collections.emptyList();
        }
        Long startTime = syncSetting.getStartTime();
        if (ObjectUtils.isEmpty(startTime) || startTime <= 0) {
            startTime = System.currentTimeMillis();
        }
        Long endTime = syncSetting.getEndTime();
        if (ObjectUtils.isNotEmpty(endTime) && endTime <= 0) {
            endTime = null;
        }
        return CronUtils.getNextTriggerTimes(syncSetting.getCron(), startTime, endTime, 5);
    }

    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, st = LogST.DATASOURCE)
    public DatasourceDTO move(BusiCreateFolderRequest busiDsRequest) {
        resourceMoveStore.move(BusiResourceEnum.DATASOURCE, busiDsRequest.getId(), busiDsRequest.getPid(), busiDsRequest);
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        return dataSourceDTO;
    }

    @Transactional
    public DatasourceDTO reName(BusiRenameRequest busiDsRequest) {
        resourceMoveGuard.lock();
        boolean isOrgRoot = Boolean.TRUE.equals(busiDsRequest.getOrgRoot());
        lockedResourceManageCheck.check(busiDsRequest.getId(), BusiResourceEnum.DATASOURCE, isOrgRoot);
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        if (StringUtils.isEmpty(dataSourceDTO.getName())) {
            DEException.throwException("名称不能为空！");
        }
        CoreDatasource datasource = dataSourceManage.getDatasource(dataSourceDTO.getId());
        if (datasource == null && isOrgRoot) {
            datasource = new CoreDatasource();
            datasource.setId(dataSourceDTO.getId());
            datasource.setName(dataSourceDTO.getName());
            datasource.setType("folder");
        }
        datasource.setName(dataSourceDTO.getName());
        dataSourceDTO.setPid(datasource.getPid());
        if (!isOrgRoot) {
            dataSourceManage.checkName(dataSourceDTO);
        }
        dataSourceManage.innerEditName(datasource);
        return dataSourceDTO;
    }

    @DeLog(id = "#p0.id", pid = "#p0.pid", ot = LogOT.CREATE, st = LogST.DATASOURCE)
    @Transactional
    public DatasourceDTO createFolder(BusiCreateFolderRequest busiDsRequest) {
        resourceMoveGuard.lock();
        resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASOURCE, busiDsRequest.getPid());
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        dataSourceDTO.setCreateTime(System.currentTimeMillis());
        dataSourceDTO.setUpdateTime(System.currentTimeMillis());
        dataSourceDTO.setType(dataSourceDTO.getNodeType());
        dataSourceDTO.setId(IDUtils.snowID());
        dataSourceDTO.setConfiguration("");
        dataSourceManage.innerSave(dataSourceDTO);
        return dataSourceDTO;
    }

    @DeLog(id = "#p0.id", pid = "#p0.pid", ot = LogOT.CREATE, st = LogST.DATASOURCE)
    @Override
    public DatasourceDTO save(BusiDsRequest busiDsRequest) throws DEException {
        boolean syncImport = busiDsRequest.getSyncSourceId() != null;
        if (syncImport) busiDsRequest = syncImportRequest(busiDsRequest);
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        if (dataSourceDTO.getId() != null && dataSourceDTO.getId() > 0) {
            return update(busiDsRequest);
        }
        Long destinationOrg = resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASOURCE, dataSourceDTO.getPid());
        if (!syncImport && StringUtils.isNotEmpty(dataSourceDTO.getConfiguration())) {
            dataSourceDTO.setConfiguration(restoreConfiguration(dataSourceDTO.getConfiguration(),
                credentialSourceId(busiDsRequest), busiDsRequest.getType()));
        }
        validateSyncSetting(dataSourceDTO.getSyncSetting());
        validateExcelFiles(dataSourceDTO, null);
        preCheckDs(dataSourceDTO);
        dataSourceDTO.setId(IDUtils.snowID());
        dataSourceDTO.setCreateTime(System.currentTimeMillis());
        dataSourceDTO.setUpdateTime(System.currentTimeMillis());
        normalizeExcelAppendRule(dataSourceDTO, null);
        checkDatasourceStatus(dataSourceDTO);
        dataSourceDTO.setTaskStatus(TaskStatus.WaitingForExecution.name());
        dataSourceDTO.setCreateBy(V3UserUtil.getUid().toString());
        dataSourceDTO.setUpdateBy(V3UserUtil.getUid());

        if (!dataSourceDTO.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name())
            && !dataSourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.name())
            && !dataSourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
            checkParams(dataSourceDTO.getConfiguration());
            dataSourceDTO.setConfiguration(refreshJdbc(dataSourceDTO.getType(), dataSourceDTO.getConfiguration()));
        }

        dataSourceManage.checkName(dataSourceDTO);

        CoreDatasource coreDatasource = new CoreDatasource();
        BeanUtils.copyBean(coreDatasource, dataSourceDTO);
        DatasourceWriteStrategy writeStrategy = strategyFor(dataSourceDTO.getType());
        var execution = datasourceSaveOrchestrator.beginCreate(dataSourceDTO.getId(), String.valueOf(dataSourceDTO.getUpdateTime()));
        Long executionId = execution.id();
        DatasourceCreateReceipt receipt = new DatasourceCreateReceipt();
        String step = "EXECUTE";
        try {
            writeStrategy.executeCreate(dataSourceDTO, coreDatasource, executionId, receipt);
            step = "COMMIT";
            datasourceSaveOrchestrator.commitPlannedCreate(dataSourceDTO, execution, destinationOrg);
            receipt.commit();
            try {
                Provider provider = ProviderFactory.getProvider(dataSourceDTO.getType());
                if (provider instanceof PooledDatasourceProvider pooled) {
                    pooled.rebuildPool(dataSourceDTO);
                }
            } catch (Exception e) {
                LogUtil.warn("Failed to build datasource pool: " + dataSourceDTO.getId(), e);
            }
        } catch (Exception e) {
            try {
                var outcome = datasourceSaveOrchestrator.resolveCreateFailure(execution, dataSourceDTO.getId(), step, e.getMessage());
                if (outcome == DatasourceSaveOrchestrator.CreateOutcome.COMMITTED) return dataSourceDTO;
                if (outcome == DatasourceSaveOrchestrator.CreateOutcome.NOT_COMMITTED) receipt.rollback();
                else LogUtil.warn("Unknown datasource creation outcome for execution " + executionId);
            } catch (Exception resolutionFailure) {
                e.addSuppressed(resolutionFailure);
                LogUtil.warn("Unable to resolve or compensate datasource creation for execution " + executionId);
            }
            if (e instanceof DEException de) {
                throw de;
            }
            LogUtil.error("Datasource operation failed", e);
            DEException.throwException(Translator.get("i18n_error_internal"));
            return dataSourceDTO;
        }
        return dataSourceDTO;
    }

    @DeLog(id = "#p0.id", ot = LogOT.MODIFY, st = LogST.DATASOURCE)
    @Override
    public DatasourceDTO update(BusiDsRequest busiDsRequest) throws DEException {
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        Long pk = null;
        if (ObjectUtils.isEmpty(pk = dataSourceDTO.getId())) {
            return save(busiDsRequest);
        }
        DatasourceDTO sourceData = dataSourceManage.getDs(pk);
        var expectedSource = DatasourceSaveOrchestrator.EditSource.of(sourceData);
        dataSourceDTO.setConfiguration(restoreConfiguration(dataSourceDTO.getConfiguration(),
            credentialSourceId(busiDsRequest), busiDsRequest.getType()));
        dataSourceDTO.setPid(sourceData.getPid());
        validateSyncSetting(dataSourceDTO.getSyncSetting());
        normalizeExcelAppendRule(dataSourceDTO, sourceData.getConfiguration());
        validateExcelFiles(dataSourceDTO, sourceData);
        preCheckDs(dataSourceDTO);

        dataSourceDTO.setUpdateTime(System.currentTimeMillis());
        dataSourceDTO.setUpdateBy(V3UserUtil.getUid());
        checkDatasourceStatus(dataSourceDTO);

        CoreDatasource requestDatasource = new CoreDatasource();
        BeanUtils.copyBean(requestDatasource, dataSourceDTO);

        if (dataSourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.name()) || dataSourceDTO.getType().equals(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
            requestDatasource.setEnableDataFill(null);
            DatasourceRequest sourceTableRequest = new DatasourceRequest();
            sourceTableRequest.setDatasource(sourceData);
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setDatasource(dataSourceDTO);
            List<DatasetTableDTO> datasetTableDTOS = dataSourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.name()) ? (List<DatasetTableDTO>) invokeMethod(sourceData.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest) : ExcelUtils.getTables(datasourceRequest);
            checkName(datasetTableDTOS.stream().map(DatasetTableDTO::getName).collect(Collectors.toList()));
        } else if (dataSourceDTO.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name())) {
            requestDatasource.setEnableDataFill(null);
        } else {
            if (!LicenseUtil.licenseValid()) {
                requestDatasource.setEnableDataFill(null);
            }
            checkParams(dataSourceDTO.getConfiguration());
            dataSourceDTO.setConfiguration(refreshJdbc(dataSourceDTO.getType(), dataSourceDTO.getConfiguration()));
            requestDatasource.setConfiguration(dataSourceDTO.getConfiguration());
        }

        dataSourceManage.checkName(dataSourceDTO);
        Long executionId = datasourceSaveOrchestrator.begin(dataSourceDTO.getId(), String.valueOf(dataSourceDTO.getUpdateTime()));
        var execution = new DatasourceSaveOrchestrator.EditExecution(executionId);
        String step = "EXECUTE";
        try {
            datasourceSaveOrchestrator.executePlannedEdit(expectedSource, requestDatasource, execution,
                dataSourceDTO.getNodeType(), () -> {
                    dataSourceDTO.setPid(requestDatasource.getPid());
                    strategyFor(dataSourceDTO.getType()).executeUpdate(dataSourceDTO, sourceData, requestDatasource, execution);
                    if (dataSourceDTO.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name())) {
                        ExcelUtils.mergeSheets(requestDatasource, sourceData);
                    }
                });
        } catch (Exception failure) {
            Throwable error = failure;
            boolean updateStatus = false;
            if (failure instanceof DatasourceSaveOrchestrator.EditFailure edit) {
                step = edit.step();
                updateStatus = edit.updateStatus();
                error = edit.getCause();
            }
            boolean ownedFailure = false;
            try {
                ownedFailure = datasourceSaveOrchestrator.markFailure(executionId, step, error.getMessage());
            } catch (Exception recordFailure) {
                error.addSuppressed(recordFailure);
                LogUtil.error(recordFailure);
            }
            if (updateStatus && ownedFailure) {
                try {
                    datasourceSaveOrchestrator.markEditErrorIfCurrent(expectedSource);
                } catch (Exception statusFailure) {
                    error.addSuppressed(statusFailure);
                    LogUtil.error(statusFailure);
                }
            }
            if (error instanceof DEException de) {
                throw de;
            }
            LogUtil.error("Datasource operation failed", error);
            DEException.throwException(Translator.get("i18n_error_internal"));
            return dataSourceDTO;
        } finally {
            if (execution.hasScheduleChanges()) {
                try {
                    datasourceSaveOrchestrator.finishEditSchedule(requestDatasource.getId(), execution);
                } catch (Exception scheduleFailure) {
                    LogUtil.error("Datasource schedule cleanup failed", scheduleFailure);
                }
            }
        }
        try {
            Provider provider = ProviderFactory.getProvider(dataSourceDTO.getType());
            if (provider instanceof PooledDatasourceProvider pooled) {
                pooled.rebuildPool(dataSourceDTO);
            }
        } catch (Exception e) {
            LogUtil.warn("Failed to rebuild datasource pool: " + dataSourceDTO.getId(), e);
        }
        return dataSourceDTO;
    }


    @Override
    public List<DatasourceConfiguration.DatasourceType> datasourceTypes() {
        List<DatasourceConfiguration.DatasourceType> types = new ArrayList<>(Arrays.asList(DatasourceConfiguration.DatasourceType.values()));
        if (!LocalModelUtils.isDesktop()) {
            types.remove(DatasourceConfiguration.DatasourceType.h2);
        }
        return types;
    }

    @Override
    public DatasourceDTO validate(BusiDsRequest busiDsRequest) throws DEException {
        if (busiDsRequest.getId() == null || busiDsRequest.getId() <= 0) {
            // 新建数据源的校验请求：最终目录尚未确定，按是否存在可管理目录校验。
            checkDatasourceCreationPermission();
        }
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        dataSourceDTO.setConfiguration(restoreConfiguration(dataSourceDTO.getConfiguration(),
            credentialSourceId(busiDsRequest), busiDsRequest.getType()));
        preCheckDs(dataSourceDTO);
        CoreDatasource coreDatasource = new CoreDatasource();
        BeanUtils.copyBean(coreDatasource, dataSourceDTO);
        checkDatasourceStatus(dataSourceDTO);
        DatasourceDTO result = new DatasourceDTO();
        result.setType(dataSourceDTO.getType());
        result.setStatus(dataSourceDTO.getStatus());
        return result;
    }

    @Override
    public List<String> getSchema(BusiDsRequest busiDsRequest) throws DEException {
        checkGetSchemaPermission(busiDsRequest);
        DatasourceDTO dataSourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(dataSourceDTO, busiDsRequest);
        dataSourceDTO.setConfiguration(restoreConfiguration(dataSourceDTO.getConfiguration(),
            credentialSourceId(busiDsRequest), busiDsRequest.getType()));
        preCheckDs(dataSourceDTO);
        CoreDatasource coreDatasource = new CoreDatasource();
        BeanUtils.copyBean(coreDatasource, dataSourceDTO);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(dataSourceDTO);
        Provider provider = ProviderFactory.getProvider(dataSourceDTO.getType());
        return provider.getSchema(datasourceRequest);
    }

    @Override
    public DatasourceDTO hidePw(Long datasourceId) throws DEException {
        return getDatasourceDTOById(datasourceId, true);
    }

    @Override
    public DatasourceDTO getSimpleDs(Long datasourceId) throws DEException {
        CoreDatasource datasource = dataSourceManage.getCoreDatasource(datasourceId);
        if (datasource == null) {
            DEException.throwException(Translator.get("i18n_datasource_not_exists"));
        }
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, datasource);
        if (datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.Excel.toString())) {
            datasourceDTO.setFileName(ExcelUtils.getFileName(datasource));
            datasourceDTO.setSize(ExcelUtils.getSize(datasource));
        }
        if (datasourceDTO.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.ExcelRemote.name()) || datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.toString())) {
            CoreDatasourceTask coreDatasourceTask = datasourceTaskServer.selectByDSId(datasourceDTO.getId());
            TaskDTO taskDTO = new TaskDTO();
            BeanUtils.copyBean(taskDTO, coreDatasourceTask);
            datasourceDTO.setSyncSetting(taskDTO);
            CoreDatasourceTask task = datasourceTaskServer.selectByDSId(datasourceDTO.getId());
            CoreDatasourceTaskLog latestLog = datasourceTaskServer.lastSyncLogForTable(datasourceDTO.getId(), null);
            if (latestLog != null) {
                datasourceDTO.setLastSyncTime(latestLog.getEndTime() != null ? latestLog.getEndTime() : latestLog.getStartTime());
            } else if (task != null) {
                datasourceDTO.setLastSyncTime(task.getStartTime());
            }
        }
        if (StringUtils.isNotBlank(datasourceDTO.getCreateBy())) {
            datasourceDTO.setCreator(coreUserManage.getUserName(Long.valueOf(datasourceDTO.getCreateBy())));
        }
        if (datasourceDTO.getType().contains("API")) {
            datasourceDTO.setConfiguration("[]");
        } else {
            datasourceDTO.setConfiguration("");
        }
        datasourceDTO.setConfiguration("");
        return datasourceDTO;
    }

    @Override
    public DatasourceDTO get(Long datasourceId) throws DEException {
        return getDatasourceDTOById(datasourceId, false);
    }

    @Override
    public DatasourceDTO innerGet(Long datasourceId) throws DEException {
        return getDatasourceDTOById(datasourceId, false);
    }

    @Override
    public String getName(Long datasourceId) throws DEException {
        CoreDatasource datasource = dataSourceManage.getCoreDatasource(datasourceId);
        if (datasource == null) {
            DEException.throwException(Translator.get("i18n_datasource_not_exists"));
        }
        return datasource.getName();
    }

    @Override
    public List<DatasourceDTO> innerList(List<Long> ids, List<String> types) throws DEException {
        List<DatasourceDTO> list = new ArrayList<>();
        List<CoreDatasource> dsList = new ArrayList<>();
        if (ids != null) {
            if (ids.isEmpty()) {
                return list;
            } else {
                dsList = coreDatasourceRepository.findAllById(ids);
            }
        }
        if (types != null) {
            if (types.isEmpty()) {
                return list;
            } else {
                Specification<CoreDatasource> findInTypesSpec = (root, query, cb) -> root.get("type").in(types);
                dsList = coreDatasourceRepository.findAll(findInTypesSpec);
            }
        }

        for (CoreDatasource datasource : dsList) {
            DatasourceDTO datasourceDTO = new DatasourceDTO();
            BeanUtils.copyBean(datasourceDTO, datasource);

            if (datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.toString())) {
                List<ApiDefinition> apiDefinitionList = JsonUtil.parseList(datasourceDTO.getConfiguration(), listTypeReference);
                if (apiDefinitionList == null) {
                    apiDefinitionList = new ArrayList<>();
                }
                int success = 0;
                for (ApiDefinition apiDefinition : apiDefinitionList) {
                    String status = null;
                    if (StringUtils.isNotEmpty(datasourceDTO.getStatus())) {
                        JsonNode jsonNode = null;
                        try {
                            jsonNode = objectMapper.readTree(datasourceDTO.getStatus());
                            for (JsonNode node : jsonNode) {
                                if (node.get("name").asText().equals(apiDefinition.getName())) {
                                    status = node.get("status").asText();
                                }
                            }
                            apiDefinition.setStatus(status);
                        } catch (Exception ignore) {
                        }
                    }
                    if (StringUtils.isNotEmpty(status) && status.equalsIgnoreCase("Success")) {
                        success++;
                    }
                }
                if (success == apiDefinitionList.size()) {
                    datasourceDTO.setStatus("Success");
                } else {
                    if (success > 0 && success < apiDefinitionList.size()) {
                        datasourceDTO.setStatus("Warning");
                    } else {
                        datasourceDTO.setStatus("Error");
                    }
                }
            }

            list.add(datasourceDTO);
        }
        return list;
    }

    @Override
    public boolean perDelete(Long id) {
        if (LicenseUtil.licenseValid()) {
            try {
                relationManage.checkAuth();
            } catch (Exception e) {
                return false;
            }
            Long count = relationManage.getDsResource(id);
            if (count > 0) {
                return true;
            }
        }
        return false;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    @DeLog(id = "#p0.id", ot = LogOT.DELETE, st = LogST.DATASOURCE)
    @Override
    public void deleteDs(ResourceDeleteRequest request) throws DEException {
        Long id = request.getId();
        if (id == null || id <= 0) throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        boolean organizationRoot = Boolean.TRUE.equals(request.getRootOrgNode());
        resourceMoveGuard.lock();
        if (LicenseUtil.licenseValid()) {
            var permissions = datasourceDeletePermissions.getIfAvailable();
            if (permissions == null) throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
            permissions.delete(id, organizationRoot, this::deleteAuthorizedDatasources);
            return;
        }
        if (organizationRoot) throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        var root = coreDatasourceRepository.findById(id).orElse(null);
        if (root == null) return;
        var business = datasourceDeleteTree(root, List.of());
        var ids = new ArrayList<>(business.keySet());
        for (int start = 0; start < ids.size(); start += 500) {
            if (perBusiResourceRepository.findAllById(ids.subList(start, Math.min(start + 500, ids.size()))).iterator().hasNext()) {
                throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
            }
        }
        deleteDatasourceRows(business.values());
    }

    private void deleteAuthorizedDatasources(List<DatasourceDeletePermissionProvider.Node> scope) {
        var source = scope.getFirst();
        var virtualRoots = scope.stream().filter(DatasourceDeletePermissionProvider.Node::organizationRoot)
            .map(DatasourceDeletePermissionProvider.Node::id).toList();
        for (int start = 0; start < virtualRoots.size(); start += 500) {
            if (coreDatasourceRepository.findAllById(virtualRoots.subList(start, Math.min(start + 500, virtualRoots.size())))
                .iterator().hasNext()) throw deleteScopeConflict();
        }
        CoreDatasource root = source.organizationRoot() ? null
            : coreDatasourceRepository.findById(source.id()).orElseThrow(DatasourceServer::deleteScopeConflict);
        var business = datasourceDeleteTree(root, virtualRoots);
        if (business.size() != scope.size() - virtualRoots.size()) throw deleteScopeConflict();
        for (var node : scope) {
            if (node.organizationRoot()) continue;
            var row = business.get(node.id());
            if (row == null || !Objects.equals(row.getPid(), node.pid()) || isDatasourceFolder(row) != node.folder()) {
                throw deleteScopeConflict();
            }
        }
        deleteDatasourceRows(business.values());
    }

    private Map<Long, CoreDatasource> datasourceDeleteTree(CoreDatasource root, List<Long> virtualRoots) {
        Map<Long, CoreDatasource> rows = new LinkedHashMap<>();
        List<Long> parents = new ArrayList<>(virtualRoots);
        if (root != null) {
            rows.put(root.getId(), root);
            parents.add(root.getId());
        }
        while (!parents.isEmpty()) {
            List<Long> next = new ArrayList<>();
            for (int start = 0; start < parents.size(); start += 500) {
                var chunk = parents.subList(start, Math.min(start + 500, parents.size()));
                for (var child : coreDatasourceRepository.findAll((row, query, cb) -> row.get("pid").in(chunk))) {
                    var parent = rows.get(child.getPid());
                    if ((parent != null && !isDatasourceFolder(parent)) || rows.putIfAbsent(child.getId(), child) != null) {
                        throw deleteScopeConflict();
                    }
                    next.add(child.getId());
                }
            }
            parents = next;
        }
        return rows;
    }

    private void deleteDatasourceRows(Collection<CoreDatasource> rows) {
        if (rows.isEmpty()) return;
        for (var row : rows) {
            deleteDatasourceData(row, row.getConfiguration());
        }
    }

    private static boolean isDatasourceFolder(CoreDatasource row) {
        return DatasourceConfiguration.DatasourceType.folder.name().equals(row.getType());
    }

    private static DEException deleteScopeConflict() {
        return DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void delete(Long datasourceId) {
        Objects.requireNonNull(CommonBeanFactory.getBean(DatasourceServer.class)).delete(datasourceId, false);
    }

    @XpackInteract(value = "datasourceResourceTree", before = false)
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void delete(Long datasourceId, boolean rootOrgNode) throws DEException {
        // Keep the synchronous external cleanup and metadata deletion within the same structural lock.
        resourceMoveGuard.lock();
        if (rootOrgNode) {
            // 组织同名根目录为虚拟目录：跳过自身，递归删除 pid 指向它的子节点
            Specification<CoreDatasource> findByPidSpec = (root, query, cb) -> cb.equal(root.get("pid"), datasourceId);
            List<CoreDatasource> coreDatasources = coreDatasourceRepository.findAll(findByPidSpec);
            if (ObjectUtils.isNotEmpty(coreDatasources)) {
                for (CoreDatasource record : coreDatasources) {
                    recursionDel(record.getId());
                }
            }
            return;
        }
        recursionDel(datasourceId);
    }

    private void recursionDel(Long datasourceId) throws DEException {
        CoreDatasource coreDatasource = dataSourceManage.getDatasource(datasourceId);
        if (ObjectUtils.isEmpty(coreDatasource)) {
            return;
        }
        deleteDatasourceData(coreDatasource, coreDatasource.getConfiguration());
        if (isDatasourceFolder(coreDatasource)) {
            Specification<CoreDatasource> findByPidSpec = (root, query, cb) -> cb.equal(root.get("pid"), datasourceId);
            List<CoreDatasource> coreDatasources = coreDatasourceRepository.findAll(findByPidSpec);
            if (ObjectUtils.isNotEmpty(coreDatasources)) {
                for (CoreDatasource record : coreDatasources) {
                    recursionDel(record.getId());
                }
            }
        }
    }

    private void deleteDatasourceData(CoreDatasource coreDatasource, String configuration) {
        Long datasourceId = coreDatasource.getId();
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, coreDatasource);
        datasourceDTO.setConfiguration(configuration);
        if (coreDatasource.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name())
            || coreDatasource.getType().equals(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setDatasource(datasourceDTO);
            List<DatasetTableDTO> tables = ExcelUtils.getTables(datasourceRequest);
            for (DatasetTableDTO table : tables) {
                datasourceRequest.setTable(table.getTableName());
                try {
                    datasourceSyncManage.dropEngineTable(datasourceRequest.getTable());
                } catch (Exception e) {
                    DEException.throwException("Failed to drop table " + datasourceRequest.getTable());
                }
            }
            datasourceTaskServer.deleteByDSId(datasourceId);
        }
        if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setDatasource(datasourceDTO);
            List<DatasetTableDTO> tables = (List<DatasetTableDTO>) invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
            for (DatasetTableDTO api : tables) {
                datasourceRequest.setTable(api.getTableName());
                try {
                    datasourceSyncManage.dropEngineTable(datasourceRequest.getTable());
                } catch (Exception e) {
                    DEException.throwException("Failed to drop table " + datasourceRequest.getTable());
                }

            }

            datasourceTaskServer.deleteByDSId(datasourceId);
        }
        try {
            Provider provider = ProviderFactory.getProvider(coreDatasource.getType());
            if (provider instanceof PooledDatasourceProvider pooled) {
                pooled.closePool(datasourceId);
            }
        } catch (Exception e) {
            LogUtil.warn("Failed to close datasource pool: " + datasourceId, e);
        }
        datasourceMetadataAccess.deleteDatasource(datasourceId);
        if (notFullDs.stream().allMatch(e -> !coreDatasource.getType().contains(e))) {
            calciteProvider.delete(coreDatasource);
        }

    }


    @Override
    public DatasourceDTO validate(Long datasourceId) throws DEException {
        CoreDatasource coreDatasource = new CoreDatasource();
        BeanUtils.copyBean(coreDatasource, dataSourceManage.getCoreDatasource(datasourceId));
        return validate(coreDatasource);
    }

    public void addJob(List<CoreSysSetting> sysSettings) {
        datasourceScheduleManage.addJob(sysSettings);
    }

    @Override
    public List<BusiNodeVO> tree(BusiNodeRequest request) throws DEException {
        return dataSourceManage.tree(request);
    }

    @Override
    public List<DatasetTableDTO> getTables(DatasetTableDTO datasetTableDTO) throws DEException {
        Long datasourceId = datasetTableDTO.getDatasourceId();
        return semanticSnapshot.tables(datasourceId, listPhysicalTables(datasourceId, dataSourceManage.getCoreDatasource(datasourceId)));
    }

    List<DatasetTableDTO> listPhysicalTables(Long datasourceId, CoreDatasource coreDatasource) {
        if (coreDatasource == null) {
            DEException.throwException(Translator.get("i18n_datasource_not_exists"));
        }
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, coreDatasource);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(datasourceDTO);
        List<DatasetTableDTO> result;
        if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
            result = (List<DatasetTableDTO>) invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
            datasetCacheManage.cacheTablesByDatasource(datasourceId, result);
            return result;
        }
        if (coreDatasource.getType().contains("Excel")) {
            result = ExcelUtils.getTables(datasourceRequest);
            datasetCacheManage.cacheTablesByDatasource(datasourceId, result);
            return result;
        }
        Provider provider = ProviderFactory.getProvider(datasourceDTO.getType());
        List<DatasetTableDTO> tables = provider.getTables(datasourceRequest);
        if (StringUtils.equalsIgnoreCase(coreDatasource.getType(), DatasourceConfiguration.DatasourceType.oracle.name())) {
            result = tables.stream().filter(table -> !isOracleRecycleBinTable(table)).collect(Collectors.toList());
        } else {
            result = tables;
        }
        datasetCacheManage.cacheTablesByDatasource(datasourceId, result);
        return result;
    }

    private boolean isOracleRecycleBinTable(DatasetTableDTO table) {
        if (table == null) {
            return false;
        }
        return isOracleRecycleBinName(table.getTableName()) || isOracleRecycleBinName(table.getName());
    }

    static boolean isOracleRecycleBinName(String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return false;
        }
        String normalized = StringUtils.removeEnd(StringUtils.removeStart(tableName.trim(), "\""), "\"");
        return ORACLE_RECYCLE_BIN_TABLE_PATTERN.matcher(normalized).matches();
    }

    @Override
    public List<DatasetTableDTO> getTableStatus(DatasetTableDTO datasetTableDTO) throws DEException {
        CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(datasetTableDTO.getDatasourceId());
        if (coreDatasource == null) {
            DEException.throwException("无效数据源！");
        }
        List<DatasetTableDTO> datasetTableDTOS = new ArrayList<>();
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, coreDatasource);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(datasourceDTO);
        if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name())) {
            datasetTableDTOS = (List<DatasetTableDTO>) invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
        }
        if (coreDatasource.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
            datasetTableDTOS = ExcelUtils.getTables(datasourceRequest);
        }
        datasetTableDTOS.forEach(datasetTableDTO1 -> {
            CoreDatasourceTaskLog log = datasourceTaskServer.lastSyncLogForTable(datasetTableDTO.getDatasourceId(), datasetTableDTO1.getTableName());
            if (log != null) {
                datasetTableDTO1.setLastUpdateTime(log.getStartTime());
                datasetTableDTO1.setStatus(log.getTaskStatus());
            }
        });
        return datasetTableDTOS;
    }

    @Override
    public List<TableField> getTableField(DatasetTableFieldRequest req) throws DEException {
        String tableName = req.getTableName();
        Long datasourceId = req.getDatasourceId();
        CoreDatasource source = dataSourceManage.getCoreDatasource(datasourceId);
        if (listPhysicalTables(datasourceId, source).stream().noneMatch(table -> Objects.equals(table.getTableName(), tableName))) {
            DEException.throwException(Translator.get("i18n_datasource_metadata_table_unavailable", tableName));
        }
        return getFieldsForListedTable(source, tableName);
    }

    // Callers must validate the table name against this datasource's physical table list first.
    List<TableField> getFieldsForListedTable(CoreDatasource coreDatasource, String tableName) {
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name()) || coreDatasource.getType().contains("Excel")) {
            datasourceRequest.setDatasource(transDTO(engineConfigManage.getDeEngine()));
            DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
            BeanUtils.copyBean(datasourceSchemaDTO, engineConfigManage.getDeEngine());
            datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
            datasourceRequest.setDsList(Map.of(datasourceSchemaDTO.getId(), datasourceSchemaDTO));
            datasourceRequest.setQuery(TableUtils.tableName2Sql(datasourceSchemaDTO, tableName) + " LIMIT 0 OFFSET 0");
            datasourceRequest.setTable(tableName);
            Provider provider = ProviderFactory.getProvider(datasourceSchemaDTO.getType());
            List<TableField> tableFields = (List<TableField>) provider.fetchTableField(datasourceRequest);
            return tableFields.stream().filter(tableField -> {
                return !tableField.getOriginName().equalsIgnoreCase("dataease_uuid");
            }).collect(Collectors.toList());
        }

        DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
        BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
        datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
        datasourceRequest.setDsList(Map.of(datasourceSchemaDTO.getId(), datasourceSchemaDTO));
        datasourceRequest.setTable(tableName);
        Provider provider = ProviderFactory.getProvider(datasourceSchemaDTO.getType());
        return (List<TableField>) provider.fetchTableField(datasourceRequest);
    }

    @Override
    public void syncApiTable(Map<String, String> req) throws DEException {
        String tableName = req.get("tableName");
        String name = req.get("name");
        Long datasourceId = Long.valueOf(req.get("datasourceId"));
        checkSyncDatasourcePermission(datasourceId);
        datasourceSyncManage.extractDataForTable(datasourceId, name, tableName, datasourceTaskServer.selectByDSId(datasourceId).getUpdateType());
    }

    @Override
    public void syncApiDs(Map<String, String> req) throws Exception {
        Long datasourceId = Long.valueOf(req.get("datasourceId"));
        checkSyncDatasourcePermission(datasourceId);
        CoreDatasourceTask coreDatasourceTask = datasourceTaskServer.selectByDSId(datasourceId);
        CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(datasourceId);
        String updateTypeStr = StringUtils.defaultIfBlank(coreDatasourceTask.getUpdateType(),
            DatasourceServer.UpdateType.add_scope.name());
        DatasourceServer.UpdateType updateType = DatasourceServer.UpdateType.valueOf(updateTypeStr);
        boolean force = Boolean.parseBoolean(req.get("force"));
        if (coreDatasource.getType().equalsIgnoreCase("ExcelRemote")) {
            ExcelConfiguration config = JsonUtil.parseObject(coreDatasource.getConfiguration(), ExcelConfiguration.class);
            if (DatasourceServer.UpdateType.add_scope.equals(updateType)
                && config != null && StringUtils.isNotBlank(config.getExcelAppendRule())) {
                datasourceSyncManage.appendRemoteExcelScheduled(null, coreDatasource, config, MANUAL.toString(), force);
            } else {
                datasourceSyncManage.extractedExcelData(null, coreDatasource, updateType, MANUAL.toString());
            }
        } else {
            datasourceSyncManage.extractedData(null, coreDatasource, updateType, MANUAL.toString());
        }

    }

    private void checkSyncDatasourcePermission(Long datasourceId) {
        if (datasourceId == null || datasourceId <= 0
            || V3UserUtil.getUid() == null || V3UserUtil.getLink() != null
            || !corePermissionManage.checkAuth(
            new BusiPerCheckDTO(datasourceId, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
    }

    public static <T> List<T> deepCopy(List<T> originalList) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ObjectOutputStream oos = new ObjectOutputStream(bos);
            oos.writeObject(originalList);
            oos.close();

            ByteArrayInputStream bis = new ByteArrayInputStream(bos.toByteArray());
            ObjectInputStream objectInputStream = new ObjectInputStream(bis);
            List<T> newList = (List<T>) objectInputStream.readObject();
            objectInputStream.close();

            return newList;
        } catch (Exception e) {
            LogUtil.error(e);
            return null;
        }
    }

    private static final Integer replace = 0;
    private static final Integer append = 1;
    private static final List<String> EXCEL_UPLOAD_SUFFIXES = List.of("xlsx", "xls", "csv");
    private static final int APPEND_VALIDATE_MAX_ERRORS_PER_SHEET = 10;

    public ExcelFileData uploadFile(@RequestParam("file") MultipartFile file, @RequestParam("id") long datasourceId, @RequestParam("editType") Integer editType) throws DEException {
        String fileName = file == null ? null : file.getOriginalFilename();
        String suffix = StringUtils.substringAfterLast(StringUtils.defaultString(fileName), ".").toLowerCase(Locale.ROOT);
        if (!EXCEL_UPLOAD_SUFFIXES.contains(suffix)) {
            DEException.throwException(Translator.get("i18n_unsupported_file_format"));
        }
        CoreDatasource coreDatasource = null;
        if (ObjectUtils.isNotEmpty(datasourceId) && 0L != datasourceId) {
            coreDatasource = dataSourceManage.getCoreDatasource(datasourceId);
        }
        ExcelUtils excelUtils = new ExcelUtils();
        ExcelFileData excelFileData = excelUtils.excelSaveAndParse(file, String.valueOf(V3UserUtil.getUid()));
        mergeExcelEditConfig(excelFileData, coreDatasource, editType);
        for (ExcelSheetData sheet : excelFileData.getSheets()) {
            for (int i = 0; i < sheet.getFields().size() - 1; i++) {
                for (int j = i + 1; j < sheet.getFields().size(); j++) {
                    if (sheet.getFields().get(i).getName().equalsIgnoreCase(sheet.getFields().get(j).getName())) {
                        DEException.throwException(sheet.getExcelLabel() + Translator.get("i18n_field_name_repeat") + sheet.getFields().get(i).getName());
                    }
                }
            }
        }
        if (coreDatasource != null && editType == 1) {
            boolean allDataEmpty = excelFileData.getSheets().stream().allMatch(sheet ->
                sheet != null && (sheet.getData() == null || CollectionUtils.isEmpty(sheet.getData()))
            );
            if (allDataEmpty) {
                DEException.throwException(Translator.get("i18n_excel_empty_file_append"));
            }
        }

        return excelFileData;
    }

    public ExcelFileData loadRemoteFile(RemoteExcelRequest remoteExcelRequest) throws DEException, IOException {
        if (remoteExcelRequest == null || StringUtils.isBlank(remoteExcelRequest.getUrl())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        checkLoadRemoteFilePermission(remoteExcelRequest);
        try {
            remoteExcelRequest.setUserName(new String(Base64.getDecoder().decode(
                java.util.Objects.toString(remoteExcelRequest.getUserName(), "")), java.nio.charset.StandardCharsets.UTF_8));
            remoteExcelRequest.setPasswd(new String(Base64.getDecoder().decode(
                java.util.Objects.toString(remoteExcelRequest.getPasswd(), "")), java.nio.charset.StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter").causedBy(e);
        }
        String restored = restorePlainConfiguration(JsonUtil.toJSONString(remoteExcelRequest).toString(),
            remoteExcelRequest.getDatasourceId(), "ExcelRemote");
        RemoteExcelRequest resolved = JsonUtil.parseObject(restored, RemoteExcelRequest.class);
        remoteExcelRequest.setPasswd(resolved.getPasswd());
        remoteExcelRequest.setUrl(resolved.getUrl());
        ExcelFileData excelFileData = new ExcelUtils().parseRemoteExcel(remoteExcelRequest);
        CoreDatasource coreDatasource = null;
        if (ObjectUtils.isNotEmpty(remoteExcelRequest.getDatasourceId()) && 0L != remoteExcelRequest.getDatasourceId()) {
            coreDatasource = dataSourceManage.getCoreDatasource(remoteExcelRequest.getDatasourceId());
        }
        mergeExcelEditConfig(excelFileData, coreDatasource, remoteExcelRequest.getEditType());
        for (ExcelSheetData sheet : excelFileData.getSheets()) {
            for (int i = 0; i < sheet.getFields().size() - 1; i++) {
                for (int j = i + 1; j < sheet.getFields().size(); j++) {
                    if (sheet.getFields().get(i).getName().equalsIgnoreCase(sheet.getFields().get(j).getName())) {
                        DEException.throwException(sheet.getExcelLabel() + Translator.get("i18n_field_name_repeat") + sheet.getFields().get(i).getName());
                    }
                }
            }
        }
        return excelFileData;
    }

    private void checkLoadRemoteFilePermission(RemoteExcelRequest request) {
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
        Long datasourceId = request.getDatasourceId();
        if (datasourceId == null || datasourceId <= 0) {
            // 新建远程 Excel 的加载请求：最终目录尚未确定，按是否存在可管理目录校验。
            checkDatasourceCreationPermission();
            return;
        }
        if (!corePermissionManage.checkAuth(
            new BusiPerCheckDTO(datasourceId, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
    }

    private void checkGetSchemaPermission(BusiDsRequest request) {
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
        Long datasourceId = request.getId();
        if (datasourceId == null || datasourceId <= 0) {
            // 新建数据源时获取 schema：最终目录尚未确定，按是否存在可管理目录校验。
            checkDatasourceCreationPermission();
            return;
        }
        if (!corePermissionManage.checkAuth(
            new BusiPerCheckDTO(datasourceId, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
    }

    /**
     * 新建数据源阶段（尚未落库、最终目录未确定）的权限校验：
     * 表单 pid 只是当前上下文，不能代表最终创建目录。
     * 企业模式要求当前用户至少存在一个可管理的目录（与新建入口一致）；
     * 社区模式没有资源权限模块，保持原有目标目录校验。
     */
    private void checkDatasourceCreationPermission() {
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
        // 社区模式没有资源权限模块，企业权限接口受许可证拦截，不能调用。
        if (!LicenseUtil.licenseValid()) {
            return;
        }
        InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
        if (auth == null || !hasWritableDatasourceDirectory(auth)) {
            throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
        }
    }

    /**
     * 是否存在当前用户可管理（MANAGE）的数据源目录。
     */
    private boolean hasWritableDatasourceDirectory(InteractiveAuthApi auth) {
        BusiNodeRequest request = new BusiNodeRequest();
        request.setBusiFlag(BusiResourceEnum.DATASOURCE.name());
        request.setLeaf(false);
        request.setWeight(AuthEnum.MANAGE.getWeight());
        return hasWritableFolder(auth.resource(request));
    }

    private boolean hasWritableFolder(List<BusiNodeVO> nodes) {
        if (nodes == null) return false;
        for (BusiNodeVO node : nodes) {
            if (node == null) continue;
            if ((Boolean.FALSE.equals(node.getLeaf()) && node.getWeight() != null
                && node.getWeight() >= AuthEnum.MANAGE.getWeight()) || hasWritableFolder(node.getChildren())) {
                return true;
            }
        }
        return false;
    }

    public ExcelAppendPreviewVO previewAppend(ExcelAppendPreviewRequest request) throws DEException {
        if (request == null || request.getDatasourceId() == null || StringUtils.isBlank(request.getFileKey())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        CoreDatasource ds = dataSourceManage.getCoreDatasource(request.getDatasourceId());
        if (ds == null || (!DatasourceConfiguration.DatasourceType.Excel.name().equals(ds.getType())
            && !DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(ds.getType()))) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        String fileKey = request.getFileKey();
        String fileName = StringUtils.substringAfterLast(fileKey.replace('\\', '/'), '/');
        ExcelFileData fileData = new ExcelUtils().parseSavedExcel(fileKey, fileName,
            StringUtils.defaultIfBlank(request.getFileName(), fileName));
        DatasourceRequest targetRequest = new DatasourceRequest();
        targetRequest.setDatasource(transDTO(ds));
        List<DatasetTableDTO> targetTables = ExcelUtils.getTables(targetRequest);
        List<ExcelSheetData> sourceSheets = fileData.getSheets();
        List<ExcelSheetAppendPreview> sheets = new ArrayList<>();
        Map<String, String> confirmedSheetByTarget = new HashMap<>();
        if (request.getConfirmedSheets() != null) {
            for (ExcelSheetAppendConfirm confirm : request.getConfirmedSheets()) {
                if (StringUtils.isNotBlank(confirm.getTargetSheetName()) && StringUtils.isNotBlank(confirm.getSheetName())) {
                    confirmedSheetByTarget.put(confirm.getTargetSheetName(), confirm.getSheetName());
                }
            }
        }
        // 本地与远程 Excel 追加统一按目标表组织预览：顶层 tab 是已有数据表，
        // 每个目标表默认按名称匹配来源 Sheet，未匹配时优先恢复用户上次保存的来源 Sheet。
        for (int i = 0; i < targetTables.size(); i++) {
            DatasetTableDTO target = targetTables.get(i);
            String confirmedSheetName = confirmedSheetByTarget.get(excelDataTableName(target.getTableName()));
            ExcelSheetData sourceSheet = null;
            if (StringUtils.isNotBlank(confirmedSheetName)) {
                sourceSheet = sourceSheets.stream()
                    .filter(s -> confirmedSheetName.equals(s.getExcelLabel()))
                    .findFirst().orElse(null);
            }
            if (sourceSheet == null) {
                sourceSheet = findDefaultSourceSheet(sourceSheets, target, i);
            }
            sheets.add(buildTargetSheetAppendPreview(target, sourceSheet, targetRequest, request.getConfirmedMappings()));
        }
        ExcelAppendPreviewVO preview = new ExcelAppendPreviewVO();
        preview.setSheets(sheets);
        preview.setFileFingerprint(request.getFileFingerprint());
        return preview;
    }

    private ExcelSheetData findDefaultSourceSheet(List<ExcelSheetData> sourceSheets,
                                                  DatasetTableDTO target,
                                                  int targetIndex) {
        for (ExcelSheetData sourceSheet : sourceSheets) {
            if (excelDataTableName(target.getTableName()).equals(sourceSheet.getTableName())) {
                return sourceSheet;
            }
        }
        return null;
    }

    private ExcelSheetAppendPreview buildTargetSheetAppendPreview(DatasetTableDTO target,
                                                                  ExcelSheetData sourceSheet,
                                                                  DatasourceRequest targetRequest,
                                                                  List<ExcelFieldMapping> confirmedMappings) {
        ExcelSheetAppendPreview preview = new ExcelSheetAppendPreview();
        preview.setTargetSheetName(excelDataTableName(target.getTableName()));
        if (sourceSheet == null) {
            // 没有同名来源 Sheet 时下拉框留空，由前端标记异常；仍返回目标表字段供手动选择后匹配。
            preview.setStatus("MISSING_SHEET");
            preview.setSourceColumns(new ArrayList<>());
            preview.setDuplicateColumns(new ArrayList<>());
            preview.setEstimatedRows(0);
            preview.setData(new ArrayList<>());
            return fillMatchedPreview(preview, new ArrayList<>(), target, targetRequest, confirmedMappings);
        }
        preview.setSheetName(sourceSheet.getExcelLabel());
        List<String> sourceColumns = sourceSheet.getFields().stream()
            .map(TableField::getName).collect(Collectors.toList());
        preview.setSourceColumns(sourceColumns);
        List<String> duplicateColumns = sourceColumns.stream()
            .collect(Collectors.groupingBy(this::normalizeExcelField, Collectors.counting()))
            .entrySet().stream().filter(e -> e.getValue() > 1)
            .map(Map.Entry::getKey).collect(Collectors.toList());
        preview.setDuplicateColumns(duplicateColumns);
        preview.setEstimatedRows(sourceSheet.getData() == null ? 0 : sourceSheet.getData().size());
        preview.setData(sourceSheet.getData() == null ? new ArrayList<>()
            : sourceSheet.getData().stream().limit(9).collect(Collectors.toList()));
        if (!duplicateColumns.isEmpty()) {
            fillMatchedPreview(preview, sourceColumns, target, targetRequest, confirmedMappings);
            preview.setStatus("DUPLICATE_COLUMN");
            preview.setMissingFields(new ArrayList<>());
            preview.setNewColumns(new ArrayList<>());
            preview.setMappings(new ArrayList<>());
            return preview;
        }
        return fillMatchedPreview(preview, sourceColumns, target, targetRequest, confirmedMappings);
    }

    private ExcelSheetAppendPreview buildSheetAppendPreview(ExcelSheetData sourceSheet,
                                                            List<DatasetTableDTO> targetTables,
                                                            DatasourceRequest targetRequest,
                                                            ExcelFileData fileData,
                                                            List<ExcelFieldMapping> confirmedMappings) {
        ExcelSheetAppendPreview preview = new ExcelSheetAppendPreview();
        preview.setSheetName(sourceSheet.getExcelLabel());
        List<String> sourceColumns = sourceSheet.getFields().stream()
            .map(TableField::getName).collect(Collectors.toList());
        preview.setSourceColumns(sourceColumns);
        List<String> duplicateColumns = sourceColumns.stream()
            .collect(Collectors.groupingBy(this::normalizeExcelField, Collectors.counting()))
            .entrySet().stream().filter(e -> e.getValue() > 1)
            .map(Map.Entry::getKey).collect(Collectors.toList());
        preview.setDuplicateColumns(duplicateColumns);
        preview.setEstimatedRows(sourceSheet.getData() == null ? 0 : sourceSheet.getData().size());
        preview.setData(sourceSheet.getData() == null ? new ArrayList<>()
            : sourceSheet.getData().stream().limit(9).collect(Collectors.toList()));
        DatasetTableDTO matched = null;
        for (DatasetTableDTO target : targetTables) {
            boolean singleCsvTable = fileData.getSheets().size() == 1
                && targetTables.size() == 1 && isCsv(sourceSheet.getFileName());
            if (singleCsvTable || excelDataTableName(target.getTableName()).equals(sourceSheet.getTableName())) {
                matched = target;
                break;
            }
        }
        if (matched == null && fileData.getSheets().size() == targetTables.size()) {
            // 来源 Sheet 名称与目标表不一致时，按文件内顺序回退匹配，前端仍可手动切换来源 Sheet。
            int index = fileData.getSheets().indexOf(sourceSheet);
            if (index >= 0 && index < targetTables.size()) {
                matched = targetTables.get(index);
            }
        }
        if (matched == null) {
            preview.setStatus("MISSING_SHEET");
            preview.setMissingFields(new ArrayList<>());
            preview.setNewColumns(new ArrayList<>(sourceColumns));
            preview.setMappings(new ArrayList<>());
            return preview;
        }
        if (!duplicateColumns.isEmpty()) {
            preview.setStatus("DUPLICATE_COLUMN");
            preview.setMissingFields(new ArrayList<>());
            preview.setNewColumns(new ArrayList<>());
            preview.setMappings(new ArrayList<>());
            return preview;
        }
        return fillMatchedPreview(preview, sourceColumns, matched, targetRequest, confirmedMappings);
    }

    private ExcelSheetAppendPreview fillMatchedPreview(ExcelSheetAppendPreview preview,
                                                       List<String> sourceColumns,
                                                       DatasetTableDTO matched,
                                                       DatasourceRequest targetRequest,
                                                       List<ExcelFieldMapping> confirmedMappings) {
        preview.setTargetSheetName(excelDataTableName(matched.getTableName()));
        targetRequest.setTable(matched.getTableName());
        List<TableField> targetTableFields = ExcelUtils.getTableFields(targetRequest).stream()
            .filter(TableField::isChecked)
            .toList();
        List<String> targetFields = targetTableFields.stream()
            .map(TableField::getName).collect(Collectors.toList());
        preview.setTargetFields(targetFields);
        Map<String, String> targetFieldTypes = new HashMap<>();
        for (TableField field : targetTableFields) {
            targetFieldTypes.put(field.getName(), fieldTypeDisplay(field));
        }
        preview.setTargetFieldTypes(targetFieldTypes);
        preview.setPrimaryKeys(targetTableFields.stream()
            .filter(TableField::isPrimaryKey)
            .map(TableField::getName)
            .collect(Collectors.toList()));
        List<String> missingFields = new ArrayList<>();
        List<String> newColumns = new ArrayList<>();
        List<ExcelFieldMapping> mappings = new ArrayList<>();
        Map<String, String> confirmedByTarget = new HashMap<>();
        if (confirmedMappings != null) {
            for (ExcelFieldMapping mapping : confirmedMappings) {
                if (mapping.getTargetField() != null) {
                    confirmedByTarget.put(mapping.getTargetField(), mapping.getSourceColumn());
                }
            }
        }
        for (String target : targetFields) {
            String source = null;
            // 用户已确认的映射优先于按名称自动匹配：源文件里仍存在同名列时，
            // 自动匹配会覆盖用户上次保存的映射（例如目标字段「金额」已映射到来源列「实收」）。
            String confirmed = confirmedByTarget.get(target);
            if (StringUtils.isNotBlank(confirmed)) {
                source = sourceColumns.stream()
                    .filter(s -> normalizeExcelField(s).equals(normalizeExcelField(confirmed)))
                    .findFirst().orElse(null);
            }
            if (source == null) {
                source = sourceColumns.stream()
                    .filter(s -> normalizeExcelField(s).equals(normalizeExcelField(target)))
                    .findFirst().orElse(null);
            }
            if (source == null) {
                missingFields.add(target);
            } else {
                ExcelFieldMapping mapping = new ExcelFieldMapping();
                mapping.setSourceColumn(source);
                mapping.setTargetField(target);
                mappings.add(mapping);
            }
        }
        for (String source : sourceColumns) {
            boolean known = targetFields.stream()
                .anyMatch(t -> normalizeExcelField(t).equals(normalizeExcelField(source)))
                || mappings.stream().anyMatch(m -> normalizeExcelField(m.getSourceColumn()).equals(normalizeExcelField(source)));
            if (!known) {
                newColumns.add(source);
            }
        }
        preview.setStatus(missingFields.isEmpty() ? "MATCHED" : "FIELD_MISSING");
        preview.setMissingFields(missingFields);
        preview.setNewColumns(newColumns);
        preview.setMappings(mappings);
        return preview;
    }

    private String normalizeExcelField(String name) {
        if (name == null) return "";
        return name.replace("\uFEFF", "");
    }

    private String fieldTypeDisplay(TableField field) {
        String type = StringUtils.defaultIfBlank(field.getFieldType(), field.getType());
        if ("TEXT".equalsIgnoreCase(type)) {
            return field.getSize() > 0 ? "文本（" + field.getSize() + "）" : "文本";
        }
        if ("LONG".equalsIgnoreCase(type)) {
            return "数值";
        }
        if ("DOUBLE".equalsIgnoreCase(type)) {
            return "数值（小数）";
        }
        if ("DATETIME".equalsIgnoreCase(type)) {
            return "时间";
        }
        return type == null ? "" : type;
    }

    public ExcelAppendBatchResult confirmAppend(ExcelAppendConfirmRequest request) throws DEException {
        if (request == null || request.getDatasourceId() == null || StringUtils.isBlank(request.getFileKey())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        CoreDatasource ds = dataSourceManage.getCoreDatasource(request.getDatasourceId());
        if (ds == null || (!DatasourceConfiguration.DatasourceType.Excel.name().equals(ds.getType())
            && !DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(ds.getType()))) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        Long batchId = IDUtils.snowID();
        commonThreadPool.addTask(() -> {
            try {
                String fileKey = request.getFileKey();
                String fileName = StringUtils.substringAfterLast(fileKey.replace('\\', '/'), '/');
                ExcelFileData fileData = new ExcelUtils().parseSavedExcel(fileKey, fileName,
                    StringUtils.defaultIfBlank(request.getFileName(), fileName));
                datasourceSyncManage.appendUploadedExcel(ds, fileData, request, MANUAL.toString(), false);
            } catch (IllegalStateException e) {
                LogUtil.error("async append failed: " + e.getMessage(), e);
            } catch (Exception e) {
                LogUtil.error("async append failed: " + e.getMessage(), e);
            }
        });
        ExcelAppendBatchResult pending = new ExcelAppendBatchResult();
        pending.setBatchId(batchId);
        pending.setStatus("PENDING");
        pending.setSheets(new ArrayList<>());
        pending.setCreatedAt(System.currentTimeMillis());
        return pending;
    }

    public ExcelAppendBatchResult validateAppend(ExcelAppendConfirmRequest request) throws DEException {
        if (request == null || request.getDatasourceId() == null || StringUtils.isBlank(request.getFileKey())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        CoreDatasource ds = dataSourceManage.getCoreDatasource(request.getDatasourceId());
        if (ds == null || (!DatasourceConfiguration.DatasourceType.Excel.name().equals(ds.getType())
            && !DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(ds.getType()))) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        String fileKey = request.getFileKey();
        String fileName = StringUtils.substringAfterLast(fileKey.replace('\\', '/'), '/');
        ExcelFileData fileData = new ExcelUtils().parseSavedExcel(fileKey, fileName,
            StringUtils.defaultIfBlank(request.getFileName(), fileName));
        try {
            ExcelAppendBatchResult batch = datasourceSyncManage.appendUploadedExcel(
                ds, fileData, request, MANUAL.toString(), true);
            if (batch != null && batch.getSheets() != null) {
                for (ExcelSheetAppendResult sheet : batch.getSheets()) {
                    if (sheet.getErrors() != null
                        && sheet.getErrors().size() > APPEND_VALIDATE_MAX_ERRORS_PER_SHEET) {
                        sheet.setErrors(new ArrayList<>(
                            sheet.getErrors().subList(0, APPEND_VALIDATE_MAX_ERRORS_PER_SHEET)));
                    }
                }
            }
            return batch;
        } catch (IllegalStateException e) {
            throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, e.getMessage());
        } catch (Exception e) {
            throw DEException.of(io.dataease.exception.ErrorCategory.INTERNAL, e.getMessage());
        }
    }

    public ExcelAppendBatchResult validateSourceFile(ExcelSourceValidateRequest request) throws DEException {
        if (request == null || StringUtils.isBlank(request.getFileKey())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        String fileKey = request.getFileKey();
        String fileName = StringUtils.substringAfterLast(fileKey.replace('\\', '/'), '/');
        String originalFileName = StringUtils.defaultIfBlank(request.getFileName(), fileName);
        if (StringUtils.isBlank(request.getFileName()) && request.getSheets() != null
            && !request.getSheets().isEmpty()
            && StringUtils.isNotBlank(request.getSheets().get(0).getSheetName())) {
            // CSV 的 excelLabel 来自文件名；重读时若没有原文件名，使用选中表名作为稳定标识。
            originalFileName = request.getSheets().get(0).getSheetName();
        }
        ExcelFileData fileData = new ExcelUtils().parseSavedExcel(fileKey, fileName, originalFileName);
        ExcelAppendBatchResult batch = datasourceSyncManage.validateSourceFile(fileData, request.getSheets());
        if (batch != null && batch.getSheets() != null) {
            for (ExcelSheetAppendResult sheet : batch.getSheets()) {
                if (sheet.getErrors() != null && sheet.getErrors().size() > APPEND_VALIDATE_MAX_ERRORS_PER_SHEET) {
                    sheet.setErrors(new ArrayList<>(
                        sheet.getErrors().subList(0, APPEND_VALIDATE_MAX_ERRORS_PER_SHEET)));
                }
            }
        }
        return batch;
    }

    public void exportAppendErrors(Long batchId, HttpServletResponse response) throws Exception {
        ExcelAppendBatchResult batch = datasourceSyncManage.getAppendBatch(batchId);
        if (batch == null) {
            throw DEException.of(io.dataease.exception.ErrorCategory.NOT_FOUND, "i18n_error_batch_not_found");
        }
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=excel_append_errors_" + batchId + ".csv");
        try (java.io.PrintWriter writer = response.getWriter()) {
            writer.println("\uFEFFsheet,rowNumber,field,errorType,message");
            for (ExcelSheetAppendResult sheet : batch.getSheets()) {
                if (sheet.getErrors() == null) continue;
                for (ExcelAppendError error : sheet.getErrors()) {
                    writer.println(csvCell(sheet.getSheetName()) + "," + error.getRowNumber() + ","
                        + csvCell(error.getField()) + "," + csvCell(error.getErrorType()) + "," + csvCell(error.getMessage()));
                }
            }
        }
    }

    private String csvCell(String value) {
        if (value == null) return "";
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public ExcelAppendRuleSaveRequest saveAppendRule(ExcelAppendRuleSaveRequest request) throws DEException {
        if (request == null || request.getDatasourceId() == null) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        CoreDatasource ds = dataSourceManage.getCoreDatasource(request.getDatasourceId());
        if (ds == null || !DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(ds.getType())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        ExcelConfiguration config = JsonUtil.parseObject(ds.getConfiguration(), ExcelConfiguration.class);
        if (config == null) {
            config = new ExcelConfiguration();
        }
        ExcelAppendRuleSaveRequest existing = StringUtils.isBlank(config.getExcelAppendRule()) ? null
            : JsonUtil.parseObject(config.getExcelAppendRule(), ExcelAppendRuleSaveRequest.class);
        int existingVersion = existing == null || existing.getVersion() == null ? 0 : existing.getVersion();
        int requestVersion = request.getVersion() == null ? 0 : request.getVersion();
        if (existing != null && requestVersion < existingVersion) {
            throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_append_rule_version_conflict");
        }
        request.setVersion(existingVersion + 1);
        request.setSavedAt(System.currentTimeMillis());
        config.setExcelAppendRule(JsonUtil.toJSONString(request).toString());
        ds.setConfiguration(JsonUtil.toJSONString(config).toString());
        coreDatasourceRepository.saveAndFlush(ds);
        CoreDatasourceTask task = datasourceTaskServer.selectByDSId(ds.getId());
        if (task != null) {
            task.setUpdateType(UpdateType.add_scope.name());
            datasourceTaskServer.update(task);
        }
        return request;
    }

    public ExcelAppendRuleSaveRequest getAppendRule(Long datasourceId) throws DEException {
        CoreDatasource ds = dataSourceManage.getCoreDatasource(datasourceId);
        if (ds == null || !DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(ds.getType())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        ExcelConfiguration config = JsonUtil.parseObject(ds.getConfiguration(), ExcelConfiguration.class);
        if (config == null || StringUtils.isBlank(config.getExcelAppendRule())) {
            return null;
        }
        return JsonUtil.parseObject(config.getExcelAppendRule(), ExcelAppendRuleSaveRequest.class);
    }

    public List<ExcelAppendNotification> appendNotifications(Long datasourceId) throws DEException {
        if (datasourceId == null) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        return datasourceSyncManage.appendNotifications(datasourceId);
    }


    private void mergeExcelEditConfig(ExcelFileData excelFileData, CoreDatasource coreDatasource, Integer editType) throws DEException {
        if (coreDatasource == null) {
            return;
        }
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> datasetTableDTOS = ExcelUtils.getTables(datasourceRequest);
        if (Objects.equals(editType, append)) { // 按照 excel sheet 名称匹配，替换：0；追加：1
            // 保留追加文件中的全部 sheet：名称与目标表不一致的 sheet 仍可由用户在追加弹窗中手动选择。
            for (ExcelSheetData sheet : excelFileData.getSheets()) {
                for (DatasetTableDTO datasetTableDTO : datasetTableDTOS) {
                    // CSV has no sheet name; match a unique target by fields rather than filename.
                    boolean singleCsvTable = excelFileData.getSheets().size() == 1
                        && datasetTableDTOS.size() == 1 && isCsv(sheet.getFileName());
                    if (singleCsvTable || excelDataTableName(datasetTableDTO.getTableName()).equals(sheet.getTableName())) {
                        List<TableField> newTableFields = sheet.getFields();
                        datasourceRequest.setTable(datasetTableDTO.getTableName());
                        List<TableField> oldTableFields = ExcelUtils.getTableFields(datasourceRequest);
                        if (isEqual(newTableFields, oldTableFields)) {
                            sheet.setDeTableName(datasetTableDTO.getTableName());
                        }
                    }
                }
            }
            return;
        }
        for (ExcelSheetData sheet : excelFileData.getSheets()) {
            for (DatasetTableDTO datasetTableDTO : datasetTableDTOS) {
                if (excelDataTableName(datasetTableDTO.getTableName()).equals(sheet.getTableName())) {
                    sheet.setDeTableName(datasetTableDTO.getTableName());
                    datasourceRequest.setTable(datasetTableDTO.getTableName());
                    mergeFields(ExcelUtils.getTableFields(datasourceRequest), sheet.getFields());
                }
            }
        }
    }


    private boolean isEqual(List<TableField> newTableFields, List<TableField> oldTableFields) {
        if (CollectionUtils.isEmpty(newTableFields) || CollectionUtils.isEmpty(oldTableFields)) {
            return false;
        }
        boolean isHistory = oldTableFields.stream().filter(tableField -> !tableField.isChecked()).collect(Collectors.toList()).size() == oldTableFields.size();
        if (isHistory) {
            oldTableFields.forEach(tableField -> tableField.setChecked(true));
        }
        newTableFields.forEach(tableField -> tableField.setChecked(false));
        for (TableField oldField : oldTableFields) {
            if (!oldField.isChecked()) {
                continue;
            }
            boolean find = false;
            for (TableField newField : newTableFields) {
                if (oldField.getName().equals(newField.getName())) {
                    find = true;
                    newField.setChecked(oldField.isChecked());
                    newField.setPrimaryKey(oldField.isPrimaryKey());
                    newField.setLength(oldField.getLength());
                    break;
                }
            }
            if (!find) {
                return find;
            }
        }
        return true;
    }

    private void mergeFields(List<TableField> oldFields, List<TableField> newFields) {
        newFields.forEach(tableField -> tableField.setChecked(false));
        boolean isHistory = oldFields.stream().filter(tableField -> !tableField.isChecked()).collect(Collectors.toList()).size() == oldFields.size();
        if (isHistory) {
            oldFields.forEach(tableField -> tableField.setChecked(true));
        }
        for (TableField newField : newFields) {
            for (TableField oldField : oldFields) {
                if (oldField.getName().equals(newField.getName())) {
                    newField.setChecked(oldField.isChecked());
                    newField.setPrimaryKey(oldField.isPrimaryKey());
                    newField.setLength(oldField.getLength());
                }
            }
        }
    }

    private boolean isCsv(String fileName) {
        return "csv".equalsIgnoreCase(StringUtils.substringAfterLast(fileName, "."));
    }

    public ApiDefinition checkApiDatasource(Map<String, String> request) throws DEException {
        ApiDefinition apiDefinition = JsonUtil.parseObject(new String(java.util.Base64.getDecoder().decode(request.get("data"))), ApiDefinition.class);
        String sourceId = request.get("datasourceId");
        List<ApiDefinition> originals = List.of();
        if (sourceId != null && !sourceId.isBlank() && !"0".equals(sourceId)) {
            Long id = Long.valueOf(sourceId);
            if (V3UserUtil.getLink() != null || !corePermissionManage.checkAuth(
                new BusiPerCheckDTO(id, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
                throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
            }
            DatasourceDTO stored = dataSourceManage.getDs(id);
            if (stored == null || !Objects.equals(stored.getType(), request.get("dsType"))) {
                throw new DEException(ResultCode.PARAM_IS_INVALID.code(), Translator.get("i18n_configuration_type_mismatch"));
            }
            originals = JsonUtil.parseList(stored.getConfiguration(), listTypeReference);
        } else {
            // 新建 API 数据源的测试请求：最终目录尚未确定，按是否存在可管理目录校验。
            if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
                throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
            }
            checkDatasourceCreationPermission();
        }
        apiDefinition = restoreApiDefinition(apiDefinition, originals);
        apiDefinition.setType("table");
        if (request.keySet().contains("type") && request.get("type").equals("apiStructure")) {
            apiDefinition.setShowApiStructure(true);
        }
        List<ApiDefinition> paramsList = JsonUtil.parseList(new String(java.util.Base64.getDecoder().decode(request.get("paramsList"))), listTypeReference);
        List<ApiDefinition> restoredParams = new ArrayList<>();
        for (ApiDefinition item : paramsList) restoredParams.add(restoreApiDefinition(item, originals));
        paramsList = restoredParams;
        paramsList.add(apiDefinition);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO datasource = new DatasourceDTO();
        datasource.setConfiguration(JsonUtil.toJSONString(paramsList).toString());
        datasourceRequest.setDatasource(datasource);

        apiDefinition = (ApiDefinition) invokeMethod(request.get("dsType"), "checkApiDefinition", DatasourceRequest.class, datasourceRequest);
        return apiDefinition;
    }

    private ApiDefinition restoreApiDefinition(ApiDefinition requested, List<ApiDefinition> originals) {
        List<ApiDefinition> matches = originals.stream().filter(item ->
            Objects.equals(item.getSerialNumber(), requested.getSerialNumber())
                && Objects.equals(item.getName(), requested.getName())).toList();
        String stored = matches.size() == 1 ? JsonUtil.toJSONString(matches.getFirst()).toString() : null;
        return JsonUtil.parseObject(ConfigurationCredentials.restore(
            JsonUtil.toJSONString(requested).toString(), stored), ApiDefinition.class);
    }

    private Map<String, Object> buildAccessTokenResult(String json) {
        if (ObjectUtils.isEmpty(json)) {
            DEException.throwException("get access token error");
        }
        Map<String, Object> resultMap = JsonUtil.parse(json, Map.class);
        if (Integer.parseInt(resultMap.get("code").toString()) != 0) {
            DEException.throwException(resultMap.get("msg").toString());
        }
        return resultMap;
    }

    private String buildAccessTokenParam(String appId, String appSecret) {
        Map<String, String> param = new HashMap<>();
        param.put("app_id", appId);
        param.put("app_secret", appSecret);
        return Objects.requireNonNull(JsonUtil.toJSONString(param)).toString();
    }

    @Resource
    private CorePermissionManage corePermissionManage;

    private String configurationForEdit(String type, String configuration) {
        if (JdbcConfigurationSupport.beanClass(type) != null) {
            DatasourceConfiguration editable = JdbcConfigurationSupport.parseTypedConfiguration(type, configuration);
            if (editable == null) {
                throw DEException.getException("Failed to parse datasource configuration");
            }
            if (StringUtils.isBlank(editable.getUrlType())) {
                editable.setUrlType("h2".equalsIgnoreCase(type) ? "jdbcUrl" : "hostName");
            }
            if (StringUtils.isBlank(editable.getSshType())) {
                editable.setSshType("password");
            }
            return JdbcConfigurationSupport.serializeOrThrow(editable);
        }
        if ("es".equalsIgnoreCase(type)) {
            if (StringUtils.isBlank(configuration)) {
                return configuration;
            }
            Es es = JsonUtil.parseObject(configuration, Es.class);
            if (es == null) {
                throw DEException.getException("Failed to parse datasource configuration");
            }
            return JdbcConfigurationSupport.serializeOrThrow(es);
        }
        return configuration;
    }

    private String configurationForDisplay(String type, String configuration) {
        return configurationForEdit(type, configuration);
    }

    /**
     * 保存/更新时重新计算并写回 jdbc，避免 hostName 模式修改 host/port/dataBase 后
     * 存储的 jdbc 仍是旧值。读取路径不调用本方法。
     */
    private String refreshJdbc(String type, String configurationJson) {
        if ("h2".equalsIgnoreCase(type)) {
            return configurationJson;
        }
        if (JdbcConfigurationSupport.beanClass(type) == null && !(type.equalsIgnoreCase("dm") || type.equalsIgnoreCase("hive"))) {
            return configurationJson;
        }
        JsonNode root = JsonUtil.parseObject(configurationJson, JsonNode.class);
        if (!(root instanceof ObjectNode node)) {
            return configurationJson;
        }
        String urlType = node.path("urlType").asText(null);
        if (StringUtils.isNotBlank(urlType) && !"hostName".equalsIgnoreCase(urlType)) {
            return configurationJson;
        }
        node.put("jdbc", "");
        return node.toString();
    }

    private Long credentialSourceId(BusiDsRequest request) {
        // Only an existing resource may retain credentials; copies must supply new values.
        return request.getId() != null && request.getId() > 0 ? request.getId() : null;
    }

    /**
     * Only this explicit import path may copy a separately authorized sync target's credentials.
     */
    private BusiDsRequest syncImportRequest(BusiDsRequest request) {
        if (StringUtils.isBlank(request.getSyncSourceId()) || request.getId() != null
            || request.getCopySourceId() != null || request.getType() != null
            || request.getConfiguration() != null || request.getApiConfigurationStr() != null
            || request.getParamsStr() != null || request.getSyncSetting() != null
            || request.getPid() == null || request.getPid() < 0) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null
            || !LicenseUtil.licenseValid() || syncDatasourceImportProvider == null) {
            throw DEException.of(io.dataease.exception.ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        // Use the current organization's directory tree, including the root's own permission.
        InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
        BusiNodeRequest directories = new BusiNodeRequest();
        directories.setBusiFlag("datasource");
        directories.setLeaf(false);
        directories.setWeight(AuthEnum.MANAGE.getWeight());
        if (auth == null || !writableImportDirectory(auth.resource(directories), request.getPid())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        var source = syncDatasourceImportProvider.loadAuthorized(request.getSyncSourceId());
        if (source == null || StringUtils.isBlank(source.getType())
            || StringUtils.isBlank(source.getConfiguration())) {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        // Do not copy client connection fields or metadata into this server-built request.
        BusiDsRequest imported = new BusiDsRequest();
        imported.setName(request.getName());
        imported.setPid(request.getPid());
        imported.setType(source.getType());
        imported.setDescription(source.getDescription());
        imported.setConfiguration(source.getConfiguration());
        return imported;
    }

    private boolean writableImportDirectory(List<BusiNodeVO> nodes, Long pid) {
        if (nodes == null) return false;
        return nodes.stream().filter(Objects::nonNull).anyMatch(node ->
            (Objects.equals(node.getId(), pid) && Boolean.FALSE.equals(node.getLeaf())
                && node.getWeight() != null && node.getWeight() >= AuthEnum.MANAGE.getWeight())
                || writableImportDirectory(node.getChildren(), pid));
    }

    private String restoreConfiguration(String encoded, Long id, String type) {
        String requested = new String(Base64.getDecoder().decode(encoded), java.nio.charset.StandardCharsets.UTF_8);
        return restorePlainConfiguration(requested, id, type);
    }

    private String restorePlainConfiguration(String requested, Long id, String type) {
        DatasourceDTO stored = null;
        if ((id == null || id <= 0)
            && ConfigurationCredentials.containsMask(JsonUtil.parseObject(requested, JsonNode.class))) {
            throw new DEException(ResultCode.PARAM_IS_INVALID.code(), Translator.get("i18n_configuration_credentials_reenter"));
        }
        if (id != null && id > 0) {
            if (V3UserUtil.getLink() != null || !corePermissionManage.checkAuth(
                new BusiPerCheckDTO(id, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
                throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(),
                    ResultCode.PERMISSION_NO_ACCESS.message());
            }
            stored = dataSourceManage.getDs(id);
            if (stored == null || !Objects.equals(stored.getType(), type)) {
                throw new DEException(ResultCode.PARAM_IS_INVALID.code(), Translator.get("i18n_configuration_type_mismatch"));
            }
        }
        return ConfigurationCredentials.restore(requested, stored == null ? null
            : configurationForEdit(type, stored.getConfiguration()));
    }

    private void validateSyncSetting(TaskDTO syncSetting) {
        if (syncSetting == null || syncSetting.getStartTime() == null || syncSetting.getEndTime() == null) {
            return;
        }
        // 立即执行不使用开始/结束时间调度，避免复制场景带过来的旧时间误报。
        if (RIGHTNOW.name().equalsIgnoreCase(syncSetting.getSyncRate())) {
            return;
        }
        if (syncSetting.getEndTime() > 0 && syncSetting.getStartTime() > syncSetting.getEndTime()) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_sync_start_after_end");
        }
        if (CollectionUtils.isEmpty(CronUtils.getNextTriggerTimes(syncSetting.getCron(), syncSetting.getStartTime(), syncSetting.getEndTime(), 5))) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_cron_no_future_fire");
        }
    }

    private void validateExcelFiles(DatasourceDTO requested, DatasourceDTO stored) {
        if (!"Excel".equalsIgnoreCase(requested.getType())) return;
        if (V3UserUtil.getUid() == null || V3UserUtil.getLink() != null) {
            DEException.throwException(Translator.get("i18n_excel_file_forbidden"));
        }
        if (stored != null && !corePermissionManage.checkAuth(
            new BusiPerCheckDTO(stored.getId(), BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
            DEException.throwException(Translator.get("i18n_excel_file_forbidden"));
        }
        try {
            ExcelFileGuard.validateConfiguration(java.nio.file.Path.of(ExcelUtils.getExcelPath()),
                requested.getConfiguration(), stored != null && "Excel".equalsIgnoreCase(stored.getType())
                    ? stored.getConfiguration() : null,
                V3UserUtil.getUid().toString());
        } catch (IOException e) {
            DEException.throwException(Translator.get("i18n_excel_file_forbidden"));
        }
    }

    private void preCheckDs(DatasourceDTO datasource) throws DEException {
        List<String> list = datasourceTypes().stream().map(DatasourceConfiguration.DatasourceType::getType).collect(Collectors.toList());
        if (LicenseUtil.licenseValid()) {
            List<XpackPluginsDatasourceVO> xpackPluginsDatasourceVOS = pluginManage.queryPluginDs();
            xpackPluginsDatasourceVOS.forEach(ele -> list.add(ele.getType()));
        }

        if (!list.contains(datasource.getType())) {
            DEException.throwException("Datasource type not supported.");
        }
        validateConfigurationIdentifiers(datasource);
        if (!isNonJdbcDatasource(datasource.getType())) {
            JdbcConfigurationSupport.validateJdbcConfiguration(datasource.getType(), datasource.getConfiguration());
        }
    }

    private void validateConfigurationIdentifiers(DatasourceDTO datasource) {
        if (isNonJdbcDatasource(datasource.getType()) || StringUtils.isBlank(datasource.getConfiguration())) {
            return;
        }
        try {
            DatasourceConfiguration configuration = JsonUtil.parseObject(datasource.getConfiguration(), DatasourceConfiguration.class);
            JdbcUrlSecurityPolicy.validateIdentifiers(configuration.getDataBase(), configuration.getSchema());
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            LogUtil.warn("Unable to validate datasource identifiers: " + e.getMessage());
        }
    }

    private boolean isNonJdbcDatasource(String type) {
        return StringUtils.contains(type, DatasourceConfiguration.DatasourceType.API.name())
            || StringUtils.contains(type, DatasourceConfiguration.DatasourceType.Excel.name())
            || StringUtils.equals(type, DatasourceConfiguration.DatasourceType.folder.name());
    }

    /**
     * 远程 Excel 的追加规则随数据源配置一起保存：服务端负责版本自增与乐观并发校验，
     * 替代原先独立的 saveAppendRule 接口。
     */
    private void normalizeExcelAppendRule(DatasourceDTO dto, String storedConfiguration) {
        if (!DatasourceConfiguration.DatasourceType.ExcelRemote.name().equals(dto.getType())
            || StringUtils.isBlank(dto.getConfiguration())) {
            return;
        }
        try {
            JsonNode root = JsonUtil.parseObject(dto.getConfiguration(), JsonNode.class);
            JsonNode ruleNode = root.get("excelAppendRule");
            if (ruleNode == null || ruleNode.isNull() || !ruleNode.isTextual()
                || StringUtils.isBlank(ruleNode.asText())) {
                return;
            }
            ExcelAppendRuleSaveRequest incoming = JsonUtil.parseObject(ruleNode.asText(), ExcelAppendRuleSaveRequest.class);
            if (incoming == null) {
                return;
            }
            ExcelAppendRuleSaveRequest existing = null;
            if (StringUtils.isNotBlank(storedConfiguration)) {
                JsonNode storedRoot = JsonUtil.parseObject(storedConfiguration, JsonNode.class);
                JsonNode storedRule = storedRoot.get("excelAppendRule");
                if (storedRule != null && storedRule.isTextual() && StringUtils.isNotBlank(storedRule.asText())) {
                    existing = JsonUtil.parseObject(storedRule.asText(), ExcelAppendRuleSaveRequest.class);
                }
            }
            int existingVersion = existing == null || existing.getVersion() == null ? 0 : existing.getVersion();
            int requestVersion = incoming.getVersion() == null ? 0 : incoming.getVersion();
            if (existing != null && requestVersion < existingVersion) {
                throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_append_rule_version_conflict");
            }
            incoming.setVersion(existingVersion + 1);
            incoming.setSavedAt(System.currentTimeMillis());
            incoming.setDatasourceId(dto.getId());
            alignExcelAppendFields(root, incoming);
            ((ObjectNode) root).put("excelAppendRule", JsonUtil.toJSONString(incoming).toString());
            dto.setConfiguration(root.toString());
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            LogUtil.warn("Unable to normalize excel append rule: " + e.getMessage());
        }
    }

    /**
     * 追加规则是追加模式下字段勾选结果的唯一来源。保存时用它回写配置 sheets 中字段的
     * checked 状态，避免「字段选择里取消勾选，但配置里仍为勾选」导致建表/追加时目标字段
     * 与映射不一致（例如 append uploaded excel failed: missing mapping for target field）。
     */
    private void alignExcelAppendFields(JsonNode root, ExcelAppendRuleSaveRequest rule) {
        JsonNode sheetsNode = root.get("sheets");
        if (sheetsNode == null || !sheetsNode.isArray() || rule == null || rule.getSheets() == null) {
            return;
        }
        for (ExcelSheetAppendConfirm confirm : rule.getSheets()) {
            if (confirm == null || confirm.getMappings() == null || confirm.getMappings().isEmpty()) {
                continue;
            }
            JsonNode sheetNode = findExcelConfigSheet(sheetsNode, confirm);
            if (sheetNode == null) {
                continue;
            }
            Set<String> mappedFields = new HashSet<>();
            for (ExcelFieldMapping mapping : confirm.getMappings()) {
                if (StringUtils.isNotBlank(mapping.getTargetField())) {
                    mappedFields.add(normalizeExcelAppendField(mapping.getTargetField()));
                }
            }
            JsonNode fieldsNode = sheetNode.get("fields");
            if (fieldsNode == null || !fieldsNode.isArray()) {
                continue;
            }
            for (JsonNode fieldNode : fieldsNode) {
                if (!(fieldNode instanceof ObjectNode fieldObj)) {
                    continue;
                }
                String name = fieldNode.path("name").asText(fieldNode.path("originName").asText(null));
                fieldObj.put("checked", StringUtils.isNotBlank(name)
                    && mappedFields.contains(normalizeExcelAppendField(name)));
            }
        }
    }

    private JsonNode findExcelConfigSheet(JsonNode sheetsNode, ExcelSheetAppendConfirm confirm) {
        String targetSheetName = confirm.getTargetSheetName();
        if (StringUtils.isNotBlank(targetSheetName)) {
            for (JsonNode sheetNode : sheetsNode) {
                if (targetSheetName.equals(excelDataTableDisplayName(sheetNode.path("deTableName").asText(null)))) {
                    return sheetNode;
                }
            }
            for (JsonNode sheetNode : sheetsNode) {
                if (targetSheetName.equals(sheetNode.path("excelLabel").asText(null))) {
                    return sheetNode;
                }
            }
        }
        String sourceSheetName = confirm.getSheetName();
        if (StringUtils.isNotBlank(sourceSheetName)) {
            for (JsonNode sheetNode : sheetsNode) {
                if (sourceSheetName.equals(sheetNode.path("excelLabel").asText(null))) {
                    return sheetNode;
                }
            }
        }
        return null;
    }

    private String excelDataTableDisplayName(String tableName) {
        if (tableName == null) {
            return null;
        }
        if (tableName.startsWith("excel_") && tableName.length() > 17) {
            return tableName.substring(6, tableName.length() - 11);
        }
        return tableName;
    }

    private String normalizeExcelAppendField(String name) {
        return StringUtils.defaultString(name).replace("\uFEFF", "");
    }

    public void checkDatasourceStatus(DatasourceDTO coreDatasource) {
        if (coreDatasource.getType().equals(DatasourceConfiguration.DatasourceType.Excel.name()) || coreDatasource.getType().equals(DatasourceConfiguration.DatasourceType.folder.name())) {
            return;
        }
        try {
            DatasourceRequest datasourceRequest = new DatasourceRequest();
            datasourceRequest.setDatasource(coreDatasource);
            String status = null;
            if (coreDatasource.getType().startsWith("API")) {
                status = (String) invokeMethod(coreDatasource.getType(), "checkAPIStatus", DatasourceRequest.class, datasourceRequest);
            } else if (coreDatasource.getType().startsWith("Excel")) {
                status = ExcelUtils.checkStatus(datasourceRequest);
            } else {
                Provider provider = ProviderFactory.getProvider(coreDatasource.getType());
                status = provider.checkStatus(datasourceRequest);
            }
            coreDatasource.setStatus(status);
        } catch (Exception e) {
            DEException.throwException(e.getMessage());
        }
    }


    public void updateDemoDs() {
    }

    @Override
    public Map<String, Object> previewDataWithLimit(PreviewDataRequest req) throws DEException {
        String tableName = req.getTable();
        Long id = Long.valueOf(req.getId());
        if (ObjectUtils.isEmpty(tableName) || ObjectUtils.isEmpty(id)) {
            return null;
        }
        if (id <= 0) {
            DEException.throwException(Translator.get("i18n_dataset_table_not_exist"));
        }
        CoreDatasource authorizedDs = dataSourceManage.getCoreDatasource(id);
        if (authorizedDs == null) {
            DEException.throwException(Translator.get("i18n_dataset_ds_error") + ",ID:" + id);
        }
        boolean sharedEngineDs = authorizedDs.getType().contains(DatasourceConfiguration.DatasourceType.API.name())
            || authorizedDs.getType().contains(DatasourceConfiguration.DatasourceType.Excel.name());
        if (sharedEngineDs) {
            datasetCacheManage.validateTable(id, tableName);
        }
        DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
        BeanUtils.copyBean(datasourceSchemaDTO, engineConfigManage.getDeEngine());

        Configuration configuration = JsonUtil.parseObject(datasourceSchemaDTO.getConfiguration(), Configuration.class);
        Map<Long, DatasourceSchemaDTO> dsMap = new HashMap<>();
        datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
        dsMap.put(datasourceSchemaDTO.getId(), datasourceSchemaDTO);
        DsTypeDTO datasourceType = datasetSQLManage.getDatasourceType(dsMap, datasourceSchemaDTO.getId());
        String schema = StringUtils.isNotEmpty(configuration.getSchema())
            ? quoteIdentifier(configuration.getSchema(), datasourceType.getPrefix(), datasourceType.getSuffix()) + "."
            : "";
        String quotedTable = quoteIdentifier(tableName, datasourceType.getPrefix(), datasourceType.getSuffix());
        String sql = "SELECT * FROM " + schema + quotedTable;
        Provider provider = ProviderFactory.getProvider(datasourceSchemaDTO.getType());
        sql = new String(Base64.getEncoder().encode(sql.getBytes()));
        PreviewSqlDTO previewSqlDTO = new PreviewSqlDTO();
        previewSqlDTO.setSql(sql);
        previewSqlDTO.setDatasourceId(id);
        previewSqlDTO.setIsCross(false);
        return datasetDataManage.previewSql(previewSqlDTO);
    }

    private String quoteIdentifier(String identifier, String prefix, String suffix) {
        if (StringUtils.isBlank(identifier)) {
            DEException.throwException(Translator.get("i18n_dataset_table_not_exist"));
        }
        // prefix/suffix 为空时无法安全转义标识符（如 db2），必须显式拒绝，避免原始表名直接拼入 SQL
        if (StringUtils.isBlank(prefix) || StringUtils.isBlank(suffix)) {
            DEException.throwException("Unsupported datasource identifier quoting");
        }
        String escaped = identifier;
        if (!StringUtils.equals(prefix, suffix) && "[".equals(prefix) && "]".equals(suffix)) {
            escaped = escaped.replace("]", "]]");
        } else {
            escaped = escaped.replace(prefix, prefix + prefix);
        }
        return prefix + escaped + suffix;
    }

    @Override
    public DatasourceDTO getById(Long datasourceId) throws DEException {
        return dataSourceManage.getDs(datasourceId);
    }

    @Override
    public List<String> latestUse() {
        List<String> types = new ArrayList<>();
        Sort sort = Sort.by(Sort.Direction.DESC, "createTime");
        org.springframework.data.domain.Pageable pageableWithSort = PageRequest.of(0, 5, sort);
        Specification<CoreDatasource> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("createBy"), V3UserUtil.getUid()));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<CoreDatasource> coreDatasources = coreDatasourceRepository.findAll(spec, pageableWithSort).getContent();
        if (CollectionUtils.isEmpty(coreDatasources)) {
            return types;
        }
        for (CoreDatasource coreDatasource : coreDatasources) {
            if (!coreDatasource.getType().equalsIgnoreCase("folder") && !types.contains(coreDatasource.getType())) {
                types.add(coreDatasource.getType());
            }
        }
        return types;
    }

    private Function<CoreDatasourceTaskLog, CoreDatasourceTaskLogDTO> coreExportToDtoConverter = c -> {
        CoreDatasourceTaskLogDTO dto = new CoreDatasourceTaskLogDTO();
        BeanUtils.copyBean(dto, c);
        return dto;
    };

    public PageResult<CoreDatasourceTaskLogDTO> listSyncRecord(int goPage, int pageSize, Long dsId) {
        Pageable pageable = PageRequest.of(goPage - 1, pageSize, Sort.by(Sort.Direction.DESC, "startTime"));
        Specification<CoreDatasourceTaskLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("dsId"), dsId));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<CoreDatasourceTaskLogDTO> pager = coreDatasourceTaskLogRepository.findAll(spec, pageable).map(coreExportToDtoConverter);
        CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(dsId);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> datasetTableDTOS = new ArrayList<>();
        if (coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.toString())) {
            datasetTableDTOS = (List<DatasetTableDTO>) invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
        } else {
            datasetTableDTOS = ExcelUtils.getTables(datasourceRequest);
        }
        for (int i = 0; i < pager.getContent().size(); i++) {
            for (int i1 = 0; i1 < datasetTableDTOS.size(); i1++) {
                if (pager.getContent().get(i).getTableName().equalsIgnoreCase(datasetTableDTOS.get(i1).getTableName())) {
                    pager.getContent().get(i).setName(datasetTableDTOS.get(i1).getName());
                }
            }
        }
        return new PageResult<>(pager.getContent(), pager.getTotalElements(), pageable);
    }


    @XpackInteract(value = "syncDatasourceStatus", before = false)
    public void updateDatasourceStatus() {
        Specification<CoreDatasource> findTypeNotInSpec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.not(root.get("type").in(Arrays.asList("Excel", "folder"))));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<CoreDatasource> datasources = coreDatasourceRepository.findAll(findTypeNotInSpec);
        datasources.forEach(datasource -> {
            if (!syncDsIds.contains(datasource.getId())) {
                syncDsIds.add(datasource.getId());
                commonThreadPool.addTask(() -> {
                    try {
                        LogUtil.info("Begin to check ds status: " + datasource.getName());
                        LicenseUtil.validate();
                        validate(datasource);
                        LogUtil.info("Finish to check ds status: " + datasource.getName());
                    } catch (Exception e) {
                        LogUtil.info("Error to check ds status: " + datasource.getName() + ", error message: " + e.getMessage());
                    } finally {
                        syncDsIds.removeIf(id -> id.equals(datasource.getId()));
                    }
                });
            }
        });
        coreDeEngineRepository.findAll().forEach(engine -> {
            commonThreadPool.addTask(() -> {
                try {
                    LogUtil.info("Begin to check engine status: " + engine.getName());
                    LicenseUtil.validate();
                    engineManage.validate(engine, true);
                    LogUtil.info("Finish to check engine status: " + engine.getName());
                } catch (Exception e) {
                    LogUtil.info("Error to check engine status: " + engine.getName() + ", error message: " + e.getMessage());
                }
            });
        });
    }

    public void updateStopJobStatus() {
        if (this.isUpdatingStatus) {
            return;
        } else {
            this.isUpdatingStatus = true;
        }

        try {
            doUpdate();
        } catch (Exception e) {
            LogUtil.error(e);
        } finally {
            this.isUpdatingStatus = false;
        }
    }

    private void doUpdate() {
        List<QrtzSchedulerState> qrtzSchedulerStates = qrtzSchedulerStateRepository.findAll();
        Timestamp currentTimestamp = databaseTimeManage.getCurrentDatabaseTime();
        List<String> activeQrtzInstances = qrtzSchedulerStates.stream().filter(qrtzSchedulerState -> qrtzSchedulerState.getLastCheckinTime() + qrtzSchedulerState.getCheckinInterval() + 1000 > currentTimestamp.getTime()).map(QrtzSchedulerState::getInstanceName).collect(Collectors.toList());
        List<CoreDatasource> datasources = coreDatasourceRepository.findByTaskStatus(TaskStatus.UnderExecution.name());

        List<CoreDatasource> syncCoreDatasources = new ArrayList<>();
        List<CoreDatasource> jobStoppedCoreDatasources = new ArrayList<>();
        datasources.forEach(coreDatasource -> {
            if (StringUtils.isNotEmpty(coreDatasource.getQrtzInstance()) && !activeQrtzInstances.contains(coreDatasource.getQrtzInstance())) {
                jobStoppedCoreDatasources.add(coreDatasource);
            } else {
                syncCoreDatasources.add(coreDatasource);
            }
        });

        if (CollectionUtils.isEmpty(jobStoppedCoreDatasources)) {
            return;
        }
        coreDatasourceRepository.updateTaskStatusByIds(jobStoppedCoreDatasources.stream().map(CoreDatasource::getId).collect(Collectors.toList()), TaskStatus.WaitingForExecution.name());
        //Task
        datasourceTaskServer.updateByDsIds(jobStoppedCoreDatasources.stream().map(CoreDatasource::getId).collect(Collectors.toList()));
        //TaskLog
        datasourceTaskServer.markInterruptedLogsByDsIds(jobStoppedCoreDatasources.stream().map(CoreDatasource::getId).collect(Collectors.toList()));
    }

    public boolean showFinishPage() throws DEException {
        return coreDsFinishPageRepository.findById(V3UserUtil.getUid()).orElse(null) == null;
    }


    public void setShowFinishPage() throws DEException {
        CoreDsFinishPage coreDsFinishPage = new CoreDsFinishPage();
        coreDsFinishPage.setId(V3UserUtil.getUid());
        coreDsFinishPageRepository.saveAndFlush(coreDsFinishPage);
    }

    private DatasourceDTO transDTO(CoreDatasource record) {
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, record);
        return datasourceDTO;
    }


    private void filterDs(List<BusiNodeVO> busiNodeVOS, List<Long> ids, String type, Long id) {
        for (BusiNodeVO busiNodeVO : busiNodeVOS) {
            if (busiNodeVO.getType() != null && busiNodeVO.getType().equalsIgnoreCase(type)) {
                if (id != null) {
                    if (!busiNodeVO.getId().equals(id)) {
                        ids.add(busiNodeVO.getId());
                    }
                } else {
                    ids.add(busiNodeVO.getId());
                }
            }
            if (CollectionUtils.isNotEmpty(busiNodeVO.getChildren())) {
                filterDs(busiNodeVO.getChildren(), ids, type, id);
            }
        }
    }

    private static void checkParams(String configurationStr) {
        DatasourceConfiguration configuration = JsonUtil.parseObject(configurationStr, DatasourceConfiguration.class);
        if (configuration.getInitialPoolSize() < configuration.getMinPoolSize()) {
            DEException.throwException("初始连接数不能小于最小连接数！");
        }
        if (configuration.getInitialPoolSize() > configuration.getMaxPoolSize()) {
            DEException.throwException("初始连接数不能大于最大连接数！");
        }
        if (configuration.getMaxPoolSize() < configuration.getMinPoolSize()) {
            DEException.throwException("最大连接数不能小于最小连接数！");
        }
        if (configuration.getQueryTimeout() < 0) {
            DEException.throwException("查询超时不能小于0！");
        }
    }

    private static void checkName(List<String> tables) {
        for (int i = 0; i < tables.size() - 1; i++) {
            for (int j = i + 1; j < tables.size(); j++) {
                if (tables.get(i).equalsIgnoreCase(tables.get(j))) {
                    DEException.throwException(Translator.get("i18n_table_name_repeat") + tables.get(i));
                }
            }
        }
    }

    private String excelDataTableName(String name) {
        return StringUtils.substring(name, 6, name.length() - 11);
    }

    private DatasourceDTO getDatasourceDTOById(Long datasourceId, boolean hidePw) throws DEException {
        CoreDatasource datasource = dataSourceManage.getCoreDatasource(datasourceId);
        if (datasource == null) {
            DEException.throwException(Translator.get("i18n_datasource_not_exists"));
        }
        return convertCoreDatasource(datasourceId, hidePw, datasource);
    }

    private DatasourceDTO convertCoreDatasource(Long datasourceId, boolean hidePw, CoreDatasource datasource) {
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, datasource);
        if (ObjectUtils.isNotEmpty(datasourceDTO.getConfiguration())) {
            try {
                objectMapper.readTree(datasourceDTO.getConfiguration());
            } catch (Exception e) {
                LogUtil.error("解析数据源配置失败", e);
                datasourceDTO.setConfiguration(null);
                return datasourceDTO;

            }
        }

        if (datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.toString())) {
            List<ApiDefinition> apiDefinitionList = JsonUtil.parseList(datasourceDTO.getConfiguration(), listTypeReference);
            List<ApiDefinition> apiDefinitionListWithStatus = new ArrayList<>();
            List<ApiDefinition> params = new ArrayList<>();
            int success = 0;
            for (ApiDefinition apiDefinition : apiDefinitionList) {
                String status = null;
                if (StringUtils.isNotEmpty(datasourceDTO.getStatus())) {
                    JsonNode jsonNode = null;
                    try {
                        jsonNode = objectMapper.readTree(datasourceDTO.getStatus());
                        for (JsonNode node : jsonNode) {
                            if (node.get("name").asText().equals(apiDefinition.getName())) {
                                status = node.get("status").asText();
                            }
                        }
                        apiDefinition.setStatus(status);
                    } catch (Exception ignore) {
                    }
                }
                if (StringUtils.isNotEmpty(status) && status.equalsIgnoreCase("Success")) {
                    success++;
                }
                CoreDatasourceTaskLog log = datasourceTaskServer.lastSyncLogForTable(datasourceId, apiDefinition.getDeTableName());
                if (log != null) {
                    apiDefinition.setUpdateTime(log.getStartTime());
                }


                if (StringUtils.isEmpty(apiDefinition.getType()) || apiDefinition.getType().equalsIgnoreCase("table")) {
                    apiDefinitionListWithStatus.add(apiDefinition);
                } else {
                    params.add(apiDefinition);
                }
            }
            if (CollectionUtils.isNotEmpty(params)) {
                datasourceDTO.setParamsStr(JsonUtil.toJSONString(params).toString());
            }
            if (CollectionUtils.isNotEmpty(apiDefinitionListWithStatus)) {
                datasourceDTO.setApiConfigurationStr(JsonUtil.toJSONString(apiDefinitionListWithStatus).toString());
            }
            if (success == apiDefinitionList.size()) {
                datasourceDTO.setStatus("Success");
            } else {
                if (success > 0 && success < apiDefinitionList.size()) {
                    datasourceDTO.setStatus("Warning");
                } else {
                    datasourceDTO.setStatus("Error");
                }
            }
        } else {
            if (hidePw) {
                Provider provider = ProviderFactory.getProvider(datasourceDTO.getType());
                provider.hidePW(datasourceDTO);
            } else {
                datasourceDTO.setConfiguration(configurationForDisplay(datasourceDTO.getType(), datasourceDTO.getConfiguration()));
            }
        }
        if (datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.Excel.toString())) {
            datasourceDTO.setFileName(ExcelUtils.getFileName(datasource));
            datasourceDTO.setSize(ExcelUtils.getSize(datasource));
        }
        if (datasourceDTO.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.ExcelRemote.name()) || datasourceDTO.getType().contains(DatasourceConfiguration.DatasourceType.API.toString())) {
            CoreDatasourceTask coreDatasourceTask = datasourceTaskServer.selectByDSId(datasourceDTO.getId());
            TaskDTO taskDTO = new TaskDTO();
            BeanUtils.copyBean(taskDTO, coreDatasourceTask);
            datasourceDTO.setSyncSetting(taskDTO);
            CoreDatasourceTask task = datasourceTaskServer.selectByDSId(datasourceDTO.getId());
            CoreDatasourceTaskLog latestLog = datasourceTaskServer.lastSyncLogForTable(datasourceDTO.getId(), null);
            if (latestLog != null) {
                datasourceDTO.setLastSyncTime(latestLog.getEndTime() != null ? latestLog.getEndTime() : latestLog.getStartTime());
            } else if (task != null) {
                datasourceDTO.setLastSyncTime(task.getStartTime());
            }
        }
        if (StringUtils.isNotBlank(datasourceDTO.getCreateBy())) {
            datasourceDTO.setCreator(coreUserManage.getUserName(Long.valueOf(datasourceDTO.getCreateBy())));
        }
        return datasourceDTO;
    }

    private DatasourceDTO validate(CoreDatasource coreDatasource) {
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, coreDatasource);
        try {
            validateConfigurationIdentifiers(datasourceDTO);
            if (!isNonJdbcDatasource(datasourceDTO.getType())) {
                JdbcConfigurationSupport.validateJdbcConfiguration(datasourceDTO.getType(), datasourceDTO.getConfiguration());
            }
            checkDatasourceStatus(datasourceDTO);
            if (!Arrays.asList("API", "Excel", "folder").contains(coreDatasource.getType()) && !coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.API.name()) && !coreDatasource.getType().contains(DatasourceConfiguration.DatasourceType.ExcelRemote.name())) {
                if (ProviderFactory.getProvider(coreDatasource.getType()) instanceof CalciteProvider) {
                    calciteProvider.updateDsPoolAfterCheckStatus(datasourceDTO);
                }
            }
        } catch (DEException e) {
            LogUtil.error(e);
            datasourceDTO.setStatus("Error");
            DEException.throwException(e.getMessage());
        } catch (Exception e) {
            datasourceDTO.setStatus("Error");
            DEException.throwException(e.getMessage());
        } finally {
            datasourceSaveOrchestrator.commitStatus(coreDatasource, datasourceDTO.getStatus());
        }
        datasourceDTO.setConfiguration("");
        return datasourceDTO;
    }

    @Override
    public DsSimpleVO simple(Long id) {
        if (ObjectUtils.isEmpty(id)) DEException.throwException("id is null");
        CoreDatasource coreDatasource = dataSourceManage.getCoreDatasource(id);
        if (ObjectUtils.isEmpty(coreDatasource)) return null;
        DsSimpleVO vo = new DsSimpleVO();
        vo.setName(coreDatasource.getName());
        vo.setType(coreDatasource.getType());
        vo.setDescription(coreDatasource.getDescription());
        String configuration = coreDatasource.getConfiguration();
        DatasourceConfiguration config = null;
        String host = null;
        if (StringUtils.isBlank(configuration) || StringUtils.equalsIgnoreCase("[]", configuration) || ObjectUtils.isEmpty(config = JsonUtil.parseObject(configuration, DatasourceConfiguration.class)) || StringUtils.isBlank(host = config.getHost())) {
            return vo;
        }
        vo.setHost(host);
        return vo;
    }

    @Override
    public List<Map<String, String>> multidimensionalTables(Map<String, String> request) throws DEException {
        List<ApiDefinition> paramsList = new ArrayList<>();
        ApiDefinition apiDefinition = JsonUtil.parseObject(new String(java.util.Base64.getDecoder().decode(request.get("data"))), ApiDefinition.class);
        String sourceId = request.get("datasourceId");
        List<ApiDefinition> originals = List.of();
        if (sourceId != null && !sourceId.isBlank() && !"0".equals(sourceId)) {
            Long id = Long.valueOf(sourceId);
            if (V3UserUtil.getLink() != null || !corePermissionManage.checkAuth(
                new BusiPerCheckDTO(id, BusiResourceEnum.DATASOURCE, AuthEnum.MANAGE))) {
                throw new DEException(ResultCode.PERMISSION_NO_ACCESS.code(), ResultCode.PERMISSION_NO_ACCESS.message());
            }
            DatasourceDTO stored = dataSourceManage.getDs(id);
            if (stored == null || !Objects.equals(stored.getType(), request.get("dsType"))) {
                throw new DEException(ResultCode.PARAM_IS_INVALID.code(), Translator.get("i18n_configuration_type_mismatch"));
            }
            originals = JsonUtil.parseList(stored.getConfiguration(), listTypeReference);
        } else {
            // 新建数据源的多维表查询：与 save 保持一致，校验目标目录的写入（管理）权限。
            Long pid = null;
            String pidStr = request.get("pid");
            if (StringUtils.isNotBlank(pidStr)) {
                try {
                    pid = Long.valueOf(pidStr);
                } catch (NumberFormatException e) {
                    throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
                }
            }
            resourceMoveStore.checkCreationDestination(BusiResourceEnum.DATASOURCE, pid);
        }
        apiDefinition = restoreApiDefinition(apiDefinition, originals);
        paramsList.add(apiDefinition);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO datasource = new DatasourceDTO();
        datasource.setConfiguration(JsonUtil.toJSONString(paramsList).toString());
        datasourceRequest.setDatasource(datasource);
        List<Map<String, String>> result = new ArrayList<>();
        if (request.keySet().contains("type") && request.get("type").equals("tables")) {
            result = (List<Map<String, String>>) invokeMethod(request.get("dsType"), "listTables", DatasourceRequest.class, datasourceRequest);
        }
        if (request.keySet().contains("type") && request.get("type").equals("views")) {
            result = (List<Map<String, String>>) invokeMethod(request.get("dsType"), "listViews", DatasourceRequest.class, datasourceRequest);
        }
        return result;
    }

    private Method getMethod(String dsType, String methodName, Class<?> classes) {
        Method method = null;
        try {
            String ClassName = "io.dataease.datasource.provider.ApiUtils";
            if (!dsType.equals(DatasourceConfiguration.DatasourceType.API.name())) {
                Provider provider = ProviderFactory.getProvider(dsType);
                method = provider.getClass().getMethod(methodName, classes);
            } else {
                Class<?> clazz = Class.forName(ClassName);
                method = clazz.getMethod(methodName, classes);
            }

        } catch (Exception e) {
            DEException.throwException("Cant find method: " + e.getMessage());
        }
        return method;
    }

    public Object invokeMethod(String dsType, String methodName, Class<?> classes, Object object) {
        return datasourceInvokeManage.invokeMethod(dsType, methodName, classes, object);
    }

    private DatasourceWriteStrategy strategyFor(String type) {
        return datasourceWriteStrategies.stream()
            .filter(strategy -> strategy.supports(type))
            .findFirst()
            .orElseGet(() -> {
                DEException.throwException("未找到数据源写入策略: " + type);
                return null;
            });
    }
}
