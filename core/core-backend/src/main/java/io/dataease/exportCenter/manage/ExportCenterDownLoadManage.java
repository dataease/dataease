package io.dataease.exportCenter.manage;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.chart.dto.DeSortField;
import io.dataease.api.chart.dto.ViewDetailField;
import io.dataease.api.chart.request.ChartExcelRequest;
import io.dataease.api.chart.request.ChartExcelRequestInner;
import io.dataease.api.dataset.dto.DataSetExportRequest;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.dataset.union.UnionDTO;
import io.dataease.api.log.LogApi;
import io.dataease.api.spreadsheet.SpreadsheetExportService;
import io.dataease.api.spreadsheet.SpreadsheetExportSnapshot;
import io.dataease.api.log.dto.LogGridRequest;
import io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO;
import io.dataease.api.permissions.org.api.OrgApi;
import io.dataease.api.permissions.user.api.UserApi;
import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.api.xpack.dataFilling.DataFillingApi;
import io.dataease.api.xpack.dataFilling.dto.DataFillFormTableDataRequest;
import io.dataease.api.xpack.dataFilling.dto.DataFillFormTableDataSearchParam;
import io.dataease.chart.dao.auto.mapper.CoreChartViewRepository;
import io.dataease.chart.manage.ExcelExportContentService;
import io.dataease.chart.server.ChartDataServer;
import io.dataease.commons.utils.ExcelWatermarkUtils;
import io.dataease.constant.DeTypeConstants;
import io.dataease.constant.LogOT;
import io.dataease.constant.LogST;
import io.dataease.dao.auto.entity.CoreChartView;
import io.dataease.dao.auto.entity.CoreDatasetGroup;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.dataset.dao.auto.mapper.CoreDatasetGroupRepository;
import io.dataease.dataset.manage.*;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.JdbcExport;
import io.dataease.extensions.view.dto.ChartExtRequest;
import io.dataease.datasource.utils.DatasourceUtils;
import io.dataease.engine.sql.SQLProvider;
import io.dataease.engine.trans.*;
import io.dataease.engine.utils.Utils;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exportCenter.dao.auto.mapper.CoreExportTaskRepository;
import io.dataease.exportCenter.util.ExportCenterUtils;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.TableFieldWithValue;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.view.dto.ChartSeniorFunctionCfgDTO;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.dto.ColumnPermissionItem;
import io.dataease.extensions.view.dto.DatasetRowPermissionsTreeObj;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.log.DeLog;
import io.dataease.model.ExportTaskDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.permission.template.V3AuthTemplate;
import io.dataease.utils.*;
import io.dataease.visualization.dao.auto.entity.VisualizationWatermark;
import io.dataease.visualization.dao.auto.mapper.VisualizationWatermarkRepository;
import io.dataease.visualization.dto.WatermarkContentDTO;
import io.dataease.websocket.WsMessage;
import io.dataease.websocket.WsService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.context.request.RequestContextHolder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@Transactional(rollbackFor = Exception.class)
public class ExportCenterDownLoadManage {
    @Resource
    private ObjectProvider<SpreadsheetExportService> spreadsheetExporter;
    @Value("${dataease.spreadsheet-export.timeout-ms:120000}")
    private int spreadsheetTimeout;
    @Resource
    private ObjectProvider<V3AuthTemplate> authTemplate;
    @Resource
    private PlatformTransactionManager transactionManager;
    private static final String PLAIN_NUMBER_FORMAT = "0";

    @Resource
    private PermissionManage permissionManage;
    @Autowired
    private WsService wsService;
    @Autowired(required = false)
    private PluginManageApi pluginManage;
    @Value("${dataease.export.core.size:10}")
    private int core;
    @Value("${dataease.export.max.size:10}")
    private int max;
    @Value("${dataease.export.queue.size:100}")
    private int queueSize;

    @Value("${dataease.path.exportData:/opt/dataease3.0/data/exportData/}")
    private String exportData_path;
    @Value("${dataease.export.page.size:50000}")
    private Integer extractPageSize;
    @Value("${dataease.export.stream.enabled:true}")
    private boolean streamEnabled;
    static private List<String> STATUS = Arrays.asList("SUCCESS", "FAILED", "PENDING", "IN_PROGRESS", "ALL");
    @Resource
    private ExportTaskExecutionService exportTaskExecutionService;
    @Resource
    private ExportNodeIdentity exportNodeIdentity;
    @Resource
    private ExcelExportContentService excelExportContentService;
    @Resource
    private ExportContentService exportContentService;
    @Resource
    private VisualizationWatermarkRepository watermarkRepository;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private DatasetSQLManage datasetSQLManage;
    @Resource
    private DatasetTableFieldManage datasetTableFieldManage;
    @Resource
    private DatasetDataManage datasetDataManage;
    @Resource
    private CoreExportTaskRepository coreExportTaskRepository;
    private final Long sheetLimit = 1000000L;
    @Autowired(required = false)
    private DataFillingApi dataFillingApi = null;
    @Autowired(required = false)
    private LogApi logApi = null;
    @Autowired(required = false)
    private OrgApi orgApi = null;
    @Resource
    private CoreChartViewRepository coreChartViewRepository;
    @Resource
    private CoreDatasetGroupRepository coreDatasetGroupRepository;
    @Resource
    private DatasetGroupManage datasetGroupManage;

    private void applyPreparedParams(DatasourceRequest datasourceRequest, Map<String, Object> sqlMap) {
        if (sqlMap == null) {
            return;
        }
        List<TableFieldWithValue> tableFieldWithValues = (List<TableFieldWithValue>) sqlMap.get("tableFieldWithValues");
        if (CollectionUtils.isEmpty(tableFieldWithValues)) {
            return;
        }
        datasourceRequest.setTableFieldWithValues(tableFieldWithValues.stream().map(TableFieldWithValue::copy).toList());
    }

    private DataFillingApi getDataFillingApi() {
        return dataFillingApi;
    }

    private LogApi getLogApi() {
        return logApi;
    }

    @Scheduled(fixedRate = 5000)
    public void checkRunningTask() {
        pollCancelRequests();
        for (String taskId : exportTaskExecutionService.drainCompleted()) {
            try {
                CoreExportTask exportTask = coreExportTaskRepository.findById(taskId).orElse(null);
                if (exportTask == null || Boolean.TRUE.equals(exportTask.getCancelFlag())) {
                    continue;
                }
                ExportTaskDTO exportTaskDTO = new ExportTaskDTO();
                BeanUtils.copyBean(exportTaskDTO, exportTask);
                SpreadsheetTaskParameters.describe(exportTask, exportTaskDTO, objectMapper);
                setExportFromName(exportTaskDTO);
                WsMessage message = new WsMessage(exportTask.getUserId(), "/task-export-topic", exportTaskDTO);
                wsService.releaseMessage(message);
            } catch (Exception ignore) {
            }
        }
    }

    /**
     * 本节点仅在事务提交后处理删除标记。先确保任务退出，再清理目录和记录。
     */
    private void pollCancelRequests() {
        List<CoreExportTask> cancelRequests = coreExportTaskRepository.findByCancelFlagTrue();
        String nodeId = exportNodeIdentity.currentInstanceId();
        for (CoreExportTask task : cancelRequests) {
            if (task.getExportMachineName() == null || !task.getExportMachineName().equals(nodeId)) {
                continue;
            }
            ExportTaskExecutionService.CancelResult result = exportTaskExecutionService.cancel(task.getId());
            if (result == ExportTaskExecutionService.CancelResult.QUEUED_CANCELLED
                    || result == ExportTaskExecutionService.CancelResult.NOT_FOUND) {
                cleanupCancelledTask(exportTarget(task.getId()), true);
            }
        }
    }

    private ExportTaskFileTarget exportTarget(String taskId) {
        Path base = Paths.get(exportData_path).toAbsolutePath().normalize();
        return new ExportTaskFileTarget(taskId, base.resolve(taskId).resolve(taskId + ".xlsx"));
    }

    private void setExportFromName(ExportTaskDTO exportTaskDTO) {
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("chart")) {
            exportTaskDTO.setExportFromName(coreChartViewRepository.findById(exportTaskDTO.getExportFrom()).orElse(new CoreChartView()).getTitle());
            if (StringUtils.isEmpty(exportTaskDTO.getExportFromName())) {
                ChartExcelRequest request = JsonUtil.parseObject(exportTaskDTO.getParams(), ChartExcelRequest.class);
                if (request.getViewInfo() != null && request.getViewInfo().getId() != null && request.getViewInfo().getId().equals(exportTaskDTO.getExportFrom())) {
                    exportTaskDTO.setExportFromName(request.getViewInfo().getTitle());
                }
            }
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("dataset")) {
            exportTaskDTO.setExportFromName(coreDatasetGroupRepository.findById(exportTaskDTO.getExportFrom()).orElse(new CoreDatasetGroup()).getName());
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("data_filling")) {
            // Completion notifications run outside the filling request and its license context.
            exportTaskDTO.setExportFromName(savedDataFillingName(exportTaskDTO));
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("log")) {
            exportTaskDTO.setExportFromName("操作日志");
        }
    }

    static String savedDataFillingName(ExportTaskDTO task) {
        var params = JsonUtil.parseObject(task.getParams(), new TypeReference<Map<String, Object>>() {});
        String name = params == null ? null : Objects.toString(params.get("name"), null);
        return StringUtils.defaultIfBlank(name, task.getFileName());
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public void startSpreadsheetTask(ExportTaskFileTarget target, long uid, long accepted) {
        String id = target.taskId();
        String machine = exportNodeIdentity.currentInstanceId();
        try {
            exportTaskExecutionService.submit(id, () -> generateSpreadsheetFile(target, machine, uid, accepted));
        } catch (java.util.concurrent.RejectedExecutionException e) {
            coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "PENDING", "FAILED",
                    "导出任务队列已满，请稍后重试");
        }
    }

    private void generateSpreadsheetFile(ExportTaskFileTarget target, String machine, long uid, long accepted) {
        String id = target.taskId();
        if (coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "PENDING", "IN_PROGRESS", null) == 0) {
            return;
        }
        try {
            var task = coreExportTaskRepository.findRunningSpreadsheetAttempt(id, uid, machine, accepted)
                    .orElseThrow(SpreadsheetQueryTicket::denied);
            var snapshot = restoreSpreadsheetContext(task);
            target.createParentDirectory();
            Path file = Path.of(target.filePath());
            Path partial = Files.createTempFile(file.getParent(), id + "-", ".part");
            try {
                String ticket = SpreadsheetQueryTicket.issue(task, spreadsheetTimeout);
                var exporter = spreadsheetExporter.getObject();
                if (snapshot.workbookUtf8() == null) {
                    // 历史任务沿用完整请求和原扩展入口。
                    exporter.writeWorkbook(task.getExportFrom(), snapshot.options(), partial, ticket);
                } else {
                    exporter.writeSnapshot(task.getExportFrom(), snapshot, partial, ticket);
                }
                if (Files.size(partial) == 0) {
                    throw DEException.getException("未收到电子表格导出文件");
                }
                publishExcelFile(target, partial, machine, uid, accepted);
            } finally {
                Files.deleteIfExists(partial);
            }
        } catch (Exception e) {
            String message = e instanceof DEException ? e.getMessage() : "电子表格导出失败，请检查服务配置或稍后重试";
            coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "IN_PROGRESS", "FAILED", message);
            // 执行器也要记为失败；原始异常可能带查询或连接内容，仅在任务上记录已筛选的消息。
            throw new IllegalStateException("Spreadsheet export failed: " + id + " (" + e.getClass().getSimpleName() + ")");
        } finally {
            LicenseUtil.set(null);
            // 已取消任务由导出中心根据 cancelFlag 清理，过期的执行线程只清自己的临时文件。
            LocaleContextHolder.resetLocaleContext();
            IPUtils.remove();
            V3UserUtil.clear();
        }
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Object querySpreadsheetTask(String token, InputStream body) throws IOException {
        var ticket = SpreadsheetQueryTicket.verify(token);
        var task = coreExportTaskRepository.findRunningSpreadsheetAttempt(ticket.taskId(), ticket.uid(),
                ticket.machine(), ticket.accepted()).orElseThrow(SpreadsheetQueryTicket::denied);
        var previousRequest = RequestContextHolder.getRequestAttributes();
        var previousLocale = LocaleContextHolder.getLocaleContext();
        var previousLicense = LicenseUtil.get();
        // 取数期间与后台线程相同，只允许访问发起人上下文，不能读取容器的地址和请求头。
        RequestContextHolder.resetRequestAttributes();
        try {
            // 验签并确认任务仍在本轮执行后才读取请求正文。
            JsonNode query = objectMapper.readTree(body);
            if (query == null || !query.isObject()) {
                throw DEException.getException("导出取数参数无效");
            }
            var request = restoreSpreadsheetContext(task).request();
            var result = spreadsheetExporter.getObject().queryFrozenTable(task.getExportFrom(), request, query);
            if (coreExportTaskRepository.countRunningSpreadsheetAttempt(ticket.taskId(), ticket.uid(),
                    ticket.machine(), ticket.accepted()) == 0) {
                throw SpreadsheetQueryTicket.denied();
            }
            return result;
        } finally {
            V3UserUtil.clear();
            IPUtils.remove();
            LicenseUtil.set(previousLicense);
            LocaleContextHolder.setLocaleContext(previousLocale);
            RequestContextHolder.setRequestAttributes(previousRequest);
        }
    }

    private SpreadsheetExportSnapshot restoreSpreadsheetContext(CoreExportTask task) throws IOException {
        LicenseUtil.set(null);
        if (!LicenseUtil.validate() || !LicenseUtil.licenseValid()) {
            throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
        }
        var params = objectMapper.readValue(task.getParams(), SpreadsheetTaskParameters.class);
        V3UserUtil.clear();
        V3UserUtil.setUid(task.getUserId());
        if (params.proxyId() != null) {
            if (!authTemplate.getObject().canProxy(task.getUserId(), params.proxyId())) {
                throw DEException.getException("已失去原工作空间的代理权限");
            }
            V3UserUtil.setProxy(params.proxyId());
        }
        var actor = V3UserUtil.getUser();
        if (actor == null || !Boolean.TRUE.equals(actor.getEnable()) || !Objects.equals(actor.getOid(), params.organizationId())) {
            throw DEException.getException("发起人已禁用或工作空间已变更");
        }
        IPUtils.set(params.clientIp());
        SpreadsheetExportSnapshot snapshot;
        try {
            snapshot = params.snapshot(objectMapper, exportData_path, task.getId());
        } catch (IOException e) {
            LogUtil.error("Failed to read spreadsheet export snapshot {} ({})", task.getId(), e.getClass().getSimpleName());
            throw DEException.of(ErrorCategory.INTERNAL, "i18n_spreadsheet_export_snapshot_read");
        }
        var request = snapshot.options();
        if (StringUtils.isNotBlank(request.locale())) {
            String locale = "tw".equalsIgnoreCase(request.locale()) ? "zh-TW" : request.locale().replace('_', '-');
            LocaleContextHolder.setLocale(Locale.forLanguageTag(locale));
        }
        return snapshot;
    }

    private CoreExportTask lockRunningAttempt(String id, long uid, String machine, long accepted) {
        return coreExportTaskRepository.lockOwnedTask(id, uid)
                .filter(task -> machine.equals(task.getExportMachineName()) && Objects.equals(task.getExportTime(), accepted)
                        && "IN_PROGRESS".equals(task.getExportStatus()) && !Boolean.TRUE.equals(task.getCancelFlag()))
                .orElse(null);
    }

    private void publishExcelFile(ExportTaskFileTarget target, Path partial, String machine, long uid, long accepted) throws IOException {
        var size = new ExportTaskFileTarget(target.taskId(), partial).readFileSize();
        var transaction = new TransactionTemplate(transactionManager);
        Path file = Path.of(target.filePath());
        try {
            // 文件发布与成功状态共用行锁，失联后迟到的任务不能覆盖重试成功的文件。
            transaction.executeWithoutResult(tx -> {
                var owned = lockRunningAttempt(target.taskId(), uid, machine, accepted);
                if (owned == null) {
                    return;
                }
                try {
                    Files.move(partial, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
                owned.setFileSize(size.size());
                owned.setFileSizeUnit(size.unit());
                owned.setExportStatus("SUCCESS");
                owned.setExportProgress("100");
                owned.setMsg(null);
            });
        } catch (RuntimeException failure) {
            // A database commit may have succeeded despite a lost acknowledgement. Recheck ownership first.
            if (Files.notExists(partial)) {
                try {
                    transaction.executeWithoutResult(tx -> {
                        if (lockRunningAttempt(target.taskId(), uid, machine, accepted) != null) {
                            try {
                                Files.deleteIfExists(file);
                            } catch (IOException e) {
                                failure.addSuppressed(e);
                            }
                        }
                    });
                } catch (RuntimeException cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }

    @DeLog(id = "#p2", ot = LogOT.EXPORT, st = LogST.DATA_FILLING)
    public void startDataFillingTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, Long exportFrom, Long userId, HashMap<String, Object> request) {
        if (ObjectUtils.isEmpty(getDataFillingApi())) {
            return;
        }
        Long uid = V3UserUtil.getUid();
        Long proxyOid = V3UserUtil.getProxy().getProxyOid();
        try {
            exportTaskExecutionService.submit(exportTarget.taskId(), () -> {
            boolean started = false;
            try {
                LicenseUtil.set(null);
                if (!LicenseUtil.validate() || !LicenseUtil.licenseValid()) {
                    throw DEException.of(io.dataease.exception.ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
                }
                started = transitionTask(exportTask, "PENDING", "IN_PROGRESS", null);
                if (!started) {
                    return;
                }
                exportTarget.createParentDirectory();
                LocaleContextHolder.setLocale(parseLocale(request));
                V3UserUtil.setUid(uid);
                if (ObjectUtils.isNotEmpty(proxyOid) && proxyOid > 0) {
                    V3UserUtil.setProxy(proxyOid);
                }
                Object orgObj = request.get("org");
                Long org = ObjectUtils.isNotEmpty(orgObj) ? Long.parseLong(orgObj.toString()) : null;

                List<DataFillFormTableDataSearchParam> searchParams = null;
                if (request.get("searchParams") != null) {
                    searchParams = JsonUtil.parseList(request.get("searchParams").toString(), new TypeReference<>() {
                    });
                }

                getDataFillingApi().writeExcel(exportTarget.filePath(), new DataFillFormTableDataRequest()
                        .setId(exportFrom)
                        .setSearchParams(searchParams)
                        .setWithoutLogs(true),
                    userId, org);
                if (isCancelled(exportTarget.taskId())) {
                        cleanupCancelledTask(exportTarget);
                    } else {
                        updateExportTaskSuccess(exportTarget, "100");
                    }
            } catch (Exception e) {
                LogUtil.error("Failed to export data", e);
                if (isCancelled(exportTarget.taskId())) {
                        cleanupCancelledTask(exportTarget);
                    } else {
                        transitionTask(exportTask, started ? "IN_PROGRESS" : "PENDING", "FAILED", e.getMessage());
                    }
            } finally {
                LicenseUtil.set(null);
                LocaleContextHolder.resetLocaleContext();
                V3UserUtil.clear();
            }
        });
        } catch (Exception e) {
            LogUtil.error("Failed to enqueue data filling export task " + exportTarget.taskId(), e);
            transitionTask(exportTask, "PENDING", "FAILED", e.getMessage());
        }
    }

    public void startLogTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, Long userId, HashMap<String, Object> request) {
        if (ObjectUtils.isEmpty(getLogApi())) {
            return;
        }
        try {
            String clientIp = IPUtils.get();
            Object proxyObj = request.get("proxy");
            Long proxyOid = ObjectUtils.isNotEmpty(proxyObj) ? Long.parseLong(proxyObj.toString()) : null;
            final List<Long> scope = resolveLogScope(request);
            exportTaskExecutionService.submit(exportTarget.taskId(), () -> {
            V3UserUtil.setUid(userId);
            if (ObjectUtils.isNotEmpty(proxyOid) && proxyOid > 0) {
                V3UserUtil.setProxy(proxyOid);
            }
            IPUtils.set(clientIp);
            LocaleContextHolder.setLocale(parseLocale(request));
            boolean started = false;
            try {
                // 入队成功后才创建导出目录；队列满被拒绝时不会留下孤儿目录。
                started = transitionTask(exportTask, "PENDING", "IN_PROGRESS", null);
                if (!started) {
                    return;
                }
                exportTarget.createParentDirectory();
                LogGridRequest logGridRequest = JsonUtil.parseObject(request.get("logGridRequest").toString(), LogGridRequest.class);
                getLogApi().writeExcel(exportTarget.filePath(), logGridRequest, scope);
                if (isCancelled(exportTarget.taskId())) {
                        cleanupCancelledTask(exportTarget);
                    } else {
                        updateExportTaskSuccess(exportTarget, "100");
                    }
            } catch (Exception e) {
                LogUtil.error("Failed to export data", e);
                if (isCancelled(exportTarget.taskId())) {
                        cleanupCancelledTask(exportTarget);
                    } else {
                        transitionTask(exportTask, started ? "IN_PROGRESS" : "PENDING", "FAILED", e.getMessage());
                    }
            } finally {
                LocaleContextHolder.resetLocaleContext();
                IPUtils.remove();
                V3UserUtil.clear();
            }
        });
        } catch (Exception e) {
            LogUtil.error("Failed to enqueue log export task " + exportTarget.taskId(), e);
            transitionTask(exportTask, "PENDING", "FAILED", e.getMessage());
        }
    }

    private List<Long> resolveLogScope(HashMap<String, Object> request) {
        Object scopeObj = request.get("logScope");
        if (scopeObj != null) {
            // 新任务:export() 已序列化 JSON 字符串,三态可区分("null"/"[]"/"[...]")
            return JsonUtil.parseObject(scopeObj.toString(), new TypeReference<List<Long>>() {
            });
        }
        if (orgApi != null) {
            // 旧任务兼容:HTTP 线程按页面查询同逻辑重算
            return orgApi.logScope();
        }
        return null;
    }

    private Locale parseLocale(HashMap<String, Object> request) {
        Object localeValue = request.get("locale");
        if (ObjectUtils.isNotEmpty(localeValue)) {
            try {
                return Locale.forLanguageTag(localeValue.toString().replace('_', '-'));
            } catch (Exception e) {
                LogUtil.error(e.getMessage());
            }
        }
        return Locale.getDefault();
    }

    @FunctionalInterface
    private interface ExcelJob {
        void generate(ExportTaskFileTarget partial) throws Exception;
    }

    private void submitExcel(CoreExportTask task, ExportTaskFileTarget target, ExcelJob job) {
        String id = target.taskId();
        long accepted = task.getExportTime();
        String machine = task.getExportMachineName();
        long uid = task.getUserId();
        try {
            Long proxyOid = V3UserUtil.getProxy().getProxyOid();
            String clientIp = IPUtils.get();
            exportTaskExecutionService.submit(id, () -> {
                boolean started = false;
                try {
                    if (coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "PENDING", "IN_PROGRESS", null) == 0) {
                        return;
                    }
                    started = true;
                    V3UserUtil.setUid(uid);
                    if (proxyOid != null && proxyOid > 0) {
                        V3UserUtil.setProxy(proxyOid);
                    }
                    IPUtils.set(clientIp);
                    LicenseUtil.set(null);
                    LicenseUtil.validate();
                    target.createParentDirectory();
                    Path partial = Files.createTempFile(Path.of(target.filePath()).getParent(), id + "-", ".part");
                    try {
                        job.generate(new ExportTaskFileTarget(id, partial));
                        if (!isCancelled(id)) {
                            publishExcelFile(target, partial, machine, uid, accepted);
                        }
                    } finally {
                        // Never delete a different attempt's published file on cancellation or failure.
                        Files.deleteIfExists(partial);
                    }
                } catch (Exception failure) {
                    if (!isCancelled(id)) {
                        int updated = coreExportTaskRepository.transitionExportAttempt(id, machine, accepted,
                                "IN_PROGRESS", "FAILED", failure.getMessage());
                        if (!started && updated == 0) {
                            coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "PENDING", "FAILED", failure.getMessage());
                        }
                        throw new IllegalStateException("Failed to export Excel", failure);
                    }
                } finally {
                    LicenseUtil.set(null);
                    IPUtils.remove();
                    V3UserUtil.clear();
                }
            });
        } catch (Exception failure) {
            LogUtil.error("Failed to enqueue Excel export task " + id, failure);
            coreExportTaskRepository.transitionExportAttempt(id, machine, accepted, "PENDING", "FAILED", failure.getMessage());
        }
    }

    @DeLog(id = "#p2", ot = LogOT.EXPORT, st = LogST.DATASET)
    public void startDatasetTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, Long exportFrom, DataSetExportRequest request) {
        submitExcel(exportTask, exportTarget, partial -> {
            Long uid = exportTask.getUserId();
            CoreDatasetGroup coreDatasetGroup = coreDatasetGroupRepository.findById(exportFrom).orElse(null);
            if (coreDatasetGroup == null) {
                throw new Exception("Not found dataset group: " + exportFrom);
            }
            DatasetGroupInfoDTO dto = new DatasetGroupInfoDTO();
            BeanUtils.copyBean(dto, coreDatasetGroup);
            dto.setUnionSql(null);
            List<UnionDTO> unionDTOList = JsonUtil.parseList(coreDatasetGroup.getInfo(), new TypeReference<>() {
            });
            dto.setUnion(unionDTOList);
            List<DatasetTableFieldDTO> dsFields = datasetTableFieldManage.selectByDatasetGroupId(exportFrom);
            List<DatasetTableFieldDTO> allFields = dsFields.stream().map(ele -> {
                DatasetTableFieldDTO datasetTableFieldDTO = new DatasetTableFieldDTO();
                BeanUtils.copyBean(datasetTableFieldDTO, ele);
                datasetTableFieldDTO.setFieldShortName(ele.getDataeaseName());
                return datasetTableFieldDTO;
            }).collect(Collectors.toList());
            if (ObjectUtils.isEmpty(allFields)) {
                DEException.throwException(Translator.get("i18n_no_fields"));
            }
            dto.setAllFields(allFields);

            Map<String, Object> sqlMap = datasetSQLManage.getUnionSQLForEdit(dto, null);
            String sql = (String) sqlMap.get("sql");
            Map<String, ColumnPermissionItem> desensitizationList = new HashMap<>();
            allFields = permissionManage.filterColumnPermissions(allFields, desensitizationList, dto.getId(), null);
            if (ObjectUtils.isEmpty(allFields)) {
                DEException.throwException(Translator.get("i18n_no_column_permission"));
            }
            dto.setAllFields(allFields);
            datasetDataManage.buildFieldName(sqlMap, allFields);
            Map<Long, DatasourceSchemaDTO> dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
            DatasourceUtils.checkDsStatus(dsMap);
            List<String> dsList = new ArrayList<>();
            for (Map.Entry<Long, DatasourceSchemaDTO> next : dsMap.entrySet()) {
                dsList.add(next.getValue().getType());
            }
            boolean needOrder = Utils.isNeedOrder(dsList);
            boolean crossDs = dto.getIsCross();
            if (!crossDs) {
                if (datasetDataManage.notFullDs.contains(dsMap.entrySet().iterator().next().getValue().getType()) && (boolean) sqlMap.get("isFullJoin")) {
                    DEException.throwException(Translator.get("i18n_not_full"));
                }
                sql = Utils.replaceSchemaAlias(sql, dsMap);
            }
            List<DataSetRowPermissionsTreeDTO> rowPermissionsTree = new ArrayList<>();
            if (uid != null) {
                rowPermissionsTree = permissionManage.getRowPermissionsTree(dto.getId(), uid);
            }
            if (StringUtils.isNotEmpty(request.getExpressionTree())) {
                DatasetRowPermissionsTreeObj datasetRowPermissionsTreeObj = JsonUtil.parseObject(request.getExpressionTree(), DatasetRowPermissionsTreeObj.class);
                permissionManage.getField(datasetRowPermissionsTreeObj);
                DataSetRowPermissionsTreeDTO dataSetRowPermissionsTreeDTO = new DataSetRowPermissionsTreeDTO();
                dataSetRowPermissionsTreeDTO.setTree(datasetRowPermissionsTreeObj);
                dataSetRowPermissionsTreeDTO.setExportData(true);
                rowPermissionsTree.add(dataSetRowPermissionsTreeDTO);
            }

            Provider provider;
            if (crossDs) {
                provider = ProviderFactory.getDefaultProvider();
            } else {
                provider = ProviderFactory.getProvider(dsList.getFirst());
            }
            SQLMeta sqlMeta = new SQLMeta();
            Table2SQLObj.datasetTable(sqlMeta, sql, crossDs, sqlMap);
            Field2SQLObj.field2sqlObj(sqlMeta, allFields, allFields, crossDs, dsMap, Utils.getParams(allFields), null, pluginManage);
            WhereTree2Str.transFilterTrees(sqlMeta, rowPermissionsTree, allFields, crossDs, dsMap, Utils.getParams(allFields), null, pluginManage);
            List<DeSortField> sortFields = new ArrayList<>();
            for (DatasetTableFieldDTO field : allFields) {
                if (field.getOrderChecked() != null && field.getOrderChecked()) {
                    DeSortField sortField = new DeSortField();
                    BeanUtils.copyBean(sortField, field);
                    sortField.setOrderDirection("asc");
                    sortFields.add(sortField);
                }
            }
            dto.setSortFields(sortFields);
            DatasetOrder2SQLObj.getOrders(sqlMeta, dto.getSortFields(), allFields);
            long maximum = ExportCenterUtils.getExportLimit("dataset");
            if (streamEnabled && !crossDs && JdbcExport.candidate(dsMap) != null && provider instanceof CalciteProvider jdbc
                    && maximum > 0 && maximum <= Integer.MAX_VALUE) {
                String query = SQLProvider.createQuerySQLWithLimit(sqlMeta, false, needOrder, false, 0, (int) maximum);
                DatasourceRequest source = new DatasourceRequest();
                source.setQuery(provider.rebuildSQL(query, sqlMeta, false, dsMap));
                source.setDsList(dsMap);
                source.setIsCross(false);
                applyPreparedParams(source, sqlMap);
                var columns = new StreamingExcelWriter.Projection(allFields,
                        allFields.stream().map(DatasetTableFieldDTO::getName).toArray(String[]::new),
                        desensitizationList, Set.of(), false, false);
                var plan = new JdbcExport.Plan(source, maximum);
                if (streamWriter(exportTask, false).write(partial, jdbc, plan, columns, watermarkImage())) {
                    return;
                }
            }
            String replaceSql = provider.rebuildSQL(SQLProvider.createQuerySQL(sqlMeta, false, false, false), sqlMeta, crossDs, dsMap);
            long count = datasetDataManage.getDatasetTotal(dto, replaceSql, null);
            long totalCount = Math.max(1L, Math.min(count, maximum));
            Long sheetCount = (totalCount / sheetLimit) + (totalCount % sheetLimit > 0 ? 1 : 0);
            try (var wb = new SXSSFWorkbook()) {
                CellStyle cellStyle = wb.createCellStyle();
                Font font = wb.createFont();
                font.setFontHeightInPoints((short) 12);
                font.setBold(true);
                cellStyle.setFont(font);
                cellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
                cellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                CellStyle plainNumberCellStyle = createPlainNumberCellStyle(wb);

                for (Long s = 1L; s < sheetCount + 1; s++) {
                    Long sheetSize;
                    if (s.equals(sheetCount)) {
                        sheetSize = totalCount - (s - 1) * sheetLimit;
                    } else {
                        sheetSize = sheetLimit;
                    }
                    Long pageSize = (sheetSize / extractPageSize) + (sheetSize % extractPageSize > 0 ? 1 : 0);
                    Sheet detailsSheet = wb.createSheet("数据" + s);
                    var header = detailsSheet.createRow(0);
                    for (int j = 0; j < allFields.size(); j++) {
                        var cell = header.createCell(j);
                        cell.setCellValue(allFields.get(j).getName());
                        cell.setCellStyle(cellStyle);
                        detailsSheet.setColumnWidth(j, 255 * 20);
                    }
                    int nextRow = 1;
                    for (Long p = 0L; p < pageSize; p++) {
                        int beforeCount = (int) ((s - 1) * sheetLimit);
                        int offset = beforeCount + p.intValue() * extractPageSize;
                        int limit = (p + 1 < pageSize) ? extractPageSize : (int) (sheetSize - p * extractPageSize);
                        String querySQL = SQLProvider.createQuerySQLWithLimit(sqlMeta, false, needOrder, false, offset, limit);
                        querySQL = provider.rebuildSQL(querySQL, sqlMeta, crossDs, dsMap);
                        DatasourceRequest datasourceRequest = new DatasourceRequest();
                        datasourceRequest.setQuery(querySQL);
                        datasourceRequest.setDsList(dsMap);
                        datasourceRequest.setIsCross(coreDatasetGroup.getIsCross());
                        applyPreparedParams(datasourceRequest, sqlMap);
                        Map<String, Object> previewData = datasetDataManage.buildPreviewData(provider.fetchResultField(datasourceRequest), allFields, desensitizationList, false);
                        List<Map<String, Object>> data = (List<Map<String, Object>>) previewData.get("data");
                        for (var values : data) {
                            Row row = detailsSheet.createRow(nextRow++);
                            for (int j = 0; j < allFields.size(); j++) {
                                var field = allFields.get(j);
                                setDatasetCellValue(row.createCell(j), field, (String) values.get(field.getDataeaseName()), plainNumberCellStyle);
                            }
                        }
                        reportProgress(exportTask, (int) (((s - 1) * sheetLimit + (long) p * extractPageSize + limit) * 98 / totalCount));
                    }
                }
                writeExcelTask(wb, partial);
            }
        });
    }

    @DeLog(id = "#p2.viewId", ot = LogOT.EXPORT, st = LogST.PANEL)
    public void startPanelViewTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, ChartExcelRequest request) {
        startViewTask(exportTask, exportTarget, request);
    }

    @DeLog(id = "#p2.viewId", ot = LogOT.EXPORT, st = LogST.SCREEN)
    public void startDataVViewTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, ChartExcelRequest request) {
        startViewTask(exportTask, exportTarget, request);
    }

    public static void removeColumn(List<Object[]> list, List<Integer> columnIndexes) {
        if (list == null || list.isEmpty() || columnIndexes == null || columnIndexes.isEmpty()) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Object[] originalRow = list.get(i);
            Object[] newRow = new Object[originalRow.length - columnIndexes.size()];
            int newIndex = 0;
            for (int j = 0; j < originalRow.length; j++) {
                if (!columnIndexes.contains(j)) {
                    newRow[newIndex++] = originalRow[j];
                }
            }
            list.set(i, newRow);
        }
    }

    public void startViewTask(CoreExportTask exportTask, ExportTaskFileTarget exportTarget, ChartExcelRequest request) {
        submitExcel(exportTask, exportTarget, partial -> {
            if (streamEnabled && streamDetail(request, partial, exportTask)) {
                return;
            }
            try (var wb = new SXSSFWorkbook()) {
                CellStyle cellStyle = wb.createCellStyle();
                Font font = wb.createFont();
                font.setFontHeightInPoints((short) 12);
                font.setBold(true);
                cellStyle.setFont(font);
                cellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
                cellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

                List<Object[]> details = new ArrayList<>();
                Sheet detailsSheet;
                Integer sheetIndex = 1;
                if ("dataset".equals(request.getDownloadType()) || request.getViewInfo().getType().equalsIgnoreCase("table-info") || request.getViewInfo().getType().equalsIgnoreCase("table-normal")) {
                    boolean summaryEnabled = !"dataset".equals(request.getDownloadType()) && excelExportContentService.isSummaryEnabled(request.getViewInfo());
                    ExcelExportContentService.SummaryConfig summaryConfig = null;
                    ExcelExportContentService.SummaryAccumulator summaryAcc = null;
                    List<ChartViewFieldDTO> allExportColumns = null;
                    Map<String, java.math.BigDecimal> customSumResult = null;
                    if (summaryEnabled) {
                        summaryConfig = excelExportContentService.parseSummaryConfig(request.getViewInfo());
                        summaryAcc = new ExcelExportContentService.SummaryAccumulator();
                        allExportColumns = excelExportContentService.getAllExportColumns(request.getViewInfo());
                    }

                    var view = request.getViewInfo();
                    if (view.getChartExtRequest() == null) {
                        view.setChartExtRequest(new ChartExtRequest());
                    }
                    var page = view.getChartExtRequest();
                    page.setPageSize(Long.valueOf(extractPageSize));
                    page.setGoPage(1L);
                    if (CollectionUtils.isNotEmpty(view.getExtStack())) {
                        view.setExtStack(view.getExtStack().stream().filter(ele -> !ele.isHide()).collect(Collectors.toList()));
                    }
                    ChartViewDTO firstPage = exportContentService.findExcelData(request);
                    // Keep the first rows and server-side count. Empty exports still need a header.
                    long totalPage = Math.max(firstPage.getTotalPage(), 1L);
                    for (long i = 1; i <= totalPage; i++) {
                        page.setGoPage(i);
                        ChartViewDTO pageDto = i == 1 ? firstPage : exportContentService.findExcelData(request, true);
                        details.addAll(request.getDetails());

                        if (summaryEnabled) {
                            excelExportContentService.accumulatePageStats(summaryAcc, request.getDetails(), allExportColumns, summaryConfig);
                            if (i == totalPage && pageDto.getData() != null && pageDto.getData().get("customSumResult") != null) {
                                customSumResult = (Map<String, java.math.BigDecimal>) pageDto.getData().get("customSumResult");
                            }
                        }
                        if (((details.size() + extractPageSize) > sheetLimit) || i == totalPage) {
                            boolean hasSummaryRow = i == totalPage && summaryEnabled && summaryAcc.totalCount > 0;
                            if (hasSummaryRow) {
                                Object[] totalRow = excelExportContentService.buildSummaryRow(allExportColumns, summaryConfig, summaryAcc, customSumResult);
                                details.add(totalRow);
                            }

                            detailsSheet = wb.createSheet("数据" + sheetIndex);
                            Integer[] excelTypes = request.getExcelTypes();
                            ViewDetailField[] detailFields = request.getDetailFields();
                            Object[] header = excelExportContentService.filterExportHeader(request.getHeader(), request.getViewInfo());
                            details.add(0, header);
                            List<Integer> columnIndexes = excelExportContentService.getHiddenExportColumnIndexes(header, request.getViewInfo());
                            removeColumn(details, columnIndexes);
                            excelExportContentService.setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, null, request.getViewInfo(), wb, hasSummaryRow);
                            sheetIndex++;
                            details.clear();
                        }
                        reportProgress(exportTask, (int) (i * 98 / totalPage));
                    }
                } else {
                    downloadNotTableInfoData(request, wb);
                }
                writeExcelTask(wb, partial);
            }
        });
    }

    private StreamingExcelWriter streamWriter(CoreExportTask task, boolean chart) {
        int limit = sheetLimit.intValue();
        if (chart && extractPageSize > 0 && extractPageSize < limit) {
            limit -= limit % extractPageSize;
        }
        return new StreamingExcelWriter(excelExportContentService, () -> isCancelled(task.getId()),
                (percent, rows) -> reportProgress(task, percent, "rows:" + rows), limit);
    }

    private boolean streamDetail(ChartExcelRequest request, ExportTaskFileTarget target, CoreExportTask task) throws Exception {
        var view = request.getViewInfo();
        boolean dataset = "dataset".equals(request.getDownloadType());
        if ((!dataset && (!"table-info".equalsIgnoreCase(view.getType()) || Boolean.TRUE.equals(view.getIsPlugin())))
                || request.getDetailFields() != null && request.getDetailFields().length > 0
                || CollectionUtils.isNotEmpty(view.getExtStack())
                || view.getCustomAttr() == null || excelExportContentService.isSummaryEnabled(view)
                || enabled(view, "tableHeader", "headerGroup")) {
            return false;
        }
        // Axis expansion, drill and filter normalization mutate the view. A fallback must get the original request.
        var copy = new ChartExcelRequest();
        copy.setViewInfo(objectMapper.convertValue(view, ChartViewDTO.class));
        copy.setDownloadType(request.getDownloadType());
        var copiedView = copy.getViewInfo();
        if (copiedView.getChartExtRequest() == null) {
            copiedView.setChartExtRequest(new ChartExtRequest());
        }
        copiedView.getChartExtRequest().setGoPage(1L);
        copiedView.getChartExtRequest().setPageSize(Long.valueOf(extractPageSize));
        var query = exportContentService.prepareDetailExport(copy);
        if (query == null) {
            return false;
        }
        var fields = query.fields();
        if (dataset) {
            // 下钻追加的图表字段仍参与过滤和排序，原始明细仅写入数据集列。
            var originals = copiedView.getXAxis();
            if (fields.size() < originals.size()) {
                return false;
            }
            fields = fields.subList(0, originals.size());
            for (int i = 0; i < fields.size(); i++) {
                if (!Objects.equals(originals.get(i).getId(), fields.get(i).getId())) {
                    return false;
                }
            }
        }
        if (fields.isEmpty() || fields.stream().allMatch(ChartViewFieldDTO::isHide)) {
            return false;
        }
        String[] headers = fields.stream().map(f -> dataset || StringUtils.isBlank(f.getChartShowName())
                ? f.getName() : f.getChartShowName()).toArray(String[]::new);
        var senior = view.getSenior();
        var config = senior == null ? null : objectMapper.convertValue(senior.get("functionCfg"), ChartSeniorFunctionCfgDTO.class);
        Set<String> zeros = config != null && "setZero".equalsIgnoreCase(config.getEmptyDataStrategy())
                && config.getEmptyDataFieldCtrl() != null ? new HashSet<>(config.getEmptyDataFieldCtrl()) : Set.of();
        boolean merge = !dataset && enabled(view, "tableCell", "mergeCells");
        var columns = new StreamingExcelWriter.Projection(fields, headers, query.masks(), zeros, true, merge);
        var plan = new JdbcExport.Plan(query.request(), copiedView.getResultCount());
        return streamWriter(task, true).write(target, query.provider(), plan, columns, watermarkImage());
    }

    private boolean enabled(ChartViewDTO view, String group, String setting) {
        return view.getCustomAttr().get(group) instanceof Map<?, ?> values
                && Boolean.parseBoolean(String.valueOf(values.get(setting)));
    }

    private void reportProgress(CoreExportTask task, int percent) {
        reportProgress(task, percent, null);
    }

    // Only running streams carry a row count in the task message. Completion clears it,
    // failure replaces it with the error, and the numeric API stays compatible.
    private void reportProgress(CoreExportTask task, int percent, String message) {
        if (isCancelled(task.getId()) || coreExportTaskRepository.progressExportAttempt(task.getId(),
                task.getExportMachineName(), task.getExportTime(), Integer.toString(percent), message) == 0) {
            throw new java.util.concurrent.CancellationException("Export stopped");
        }
    }

    private void writeExcelTask(Workbook book, ExportTaskFileTarget target) throws IOException {
        addWatermarkTools(book);
        try (var out = target.newOutputStream()) {
            book.write(out);
        }
    }

    private void closeWorkbook(Workbook wb) {
        if (wb == null) return;
        try {
            wb.close();
        } catch (Exception e) {
            LogUtil.warn("Failed to close workbook", e);
        }
    }

    // 日志和填报也可能被批量取消，不能用工作线程里的旧实体覆盖已提交的取消标记。
    private boolean transitionTask(CoreExportTask task, String expected, String status, String message) {
        return coreExportTaskRepository.transitionExportAttempt(task.getId(), task.getExportMachineName(),
                task.getExportTime(), expected, status, message) > 0;
    }

    private void downloadNotTableInfoData(ChartExcelRequest request, Workbook wb) {
        exportContentService.findExcelData(request);
        //给单元格设置样式
        CellStyle cellStyle = wb.createCellStyle();
        Font font = wb.createFont();
        //设置字体大小
        font.setFontHeightInPoints((short) 12);
        //设置字体加粗
        font.setBold(true);
        //给字体设置样式
        cellStyle.setFont(font);
        //设置单元格背景颜色
        cellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        //设置单元格填充样式(使用纯色背景颜色填充)
        cellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        if (CollectionUtils.isEmpty(request.getMultiInfo())) {
            if (request.getViewInfo().getType().equalsIgnoreCase("chart-mix-dual-line")) {
            } else {
                List<Object[]> details = request.getDetails();
                Integer[] excelTypes = request.getExcelTypes();
                details.add(0, request.getHeader());
                ViewDetailField[] detailFields = request.getDetailFields();
                Object[] header = request.getHeader();
                Sheet detailsSheet = wb.createSheet("数据");
                if (request.getViewInfo().getType().equalsIgnoreCase("table-normal")) {
                    excelExportContentService.setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, request.getViewInfo(), wb);
                } else {
                    excelExportContentService.setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, request.getViewInfo(), null);
                }
            }
        } else {
            //多个sheet
            for (int i = 0; i < request.getMultiInfo().size(); i++) {
                ChartExcelRequestInner requestInner = request.getMultiInfo().get(i);

                List<Object[]> details = requestInner.getDetails();
                Integer[] excelTypes = requestInner.getExcelTypes();
                details.add(0, requestInner.getHeader());
                ViewDetailField[] detailFields = requestInner.getDetailFields();
                Object[] header = requestInner.getHeader();
                //明细sheet
                Sheet detailsSheet = wb.createSheet("数据 " + (i + 1));
                excelExportContentService.setExcelData(detailsSheet, cellStyle, header, details, detailFields, excelTypes, request.getViewInfo(), null);
            }
        }
    }

    private boolean updateExportTaskSuccess(ExportTaskFileTarget exportTarget, String exportProgress) {
        try {
            ExportTaskFileTarget.FileSize fileSize = exportTarget.readFileSize();
            int updated = coreExportTaskRepository.transitionExportTask(exportTarget.taskId(),
                    "IN_PROGRESS", "SUCCESS", exportProgress, null, fileSize.size(), fileSize.unit());
            if (updated == 0) {
                // 已接受的取消或状态变化不能由后到的成功写入覆盖。
                cleanupCancelledTask(exportTarget);
                return false;
            }
            return true;
        } catch (IOException e) {
            DEException.throwException(e);
            return false;
        }
    }

    private boolean isCancelled(String taskId) {
        ExportTaskExecutionService.ExportTaskHandle handle = exportTaskExecutionService.get(taskId);
        return handle == null
                || handle.state == ExportTaskState.CANCELLING
                || handle.state == ExportTaskState.CANCELLED;
    }

    private void cleanupCancelledTask(ExportTaskFileTarget exportTarget) {
        cleanupCancelledTask(exportTarget, true);
    }

    private void cleanupCancelledTask(ExportTaskFileTarget exportTarget, boolean retryOnFailure) {
        String taskId = exportTarget.taskId();
        try {
            Path exportBasePath = Paths.get(exportData_path).toAbsolutePath().normalize();
            Path exportTaskPath = exportBasePath.resolve(taskId).normalize();
            if (exportTaskPath.startsWith(exportBasePath) && !Files.notExists(exportTaskPath)) {
                Files.walkFileTree(exportTaskPath, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.deleteIfExists(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                        if (exc != null) {
                            throw exc;
                        }
                        Files.deleteIfExists(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
            }
        } catch (IOException e) {
            LogUtil.error("Failed to cleanup cancelled export task " + taskId, e);
            if (retryOnFailure) {
                // 保留删除标记，下一轮继续清理文件和快照。
                return;
            }
        }
        coreExportTaskRepository.deleteById(taskId);
    }

    public void addWatermarkTools(Workbook wb) {
        addWatermarkTools(wb, null);
    }

    public void addWatermarkTools(Workbook wb, Map<Sheet, int[]> sheetBounds) {
        byte[] image = watermarkImage();
        if (image == null) {
            return;
        }
        int watermarkPictureIdx = wb.addPicture(image, Workbook.PICTURE_TYPE_PNG);
        for (Sheet sheet : wb) {
            int[] bounds = sheetBounds == null ? null : sheetBounds.get(sheet);
            if (bounds == null) {
                ExcelWatermarkUtils.addWatermarkToSheet(sheet, watermarkPictureIdx);
            } else {
                ExcelWatermarkUtils.addWatermarkToSheet(sheet, watermarkPictureIdx, bounds[0], bounds[1]);
            }
        }
    }

    private byte[] watermarkImage() {
        VisualizationWatermark watermark = watermarkRepository.findById("system_default").orElse(null);
        if (watermark == null || StringUtils.isBlank(watermark.getSettingContent())) {
            return null;
        }
        WatermarkContentDTO watermarkContent;
        try {
            // 配置损坏必须中止导出，不能与合法 JSON null 一样跳过水印。
            watermarkContent = objectMapper.readerFor(WatermarkContentDTO.class)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(watermark.getSettingContent());
        } catch (JsonProcessingException e) {
            throw DEException.getException(Translator.get("i18n_watermark_config_invalid"));
        }
        if (watermarkContent == null || !Boolean.TRUE.equals(watermarkContent.getEnable()) || !Boolean.TRUE.equals(watermarkContent.getExcelEnable())) {
            return null;
        }
        UserFormVO userInfo = CommonBeanFactory.getBean(UserApi.class).queryById(V3UserUtil.getUid());
        return ExcelWatermarkUtils.createTextImage(ExcelWatermarkUtils.transContent(watermarkContent, userInfo), watermarkContent);
    }

    public void download(ExportTaskFileTarget exportTarget, String downloadFileName, HttpServletResponse response) throws Exception {
        response.setContentType("application/octet-stream");
        String encodedFileName = URLEncoder.encode(downloadFileName, StandardCharsets.UTF_8);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + encodedFileName + "\"; filename*=utf-8''" + encodedFileName);
        try (InputStream fileInputStream = exportTarget.newInputStream(); OutputStream outputStream = response.getOutputStream()) {
            fileInputStream.transferTo(outputStream);
            outputStream.flush();
            response.flushBuffer();
        } catch (IOException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void downloadDataset(DataSetExportRequest request, HttpServletResponse response) throws Exception {
        OutputStream outputStream = response.getOutputStream();
        Workbook wb = null;
        try {
            CoreDatasetGroup coreDatasetGroup = coreDatasetGroupRepository.findById(request.getId()).orElse(null);
            if (coreDatasetGroup == null) {
                throw new Exception("Not found dataset group: " + request.getFilename());
            }
            DatasetGroupInfoDTO dto = new DatasetGroupInfoDTO();
            BeanUtils.copyBean(dto, coreDatasetGroup);
            dto.setUnionSql(null);
            List<UnionDTO> unionDTOList = JsonUtil.parseList(coreDatasetGroup.getInfo(), new TypeReference<>() {
            });
            dto.setUnion(unionDTOList);
            List<DatasetTableFieldDTO> dsFields = datasetTableFieldManage.selectByDatasetGroupId(request.getId());
            List<DatasetTableFieldDTO> allFields = dsFields.stream().map(ele -> {
                DatasetTableFieldDTO datasetTableFieldDTO = new DatasetTableFieldDTO();
                BeanUtils.copyBean(datasetTableFieldDTO, ele);
                datasetTableFieldDTO.setFieldShortName(ele.getDataeaseName());
                return datasetTableFieldDTO;
            }).collect(Collectors.toList());
            if (ObjectUtils.isEmpty(allFields)) {
                DEException.throwException(Translator.get("i18n_no_fields"));
            }
            dto.setAllFields(allFields);

            Map<String, Object> sqlMap = datasetSQLManage.getUnionSQLForEdit(dto, null);
            String sql = (String) sqlMap.get("sql");
            Map<String, ColumnPermissionItem> desensitizationList = new HashMap<>();
            allFields = permissionManage.filterColumnPermissions(allFields, desensitizationList, dto.getId(), null);
            if (ObjectUtils.isEmpty(allFields)) {
                DEException.throwException(Translator.get("i18n_no_column_permission"));
            }
            dto.setAllFields(allFields);
            datasetDataManage.buildFieldName(sqlMap, allFields);
            Map<Long, DatasourceSchemaDTO> dsMap = (Map<Long, DatasourceSchemaDTO>) sqlMap.get("dsMap");
            DatasourceUtils.checkDsStatus(dsMap);
            List<String> dsList = new ArrayList<>();
            for (Map.Entry<Long, DatasourceSchemaDTO> next : dsMap.entrySet()) {
                dsList.add(next.getValue().getType());
            }
            boolean needOrder = Utils.isNeedOrder(dsList);
            boolean crossDs = dto.getIsCross();
            if (!crossDs) {
                if (datasetDataManage.notFullDs.contains(dsMap.entrySet().iterator().next().getValue().getType()) && (boolean) sqlMap.get("isFullJoin")) {
                    DEException.throwException(Translator.get("i18n_not_full"));
                }
                sql = Utils.replaceSchemaAlias(sql, dsMap);
            }
            List<DataSetRowPermissionsTreeDTO> rowPermissionsTree = new ArrayList<>();
            Long uid = V3UserUtil.getUid();
            if (uid != null) {
                rowPermissionsTree = permissionManage.getRowPermissionsTree(dto.getId(), uid);
            }
            if (StringUtils.isNotEmpty(request.getExpressionTree())) {
                DatasetRowPermissionsTreeObj datasetRowPermissionsTreeObj = JsonUtil.parseObject(request.getExpressionTree(), DatasetRowPermissionsTreeObj.class);
                permissionManage.getField(datasetRowPermissionsTreeObj);
                DataSetRowPermissionsTreeDTO dataSetRowPermissionsTreeDTO = new DataSetRowPermissionsTreeDTO();
                dataSetRowPermissionsTreeDTO.setTree(datasetRowPermissionsTreeObj);
                dataSetRowPermissionsTreeDTO.setExportData(true);
                rowPermissionsTree.add(dataSetRowPermissionsTreeDTO);
            }

            Provider provider;
            if (crossDs) {
                provider = ProviderFactory.getDefaultProvider();
            } else {
                provider = ProviderFactory.getProvider(dsList.getFirst());
            }
            SQLMeta sqlMeta = new SQLMeta();
            Table2SQLObj.datasetTable(sqlMeta, sql, crossDs, sqlMap);
            Field2SQLObj.field2sqlObj(sqlMeta, allFields, allFields, crossDs, dsMap, Utils.getParams(allFields), null, pluginManage);
            WhereTree2Str.transFilterTrees(sqlMeta, rowPermissionsTree, allFields, crossDs, dsMap, Utils.getParams(allFields), null, pluginManage);
            Order2SQLObj.getOrders(sqlMeta, dto.getSortFields(), allFields, crossDs, dsMap, Utils.getParams(allFields), null, pluginManage);
            String replaceSql = provider.rebuildSQL(SQLProvider.createQuerySQL(sqlMeta, false, false, false), sqlMeta, crossDs, dsMap);
            Long totalCount = datasetDataManage.getDatasetTotal(dto, replaceSql, null);
            Long curLimit = ExportCenterUtils.getExportLimit("dataset");
            totalCount = totalCount > curLimit ? curLimit : totalCount;
            totalCount = Math.max(totalCount, 1L);

            Long sheetCount = (totalCount / sheetLimit) + (totalCount % sheetLimit > 0 ? 1 : 0);
            wb = new SXSSFWorkbook();
            CellStyle cellStyle = wb.createCellStyle();
            Font font = wb.createFont();
            font.setFontHeightInPoints((short) 12);
            font.setBold(true);
            cellStyle.setFont(font);
            cellStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            cellStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle plainNumberCellStyle = createPlainNumberCellStyle(wb);

            for (Long s = 1L; s < sheetCount + 1; s++) {
                Long sheetSize;
                if (s.equals(sheetCount)) {
                    sheetSize = totalCount - (s - 1) * sheetLimit;
                } else {
                    sheetSize = sheetLimit;
                }
                Long pageSize = (sheetSize / extractPageSize) + (sheetSize % extractPageSize > 0 ? 1 : 0);
                Sheet detailsSheet = null;
                List<List<String>> details = new ArrayList<>();
                for (Long p = 0L; p < pageSize; p++) {
                    int beforeCount = (int) ((s - 1) * sheetLimit);
                    int offset = beforeCount + p.intValue() * extractPageSize;
                    int limit = (p + 1 < pageSize) ? extractPageSize : (int) (sheetSize - p * extractPageSize);
                    String querySQL = SQLProvider.createQuerySQLWithLimit(sqlMeta, false, needOrder, false, offset, limit);
                    querySQL = provider.rebuildSQL(querySQL, sqlMeta, crossDs, dsMap);
                    DatasourceRequest datasourceRequest = new DatasourceRequest();
                    datasourceRequest.setQuery(querySQL);
                    datasourceRequest.setDsList(dsMap);
                    datasourceRequest.setIsCross(coreDatasetGroup.getIsCross());
                    applyPreparedParams(datasourceRequest, sqlMap);
                    Map<String, Object> previewData = datasetDataManage.buildPreviewData(provider.fetchResultField(datasourceRequest), allFields, desensitizationList, false);
                    List<Map<String, Object>> data = (List<Map<String, Object>>) previewData.get("data");
                    if (p.equals(0L)) {
                        detailsSheet = wb.createSheet("数据" + s);
                        List<String> header = new ArrayList<>();
                        for (DatasetTableFieldDTO field : allFields) {
                            header.add(field.getName());
                        }
                        details.add(header);
                        for (Map<String, Object> obj : data) {
                            List<String> row = new ArrayList<>();
                            for (DatasetTableFieldDTO field : allFields) {
                                String string = (String) obj.get(field.getDataeaseName());
                                row.add(string);
                            }
                            details.add(row);
                        }
                        if (CollectionUtils.isNotEmpty(details)) {
                            for (int i = 0; i < details.size(); i++) {
                                Row row = detailsSheet.createRow(i);
                                List<String> rowData = details.get(i);
                                if (rowData != null) {
                                    for (int j = 0; j < rowData.size(); j++) {
                                        Cell cell = row.createCell(j);
                                        if (i == 0) {
                                            cell.setCellValue(rowData.get(j));
                                            cell.setCellStyle(cellStyle);
                                            detailsSheet.setColumnWidth(j, 255 * 20);
                                        } else {
                                            setDatasetCellValue(cell, allFields.get(j), rowData.get(j), plainNumberCellStyle);
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        details.clear();
                        for (Map<String, Object> obj : data) {
                            List<String> row = new ArrayList<>();
                            for (DatasetTableFieldDTO field : allFields) {
                                String string = (String) obj.get(field.getDataeaseName());
                                row.add(string);
                            }
                            details.add(row);
                        }
                        int lastNum = detailsSheet.getLastRowNum();
                        for (int i = 0; i < details.size(); i++) {
                            Row row = detailsSheet.createRow(i + lastNum + 1);
                            List<String> rowData = details.get(i);
                            if (rowData != null) {
                                for (int j = 0; j < rowData.size(); j++) {
                                    Cell cell = row.createCell(j);
                                    if (i == 0) {
                                        cell.setCellValue(rowData.get(j));
                                        cell.setCellStyle(cellStyle);
                                        detailsSheet.setColumnWidth(j, 255 * 20);
                                    } else {
                                        setDatasetCellValue(cell, allFields.get(j), rowData.get(j), plainNumberCellStyle);
                                    }

                                }
                            }
                        }
                    }
                }
            }
            this.addWatermarkTools(wb);
            response.setContentType("application/vnd.ms-excel");
            response.setHeader("Content-disposition", "attachment;filename=" + URLEncoder.encode(request.getFilename(), StandardCharsets.UTF_8) + ".xlsx");
            wb.write(outputStream);
            outputStream.flush();
            outputStream.close();
        } catch (Exception e) {
            DEException.throwException(e);
        } finally {
            closeWorkbook(wb);
        }
    }

    private CellStyle createPlainNumberCellStyle(Workbook workbook) {
        CellStyle cellStyle = workbook.createCellStyle();
        cellStyle.setDataFormat(workbook.createDataFormat().getFormat(PLAIN_NUMBER_FORMAT));
        return cellStyle;
    }

    private void setDatasetCellValue(Cell cell, DatasetTableFieldDTO field, String value, CellStyle plainNumberCellStyle) {
        if ((field.getDeType().equals(DeTypeConstants.DE_INT)) && StringUtils.isNotEmpty(value)) {
            try {
                cell.setCellValue(Double.parseDouble(value));
                cell.setCellStyle(plainNumberCellStyle);
                return;
            } catch (NumberFormatException ignored) {
            }
        }
        if ((field.getDeType() == DeTypeConstants.DE_FLOAT) && StringUtils.isNotEmpty(value)) {
            try {
                cell.setCellValue(Double.parseDouble(value));
                return;
            } catch (NumberFormatException ignored) {
            }
        }
        cell.setCellValue(value);
    }
}
