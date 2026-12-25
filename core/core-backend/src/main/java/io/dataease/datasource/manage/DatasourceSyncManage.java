package io.dataease.datasource.manage;

import io.dataease.api.ds.vo.ExcelAppendBatchResult;
import io.dataease.api.ds.vo.ExcelAppendConfirmRequest;
import io.dataease.api.ds.vo.ExcelAppendError;
import io.dataease.api.ds.vo.ExcelAppendNotification;
import io.dataease.api.ds.vo.ExcelAppendRuleSaveRequest;
import io.dataease.api.ds.vo.ExcelConfiguration;
import io.dataease.api.ds.vo.ExcelFieldMapping;
import io.dataease.api.ds.vo.ExcelFileData;
import io.dataease.api.ds.vo.ExcelSheetAppendConfirm;
import io.dataease.api.ds.vo.ExcelSheetAppendResult;
import io.dataease.api.ds.vo.ExcelSheetData;
import io.dataease.api.ds.vo.ExcelSourceFieldValidate;
import io.dataease.api.ds.vo.ExcelSourceSheetValidate;
import io.dataease.api.ds.vo.RemoteExcelRequest;
import io.dataease.commons.constants.TaskStatus;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceTaskLogRepository;
import io.dataease.datasource.provider.*;
import io.dataease.datasource.strategy.DatasourceCreateReceipt;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exportCenter.manage.ExportNodeIdentity;
import io.dataease.i18n.Translator;
import io.dataease.extensions.datasource.dto.ConnectionObj;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.job.schedule.ExtractDataJob;
import io.dataease.job.schedule.ScheduleManager;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.IDUtils;
import io.dataease.utils.LogUtil;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.lang3.StringUtils;
import org.quartz.JobExecutionContext;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.Trigger;
import org.quartz.TriggerKey;
import org.quartz.CronTrigger;
import org.quartz.SimpleTrigger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.CRON;
import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.MANUAL;

@Component
public class DatasourceSyncManage {

    private static final Map<Long, ExcelAppendBatchResult> APPEND_BATCH_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, ExcelAppendNotification> APPEND_NOTIFICATIONS = new ConcurrentHashMap<>();

    public ExcelAppendBatchResult getAppendBatch(Long batchId) {
        return APPEND_BATCH_CACHE.get(batchId);
    }

    public List<ExcelAppendNotification> appendNotifications(Long datasourceId) {
        return APPEND_NOTIFICATIONS.values().stream()
            .filter(n -> datasourceId.equals(n.getDatasourceId()))
            .collect(Collectors.toList());
    }

    private void mergeAppendFailure(Long datasourceId, String tableName, ExcelSheetAppendResult result) {
        if (result == null || result.getErrors() == null || result.getErrors().isEmpty()) return;
        String message = result.getErrors().get(0).getMessage();
        String fingerprint = datasourceId + ":" + tableName + ":" + message;
        ExcelAppendNotification notification = APPEND_NOTIFICATIONS.computeIfAbsent(fingerprint, key -> {
            ExcelAppendNotification created = new ExcelAppendNotification();
            created.setDatasourceId(datasourceId);
            created.setTableName(tableName);
            created.setFingerprint(fingerprint);
            created.setStatus("PENDING");
            created.setFirstTime(System.currentTimeMillis());
            created.setMessage(message);
            return created;
        });
        notification.setCount(notification.getCount() + 1);
        notification.setLastTime(System.currentTimeMillis());
    }

    private void resolveAppendNotifications(Long datasourceId, String tableName) {
        APPEND_NOTIFICATIONS.values().stream()
            .filter(n -> datasourceId.equals(n.getDatasourceId()) && tableName.equals(n.getTableName()))
            .forEach(n -> n.setStatus("RESOLVED"));
    }

    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Autowired
    private CoreDatasourceTaskLogRepository coreDatasourceTaskLogRepository;
    @Resource
    private EngineConfigManage engineConfigManage;
    @Resource
    private DatasourceTaskServer datasourceTaskServer;
    @Resource
    private ScheduleManager scheduleManager;
    @Resource
    private DatasourceInvokeManage datasourceInvokeManage;
    @Resource
    private ExportNodeIdentity exportNodeIdentity;


    public void extractExcelData(CoreDatasource coreDatasource, String type) {
        if (coreDatasource == null) {
            LogUtil.error("Can not find CoreDatasource: " + coreDatasource.getName());
            return;
        }
        DatasourceServer.UpdateType updateType = DatasourceServer.UpdateType.valueOf(type);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> tables = ExcelUtils.getTables(datasourceRequest);
        for (DatasetTableDTO tableDTO : tables) {
            CoreDatasourceTaskLog datasetTableTaskLog = datasourceTaskServer.initTaskLog(coreDatasource.getId(), null, tableDTO.getTableName(), CRON.toString());
            datasourceRequest.setTable(tableDTO.getTableName());
            List<TableField> tableFields = ExcelUtils.getTableFields(datasourceRequest);
            try {
                datasetTableTaskLog.setInfo("");
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                int rows = extractExcelData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo("");
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
                datasetTableTaskLog.setInsertedRows(rows);
                datasetTableTaskLog.setUpdatedRows(0);
                datasetTableTaskLog.setSkippedRows(0);
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setTaskStatus(TaskStatus.Error.toString());
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                if (e.getMessage().contains("Duplicate entry")) {
                    DEException.throwException("不能追加主键相同的数据, " + e.getMessage());
                } else {
                    DEException.throwException(e);
                }

            } finally {
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
                datasourceTaskServer.saveLog(datasetTableTaskLog);
            }
        }
    }


    public ExcelAppendBatchResult appendUploadedExcel(CoreDatasource coreDatasource, ExcelFileData fileData,
                                                      ExcelAppendConfirmRequest request, String triggerType, boolean dryRun) throws Exception {
        if (!dryRun && coreDatasourceRepository.tryMarkUnderExecution(coreDatasource.getId()) != 1) {
            throw new IllegalStateException("datasource is busy");
        }
        try {
            ExcelAppendBatchResult batch = new ExcelAppendBatchResult();
            batch.setBatchId(IDUtils.snowID());
            String fileFingerprint = computeFileFingerprint(fileData);
            batch.setFileFingerprint(fileFingerprint);
            boolean force = Boolean.TRUE.equals(request.getForce());
            List<ExcelSheetAppendResult> sheetResults = new ArrayList<>();

            DatasourceRequest targetRequest = new DatasourceRequest();
            targetRequest.setDatasource(transDTO(coreDatasource));
            List<DatasetTableDTO> targetTables = ExcelUtils.getTables(targetRequest);

            CoreDeEngine engine = engineConfigManage.info();
            Provider provider = ProviderFactory.getProvider(engine.getType());
            EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
            DatasourceDTO engineDs = new DatasourceDTO();
            BeanUtils.copyBean(engineDs, engine);
            DatasourceRequest engineRequest = new DatasourceRequest();
            engineRequest.setDatasource(engineDs);

            List<String> dedupKeys = request.getDedupRule() == null ? List.of() : request.getDedupRule().getKeys();
            int successSheets = 0;
            int emptySheets = 0;
            int duplicateSheets = 0;
            for (ExcelSheetAppendConfirm confirm : request.getSheets()) {
                ExcelSheetAppendResult result = new ExcelSheetAppendResult();
                result.setSheetName(confirm.getSheetName());
                result.setTargetSheetName(confirm.getTargetSheetName());
                try {
                    ExcelSheetData sourceSheet = fileData.getSheets().stream()
                        .filter(s -> confirm.getSheetName().equals(s.getExcelLabel()))
                        .findFirst().orElse(null);
                    DatasetTableDTO target = resolveTargetTable(confirm, sourceSheet, targetTables, fileData.getSheets().size());
                    if (target != null) {
                        result.setTargetSheetName(excelDataTableName(target.getTableName()));
                    }
                    if (sourceSheet == null || target == null) {
                        result.setStatus("FAILED");
                        result.setErrors(List.of());
                        if (!dryRun) {
                            String message = sourceSheet == null
                                ? Translator.get("i18n_excel_sheet_match_failed", confirm.getSheetName())
                                : Translator.get("i18n_excel_target_match_failed",
                                StringUtils.defaultIfBlank(confirm.getTargetSheetName(), confirm.getSheetName()));
                            CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(coreDatasource.getId(), null,
                                confirm.getSheetName(), triggerType);
                            log.setTaskStatus(TaskStatus.Error.toString());
                            log.setInfo("append uploaded excel failed: " + message);
                            log.setFileFingerprint(fileFingerprint);
                            log.setEndTime(System.currentTimeMillis());
                            datasourceTaskServer.saveLog(log);
                        }
                        sheetResults.add(result);
                        continue;
                    }
                    if (!force && coreDatasourceTaskLogRepository
                        .existsByDsIdAndTableNameAndFileFingerprintAndTaskStatus(coreDatasource.getId(),
                            target.getTableName(), fileFingerprint, TaskStatus.Completed.name())) {
                        result.setStatus("DUPLICATE");
                        duplicateSheets++;
                        sheetResults.add(result);
                        continue;
                    }
                    targetRequest.setTable(target.getTableName());
                    List<TableField> targetFields = ExcelUtils.getTableFields(targetRequest).stream()
                        .filter(TableField::isChecked)
                        .toList();
                    Map<String, Integer> sourceIndex = new HashMap<>();
                    for (int i = 0; i < sourceSheet.getFields().size(); i++) {
                        String sourceColumn = sourceSheet.getFields().get(i).getName();
                        if (sourceIndex.containsKey(sourceColumn)) {
                            throw new IllegalArgumentException(Translator.get("i18n_excel_duplicate_source_column", sourceColumn));
                        }
                        sourceIndex.put(sourceColumn, i);
                    }
                    Map<String, Integer> targetIndex = new HashMap<>();
                    for (int i = 0; i < targetFields.size(); i++) {
                        targetIndex.put(targetFields.get(i).getName(), i);
                    }
                    for (String keyField : dedupKeys) {
                        if (!targetIndex.containsKey(keyField)) {
                            throw new IllegalArgumentException("dedup key is not a target field: " + keyField);
                        }
                    }
                    Set<String> requiredFields = loadRequiredFields(provider, engineRequest, target.getTableName());
                    Map<String, String> mappingByTarget = new HashMap<>();
                    Set<String> mappedSources = new HashSet<>();
                    for (ExcelFieldMapping mapping : confirm.getMappings()) {
                        if (mapping.getTargetField() == null || mapping.getSourceColumn() == null) {
                            throw new IllegalArgumentException("mapping must contain targetField and sourceColumn");
                        }
                        if (!mappedSources.add(mapping.getSourceColumn())) {
                            throw new IllegalArgumentException("duplicate source mapping: " + mapping.getSourceColumn());
                        }
                        mappingByTarget.put(mapping.getTargetField(), mapping.getSourceColumn());
                    }
                    for (TableField targetField : targetFields) {
                        if (!mappingByTarget.containsKey(targetField.getName())) {
                            throw new IllegalArgumentException("missing mapping for target field: " + targetField.getName());
                        }
                        String sourceColumn = mappingByTarget.get(targetField.getName());
                        if (!sourceIndex.containsKey(sourceColumn)) {
                            throw new IllegalArgumentException(Translator.get("i18n_excel_source_column_not_found", sourceColumn));
                        }
                    }
                    List<String> primaryKeys = targetFields.stream()
                        .filter(TableField::isPrimaryKey)
                        .map(TableField::getName)
                        .toList();
                    Set<String> existingKeys = dedupKeys.isEmpty() ? Set.of()
                        : loadExistingKeys(provider, engineRequest, target.getTableName(), dedupKeys);
                    Set<String> existingPrimaryKeys = primaryKeys.isEmpty() ? Set.of()
                        : loadExistingKeys(provider, engineRequest, target.getTableName(), primaryKeys);
                    Set<String> seenKeys = new HashSet<>();
                    Set<String> seenPrimaryKeys = new HashSet<>();
                    List<String[]> rows = new ArrayList<>();
                    List<ExcelAppendError> errors = new ArrayList<>();
                    int readRows = 0;
                    int blankRows = 0;
                    int skipped = 0;
                    int inserted = 0;
                    int updated = 0;
                    int errorRows = 0;
                    for (int r = 0; r < sourceSheet.getData().size(); r++) {
                        readRows++;
                        String[] raw = sourceSheet.getData().get(r);
                        if (raw.length < sourceSheet.getFields().size()) {
                            raw = Arrays.copyOf(raw, sourceSheet.getFields().size());
                        }
                        boolean blankRow = true;
                        for (String cell : raw) {
                            if (StringUtils.isNotBlank(cell)) {
                                blankRow = false;
                                break;
                            }
                        }
                        if (blankRow) {
                            blankRows++;
                            continue;
                        }
                        try {
                            String[] row = new String[targetFields.size()];
                            StringJoiner keyJoiner = new StringJoiner("\u0000");
                            for (int t = 0; t < targetFields.size(); t++) {
                                String source = mappingByTarget.get(targetFields.get(t).getName());
                                if (source != null && sourceIndex.containsKey(source)) {
                                    row[t] = raw[sourceIndex.get(source)];
                                }
                                validateAppendCell(targetFields.get(t), row[t], sourceSheet.getExcelLabel(), r + 2);
                                if (dedupKeys.contains(targetFields.get(t).getName())) {
                                    keyJoiner.add(row[t] == null ? "" : row[t]);
                                }
                            }
                            for (String requiredField : requiredFields) {
                                Integer requiredIdx = targetIndex.get(requiredField);
                                if (requiredIdx != null && StringUtils.isBlank(row[requiredIdx])) {
                                    if (targetFields.get(requiredIdx).isPrimaryKey()) {
                                        throw new IllegalArgumentException(Translator.get("i18n_excel_primary_key_empty", requiredField, r + 2));
                                    }
                                    throw new IllegalArgumentException("required field is empty: " + requiredField);
                                }
                            }
                            if (!dedupKeys.isEmpty()) {
                                for (String keyField : dedupKeys) {
                                    Integer keyIdx = targetIndex.get(keyField);
                                    if (keyIdx != null && StringUtils.isBlank(row[keyIdx])) {
                                        throw new IllegalArgumentException("dedup key is empty: " + keyField);
                                    }
                                }
                                String key = keyJoiner.toString();
                                if (existingKeys.contains(key)) {
                                    skipped++;
                                    continue;
                                }
                                if (!seenKeys.add(key)) {
                                    throw new IllegalArgumentException(sourceSheet.getExcelLabel() + " row " + (r + 2)
                                        + " duplicate dedup key: " + String.join(",", dedupKeys));
                                }
                            }
                            if (!primaryKeys.isEmpty()) {
                                StringJoiner pkJoiner = new StringJoiner("\u0000");
                                for (String pk : primaryKeys) {
                                    Integer pkIdx = targetIndex.get(pk);
                                    pkJoiner.add(pkIdx == null || row[pkIdx] == null ? "" : row[pkIdx]);
                                }
                                String primaryKey = pkJoiner.toString();
                                if (!seenPrimaryKeys.add(primaryKey)) {
                                    throw new IllegalArgumentException(Translator.get("i18n_excel_duplicate_primary_key"));
                                }
                                if (existingPrimaryKeys.contains(primaryKey)) {
                                    updated++;
                                } else {
                                    inserted++;
                                }
                                existingPrimaryKeys.add(primaryKey);
                            } else {
                                inserted++;
                            }
                            rows.add(row);
                        } catch (IllegalArgumentException e) {
                            errorRows++;
                            ExcelAppendError error = new ExcelAppendError();
                            error.setSheet(sourceSheet.getExcelLabel());
                            error.setRowNumber(r + 2);
                            error.setErrorType("VALIDATION");
                            error.setMessage(e.getMessage());
                            errors.add(error);
                        }
                    }
                    result.setReadRows(readRows);
                    result.setBlankRows(blankRows);
                    result.setInsertedRows(inserted);
                    result.setUpdatedRows(updated);
                    result.setSkippedRows(skipped);
                    result.setErrorRows(errorRows);
                    if (!errors.isEmpty()) {
                        result.setStatus("FAILED");
                        result.setErrors(errors);
                        sheetResults.add(result);
                        mergeAppendFailure(coreDatasource.getId(), result.getSheetName(), result);
                        if (!dryRun) {
                            CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(coreDatasource.getId(), null,
                                target.getTableName(), triggerType);
                            log.setTaskStatus(TaskStatus.Error.toString());
                            String errorDetail = errors.stream()
                                .map(ExcelAppendError::getMessage)
                                .filter(StringUtils::isNotBlank)
                                .distinct()
                                .limit(3)
                                .collect(Collectors.joining("; "));
                            log.setInfo("append uploaded excel failed: " + errors.size() + " rows invalid"
                                + (StringUtils.isNotBlank(errorDetail) ? ": " + errorDetail : ""));
                            log.setFileFingerprint(fileFingerprint);
                            log.setInsertedRows(0);
                            log.setUpdatedRows(0);
                            log.setSkippedRows(skipped);
                            log.setEndTime(System.currentTimeMillis());
                            datasourceTaskServer.saveLog(log);
                        }
                        continue;
                    }
                    if (!dryRun) {
                        appendRowsInTransaction(provider, engineProvider, engineRequest, engine,
                            target.getTableName(), targetFields, rows);
                    }
                    if (rows.isEmpty()) {
                        if (skipped > 0) {
                            result.setStatus("DUPLICATE");
                            duplicateSheets++;
                        } else {
                            result.setStatus("EMPTY");
                            emptySheets++;
                        }
                    } else {
                        result.setStatus("SUCCESS");
                        successSheets++;
                    }
                    if (!dryRun) {
                        resolveAppendNotifications(coreDatasource.getId(), result.getSheetName());
                        CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(coreDatasource.getId(), null,
                            target.getTableName(), triggerType);
                        log.setTaskStatus(TaskStatus.Completed.toString());
                        log.setInfo("append uploaded excel: read=" + readRows + ", blank=" + blankRows
                            + ", inserted=" + inserted + ", updated=" + updated + ", skipped=" + skipped);
                        log.setFileFingerprint(fileFingerprint);
                        log.setInsertedRows(inserted);
                        log.setUpdatedRows(updated);
                        log.setSkippedRows(skipped);
                        log.setEndTime(System.currentTimeMillis());
                        datasourceTaskServer.saveLog(log);
                    }
                } catch (Exception e) {
                    result.setStatus("FAILED");
                    ExcelAppendError error = new ExcelAppendError();
                    error.setSheet(result.getSheetName());
                    error.setErrorType("INTERNAL");
                    error.setMessage(e.getMessage());
                    result.setErrors(List.of(error));
                    mergeAppendFailure(coreDatasource.getId(), result.getSheetName(), result);
                    if (!dryRun) {
                        CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(coreDatasource.getId(), null,
                            result.getSheetName(), triggerType);
                        log.setTaskStatus(TaskStatus.Error.toString());
                        log.setInfo("append uploaded excel failed: " + e.getMessage());
                        log.setFileFingerprint(fileFingerprint);
                        log.setInsertedRows(0);
                        log.setUpdatedRows(0);
                        log.setSkippedRows(0);
                        log.setEndTime(System.currentTimeMillis());
                        datasourceTaskServer.saveLog(log);
                    }
                }
                sheetResults.add(result);
            }
            batch.setSheets(sheetResults);
            int totalSheets = sheetResults.size();
            if (successSheets == totalSheets) {
                batch.setStatus("SUCCESS");
            } else if (successSheets > 0) {
                batch.setStatus("PARTIAL");
            } else if (duplicateSheets == totalSheets && totalSheets > 0) {
                batch.setStatus("DUPLICATE");
            } else if (emptySheets == totalSheets && totalSheets > 0) {
                batch.setStatus("EMPTY");
            } else {
                batch.setStatus("FAILED");
            }
            batch.setCreatedAt(System.currentTimeMillis());
            if (!dryRun) {
                APPEND_BATCH_CACHE.put(batch.getBatchId(), batch);
            }
            return batch;
        } finally {
            if (!dryRun) {
                coreDatasourceRepository.updateTaskStatusByIds(List.of(coreDatasource.getId()),
                    TaskStatus.WaitingForExecution.name());
            }
        }
    }

    private void appendRowsInTransaction(Provider provider, EngineProvider engineProvider,
                                         DatasourceRequest engineRequest, CoreDeEngine engine,
                                         String tableName, List<TableField> targetFields,
                                         List<String[]> rows) throws Exception {
        DatasourceDTO datasource = engineRequest.getDatasource();
        DatasourceConfiguration configuration = JsonUtil.parseObject(datasource.getConfiguration(), DatasourceConfiguration.class);
        int queryTimeout = configuration.getQueryTimeout();
        try (ConnectionObj connectionObj = provider.getWriteConnection(datasource)) {
            Connection connection = connectionObj.getConnection();
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                writeRowsInTransaction(connection, engineProvider, tableName, targetFields, rows, engine, queryTimeout);
                connection.commit();
            } catch (Exception e) {
                try {
                    connection.rollback();
                } catch (Exception rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            } finally {
                try {
                    connection.setAutoCommit(previousAutoCommit);
                } catch (Exception restoreFailure) {
                    LogUtil.warn("Failed to restore append connection autoCommit: " + restoreFailure.getMessage());
                }
            }
        }
    }

    /**
     * 同一张表的所有 1,000 行批次必须在同一事务中执行，由调用方负责提交或回滚。
     */
    static void writeRowsInTransaction(Connection connection, EngineProvider engineProvider,
                                       String tableName, List<TableField> targetFields,
                                       List<String[]> rows, CoreDeEngine engine,
                                       int queryTimeout) throws Exception {
        for (int from = 0; from < rows.size(); from += 1000) {
            List<String[]> batchRows = rows.subList(from, Math.min(rows.size(), from + 1000));
            String sql = engineProvider.insertSql(DatasourceConfiguration.DatasourceType.Excel.name(),
                tableName, DatasourceServer.UpdateType.add_scope, batchRows, 1, batchRows.size(), targetFields, engine);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setQueryTimeout(queryTimeout);
                statement.execute();
            }
        }
    }

    private String computeFileFingerprint(ExcelFileData fileData) {
        StringBuilder canonical = new StringBuilder();
        if (fileData.getSheets() != null) {
            for (ExcelSheetData sheet : fileData.getSheets()) {
                canonical.append("sheet:").append(sheet.getExcelLabel()).append('\n');
                if (sheet.getFields() != null) {
                    for (TableField field : sheet.getFields()) {
                        canonical.append(field.getName()).append('\u0000').append(field.getFieldType()).append('\n');
                    }
                }
                if (sheet.getData() != null) {
                    for (String[] row : sheet.getData()) {
                        for (String cell : row) {
                            canonical.append(cell == null ? "" : cell).append('\u0000');
                        }
                        canonical.append('\n');
                    }
                }
            }
        }
        return DigestUtils.sha256Hex(canonical.toString());
    }

    private void validateAppendCell(TableField field, String value, String sheet, int rowNumber) {
        validateCell(StringUtils.defaultIfBlank(field.getFieldType(), field.getType()), field.getSize(),
            field.getName(), value, sheet, rowNumber);
    }

    private static void validateCell(String type, long size, String fieldName, String value, String sheet, int rowNumber) {
        if (value == null) return;
        if ("LONG".equalsIgnoreCase(type)) {
            try {
                Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(sheet + " row " + rowNumber + " field " + fieldName + " is not a valid integer");
            }
        } else if ("DOUBLE".equalsIgnoreCase(type)) {
            try {
                Double.parseDouble(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(sheet + " row " + rowNumber + " field " + fieldName + " is not a valid number");
            }
        } else if ("TEXT".equalsIgnoreCase(type) && size > 0 && value.length() > size) {
            throw new IllegalArgumentException(sheet + " row " + rowNumber + " field " + fieldName + " exceeds max length " + size);
        }
    }

    /**
     * 源文件基础预检：重复列名 + 字段类型/长度，逐 Sheet 校验全量数据，不写入。
     */
    public ExcelAppendBatchResult validateSourceFile(ExcelFileData fileData, List<ExcelSourceSheetValidate> requestSheets) {
        ExcelAppendBatchResult batch = new ExcelAppendBatchResult();
        batch.setBatchId(IDUtils.snowID());
        batch.setStatus("SUCCESS");
        List<ExcelSheetAppendResult> results = new ArrayList<>();
        boolean failed = false;
        if (fileData == null || fileData.getSheets() == null) {
            batch.setSheets(results);
            return batch;
        }
        for (ExcelSheetData sheet : fileData.getSheets()) {
            ExcelSourceSheetValidate reqSheet = null;
            if (requestSheets != null) {
                for (ExcelSourceSheetValidate s : requestSheets) {
                    if (s != null && sheet.getExcelLabel().equals(s.getSheetName())) {
                        reqSheet = s;
                        break;
                    }
                }
            }
            if (reqSheet == null) continue;
            ExcelSheetAppendResult result = new ExcelSheetAppendResult();
            result.setSheetName(sheet.getExcelLabel());
            result.setTargetSheetName(sheet.getExcelLabel());
            List<ExcelAppendError> errors = new ArrayList<>();
            List<TableField> sheetFields = sheet.getFields();
            Map<String, Integer> colIndex = new HashMap<>();
            Set<String> seenColumns = new HashSet<>();
            if (sheetFields != null) {
                for (int i = 0; i < sheetFields.size(); i++) {
                    String name = sheetFields.get(i).getName();
                    if (name != null) {
                        colIndex.put(name, i);
                    }
                    String key = name == null ? "" : name.toLowerCase(Locale.ROOT);
                    if (StringUtils.isNotBlank(key) && !seenColumns.add(key)) {
                        ExcelAppendError error = new ExcelAppendError();
                        error.setSheet(sheet.getExcelLabel());
                        error.setField(name);
                        error.setErrorType("DUPLICATE_COLUMN");
                        error.setMessage(sheet.getExcelLabel() + Translator.get("i18n_field_name_repeat") + name);
                        errors.add(error);
                    }
                }
            }
            int readRows = 0;
            int blankRows = 0;
            int errorRows = 0;
            List<String> primaryKeyFields = reqSheet.getFields() == null ? List.of()
                : reqSheet.getFields().stream()
                .filter(f -> f != null && Boolean.TRUE.equals(f.getPrimaryKey())
                    && StringUtils.isNotBlank(f.getName()))
                .map(ExcelSourceFieldValidate::getName)
                .toList();
            Set<String> seenPrimaryKeys = new HashSet<>();
            List<String[]> data = sheet.getData();
            if (reqSheet.getFields() != null && data != null) {
                for (int r = 0; r < data.size(); r++) {
                    String[] row = data.get(r);
                    readRows++;
                    if (row == null) {
                        blankRows++;
                        continue;
                    }
                    boolean blankRow = true;
                    for (String cell : row) {
                        if (StringUtils.isNotBlank(cell)) {
                            blankRow = false;
                            break;
                        }
                    }
                    if (blankRow) {
                        blankRows++;
                        continue;
                    }
                    for (ExcelSourceFieldValidate f : reqSheet.getFields()) {
                        if (f == null || StringUtils.isBlank(f.getName())) continue;
                        Integer idx = colIndex.get(f.getName());
                        if (idx == null || idx >= row.length) continue;
                        String value = row[idx];
                        if (StringUtils.isBlank(value)) continue;
                        try {
                            validateCell(f.getFieldType(), f.getLength() == null ? 0 : f.getLength(), f.getName(),
                                value, sheet.getExcelLabel(), r + 2);
                        } catch (IllegalArgumentException e) {
                            errorRows++;
                            ExcelAppendError error = new ExcelAppendError();
                            error.setSheet(sheet.getExcelLabel());
                            error.setRowNumber(r + 2);
                            error.setField(f.getName());
                            error.setErrorType("VALIDATION");
                            error.setMessage(e.getMessage());
                            errors.add(error);
                        }
                    }
                    if (!primaryKeyFields.isEmpty()) {
                        StringJoiner pkJoiner = new StringJoiner("\u0000");
                        boolean allBlank = true;
                        for (String pkField : primaryKeyFields) {
                            Integer pkIdx = colIndex.get(pkField);
                            String pkValue = pkIdx != null && pkIdx < row.length ? StringUtils.defaultString(row[pkIdx]) : "";
                            if (StringUtils.isNotBlank(pkValue)) {
                                allBlank = false;
                            }
                            pkJoiner.add(pkValue);
                        }
                        if (!allBlank && !seenPrimaryKeys.add(pkJoiner.toString())) {
                            errorRows++;
                            ExcelAppendError error = new ExcelAppendError();
                            error.setSheet(sheet.getExcelLabel());
                            error.setRowNumber(r + 2);
                            error.setField(String.join(",", primaryKeyFields));
                            error.setErrorType("DUPLICATE_PRIMARY_KEY");
                            error.setMessage(Translator.get("i18n_excel_duplicate_primary_key"));
                            errors.add(error);
                        }
                    }
                }
            } else {
                readRows = data == null ? 0 : data.size();
            }
            result.setReadRows(readRows);
            result.setBlankRows(blankRows);
            result.setErrorRows(errorRows);
            result.setErrors(errors);
            if (!errors.isEmpty()) {
                result.setStatus("FAILED");
                failed = true;
            } else {
                result.setStatus("SUCCESS");
            }
            results.add(result);
        }
        if (requestSheets != null && !requestSheets.isEmpty()) {
            for (ExcelSourceSheetValidate requested : requestSheets) {
                if (requested == null || StringUtils.isBlank(requested.getSheetName())) {
                    continue;
                }
                boolean matched = results.stream()
                    .anyMatch(result -> requested.getSheetName().equals(result.getSheetName()));
                if (!matched) {
                    ExcelSheetAppendResult result = new ExcelSheetAppendResult();
                    result.setSheetName(requested.getSheetName());
                    result.setStatus("FAILED");
                    ExcelAppendError error = new ExcelAppendError();
                    error.setSheet(requested.getSheetName());
                    error.setErrorType("MATCH_FAILED");
                    error.setMessage(Translator.get("i18n_excel_sheet_match_failed", requested.getSheetName()));
                    result.setErrors(List.of(error));
                    results.add(result);
                    failed = true;
                }
            }
        }
        batch.setSheets(results);
        if (failed) {
            batch.setStatus("FAILED");
        }
        return batch;
    }

    private Connection engineConnection(Provider provider, DatasourceDTO datasource) throws Exception {
        if (provider instanceof CalciteProvider calcite && datasource != null && datasource.getId() != null) {
            return calcite.getConnectionFromPool(datasource.getId());
        }
        // 插件或其他非 Calcite 引擎回退到 Provider 自带的连接实现。
        return provider.getConnection(datasource).getConnection();
    }

    private Set<String> loadRequiredFields(Provider provider, DatasourceRequest engineRequest, String tableName) throws Exception {
        Set<String> required = new HashSet<>();
        try (Connection connection = engineConnection(provider, engineRequest.getDatasource())) {
            try (java.sql.ResultSet rs = connection.getMetaData().getColumns(null, null, tableName, null)) {
                while (rs.next()) {
                    String column = rs.getString("COLUMN_NAME");
                    int nullable = rs.getInt("NULLABLE");
                    String autoIncrement = rs.getString("IS_AUTOINCREMENT");
                    if (column != null && nullable == java.sql.DatabaseMetaData.columnNoNulls
                        && !"YES".equalsIgnoreCase(autoIncrement)) {
                        required.add(column);
                    }
                }
            }
        }
        return required;
    }

    private Set<String> loadExistingKeys(Provider provider, DatasourceRequest engineRequest,
                                         String tableName, List<String> keyFields) throws Exception {
        if (keyFields == null || keyFields.isEmpty()) return Set.of();
        try (Connection connection = engineConnection(provider, engineRequest.getDatasource())) {
            String quote = connection.getMetaData().getIdentifierQuoteString();
            if (StringUtils.isBlank(quote) || " ".equals(quote)) quote = "\"";
            StringJoiner columns = new StringJoiner(",");
            for (String field : keyFields) {
                columns.add(quote + field.replace(quote, quote + quote) + quote);
            }
            String sql = "select " + columns + " from " + quote + tableName.replace(quote, quote + quote) + quote;
            Set<String> keys = new HashSet<>();
            try (Statement statement = connection.createStatement();
                 java.sql.ResultSet rs = statement.executeQuery(sql)) {
                while (rs.next()) {
                    StringJoiner key = new StringJoiner("\u0000");
                    for (int i = 1; i <= keyFields.size(); i++) {
                        String value = rs.getString(i);
                        key.add(value == null ? "" : value);
                    }
                    keys.add(key.toString());
                }
            }
            return keys;
        }
    }

    private DatasetTableDTO resolveTargetTable(ExcelSheetAppendConfirm confirm,
                                               ExcelSheetData sourceSheet,
                                               List<DatasetTableDTO> targetTables,
                                               int sourceSheetCount) {
        if (StringUtils.isNotBlank(confirm.getTargetSheetName())) {
            for (DatasetTableDTO target : targetTables) {
                if (confirm.getTargetSheetName().equals(excelDataTableName(target.getTableName()))) {
                    return target;
                }
            }
            return null;
        }
        return matchTargetTable(sourceSheet, targetTables, sourceSheetCount);
    }

    private DatasetTableDTO matchTargetTable(ExcelSheetData sourceSheet, List<DatasetTableDTO> targetTables, int sourceSheetCount) {
        if (sourceSheet == null) return null;
        for (DatasetTableDTO target : targetTables) {
            boolean singleCsvTable = sourceSheetCount == 1 && targetTables.size() == 1
                && StringUtils.endsWithIgnoreCase(sourceSheet.getFileName(), ".csv");
            if (singleCsvTable) return target;
            if (excelDataTableName(target.getTableName()).equals(sourceSheet.getTableName())) return target;
        }
        return null;
    }

    private String excelDataTableName(String tableName) {
        if (tableName == null) return null;
        if (tableName.startsWith("excel_") && tableName.length() > 17) {
            return StringUtils.substring(tableName, 6, tableName.length() - 11);
        }
        return tableName;
    }

    public void extractData(Long datasourceId, Long taskId, JobExecutionContext context) {
        LicenseUtil.validate();
        CoreDatasource coreDatasource = coreDatasourceRepository.findById(datasourceId).orElse(null);
        if (coreDatasource == null) {
            LogUtil.error("Can not find datasource: " + datasourceId);
            return;
        }
        coreDatasource.setConfiguration((String) io.dataease.utils.EncryptUtils.aesDecrypt(coreDatasource.getConfiguration()));
        CoreDatasourceTask coreDatasourceTask = datasourceTaskServer.selectById(taskId);
        if (coreDatasourceTask == null) {
            return;
        }
        datasourceTaskServer.checkTaskIsStopped(coreDatasourceTask);
        Long taskEndTime = coreDatasourceTask.getEndTime();
        if (taskEndTime != null && taskEndTime > 0 && System.currentTimeMillis() > taskEndTime) {
            LogUtil.info("Skip synchronization task: {} ,due to end time reached", coreDatasourceTask.getId());
            return;
        }
        if (StringUtils.isNotEmpty(coreDatasourceTask.getTaskStatus()) && (coreDatasourceTask.getTaskStatus().equalsIgnoreCase(TaskStatus.Stopped.name()) || coreDatasourceTask.getTaskStatus().equalsIgnoreCase(TaskStatus.Suspend.name()))) {
            LogUtil.info("Skip synchronization task: {} ,due to task status is {}", coreDatasourceTask.getId(), coreDatasourceTask.getTaskStatus());
            return;
        }

        DatasourceServer.UpdateType updateType = DatasourceServer.UpdateType.valueOf(coreDatasourceTask.getUpdateType());
        boolean remoteExcelAppend = coreDatasource.getType().equalsIgnoreCase("ExcelRemote")
            && DatasourceServer.UpdateType.add_scope.equals(updateType);
        if (remoteExcelAppend) {
            ExcelConfiguration config = JsonUtil.parseObject(coreDatasource.getConfiguration(), ExcelConfiguration.class);
            remoteExcelAppend = config != null && StringUtils.isNotBlank(config.getExcelAppendRule());
        }
        // appendUploadedExcel 内部会自行抢占 core_datasource 锁，避免这里重复抢占导致 datasource is busy。
        if (!remoteExcelAppend && coreDatasourceRepository.tryMarkUnderExecution(datasourceId) != 1) {
            LogUtil.info("Skip synchronization task for datasource due to exist others, datasource ID : " + datasourceId);
            return;
        }
        try {
            datasourceTaskServer.markUnderExecution(coreDatasourceTask.getId());
            if (context != null) {
                coreDatasourceRepository.updateQrtzInstanceById(
                    context.getScheduler().getSchedulerInstanceId(), datasourceId);
            }
            if (remoteExcelAppend) {
                ExcelConfiguration config = JsonUtil.parseObject(coreDatasource.getConfiguration(), ExcelConfiguration.class);
                appendRemoteExcelScheduled(taskId, coreDatasource, config, coreDatasourceTask.getSyncRate(), true);
            } else if (coreDatasource.getType().equalsIgnoreCase("ExcelRemote")) {
                extractedExcelData(taskId, coreDatasource, updateType, coreDatasourceTask.getSyncRate());
            } else {
                extractedData(taskId, coreDatasource, updateType, coreDatasourceTask.getSyncRate());
            }
        } catch (Exception e) {
            LogUtil.error(e);
        } finally {
            datasourceTaskServer.updateTaskStatus(coreDatasourceTask);
            // 只有本任务成功抢到 core_datasource 锁时才能释放；
            // 远程 Excel 追加路径由 appendUploadedExcel 负责抢锁和释放。
            if (!remoteExcelAppend) {
                coreDatasourceRepository.updateTaskStatusByIds(Arrays.asList(datasourceId), TaskStatus.WaitingForExecution.name());
            }
        }
    }

    public void appendRemoteExcelScheduled(Long taskId, CoreDatasource coreDatasource,
                                           ExcelConfiguration config, String scheduleType) throws Exception {
        appendRemoteExcelScheduled(taskId, coreDatasource, config, scheduleType, false);
    }

    public void appendRemoteExcelScheduled(Long taskId, CoreDatasource coreDatasource,
                                           ExcelConfiguration config, String scheduleType, boolean force) throws Exception {
        RemoteExcelRequest remoteExcelRequest = new RemoteExcelRequest();
        remoteExcelRequest.setUrl(config.getUrl());
        remoteExcelRequest.setUserName(config.getUserName());
        remoteExcelRequest.setPasswd(config.getPasswd());
        remoteExcelRequest.setMaxFileSizeMb(config.getMaxFileSizeMb());
        remoteExcelRequest.setTransferTimeoutSeconds(config.getTransferTimeoutSeconds());
        ExcelFileData fileData;
        try {
            fileData = new ExcelUtils().parseRemoteExcel(remoteExcelRequest, false);
        } catch (Exception e) {
            saveRemoteExcelSyncErrorLog(coreDatasource, taskId, scheduleType, e);
            throw e;
        }
        ExcelAppendRuleSaveRequest rule = JsonUtil.parseObject(config.getExcelAppendRule(), ExcelAppendRuleSaveRequest.class);
        if (rule == null) {
            throw new IllegalStateException("append rule is empty");
        }
        ExcelAppendConfirmRequest confirmRequest = new ExcelAppendConfirmRequest();
        confirmRequest.setDatasourceId(coreDatasource.getId());
        confirmRequest.setDedupRule(rule.getDedupRule());
        confirmRequest.setSheets(rule.getSheets());
        confirmRequest.setForce(force);
        appendUploadedExcel(coreDatasource, fileData, confirmRequest, scheduleType, false);
    }

    private void saveRemoteExcelSyncErrorLog(CoreDatasource coreDatasource, Long taskId,
                                             String scheduleType, Exception failure) {
        try {
            CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(coreDatasource.getId(), taskId,
                coreDatasource.getName(), scheduleType);
            log.setTaskStatus(TaskStatus.Error.toString());
            log.setInfo(failure.getMessage());
            log.setInsertedRows(0);
            log.setUpdatedRows(0);
            log.setSkippedRows(0);
            log.setEndTime(System.currentTimeMillis());
            datasourceTaskServer.saveLog(log);
        } catch (Exception logFailure) {
            LogUtil.warn("Failed to save remote excel sync error log", logFailure);
        }
    }

    public void extractedData(Long taskId, CoreDatasource coreDatasource, DatasourceServer.UpdateType updateType, String scheduleType) {
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> tables = (List<DatasetTableDTO>) datasourceInvokeManage.invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
        for (DatasetTableDTO api : tables) {
            CoreDatasourceTaskLog datasetTableTaskLog = datasourceTaskServer.initTaskLog(coreDatasource.getId(), taskId, api.getTableName(), scheduleType);
            datasourceRequest.setTable(api.getTableName());
            List<TableField> tableFields = (List<TableField>) datasourceInvokeManage.invokeMethod(coreDatasource.getType(), "getTableFields", DatasourceRequest.class, datasourceRequest);
            try {
                datasetTableTaskLog.setInfo("");
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                int[] counts = extractApiData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo("");
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
                datasetTableTaskLog.setInsertedRows(counts[0]);
                datasetTableTaskLog.setUpdatedRows(counts[1]);
                datasetTableTaskLog.setSkippedRows(0);
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                datasetTableTaskLog.setTaskStatus(TaskStatus.Error.toString());
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
            } finally {
                datasourceTaskServer.saveLog(datasetTableTaskLog);
            }
        }
    }

    public void extractedExcelData(Long taskId, CoreDatasource coreDatasource, DatasourceServer.UpdateType updateType, String scheduleType) {
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> tables = ExcelUtils.getTables(datasourceRequest);
        for (DatasetTableDTO tableDTO : tables) {
            CoreDatasourceTaskLog datasetTableTaskLog = datasourceTaskServer.initTaskLog(coreDatasource.getId(), taskId, tableDTO.getTableName(), scheduleType);
            datasourceRequest.setTable(tableDTO.getTableName());
            ExcelUtils.getTableFields(datasourceRequest);
            List<TableField> tableFields = ExcelUtils.getTableFields(datasourceRequest);
            try {
                datasetTableTaskLog.setInfo("");
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                int rows = extractExcelData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo("");
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
                datasetTableTaskLog.setInsertedRows(rows);
                datasetTableTaskLog.setUpdatedRows(0);
                datasetTableTaskLog.setSkippedRows(0);
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                datasetTableTaskLog.setTaskStatus(TaskStatus.Error.toString());
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());

                LogUtil.error(e);
            } finally {
                datasourceTaskServer.saveLog(datasetTableTaskLog);
            }
        }
    }

    public void extractDataForTable(Long datasourceId, String name, String tableName, String type) {
        DatasourceServer.UpdateType updateType = DatasourceServer.UpdateType.valueOf(type);
        CoreDatasource coreDatasource = coreDatasourceRepository.findById(datasourceId).orElse(null);
        if (coreDatasource == null) {
            LogUtil.error("Can not find datasource: " + datasourceId);
            return;
        }
        CoreDatasourceTaskLog datasetTableTaskLog = datasourceTaskServer.initTaskLog(datasourceId, null, tableName, MANUAL.toString());

        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(transDTO(coreDatasource));
        List<DatasetTableDTO> tables = (List<DatasetTableDTO>) datasourceInvokeManage.invokeMethod(coreDatasource.getType(), "getApiTables", DatasourceRequest.class, datasourceRequest);
        for (DatasetTableDTO api : tables) {
            if (api.getTableName().equalsIgnoreCase(tableName)) {
                datasourceRequest.setTable(api.getTableName());
                List<TableField> tableFields = (List<TableField>) datasourceInvokeManage.invokeMethod(coreDatasource.getType(), "getTableFields", DatasourceRequest.class, datasourceRequest);
                try {
                    datasetTableTaskLog.setInfo("");
                    createEngineTable(datasourceRequest.getTable(), tableFields);
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                    }
                    int[] counts = extractApiData(datasourceRequest, updateType, tableFields);
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        replaceTable(datasourceRequest.getTable());
                    }
                    datasetTableTaskLog.setInfo("");
                    datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.name());
                    datasetTableTaskLog.setInsertedRows(counts[0]);
                    datasetTableTaskLog.setUpdatedRows(counts[1]);
                    datasetTableTaskLog.setSkippedRows(0);
                    datasetTableTaskLog.setEndTime(System.currentTimeMillis());
                } catch (Exception e) {
                    try {
                        if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                            dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                        }
                    } catch (Exception ignore) {
                    }
                    datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                    datasetTableTaskLog.setTaskStatus(TaskStatus.Error.name());
                    datasetTableTaskLog.setEndTime(System.currentTimeMillis());
                } finally {
                    datasourceTaskServer.saveLog(datasetTableTaskLog);
                }
            }
        }
    }

    private int[] extractApiData(DatasourceRequest request, DatasourceServer.UpdateType extractType, List<TableField> tableFields) throws Exception {
        Map<String, Object> result = (Map<String, Object>) datasourceInvokeManage.invokeMethod(request.getDatasource().getType(), "fetchApiResultField", DatasourceRequest.class, request);
        List<String[]> dataList = (List<String[]>) result.get("dataList");
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        datasourceRequest.setDatasource(coreDatasource);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());

        int inserted = 0;
        int updated = 0;
        List<String> primaryKeys = tableFields.stream()
            .filter(TableField::isPrimaryKey)
            .map(TableField::getName)
            .toList();
        if (DatasourceServer.UpdateType.add_scope.equals(extractType) && !primaryKeys.isEmpty()) {
            try {
                DatasourceDTO engineDs = new DatasourceDTO();
                BeanUtils.copyBean(engineDs, engine);
                DatasourceRequest engineRequest = new DatasourceRequest();
                engineRequest.setDatasource(engineDs);
                engineRequest.setTable(request.getTable());
                Set<String> existingKeys = loadExistingKeys(provider, engineRequest, request.getTable(), primaryKeys);
                for (String[] row : dataList) {
                    String key = buildApiRowKey(row, tableFields, primaryKeys);
                    if (existingKeys.contains(key)) {
                        updated++;
                    } else {
                        inserted++;
                        existingKeys.add(key);
                    }
                }
            } catch (Exception e) {
                LogUtil.warn("count api inserted/updated failed, fallback to inserted count: " + e.getMessage());
                inserted = dataList.size();
                updated = 0;
            }
        } else {
            inserted = dataList.size();
        }

        if (engine.getType().equalsIgnoreCase("StarRocks")) {
            ((StarRocksEngineProvider) engineProvider).streamLoadInsert(request.getTable(), extractType, dataList, tableFields, engine);
            return new int[]{inserted, updated};
        }
        int pageNumber = 1000; //一次插入 1000条
        if (engine.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.oracle.name())) {
            pageNumber = 1;
        }
        int totalPage;
        if (dataList.size() % pageNumber > 0) {
            totalPage = dataList.size() / pageNumber + 1;
        } else {
            totalPage = dataList.size() / pageNumber;
        }
        for (int page = 1; page <= totalPage; page++) {
            datasourceRequest.setQuery(engineProvider.insertSql(DatasourceConfiguration.DatasourceType.API.name(), request.getTable(), extractType, dataList, page, pageNumber, tableFields, engine));
            provider.execDDL(datasourceRequest);
        }
        return new int[]{inserted, updated};
    }

    private String buildApiRowKey(String[] row, List<TableField> tableFields, List<String> primaryKeys) {
        StringJoiner key = new StringJoiner("\u0000");
        for (String primaryKey : primaryKeys) {
            int index = -1;
            for (int i = 0; i < tableFields.size(); i++) {
                if (tableFields.get(i).getName().equals(primaryKey)) {
                    index = i;
                    break;
                }
            }
            String value = index >= 0 && index < row.length ? row[index] : "";
            key.add(value == null ? "" : value);
        }
        return key.toString();
    }

    private int extractExcelData(DatasourceRequest request, DatasourceServer.UpdateType extractType, List<TableField> tableFields) throws Exception {
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        boolean starRocks = engine.getType().equalsIgnoreCase("StarRocks");
        final int pageNumber = engine.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.oracle.name()) ? 1 : 1000;
        final List<Integer> includeColumnIndexes = buildSelectedColumnIndexes(tableFields);
        java.util.concurrent.atomic.AtomicInteger rows = new java.util.concurrent.atomic.AtomicInteger();
        ExcelUtils excelUtils = new ExcelUtils();
        if (starRocks) {
            excelUtils.consumeDataByBatch(request, tableFields.size(), pageNumber, includeColumnIndexes, batch -> {
                rows.addAndGet(batch.size());
                ((StarRocksEngineProvider) engineProvider).streamLoadInsert(request.getTable(), extractType, batch, tableFields, engine);
            });
            return rows.get();
        }
        int queryTimeout = JsonUtil.parseObject(engine.getConfiguration(), DatasourceConfiguration.class).getQueryTimeout();
        try (ConnectionObj connectionObj = provider.getConnection(coreDatasource);
             Statement statement = connectionObj.getConnection().createStatement()) {
            statement.setQueryTimeout(queryTimeout);
            boolean autoCommit = connectionObj.getConnection().getAutoCommit();
            connectionObj.getConnection().setAutoCommit(false);
            try {
                excelUtils.consumeDataByBatch(request, tableFields.size(), pageNumber, includeColumnIndexes, batch -> {
                    rows.addAndGet(batch.size());
                    statement.execute(engineProvider.insertSql(DatasourceConfiguration.DatasourceType.Excel.name(), request.getTable(), extractType, batch, 1, pageNumber, tableFields, engine));
                });
                connectionObj.getConnection().commit();
            } catch (Exception failure) {
                try {
                    connectionObj.getConnection().rollback();
                } catch (Exception rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            } finally {
                try {
                    connectionObj.getConnection().setAutoCommit(autoCommit);
                } catch (Exception ignore) {
                }
            }
        }
        return rows.get();
    }

    private List<Integer> buildSelectedColumnIndexes(List<TableField> tableFields) {
        if (tableFields == null || tableFields.isEmpty()) {
            return null;
        }
        List<Integer> selectedIndexes = new ArrayList<>();
        for (int i = 0; i < tableFields.size(); i++) {
            if (tableFields.get(i).isChecked()) {
                selectedIndexes.add(i);
            }
        }
        // 全选或全不选时走原全量读取路径，保持既有行为。
        if (selectedIndexes.isEmpty() || selectedIndexes.size() == tableFields.size()) {
            return null;
        }
        return selectedIndexes;
    }

    public void replaceEngineTable(String tableName) throws Exception {
        replaceTables(Collections.singletonList(tableName));
    }

    /**
     * 在同一连接事务内批量换表，尽量让多个表的结构切换原子化。
     */
    public void replaceEngineTables(List<String> tableNames) throws Exception {
        switchTables(tableNames, Collections.emptyList());
    }

    /**
     * 在同一连接事务内批量换表并删除旧表，尽量让结构切换与清理原子化。
     */
    public void switchEngineTables(List<String> replacedTables, List<String> dropTables) throws Exception {
        switchTables(replacedTables, dropTables);
    }

    public void restoreEngineTable(String tableName) {
        try {
            CoreDeEngine engine = engineConfigManage.info();
            Provider provider = ProviderFactory.getProvider(engine.getType());
            EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
            String restoreSql = engineProvider.restoreTable(tableName, engine);
            if (StringUtils.isNotEmpty(restoreSql)) {
                DatasourceRequest datasourceRequest = new DatasourceRequest();
                DatasourceDTO coreDatasource = new DatasourceDTO();
                BeanUtils.copyBean(coreDatasource, engine);
                datasourceRequest.setDatasource(coreDatasource);
                for (String sql : restoreSql.split(";")) {
                    if (StringUtils.isNotEmpty(sql)) {
                        datasourceRequest.setQuery(sql);
                        provider.execDDL(datasourceRequest);
                    }
                }
            }
        } catch (Exception e) {
            LogUtil.error("Failed to restore engine table " + tableName, e);
        }
    }

    private void replaceTable(String tableName) throws Exception {
        replaceTables(Collections.singletonList(tableName));
    }

    private void replaceTables(List<String> tableNames) throws Exception {
        switchTables(tableNames, Collections.emptyList());
    }

    private void switchTables(List<String> replacedTables, List<String> dropTables) throws Exception {
        List<String> replaces = replacedTables == null ? Collections.emptyList() : replacedTables;
        List<String> drops = dropTables == null ? Collections.emptyList() : dropTables;
        if (replaces.isEmpty() && drops.isEmpty()) {
            return;
        }
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        try (Connection connection = engineConnection(provider, coreDatasource)) {
            switchTablesInTransaction(connection, engineProvider, replaces, drops, engine);
        }
    }

    /**
     * 在同一连接内批量换表。任一步失败时：
     * <ul>
     *     <li>先执行 JDBC rollback；</li>
     *     <li>若方言的 DDL 支持事务回滚，则回滚成功后不再重复补偿；</li>
     *     <li>否则按逆序执行已记录步骤的 inverse，且补偿失败立即停止，避免盲目改名。</li>
     * </ul>
     * 旧表数据在全部切换提交前只暂存在 tmp_ 表中，提交成功后才延迟清理。
     */
    static void switchTablesInTransaction(Connection connection, EngineProvider engineProvider,
                                          List<String> replacedTables, List<String> dropTables,
                                          CoreDeEngine engine) throws Exception {
        List<String> replaces = replacedTables == null ? Collections.emptyList() : replacedTables;
        List<String> drops = dropTables == null ? Collections.emptyList() : dropTables;
        if (replaces.isEmpty() && drops.isEmpty()) {
            return;
        }
        Deque<EngineProvider.TableSwitchStep> executed = new ArrayDeque<>();
        List<String> switched = new ArrayList<>();
        boolean autoCommit = connection.getAutoCommit();
        try {
            connection.setAutoCommit(false);
            for (String tableName : replaces) {
                List<EngineProvider.TableSwitchStep> steps = engineProvider.switchSteps(tableName, engine);
                if (steps.isEmpty()) {
                    executeSwitchScript(connection, engineProvider.replaceTable(tableName, engine));
                    continue;
                }
                switched.add(tableName);
                for (EngineProvider.TableSwitchStep step : steps) {
                    executeSwitchScript(connection, step.forward());
                    if (StringUtils.isNotEmpty(step.inverse())) {
                        executed.push(step);
                    }
                }
            }
            for (String tableName : drops) {
                executeSwitchScript(connection, engineProvider.dropTable(tableName, engine));
            }
            connection.commit();
        } catch (Exception failure) {
            boolean rolledBack = false;
            try {
                connection.rollback();
                rolledBack = true;
            } catch (Exception rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            if (!rolledBack || !engineProvider.transactionalDdl()) {
                try {
                    compensateSwitchSteps(connection, executed);
                } catch (Exception compensationFailure) {
                    failure.addSuppressed(compensationFailure);
                    LogUtil.error("Failed to compensate table switch steps", compensationFailure);
                }
            }
            throw failure;
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (Exception ignore) {
            }
        }
        // 切换已提交，暂存在 tmp_ 中的旧表数据不再需要；清理失败不影响已提交的切换结果。
        for (String tableName : switched) {
            try {
                executeSwitchScript(connection, engineProvider.dropTable(TableUtils.tmpName(tableName), engine));
            } catch (Exception cleanupFailure) {
                LogUtil.warn("Failed to clean up switched table backup " + TableUtils.tmpName(tableName), cleanupFailure);
            }
        }
    }

    private static void executeSwitchScript(Connection connection, String script) throws Exception {
        if (StringUtils.isBlank(script)) {
            return;
        }
        for (String part : script.split(";")) {
            String sql = part.trim();
            if (StringUtils.isEmpty(sql)) {
                continue;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            }
        }
    }

    private static void compensateSwitchSteps(Connection connection,
                                              Deque<EngineProvider.TableSwitchStep> executed) throws Exception {
        while (!executed.isEmpty()) {
            EngineProvider.TableSwitchStep step = executed.pop();
            if (StringUtils.isBlank(step.inverse())) {
                continue;
            }
            executeSwitchScript(connection, step.inverse());
        }
    }

    /**
     * One fixed engine for every table, import batch and cleanup action in a creation request.
     */
    public static final class CreationEngine {
        private final CoreDeEngine engine;
        private final DatasourceDTO target;
        private final EngineProvider dialect;
        private final Provider provider;
        private final javax.sql.DataSource pool;
        private final int timeout;

        private CreationEngine(CoreDeEngine configuration) throws Exception {
            engine = BeanUtils.copyBean(new CoreDeEngine(), configuration);
            target = BeanUtils.copyBean(new DatasourceDTO(), engine);
            dialect = ProviderUtil.getEngineProvider(engine.getType());
            provider = ProviderFactory.getProvider(engine.getType());
            pool = provider instanceof CalciteProvider calcite
                ? Objects.requireNonNull(calcite.captureCreationEngineDataSource(target), "Engine pool unavailable") : null;
            timeout = JsonUtil.parseObject(engine.getConfiguration(), DatasourceConfiguration.class).getQueryTimeout();
        }

        private ConnectionObj connect() throws Exception {
            if (pool == null) return provider.getConnection(target);
            ConnectionObj connection = new ConnectionObj();
            connection.setConnection(pool.getConnection());
            return connection;
        }

        public void create(String name, List<TableField> fields, DatasourceCreateReceipt receipt) throws Exception {
            String create = dialect.createTableSql(name, fields, engine);
            if (!create.startsWith("CREATE TABLE "))
                throw new IllegalStateException("Unsupported engine CREATE TABLE form");
            if (create.startsWith("CREATE TABLE IF NOT EXISTS ")) {
                create = "CREATE TABLE " + create.substring("CREATE TABLE IF NOT EXISTS ".length());
            }
            String drop = dialect.dropTable(name, engine);
            try (ConnectionObj connection = connect(); Statement ddl = connection.getConnection().createStatement()) {
                ddl.setQueryTimeout(timeout);
                try {
                    ddl.execute(create);
                } catch (java.sql.SQLException e) {
                    if (StringUtils.containsIgnoreCase(e.getMessage(), "row size too large")) {
                        throw DEException.getException("文本内容超出最大支持范围： " + name);
                    }
                    throw e;
                }
                receipt.record(() -> {
                    try (ConnectionObj cleanup = connect(); Statement statement = cleanup.getConnection().createStatement()) {
                        statement.setQueryTimeout(timeout);
                        statement.execute(drop);
                    }
                });
            }
        }
    }

    public CreationEngine captureCreationEngine() throws Exception {
        return new CreationEngine(engineConfigManage.info());
    }

    /**
     * An owned, empty table can be filled directly. The shared update path keeps its staging/swap logic.
     */
    public void importCreatedExcelTable(DatasourceRequest request, List<TableField> fields, CreationEngine created) throws Exception {
        CoreDeEngine engine = created.engine;
        EngineProvider dialect = created.dialect;
        boolean starRocks = engine.getType().equalsIgnoreCase("StarRocks");
        int pageSize = engine.getType().equalsIgnoreCase("oracle") ? 1 : 1000;
        CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(request.getDatasource().getId(), null,
            request.getTable(), CRON.toString());
        int[] inserted = {0};
        try {
            var indexes = buildSelectedColumnIndexes(fields);
            var excel = new ExcelUtils();
            var append = DatasourceServer.UpdateType.add_scope;
            if (starRocks) {
                excel.consumeDataByBatch(request, fields.size(), pageSize, indexes, batch -> {
                    ((StarRocksEngineProvider) dialect).streamLoadInsert(request.getTable(), append, batch, fields, engine);
                    inserted[0] += batch.size();
                });
            } else {
                try (ConnectionObj connection = created.connect(); Statement statement = connection.getConnection().createStatement()) {
                    statement.setQueryTimeout(created.timeout);
                    boolean autoCommit = connection.getConnection().getAutoCommit();
                    connection.getConnection().setAutoCommit(false);
                    try {
                        excel.consumeDataByBatch(request, fields.size(), pageSize, indexes, batch -> {
                            statement.execute(dialect.insertSql("Excel", request.getTable(), append, batch, 1, pageSize, fields, engine));
                            inserted[0] += batch.size();
                        });
                        connection.getConnection().commit();
                    } catch (Exception failure) {
                        inserted[0] = 0;
                        try {
                            connection.getConnection().rollback();
                        } catch (Exception rollbackFailure) {
                            failure.addSuppressed(rollbackFailure);
                        }
                        if ("Excel".equalsIgnoreCase(request.getDatasource().getType())
                            && fields.stream().anyMatch(field -> field.isChecked() && field.isPrimaryKey())
                            && isDuplicateImportKey(failure, engine.getType())) {
                            throw DEException.of(ErrorCategory.VALIDATION, "i18n_excel_duplicate_primary_key").causedBy(failure);
                        }
                        throw failure;
                    } finally {
                        try {
                            connection.getConnection().setAutoCommit(autoCommit);
                        } catch (Exception ignore) {
                        }
                    }
                }
            }
            log.setTaskStatus(TaskStatus.Completed.toString());
            log.setInsertedRows(inserted[0]);
            log.setUpdatedRows(0);
            log.setSkippedRows(0);
        } catch (Exception failure) {
            log.setTaskStatus(TaskStatus.Error.toString());
            log.setInsertedRows(inserted[0]);
            log.setUpdatedRows(0);
            log.setSkippedRows(0);
            log.setInfo(log.getInfo() + "Failed to sync datatable: " + request.getTable() + "," + failure.getMessage());
            throw failure;
        } finally {
            log.setEndTime(System.currentTimeMillis());
            datasourceTaskServer.saveLog(log);
        }
    }

    private static boolean isDuplicateImportKey(Throwable failure, String engineType) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Throwable> pending = new ArrayDeque<>();
        pending.add(failure);
        while (!pending.isEmpty()) {
            Throwable current = pending.removeFirst();
            if (!visited.add(current)) continue;
            if (current instanceof java.sql.SQLException sql) {
                if (("h2".equalsIgnoreCase(engineType) || "pg".equalsIgnoreCase(engineType))
                    && "23505".equals(sql.getSQLState())) return true;
                if (Set.of("mysql", "mariadb", "TiDB", "doris").contains(engineType)
                    && sql.getErrorCode() == 1062 && "23000".equals(sql.getSQLState())) return true;
                if (sql.getNextException() != null) pending.add(sql.getNextException());
            }
            if (current.getCause() != null) pending.add(current.getCause());
        }
        return false;
    }

    public void createEngineTable(String tableName, List<TableField> tableFields) throws Exception {
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        datasourceRequest.setDatasource(coreDatasource);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        datasourceRequest.setQuery(engineProvider.createTableSql(tableName, tableFields, engine));
        LogUtil.debug(datasourceRequest.getQuery());
        if (engineProvider.needCheckExistTable()) {
            if (!provider.getTables(datasourceRequest).stream().map(DatasetTableDTO::getTableName).collect(Collectors.toList()).contains(tableName)) {
                provider.execDDL(datasourceRequest);
            }
        } else {
            provider.execDDL(datasourceRequest);
        }

    }

    public void dropEngineTable(String tableName) throws Exception {
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        datasourceRequest.setDatasource(coreDatasource);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        datasourceRequest.setQuery(engineProvider.dropTable(tableName, engine));
        if (engineProvider.needCheckExistTable()) {
            if (provider.getTables(datasourceRequest).stream().map(DatasetTableDTO::getTableName).collect(Collectors.toList()).contains(tableName)) {
                provider.execDDL(datasourceRequest);
            }
        } else {
            provider.execDDL(datasourceRequest);
        }
    }

    public void addScheduleForCreate(CoreDatasourceTask task) {
        datasourceTaskServer.markSchedulePending(task.getId());
        try {
            JobKey job = new JobKey(task.getId().toString(), task.getDsId().toString());
            TriggerKey trigger = new TriggerKey(job.getName(), job.getGroup());
            var data = scheduleManager.getDefaultJobDataMap(job.getGroup(), task.getCron(), job.getName(), task.getUpdateType());
            boolean immediate = StringUtils.equalsIgnoreCase(task.getSyncRate(), DatasourceTaskServer.ScheduleType.RIGHTNOW.toString());
            Date start = task.getStartTime() == null ? new Date() : new Date(task.getStartTime());
            Date end = task.getEndTime() == null || task.getEndTime() == 0 ? null : new Date(task.getEndTime());
            if (!immediate && end != null && start.after(end)) {
                throw DEException.of(ErrorCategory.VALIDATION, "i18n_sync_start_after_end");
            }
            if (immediate) {
                scheduleManager.addSingleJob(job, trigger, ExtractDataJob.class, start, data);
            } else {
                if (end != null && end.before(new Date())) {
                    datasourceTaskServer.markScheduleRegistered(task.getId());
                    return;
                }
                scheduleManager.addCronJob(job, trigger, ExtractDataJob.class, task.getCron(), start, end, data);
            }
            datasourceTaskServer.markScheduleRegistered(task.getId());
        } catch (Exception e) {
            datasourceTaskServer.markScheduleFailed(task.getId(), e.getMessage());
            throw e;
        }
    }

    public void recoverPendingSchedules() {
        for (CoreDatasourceTask task : datasourceTaskServer.pendingScheduleTasks()) {
            try {
                JobKey job = new JobKey(task.getId().toString(), task.getDsId().toString());
                TriggerKey trigger = new TriggerKey(job.getName(), job.getGroup());
                Trigger existing = scheduleManager.readTrigger(trigger);
                if (existing != null && scheduleMatches(task, existing)) {
                    datasourceTaskServer.markScheduleRegistered(task.getId());
                    continue;
                }
                CoreDatasource datasource = coreDatasourceRepository.findById(task.getDsId()).orElse(null);
                if (datasource == null) {
                    continue;
                }
                addSchedule(task);
            } catch (Exception e) {
                LogUtil.error("Failed to recover schedule for task " + task.getId(), e);
            }
        }
    }

    private boolean scheduleMatches(CoreDatasourceTask task, Trigger trigger) {
        boolean immediate = StringUtils.equalsIgnoreCase(task.getSyncRate(),
            DatasourceTaskServer.ScheduleType.RIGHTNOW.toString());
        if (immediate) {
            return trigger instanceof SimpleTrigger;
        }
        if (!(trigger instanceof CronTrigger cron)) {
            return false;
        }
        if (!StringUtils.equals(task.getCron(), cron.getCronExpression())) {
            return false;
        }
        Date start = task.getStartTime() == null ? null : new Date(task.getStartTime());
        if (!Objects.equals(cron.getStartTime(), start)) {
            return false;
        }
        Date end = task.getEndTime() == null || task.getEndTime() == 0 ? null : new Date(task.getEndTime());
        return Objects.equals(cron.getEndTime(), end);
    }

    public void addSchedule(CoreDatasourceTask datasourceTask) throws DEException {
        addSchedule(datasourceTask, null);
    }

    public void addSchedule(CoreDatasourceTask datasourceTask, DatasourceSaveOrchestrator.EditExecution edit) throws DEException {
        datasourceTaskServer.markSchedulePending(datasourceTask.getId());
        var job = new JobKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString());
        var trigger = new TriggerKey(job.getName(), job.getGroup());
        var data = scheduleManager.getDefaultJobDataMap(job.getGroup(), datasourceTask.getCron(), job.getName(),
            datasourceTask.getUpdateType());
        boolean immediate = StringUtils.equalsIgnoreCase(datasourceTask.getSyncRate(),
            DatasourceTaskServer.ScheduleType.RIGHTNOW.toString());
        Long end = datasourceTask.getEndTime();
        Date endTime = end == null || end == 0 ? null : new Date(end);
        if (!immediate && endTime != null && endTime.before(new Date())) {
            if (edit == null) {
                deleteSchedule(datasourceTask);
                datasourceTaskServer.markScheduleRegistered(datasourceTask.getId());
            } else {
                var previous = scheduleManager.readTrigger(trigger);
                if (previous != null) edit.afterCommit(() -> scheduleManager.removeUnchangedTrigger(previous));
            }
            return;
        }
        var start = new Date(datasourceTask.getStartTime() == null ? System.currentTimeMillis() : datasourceTask.getStartTime());
        if (!immediate && endTime != null && start.after(endTime)) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_sync_start_after_end");
        }
        var triggerData = new JobDataMap();
        Runnable publish = immediate
            ? () -> scheduleManager.addOrUpdateSingleJob(job, trigger, ExtractDataJob.class, start, data, triggerData)
            : () -> scheduleManager.addOrUpdateCronJob(job, trigger, ExtractDataJob.class, datasourceTask.getCron(),
            start, endTime, data, triggerData);
        Runnable publishWithState = () -> {
            try {
                publish.run();
                datasourceTaskServer.markScheduleRegistered(datasourceTask.getId());
            } catch (Exception e) {
                datasourceTaskServer.markScheduleFailed(datasourceTask.getId(), e.getMessage());
                throw e;
            }
        };
        if (edit != null) {
            String marker = edit.id().toString();
            var previous = scheduleManager.readTrigger(trigger);
            triggerData.put(ExtractDataJob.UPDATE_EXECUTION_ID, marker);
            if (previous != null) {
                // A replaced trigger can expire before rollback is resolved. Keep the old schedule
                // in place until commit, while still checking the new cron before external tables change.
                if (!immediate && ScheduleManager.getNTimeByCron(datasourceTask.getCron(), start) == null) {
                    throw DEException.of(ErrorCategory.VALIDATION, "I18N_CRON_ERROR");
                }
                var expectedTask = TaskSchedule.of(datasourceTask);
                edit.afterCommit(() -> {
                    var current = datasourceTaskServer.selectById(expectedTask.id());
                    if (current != null && expectedTask.equals(TaskSchedule.of(current))) publishWithState.run();
                });
                return;
            }
            edit.afterRollback(() -> scheduleManager.removeUncommittedEditTrigger(trigger, marker));
        }
        publishWithState.run();
    }

    public void retireScheduleAfterEdit(CoreDatasourceTask task, DatasourceSaveOrchestrator.EditExecution edit) {
        var key = new TriggerKey(task.getId().toString(), task.getDsId().toString());
        var previous = scheduleManager.readTrigger(key);
        if (previous != null) edit.retireAfterCommit(() -> scheduleManager.removeUnchangedTrigger(previous));
    }

    private record TaskSchedule(Long id, Long datasourceId, String rate, String expression, Long start, Long end,
                                String updateType) {
        private static TaskSchedule of(CoreDatasourceTask task) {
            return new TaskSchedule(task.getId(), task.getDsId(), task.getSyncRate(), task.getCron(), task.getStartTime(),
                task.getEndTime(), task.getUpdateType());
        }
    }

    public void deleteSchedule(CoreDatasourceTask datasourceTask) {
        scheduleManager.removeJob(new JobKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()), new TriggerKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()));
    }

    public void fireNow(CoreDatasourceTask datasourceTask) throws Exception {
        scheduleManager.fireNow(datasourceTask.getId().toString(), datasourceTask.getDsId().toString());
    }

    private DatasourceDTO transDTO(CoreDatasource record) {
        DatasourceDTO datasourceDTO = new DatasourceDTO();
        BeanUtils.copyBean(datasourceDTO, record);
        return datasourceDTO;
    }
}
