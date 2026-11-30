package io.dataease.datasource.manage;

import io.dataease.commons.constants.TaskStatus;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.provider.*;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.exception.DEException;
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
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.quartz.JobExecutionContext;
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

    public void addSchedule(CoreDatasourceTask datasourceTask) throws DEException {
        if (StringUtils.equalsIgnoreCase(datasourceTask.getSyncRate(), DatasourceTaskServer.ScheduleType.RIGHTNOW.toString())) {
            scheduleManager.addOrUpdateSingleJob(new JobKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()), new TriggerKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()), ExtractDataJob.class, new Date(datasourceTask.getStartTime()), scheduleManager.getDefaultJobDataMap(datasourceTask.getDsId().toString(), datasourceTask.getCron(), datasourceTask.getId().toString(), datasourceTask.getUpdateType()));
        } else {
            Date endTime;
            if (datasourceTask.getEndTime() == null || datasourceTask.getEndTime() == 0) {
                endTime = null;
            } else {
                endTime = new Date(datasourceTask.getEndTime());
                if (endTime.before(new Date())) {
                    deleteSchedule(datasourceTask);
                    return;
                }
            }

            scheduleManager.addOrUpdateCronJob(new JobKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()), new TriggerKey(datasourceTask.getId().toString(), datasourceTask.getDsId().toString()), ExtractDataJob.class, datasourceTask.getCron(), new Date(datasourceTask.getStartTime()), endTime, scheduleManager.getDefaultJobDataMap(datasourceTask.getDsId().toString(), datasourceTask.getCron(), datasourceTask.getId().toString(), datasourceTask.getUpdateType()));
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
