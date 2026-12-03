package io.dataease.datasource.manage;

import io.dataease.commons.constants.TaskStatus;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.provider.*;
import io.dataease.datasource.strategy.DatasourceCreateReceipt;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exportCenter.manage.ExportNodeIdentity;
import io.dataease.extensions.datasource.dto.ConnectionObj;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.job.schedule.ExtractDataJob;
import io.dataease.job.schedule.ScheduleManager;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.LogUtil;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.quartz.JobExecutionContext;
import org.quartz.JobDataMap;
import org.quartz.JobKey;
import org.quartz.TriggerKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.Statement;
import java.util.*;
import java.util.stream.Collectors;

import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.CRON;
import static io.dataease.datasource.server.DatasourceTaskServer.ScheduleType.MANUAL;

@Component
public class DatasourceSyncManage {

    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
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
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Begin to sync datatable: " + datasourceRequest.getTable());
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                extractExcelData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n End to sync datatable: " + datasourceRequest.getTable());
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setTaskStatus(TaskStatus.Error.toString());
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                if (e.getMessage().contains("Duplicate entry")) {
                    DEException.throwException("不能追加主键相同的数据, " + e.getMessage());
                } else {
                    DEException.throwException(e);
                }

            } finally {
                datasourceTaskServer.saveLog(datasetTableTaskLog);
            }
        }
    }


    public void extractData(Long datasourceId, Long taskId, JobExecutionContext context) {
        LicenseUtil.validate();
        CoreDatasource coreDatasource = coreDatasourceRepository.findById(datasourceId).orElse(null);
        if (coreDatasource == null) {
            LogUtil.error("Can not find datasource: " + datasourceId);
            return;
        }
        CoreDatasourceTask coreDatasourceTask = datasourceTaskServer.selectById(taskId);
        if (coreDatasourceTask == null) {
            return;
        }
        datasourceTaskServer.checkTaskIsStopped(coreDatasourceTask);
        if (StringUtils.isNotEmpty(coreDatasourceTask.getTaskStatus()) && (coreDatasourceTask.getTaskStatus().equalsIgnoreCase(TaskStatus.Stopped.name()) || coreDatasourceTask.getTaskStatus().equalsIgnoreCase(TaskStatus.Suspend.name()))) {
            LogUtil.info("Skip synchronization task: {} ,due to task status is {}", coreDatasourceTask.getId(), coreDatasourceTask.getTaskStatus());
            return;
        }

        if (datasourceTaskServer.existUnderExecutionTask(datasourceId, coreDatasourceTask.getId())) {
            LogUtil.info("Skip synchronization task for datasource due to exist others, datasource ID : " + datasourceId);
            return;
        }
        try {
            DatasourceServer.UpdateType updateType = DatasourceServer.UpdateType.valueOf(coreDatasourceTask.getUpdateType());
            if (context != null) {
                coreDatasourceRepository.updateQrtzInstanceById(exportNodeIdentity.currentInstanceId(), datasourceId);
            }
            if (coreDatasource.getType().equalsIgnoreCase("ExcelRemote")) {
                extractedExcelData(taskId, coreDatasource, updateType, coreDatasourceTask.getSyncRate());
            } else {
                extractedData(taskId, coreDatasource, updateType, coreDatasourceTask.getSyncRate());
            }
        } catch (Exception e) {
            LogUtil.error(e);
        } finally {
            datasourceTaskServer.updateTaskStatus(coreDatasourceTask);
            coreDatasourceRepository.updateTaskStatusByIds(Arrays.asList(datasourceId), TaskStatus.WaitingForExecution.name());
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
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Begin to sync datatable: " + datasourceRequest.getTable());
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                extractApiData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n End to sync datatable: " + datasourceRequest.getTable());
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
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
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Begin to sync datatable: " + datasourceRequest.getTable());
                createEngineTable(datasourceRequest.getTable(), tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                }
                extractExcelData(datasourceRequest, updateType, tableFields);
                if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                    replaceTable(datasourceRequest.getTable());
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n End to sync datatable: " + datasourceRequest.getTable());
                datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.toString());
                datasetTableTaskLog.setEndTime(System.currentTimeMillis());
            } catch (Exception e) {
                try {
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                    }
                } catch (Exception ignore) {
                }
                datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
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
                    datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Begin to sync datatable: " + datasourceRequest.getTable());
                    createEngineTable(datasourceRequest.getTable(), tableFields);
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        createEngineTable(TableUtils.tmpName(datasourceRequest.getTable()), tableFields);
                    }
                    extractApiData(datasourceRequest, updateType, tableFields);
                    if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                        replaceTable(datasourceRequest.getTable());
                    }
                    datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n End to sync datatable: " + datasourceRequest.getTable());
                    datasetTableTaskLog.setTaskStatus(TaskStatus.Completed.name());
                    datasetTableTaskLog.setEndTime(System.currentTimeMillis());
                } catch (Exception e) {
                    try {
                        if (updateType.equals(DatasourceServer.UpdateType.all_scope)) {
                            dropEngineTable(TableUtils.tmpName(datasourceRequest.getTable()));
                        }
                    } catch (Exception ignore) {
                    }
                    datasetTableTaskLog.setInfo(datasetTableTaskLog.getInfo() + "/n Failed to sync datatable: " + datasourceRequest.getTable() + ", " + e.getMessage());
                    datasetTableTaskLog.setTaskStatus(TaskStatus.Error.name());
                    datasetTableTaskLog.setEndTime(System.currentTimeMillis());
                } finally {
                    datasourceTaskServer.saveLog(datasetTableTaskLog);
                }
            }
        }
    }

    private void extractApiData(DatasourceRequest request, DatasourceServer.UpdateType extractType, List<TableField> tableFields) throws Exception {
        Map<String, Object> result = (Map<String, Object>) datasourceInvokeManage.invokeMethod(request.getDatasource().getType(), "fetchApiResultField", DatasourceRequest.class, request);
        List<String[]> dataList = (List<String[]>) result.get("dataList");
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        datasourceRequest.setDatasource(coreDatasource);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        if (engine.getType().equalsIgnoreCase("StarRocks")) {
            ((StarRocksEngineProvider) engineProvider).streamLoadInsert(request.getTable(), extractType, dataList, tableFields, engine);
            return;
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
    }

    private void extractExcelData(DatasourceRequest request, DatasourceServer.UpdateType extractType, List<TableField> tableFields) throws Exception {
        CoreDeEngine engine = engineConfigManage.info();
        Provider provider = ProviderFactory.getProvider(engine.getType());
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        DatasourceDTO coreDatasource = new DatasourceDTO();
        BeanUtils.copyBean(coreDatasource, engine);
        datasourceRequest.setDatasource(coreDatasource);
        EngineProvider engineProvider = ProviderUtil.getEngineProvider(engine.getType());
        boolean starRocks = engine.getType().equalsIgnoreCase("StarRocks");
        final int pageNumber = engine.getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.oracle.name()) ? 1 : 1000;
        final List<Integer> includeColumnIndexes = buildSelectedColumnIndexes(tableFields);
        ExcelUtils excelUtils = new ExcelUtils();
        excelUtils.consumeDataByBatch(request, tableFields.size(), pageNumber, includeColumnIndexes, batch -> {
            if (starRocks) {
                ((StarRocksEngineProvider) engineProvider).streamLoadInsert(request.getTable(), extractType, batch, tableFields, engine);
                return;
            }
            datasourceRequest.setQuery(engineProvider.insertSql(DatasourceConfiguration.DatasourceType.Excel.name(), request.getTable(), extractType, batch, 1, pageNumber, tableFields, engine));
            LogUtil.debug(datasourceRequest.getQuery());
            provider.execDDL(datasourceRequest);
        });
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

    /** 在同一连接事务内批量换表，尽量让多个表的结构切换原子化。 */
    public void replaceEngineTables(List<String> tableNames) throws Exception {
        switchTables(tableNames, Collections.emptyList());
    }

    /** 在同一连接事务内批量换表并删除旧表，尽量让结构切换与清理原子化。 */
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
        try (ConnectionObj conObj = provider.getConnection(coreDatasource)) {
            Connection connection = conObj.getConnection();
            boolean autoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                for (String tableName : replaces) {
                    for (String sql : engineProvider.replaceTable(tableName, engine).split(";")) {
                        if (StringUtils.isNotEmpty(sql)) {
                            try (Statement statement = connection.createStatement()) {
                                statement.execute(sql);
                            }
                        }
                    }
                }
                for (String tableName : drops) {
                    for (String sql : engineProvider.dropTable(tableName, engine).split(";")) {
                        if (StringUtils.isNotEmpty(sql)) {
                            try (Statement statement = connection.createStatement()) {
                                statement.execute(sql);
                            }
                        }
                    }
                }
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            } finally {
                try {
                    connection.setAutoCommit(autoCommit);
                } catch (Exception ignore) {
                }
            }
        }
    }

    /** One fixed engine for every table, import batch and cleanup action in a creation request. */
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
            if (!create.startsWith("CREATE TABLE ")) throw new IllegalStateException("Unsupported engine CREATE TABLE form");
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

    /** An owned, empty table can be filled directly. The shared update path keeps its staging/swap logic. */
    public void importCreatedExcelTable(DatasourceRequest request, List<TableField> fields, CreationEngine created) throws Exception {
        CoreDeEngine engine = created.engine;
        EngineProvider dialect = created.dialect;
        boolean starRocks = engine.getType().equalsIgnoreCase("StarRocks");
        int pageSize = engine.getType().equalsIgnoreCase("oracle") ? 1 : 1000;
        CoreDatasourceTaskLog log = datasourceTaskServer.initTaskLog(request.getDatasource().getId(), null,
                request.getTable(), CRON.toString());
        try {
            var indexes = buildSelectedColumnIndexes(fields);
            var excel = new ExcelUtils();
            var append = DatasourceServer.UpdateType.add_scope;
            if (starRocks) {
                excel.consumeDataByBatch(request, fields.size(), pageSize, indexes, batch ->
                        ((StarRocksEngineProvider) dialect).streamLoadInsert(request.getTable(), append, batch, fields, engine));
            } else {
                try (ConnectionObj connection = created.connect(); Statement statement = connection.getConnection().createStatement()) {
                    statement.setQueryTimeout(created.timeout);
                    try {
                        excel.consumeDataByBatch(request, fields.size(), pageSize, indexes, batch ->
                                statement.execute(dialect.insertSql("Excel", request.getTable(), append, batch, 1, pageSize, fields, engine)));
                    } catch (Exception failure) {
                        if ("Excel".equalsIgnoreCase(request.getDatasource().getType())
                                && fields.stream().anyMatch(field -> field.isChecked() && field.isPrimaryKey())
                                && isDuplicateImportKey(failure, engine.getType())) {
                            throw DEException.of(ErrorCategory.VALIDATION, "i18n_excel_duplicate_primary_key").causedBy(failure);
                        }
                        throw failure;
                    }
                }
            }
            log.setTaskStatus(TaskStatus.Completed.toString());
        } catch (Exception failure) {
            log.setTaskStatus(TaskStatus.Error.toString());
            log.setInfo(log.getInfo() + "/n Failed to sync datatable: " + request.getTable());
            throw failure;
        } finally {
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

    public void addScheduleForCreate(CoreDatasourceTask task, DatasourceCreateReceipt receipt) {
        JobKey job = new JobKey(task.getId().toString(), task.getDsId().toString());
        TriggerKey trigger = new TriggerKey(job.getName(), job.getGroup());
        var data = scheduleManager.getDefaultJobDataMap(job.getGroup(), task.getCron(), job.getName(), task.getUpdateType());
        Date start = new Date(task.getStartTime());
        if (StringUtils.equalsIgnoreCase(task.getSyncRate(), DatasourceTaskServer.ScheduleType.RIGHTNOW.toString())) {
            scheduleManager.addSingleJob(job, trigger, ExtractDataJob.class, start, data);
        } else {
            Date end = task.getEndTime() == null || task.getEndTime() == 0 ? null : new Date(task.getEndTime());
            if (end != null && end.before(new Date())) return;
            scheduleManager.addCronJob(job, trigger, ExtractDataJob.class, task.getCron(), start, end, data);
        }
        receipt.record(() -> scheduleManager.removeJob(job, trigger));
    }

    public void addSchedule(CoreDatasourceTask datasourceTask) throws DEException {
        addSchedule(datasourceTask, null);
    }

    public void addSchedule(CoreDatasourceTask datasourceTask, DatasourceSaveOrchestrator.EditExecution edit) throws DEException {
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
            } else {
                var previous = scheduleManager.readTrigger(trigger);
                if (previous != null) edit.afterCommit(() -> scheduleManager.removeUnchangedTrigger(previous));
            }
            return;
        }
        var start = new Date(datasourceTask.getStartTime());
        var triggerData = new JobDataMap();
        Runnable publish = immediate
                ? () -> scheduleManager.addOrUpdateSingleJob(job, trigger, ExtractDataJob.class, start, data, triggerData)
                : () -> scheduleManager.addOrUpdateCronJob(job, trigger, ExtractDataJob.class, datasourceTask.getCron(),
                        start, endTime, data, triggerData);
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
                    if (current != null && expectedTask.equals(TaskSchedule.of(current))) publish.run();
                });
                return;
            }
            edit.afterRollback(() -> scheduleManager.removeUncommittedEditTrigger(trigger, marker));
        }
        publish.run();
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
