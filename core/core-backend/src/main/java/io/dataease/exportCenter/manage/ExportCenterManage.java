package io.dataease.exportCenter.manage;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.auth0.jwt.interfaces.Verification;
import io.dataease.api.chart.request.ChartExcelRequest;
import io.dataease.api.dataset.dto.DataSetExportRequest;
import io.dataease.api.export.BaseExportApi;
import io.dataease.api.spreadsheet.SpreadsheetExportService;
import io.dataease.api.spreadsheet.dto.SpreadsheetExportRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.auth0.jwt.interfaces.DecodedJWT;
import io.dataease.api.xpack.dataFilling.DataFillingApi;
import io.dataease.constant.LogOT;
import io.dataease.constant.LogST;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.dataset.manage.*;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.datasource.dao.auto.repository.QrtzSchedulerStateRepository;
import io.dataease.datasource.manage.DatabaseTimeManage;
import io.dataease.qrtz.dao.auto.repo.entity.QrtzSchedulerState;
import io.dataease.exportCenter.dao.auto.entity.CoreExportDownloadTask;
import io.dataease.exportCenter.util.ExportFileNameUtils;
import io.dataease.exportCenter.dao.auto.mapper.CoreExportDownloadTaskRepository;
import io.dataease.exportCenter.dao.auto.mapper.CoreExportTaskRepository;
import io.dataease.i18n.Translator;
import io.dataease.license.config.XpackInteract;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.log.DeLog;
import io.dataease.model.ExportTaskDTO;
import io.dataease.constant.XpackSettingConstants;
import io.dataease.permission.model.V3BaseUser;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.result.PageResult;
import io.dataease.system.manage.SysParameterManage;
import io.dataease.utils.*;
import io.dataease.visualization.dao.auto.entity.CoreStore;

import io.dataease.visualization.manage.VisualizationPathManage;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Workbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Timestamp;
import java.util.*;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Transactional(rollbackFor = Exception.class)
public class ExportCenterManage implements BaseExportApi {
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private CoreExportTaskRepository coreExportTaskRepository;
    @Resource
    private DatasetGroupManage datasetGroupManage;
    @Resource
    private VisualizationPathManage visualizationPathManage;
    @Resource
    private ExportCenterDownLoadManage exportCenterDownLoadManage;
    @Resource
    private SysParameterManage sysParameterManage;
    @Value("${dataease.path.exportData:/opt/dataease3.0/data/exportData/}")
    private String exportData_path;
    @Resource
    private ExportNodeIdentity exportNodeIdentity;
    @Autowired
    private CoreExportDownloadTaskRepository coreExportDownloadTaskRepository;
    static private List<String> STATUS = Arrays.asList("SUCCESS", "FAILED", "PENDING", "IN_PROGRESS", "ALL");
    @Resource
    private ExportTaskExecutionService exportTaskExecutionService;
    @Resource
    private QrtzSchedulerStateRepository qrtzSchedulerStateRepository;
    @Resource
    private DatabaseTimeManage databaseTimeManage;
    private boolean isRecoveringOrphanExportTasks = false;
    @Autowired(required = false)
    private DataFillingApi dataFillingApi = null;
    @Autowired(required = false)
    private SpreadsheetExportService spreadsheetExportService;

    private DataFillingApi getDataFillingApi() {
        return dataFillingApi;
    }

    @XpackInteract(value = "perSetting", replace = true)
    public String singleValue(String key) {
        return "sync";
    }

    public void download(String id, String ticket, HttpServletResponse response) throws Exception {
        String safeTaskId = validateExportTaskId(id);
        CoreExportTask exportTask = validateDownloadTask(safeTaskId, ticket);
        exportCenterDownLoadManage.download(resolveDownloadTarget(safeTaskId, exportTask), resolveDownloadFileName(exportTask), response);
    }

    public void delete(String id) {
        CoreExportTask exportTask = getCurrentUserExportTask(validateExportTaskId(id));
        deleteTask(exportTask);
    }

    public void deleteAll(String type) {
        if (!STATUS.contains(type)) {
            DEException.throwException("无效的状态");
        }
        Specification<CoreExportTask> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), V3UserUtil.getUid()));
            if (!type.equalsIgnoreCase("ALL")) {
                predicates.add(cb.equal(root.get("exportStatus"), type));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<CoreExportTask> exportTasks = coreExportTaskRepository.findAll(spec);
        exportTasks.parallelStream().forEach(this::deleteTask);

    }

    public void delete(List<String> ids) {
        ids.forEach(this::delete);
    }

    public void retry(String id) {
        String safeTaskId = validateExportTaskId(id);
        CoreExportTask exportTask = coreExportTaskRepository.lockOwnedTask(safeTaskId, V3UserUtil.getUid())
                .orElseThrow(() -> DEException.getException("任务不存在"));
        if (!exportTask.getExportStatus().equalsIgnoreCase("FAILED")) {
            DEException.throwException("正在导出中!");
        }
        exportTask.setExportStatus("PENDING");
        exportTask.setExportProgress("0");
        exportTask.setExportMachineName(hostName());
        if (SpreadsheetTaskParameters.TYPE.equals(exportTask.getExportFromType())) {
            // 即使同一节点立即重试或时钟回拨，也能唯一标识本轮生成。
            exportTask.setExportTime(Math.max(System.currentTimeMillis(), exportTask.getExportTime() + 1));
            exportTask.setMsg(null);
            scheduleSpreadsheetTask(exportTask);
            return;
        }
        exportTask.setExportTime(System.currentTimeMillis());
        deleteExportTaskDirectory(resolveExportTaskDirectory(safeTaskId));
        if (exportTask.getExportFromType().equalsIgnoreCase("chart")) {
            ChartExcelRequest request = JsonUtil.parseObject(exportTask.getParams(), ChartExcelRequest.class);
            scheduleChartTask(exportTask, request);
        }
        if (exportTask.getExportFromType().equalsIgnoreCase("dataset")) {
            DataSetExportRequest request = JsonUtil.parseObject(exportTask.getParams(), DataSetExportRequest.class);
            scheduleDatasetTask(exportTask, request);
        }
        if (exportTask.getExportFromType().equalsIgnoreCase("data_filling")) {
            HashMap request = JsonUtil.parseObject(exportTask.getParams(), HashMap.class);
            scheduleDataFillingTask(exportTask, request);
        }
        if (exportTask.getExportFromType().equalsIgnoreCase("log")) {
            HashMap request = JsonUtil.parseObject(exportTask.getParams(), HashMap.class);
            scheduleLogTask(exportTask, request);
        }
    }

    public PageResult<ExportTaskDTO> pager(int goPage, int pageSize, String status) {
        if (!STATUS.contains(status)) {
            DEException.throwException("Invalid status: " + status);
        }
        Pageable pageable = PageRequest.of(goPage - 1, pageSize, Sort.by(Sort.Direction.DESC, "exportTime"));
        Specification<CoreExportTask> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), V3UserUtil.getUid()));
            if (!status.equalsIgnoreCase("ALL")) {
                predicates.add(cb.equal(root.get("exportStatus"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<ExportTaskDTO> pager = coreExportTaskRepository.findAll(spec, pageable).map(coreExportToDtoConverter);
        pager.getContent().forEach(exportTask -> {
            if (status.equalsIgnoreCase("ALL") || status.equalsIgnoreCase(exportTask.getExportStatus())) {
                setExportFromAbsName(exportTask);
                if (exportTask.getExportFrom() != null) {
                    proxy().setOrg(exportTask);
                }
            }
        });
        return new PageResult<>(pager.getContent(), pager.getTotalElements(), pageable);
    }

    private Function<CoreExportTask, ExportTaskDTO> coreExportToDtoConverter = c -> {
        ExportTaskDTO dto = new ExportTaskDTO();
        BeanUtils.copyBean(dto, c);
        SpreadsheetTaskParameters.describe(c, dto, objectMapper);
        return dto;
    };


    public Map<String, Long> exportTasks() {
        Map<String, Long> result = new HashMap<>();
        result.put("IN_PROGRESS", coreExportTaskRepository.countByUserIdAndExportStatus(V3UserUtil.getUid(), "IN_PROGRESS"));

        result.put("SUCCESS", coreExportTaskRepository.countByUserIdAndExportStatus(V3UserUtil.getUid(), "SUCCESS"));

        result.put("FAILED", coreExportTaskRepository.countByUserIdAndExportStatus(V3UserUtil.getUid(), "FAILED"));

        result.put("PENDING", coreExportTaskRepository.countByUserIdAndExportStatus(V3UserUtil.getUid(), "PENDING"));

        result.put("ALL", coreExportTaskRepository.countByUserId(V3UserUtil.getUid()));
        return result;
    }

    @XpackInteract(value = "exportCenter", before = false)
    public void setOrg(ExportTaskDTO exportTaskDTO) {
    }

    private ExportCenterManage proxy() {
        return CommonBeanFactory.getBean(ExportCenterManage.class);
    }

    private void setExportFromAbsName(ExportTaskDTO exportTaskDTO) {
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("chart")) {
            exportTaskDTO.setExportFromName(visualizationPathManage.getAbsPath(exportTaskDTO.getExportFrom()));
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("dataset")) {
            List<String> fullName = new ArrayList<>();
            datasetGroupManage.geFullName(Long.valueOf(exportTaskDTO.getExportFrom()), fullName);
            Collections.reverse(fullName);
            List<String> finalFullName = fullName;
            exportTaskDTO.setExportFromName(String.join("/", finalFullName));
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("data_filling")) {
            if (!LicenseUtil.licenseValid() || getDataFillingApi() == null) {
                exportTaskDTO.setExportFromName(exportTaskDTO.getFileName());
                return;
            }
            List<String> fullName = new ArrayList<>();
            if (exportTaskDTO.getExportFrom() != null) {
                getDataFillingApi().geFullName(exportTaskDTO.getExportFrom(), fullName);
            }
            // 表单删除后无法再查询目录，保留导出时的表单名。
            exportTaskDTO.setExportFromName(fullName.isEmpty()
                    ? ExportCenterDownLoadManage.savedDataFillingName(exportTaskDTO)
                    : String.join("/", fullName.reversed()));
        }
        if (SpreadsheetTaskParameters.TYPE.equalsIgnoreCase(exportTaskDTO.getExportFromType())) {
            if (!LicenseUtil.licenseValid() || spreadsheetExportService == null) {
                return;
            }
            // 仅完整路径覆盖任务保存的原名，资源删除或失去读取权限时仍能识别历史记录。
            List<String> fullName = spreadsheetExportService.getExportPathNames(exportTaskDTO.getExportFrom());
            if (!fullName.isEmpty()) {
                exportTaskDTO.setExportFromName(String.join("/", fullName.reversed()));
            }
        }
        if (exportTaskDTO.getExportFromType().equalsIgnoreCase("log")) {
            exportTaskDTO.setExportFromName("操作日志");
        }
    }

    private String hostName() {
        String instanceId = exportNodeIdentity.currentInstanceId();
        if ("unknown".equals(instanceId)) {
            DEException.throwException("请设置主机名！");
        }
        return instanceId;
    }

    @Override
    public String addSpreadsheetTask(Long resourceId, String resourceName, SpreadsheetExportRequest request) {
        CoreExportTask task = new CoreExportTask();
        task.setId(IDUtils.snowID().toString());
        task.setExportFrom(resourceId);
        task.setExportFromType(SpreadsheetTaskParameters.TYPE);
        task.setUserId(V3UserUtil.getUid());
        task.setFileName(ExportFileNameUtils.excelFileName(request.fileName()));
        FileUtils.validateUploadFilename(task.getFileName());
        task.setExportStatus("PENDING");
        task.setExportProgress("0");
        task.setExportTime(System.currentTimeMillis());
        task.setExportMachineName(hostName());
        saveSpreadsheetSnapshot(task, resourceName, request);
        coreExportTaskRepository.saveAndFlush(task);
        scheduleSpreadsheetTask(task);
        return task.getId();
    }

    private void saveSpreadsheetSnapshot(CoreExportTask task, String resourceName, SpreadsheetExportRequest request) {
        try {
            Path file = SpreadsheetTaskParameters.requestFile(exportData_path, task.getId());
            Path directory = file.getParent();
            Files.createDirectories(resolveExportBasePath());
            // 只接管新建的任务目录。写入失败或事务回滚时清理，重试沿用原文件。
            Files.createDirectory(directory);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        deleteExportTaskDirectory(directory);
                    }
                }
            });
            task.setParams(SpreadsheetTaskParameters.freezeToFile(objectMapper, resourceName, request, file));
        } catch (IOException e) {
            LogUtil.error("Failed to save spreadsheet export snapshot {} ({})", task.getId(), e.getClass().getSimpleName());
            throw DEException.of(ErrorCategory.INTERNAL, "i18n_spreadsheet_export_snapshot_write");
        }
    }

    private void scheduleSpreadsheetTask(CoreExportTask task) {
        // 等任务事务提交后再入队，后台线程才能读取已冻结的参数。
        var target = resolveExportTaskFileTarget(task.getId());
        long uid = task.getUserId();
        long accepted = task.getExportTime();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                exportCenterDownLoadManage.startSpreadsheetTask(target, uid, accepted);
            }
        });
    }

    private void scheduleDatasetTask(CoreExportTask task, DataSetExportRequest request) {
        // 与电子表格一致：任务参数和 PENDING 记录随事务提交后再入队，后台线程才能读取已保存参数。
        var target = resolveExportTaskFileTarget(task.getId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                exportCenterDownLoadManage.startDatasetTask(task, target, task.getExportFrom(), request);
            }
        });
    }

    private void scheduleChartTask(CoreExportTask task, ChartExcelRequest request, String busiFlag) {
        var target = resolveExportTaskFileTarget(task.getId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if ("dashboard".equalsIgnoreCase(busiFlag)) {
                    exportCenterDownLoadManage.startPanelViewTask(task, target, request);
                } else {
                    exportCenterDownLoadManage.startDataVViewTask(task, target, request);
                }
            }
        });
    }

    private void scheduleChartTask(CoreExportTask task, ChartExcelRequest request) {
        var target = resolveExportTaskFileTarget(task.getId());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                exportCenterDownLoadManage.startViewTask(task, target, request);
            }
        });
    }

    private void scheduleDataFillingTask(CoreExportTask task, HashMap<String, Object> request) {
        var target = resolveExportTaskFileTarget(task.getId());
        long userId = task.getUserId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                exportCenterDownLoadManage.startDataFillingTask(task, target, task.getExportFrom(), userId, request);
            }
        });
    }

    private void scheduleLogTask(CoreExportTask task, HashMap<String, Object> request) {
        var target = resolveExportTaskFileTarget(task.getId());
        long userId = task.getUserId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                exportCenterDownLoadManage.startLogTask(task, target, userId, request);
            }
        });
    }

    public void addTask(String exportFrom, String exportFromType, ChartExcelRequest request, String busiFlag) {
        CoreExportTask exportTask = new CoreExportTask();
        exportTask.setId( IDUtils.snowID().toString().toString());
        exportTask.setUserId(V3UserUtil.getUid());
        exportTask.setExportFrom(Long.valueOf(exportFrom));
        exportTask.setExportFromType(exportFromType);
        exportTask.setExportStatus("PENDING");
        exportTask.setFileName(ExportFileNameUtils.excelFileName(request.getViewName()));
        exportTask.setExportProgress("0");
        exportTask.setExportTime(System.currentTimeMillis());
        exportTask.setParams(JsonUtil.toJSONString(request).toString());
        exportTask.setExportMachineName(hostName());
        validateExportTaskId(exportTask.getId());
        coreExportTaskRepository.saveAndFlush(exportTask);
        scheduleChartTask(exportTask, request, busiFlag);
    }

    public void addTask(Long exportFrom, String exportFromType, DataSetExportRequest request) throws Exception {
        datasetGroupManage.getDatasetGroupInfoDTO(exportFrom, null);
        CoreExportTask exportTask = new CoreExportTask();
        exportTask.setId( IDUtils.snowID().toString().toString());
        exportTask.setUserId(V3UserUtil.getUid());
        exportTask.setExportFrom(exportFrom);
        exportTask.setExportFromType(exportFromType);
        exportTask.setExportStatus("PENDING");
        exportTask.setFileName(ExportFileNameUtils.excelFileName(request.getFilename()));
        exportTask.setExportProgress("0");
        exportTask.setExportTime(System.currentTimeMillis());
        exportTask.setParams(JsonUtil.toJSONString(request).toString());
        exportTask.setExportMachineName(hostName());
        validateExportTaskId(exportTask.getId());
        coreExportTaskRepository.saveAndFlush(exportTask);
        scheduleDatasetTask(exportTask, request);
    }

    @Override
    public void addTask(String exportFromId, String exportFromType, HashMap<String, Object> request, Long userId, Long org) {
        CoreExportTask exportTask = new CoreExportTask();
        request.put("org", org);
        exportTask.setId( IDUtils.snowID().toString());
        exportTask.setUserId(userId);
        exportTask.setExportFrom(Long.valueOf(exportFromId));
        exportTask.setExportFromType(exportFromType);
        exportTask.setExportStatus("PENDING");
        exportTask.setFileName(ExportFileNameUtils.excelFileName(Objects.toString(request.get("name"), null)));
        exportTask.setExportProgress("0");
        exportTask.setExportTime(System.currentTimeMillis());
        exportTask.setParams(JsonUtil.toJSONString(request).toString());
        exportTask.setExportMachineName(hostName());
        if (StringUtils.equals(exportFromType, "data_filling") || StringUtils.equals(exportFromType, "log")) {
            validateExportTaskId(exportTask.getId());
            coreExportTaskRepository.saveAndFlush(exportTask);
        }
        if (StringUtils.equals(exportFromType, "data_filling")) {
            scheduleDataFillingTask(exportTask, request);
        }
        if (StringUtils.equals(exportFromType, "log")) {
            scheduleLogTask(exportTask, request);
        }
    }

    public void cleanLog() {
        String key = "basic.exportFileLiveTime";
        String val = sysParameterManage.singleVal(key);
        if (StringUtils.isBlank(val)) {
            DEException.throwException("未获取到文件保留时间");
        }
        long expTime = Long.parseLong(val) * 24L * 3600L * 1000L;
        long threshold = System.currentTimeMillis() - expTime;
        List<CoreExportTask> expiredTasks = coreExportTaskRepository.findByExportTimeLessThan(threshold);
        for (CoreExportTask task : expiredTasks) {
            deleteExportTaskDirectory(resolveExportTaskDirectory(task.getId()));
        }
        coreExportTaskRepository.deleteByExportTimeLessThan(threshold);
    }

    public void addWatermarkTools(Workbook wb) {
        exportCenterDownLoadManage.addWatermarkTools(wb);
    }

    @DeLog(id = "#p0", ot = LogOT.DOWNLOAD, st = LogST.DATA)
    public String generateDownloadUri(String id) {
        String safeTaskId = validateExportTaskId(id);
        CoreExportTask exportTask = getCurrentUserExportTask(safeTaskId);
        if (!"SUCCESS".equals(exportTask.getExportStatus())) {
            throw DEException.getException("导出文件尚未生成");
        }
        long createTime = System.currentTimeMillis();
        CoreExportDownloadTask coreExportDownloadTask = coreExportDownloadTaskRepository.findById(safeTaskId).orElse(null);
        if (coreExportDownloadTask != null) {
            coreExportDownloadTask.setCreateTime(createTime);
            coreExportDownloadTaskRepository.saveAndFlush(coreExportDownloadTask);
        } else {
            coreExportDownloadTask = new CoreExportDownloadTask();
            coreExportDownloadTask.setId(safeTaskId);
            coreExportDownloadTask.setCreateTime(createTime);
            coreExportDownloadTask.setValidTime(5L);
            coreExportDownloadTaskRepository.saveAndFlush(coreExportDownloadTask);
        }
        return "/exportCenter/download/" + safeTaskId + "?ticket=" + buildDownloadTicket(exportTask, createTime, coreExportDownloadTask.getValidTime());
    }

    private CoreExportTask getCurrentUserExportTask(String id) {
        CoreExportTask exportTask = coreExportTaskRepository.findById(id).orElse(null);
        if (exportTask == null || !Objects.equals(exportTask.getUserId(), V3UserUtil.getUid())) {
            DEException.throwException("任务不存在");
        }
        return exportTask;
    }

    private void deleteTask(CoreExportTask exportTask) {
        if (exportTask == null) {
            return;
        }
        String id = validateExportTaskId(exportTask.getId());
        ExportTaskExecutionService.CancelResult result = exportTaskExecutionService.cancel(id);
        if (result == ExportTaskExecutionService.CancelResult.RUNNING_MARKED) {
            // 运行中：真实 Future 已收到中断，任务退出后再清理文件与记录。
            exportTask.setExportStatus("IN_PROGRESS");
            if (SpreadsheetTaskParameters.TYPE.equals(exportTask.getExportFromType())) {
                exportTask.setCancelFlag(true);
            }
            coreExportTaskRepository.saveAndFlush(exportTask);
            return;
        }
        String nodeId = exportNodeIdentity.currentInstanceId();
        if (result == ExportTaskExecutionService.CancelResult.NOT_FOUND
                && StringUtils.isNotBlank(exportTask.getExportMachineName())
                && !exportTask.getExportMachineName().equals(nodeId)
                && "IN_PROGRESS".equalsIgnoreCase(exportTask.getExportStatus())) {
            // 任务运行在其他节点：置取消标记，由运行节点心跳检测后停止并清理。
            exportTask.setCancelFlag(true);
            coreExportTaskRepository.saveAndFlush(exportTask);
            return;
        }
        deleteExportTaskDirectory(resolveExportTaskDirectory(id));
        coreExportTaskRepository.deleteById(id);
    }

    private Path resolveExportBasePath() {
        return Paths.get(exportData_path).toAbsolutePath().normalize();
    }

    private Path resolveExportTaskDirectory(String taskId) {
        Path exportBasePath = resolveExportBasePath();
        Path exportTaskPath = exportBasePath.resolve(taskId).normalize();
        if (!exportTaskPath.startsWith(exportBasePath)) {
            DEException.throwException("Invalid export task path");
        }
        return exportTaskPath;
    }

    private Path resolveExportTaskFilePath(String taskId) {
        Path exportTaskDirectory = resolveExportTaskDirectory(taskId);
        Path exportFilePath = exportTaskDirectory.resolve(taskId + ".xlsx").normalize();
        if (!exportFilePath.startsWith(exportTaskDirectory)) {
            DEException.throwException("Invalid export task file path");
        }
        return exportFilePath;
    }

    private ExportTaskFileTarget resolveExportTaskFileTarget(String taskId) {
        return new ExportTaskFileTarget(taskId, resolveExportTaskFilePath(taskId));
    }

    private ExportTaskFileTarget resolveDownloadTarget(String taskId, CoreExportTask exportTask) {
        if (exportTask.getExportTime() < 1730277243491L) {
            return new ExportTaskFileTarget(taskId, resolveExportTaskFilePath(taskId, resolveDownloadFileName(exportTask)));
        }
        return resolveExportTaskFileTarget(taskId);
    }

    private Path resolveExportTaskFilePath(String taskId, String fileName) {
        FileUtils.validateUploadFilename(fileName);
        Path exportTaskDirectory = resolveExportTaskDirectory(taskId);
        Path exportFilePath = exportTaskDirectory.resolve(fileName).normalize();
        if (!exportFilePath.startsWith(exportTaskDirectory)) {
            DEException.throwException("Invalid export task file path");
        }
        return exportFilePath;
    }

    private String resolveDownloadFileName(CoreExportTask exportTask) {
        String fileName = exportTask.getFileName();
        FileUtils.validateUploadFilename(fileName);
        return fileName;
    }

    private String validateExportTaskId(String taskId) {
        if (StringUtils.isBlank(taskId)) {
            DEException.throwException("任务不存在");
        }
        return taskId;
    }

    private void deleteExportTaskDirectory(Path exportTaskPath) {
        Path exportBasePath = resolveExportBasePath();
        if (Files.notExists(exportTaskPath)) {
            return;
        }
        try {
            Files.walkFileTree(exportTaskPath, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws java.io.IOException {
                    validateExportPath(exportBasePath, file);
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, java.io.IOException exc) throws java.io.IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    validateExportPath(exportBasePath, dir);
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (java.io.IOException e) {
            DEException.throwException(e);
        }
    }

    private void validateExportPath(Path exportBasePath, Path targetPath) {
        Path normalizedPath = targetPath.toAbsolutePath().normalize();
        if (!normalizedPath.startsWith(exportBasePath)) {
            DEException.throwException("Invalid export task path");
        }
    }

    public CoreExportTask validateDownloadTask(String id, String ticket) {
        if (StringUtils.isBlank(ticket)) {
            DEException.throwException(Translator.get("i18n_download_link_invalid"));
        }
        CoreExportDownloadTask coreExportDownloadTask = coreExportDownloadTaskRepository.findById(id).orElse(null);
        if (coreExportDownloadTask == null) {
            DEException.throwException(Translator.get("i18n_download_link_invalid"));
        }
        CoreExportTask exportTask = coreExportTaskRepository.findById(id).orElse(null);
        if (exportTask == null) {
            DEException.throwException(Translator.get("i18n_download_link_invalid"));
        }
        try {
            Algorithm algorithm = Algorithm.HMAC256(resolveTicketSecret(exportTask.getUserId()));
            Verification verification = JWT.require(algorithm);
            JWTVerifier verifier = verification.build();
            DecodedJWT jwt = verifier.verify(ticket);
            String taskId = jwt.getClaim("taskId").asString();
            Long uid = jwt.getClaim("uid").asLong();
            Long ticketTime = jwt.getClaim("ts").asLong();
            if (!StringUtils.equals(id, taskId)
                    || !Objects.equals(uid, exportTask.getUserId())
                    || !Objects.equals(ticketTime, coreExportDownloadTask.getCreateTime())
                    || System.currentTimeMillis() - coreExportDownloadTask.getCreateTime() > coreExportDownloadTask.getValidTime() * 60 * 1000) {
                DEException.throwException(Translator.get("i18n_download_link_invalid"));
            }
        } catch (Exception e) {
            DEException.throwException(Translator.get("i18n_download_link_invalid"));
        }
        coreExportDownloadTaskRepository.deleteById(id);
        return exportTask;
    }

    public void recoverOrphanExportTasks() {
        if (isRecoveringOrphanExportTasks) {
            return;
        }
        isRecoveringOrphanExportTasks = true;
        try {
            doRecoverOrphanExportTasks();
        } catch (Exception e) {
            LogUtil.error(e);
        } finally {
            isRecoveringOrphanExportTasks = false;
        }
    }

    /**
     * 参考 DatasourceServer.updateStopJobStatus：用数据库时间 + Quartz 心跳判断存活节点，
     * 周期性把失联节点上的未完成导出任务恢复为可重试或完成取消。
     */
    private void doRecoverOrphanExportTasks() {
        Timestamp dbNow = databaseTimeManage.getCurrentDatabaseTime();
        List<String> activeInstances = qrtzSchedulerStateRepository.findAll().stream()
                .filter(state -> state.getLastCheckinTime() != null && state.getCheckinInterval() != null)
                .filter(state -> state.getLastCheckinTime() + state.getCheckinInterval() + 1000 > dbNow.getTime())
                .map(QrtzSchedulerState::getInstanceName)
                .map(ExportNodeIdentity::normalizeQuartzInstanceName)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        String currentNodeId = exportNodeIdentity.currentInstanceId();
        List<CoreExportTask> unfinishedTasks = coreExportTaskRepository.findByExportStatusIn(List.of("PENDING", "IN_PROGRESS"));
        for (CoreExportTask task : unfinishedTasks) {
            String owner = task.getExportMachineName();
            if (StringUtils.isBlank(owner) || owner.equals(currentNodeId)) {
                continue;
            }
            if (activeInstances.contains(ExportNodeIdentity.normalizeQuartzInstanceName(owner))) {
                continue;
            }
            if (Boolean.TRUE.equals(task.getCancelFlag())) {
                int deleted = coreExportTaskRepository.deleteCancelRequestedIfOwned(task.getId(), owner);
                if (deleted > 0) {
                    deleteExportTaskDirectory(resolveExportTaskDirectory(validateExportTaskId(task.getId())));
                }
            } else {
                coreExportTaskRepository.markExportTaskFailedIfOwned(task.getId(), owner, Translator.get("i18n_export_interrupted_retry"));
            }
        }
    }

    @Scheduled(fixedRate = 60 * 60 * 1000)
    public void checkDownLoadInfos() {
        coreExportDownloadTaskRepository.findAll().forEach(downLoadInfo -> {
            if (System.currentTimeMillis() - downLoadInfo.getCreateTime() > downLoadInfo.getValidTime() * 60 * 1000) {
                coreExportDownloadTaskRepository.deleteById(downLoadInfo.getId());
            }
        });
    }

    @Data
    public class DownLoadInfo {
        String id;
        Long validTime; // 单位：minutes
        Long createTime;
    }

    private String buildDownloadTicket(CoreExportTask exportTask, long createTime, Long validTime) {
        Algorithm algorithm = Algorithm.HMAC256(resolveTicketSecret(exportTask.getUserId()));
        return JWT.create()
                .withClaim("taskId", exportTask.getId())
                .withClaim("uid", exportTask.getUserId())
                .withClaim("ts", createTime)
                .withExpiresAt(new Date(createTime + validTime * 60 * 1000))
                .sign(algorithm);
    }

    private String resolveTicketSecret(Long userId) {
        String secret = null;
        if (ObjectUtils.isEmpty(CommonBeanFactory.getBean("loginServer"))) {
            secret = io.dataease.auth.config.SubstituleLoginConfig.getTokenSecret();
        } else {
            V3BaseUser user = V3UserUtil.getUser(userId);
            secret = user.getPwd() + RsaUtils.publicKey();

        }
        if (StringUtils.isBlank(secret)) {
            DEException.throwException(Translator.get("i18n_download_link_invalid"));
        }
        return secret;
    }

}
