package io.dataease.datasource.strategy;

import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.utils.TableUtils;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 远程 Excel 策略：建表 + 调度 upsert 幂等。
 */
@Component
public class ExcelRemoteWriteStrategy implements DatasourceWriteStrategy {

    @Resource
    private DatasourceSyncManage datasourceSyncManage;
    @Resource
    private DatasourceTaskServer datasourceTaskServer;
    @Resource
    private DatasourceSaveOrchestrator orchestrator;

    @Override
    public boolean supports(String type) {
        return type.contains(DatasourceConfiguration.DatasourceType.ExcelRemote.name());
    }

    @Override
    public void executeCreate(DatasourceDTO dto, CoreDatasource coreDatasource, Long executionId, DatasourceCreateReceipt receipt) throws Exception {
        DatasourceRequest request = new DatasourceRequest();
        request.setDatasource(dto);
        List<DatasetTableDTO> tables = ExcelUtils.getTables(request);
        if (!tables.isEmpty()) {
            var engine = datasourceSyncManage.captureCreationEngine();
            for (DatasetTableDTO table : tables) {
                request.setTable(table.getTableName());
                List<TableField> fields = ExcelUtils.getTableFields(request);
                engine.create(table.getTableName(), fields, receipt);
            }
        }
        CoreDatasourceTask task = buildTask(dto, coreDatasource);
        datasourceTaskServer.insertForCreate(task);
        Long taskId = task.getId();
        Long datasourceId = task.getDsId();
        receipt.record(() -> datasourceTaskServer.deleteCreatedTask(taskId, datasourceId));
        boolean immediate = StringUtils.equalsIgnoreCase(task.getSyncRate(),
                DatasourceTaskServer.ScheduleType.RIGHTNOW.toString());
        if (!immediate) {
            datasourceSyncManage.addScheduleForCreate(task, receipt);
        }
        orchestrator.mark(executionId, "SCHEDULE", DatasourceSaveOrchestrator.STATUS_PENDING, null);
    }

    @Override
    public void executeUpdate(DatasourceDTO dto, DatasourceDTO sourceData, CoreDatasource requestDatasource,
                              DatasourceSaveOrchestrator.EditExecution execution) throws Exception {
        Long executionId = execution.id();
        DatasourceRequest sourceTableRequest = new DatasourceRequest();
        sourceTableRequest.setDatasource(sourceData);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDatasource(dto);

        List<DatasetTableDTO> sourceTableDTOs = ExcelUtils.getTables(sourceTableRequest);
        List<String> sourceTables = sourceTableDTOs.stream().map(DatasetTableDTO::getTableName).toList();
        List<DatasetTableDTO> datasetTableDTOS = ExcelUtils.getTables(datasourceRequest);
        List<String> tables = datasetTableDTOS.stream().map(DatasetTableDTO::getTableName).collect(java.util.stream.Collectors.toList());

        List<String> toCreateTables = new ArrayList<>(tables.stream().filter(table -> !sourceTables.contains(table)).toList());
        List<String> toDeleteTables = new ArrayList<>(sourceTables.stream().filter(table -> !tables.contains(table)).toList());
        for (String table : tables) {
            for (String sourceTable : sourceTables) {
                if (table.equals(sourceTable)) {
                    datasourceRequest.setTable(table);
                    List<TableField> tableFieldList = ExcelUtils.getTableFields(datasourceRequest);
                    List<String> tableFields = tableFieldList.stream().map(TableField::getName).sorted().collect(java.util.stream.Collectors.toList());
                    sourceTableRequest.setTable(sourceTable);
                    List<TableField> sourceTableFieldList = ExcelUtils.getTableFields(sourceTableRequest);
                    List<String> sourceTableFields = sourceTableFieldList.stream().map(TableField::getName).sorted().collect(java.util.stream.Collectors.toList());
                    if (!String.join(",", tableFields).equals(String.join(",", sourceTableFields))) {
                        toDeleteTables.add(table);
                        toCreateTables.add(table);
                    }
                }
            }
        }

        List<String> replacedTables = toCreateTables.stream().filter(toDeleteTables::contains).collect(java.util.stream.Collectors.toList());
        List<String> newTables = toCreateTables.stream().filter(table -> !replacedTables.contains(table)).collect(java.util.stream.Collectors.toList());
        List<String> preparedNewTables = new ArrayList<>();
        List<String> preparedTmpTables = new ArrayList<>();
        CoreDatasourceTask oldTask = datasourceTaskServer.selectByDSId(dto.getId());
        boolean tablesSwitched = false;

        try {
            // 1. 先准备新增表；任何一步失败都未动旧表。
            for (String toCreateTable : newTables) {
                datasourceRequest.setTable(toCreateTable);
                try {
                    datasourceSyncManage.createEngineTable(toCreateTable, ExcelUtils.getTableFields(datasourceRequest));
                    preparedNewTables.add(toCreateTable);
                } catch (Exception e) {
                    String message = "Failed to create table " + toCreateTable + ", " + e.getMessage();
                    throw DatasourceSaveOrchestrator.EditFailure.tableCreate(message);
                }
            }

            // 2. 结构变化表先建临时表，全部就绪后再切换，旧表在切换前保持可用。
            for (String replacedTable : replacedTables) {
                String tmpTable = TableUtils.tmpName(replacedTable);
                datasourceRequest.setTable(replacedTable);
                try {
                    datasourceSyncManage.createEngineTable(tmpTable, ExcelUtils.getTableFields(datasourceRequest));
                    preparedTmpTables.add(tmpTable);
                } catch (Exception e) {
                    String message = "Failed to create table " + replacedTable + ", " + e.getMessage();
                    throw DatasourceSaveOrchestrator.EditFailure.tableCreate(message);
                }
            }

            // 3. 先准备任务与调度。任务和配置一起提交，调度由事务结果决定。
            CoreDatasourceTask newTask = buildTask(dto, requestDatasource);
            datasourceTaskServer.update(newTask);
            datasourceSyncManage.addSchedule(newTask, execution);

            // 4. 切换：批量 replace 结构变化表并删除纯删除表（同一事务，尽量原子化）。
            List<String> pureDeleteTables = toDeleteTables.stream()
                    .filter(table -> !replacedTables.contains(table))
                    .collect(java.util.stream.Collectors.toList());
            datasourceSyncManage.switchEngineTables(replacedTables, pureDeleteTables);
            tablesSwitched = true;

            if (oldTask != null && oldTask.getId() != null && !oldTask.getId().equals(newTask.getId())) {
                datasourceSyncManage.retireScheduleAfterEdit(oldTask, execution);
            }
            orchestrator.mark(executionId, "SCHEDULE", DatasourceSaveOrchestrator.STATUS_PENDING, null);
        } catch (Exception e) {
            // 清理本次新建但尚未切换的资源。
            for (String tmpTable : preparedTmpTables) {
                try {
                    datasourceSyncManage.dropEngineTable(tmpTable);
                } catch (Exception ignore) {
                }
            }
            for (String preparedNewTable : preparedNewTables) {
                try {
                    datasourceSyncManage.dropEngineTable(preparedNewTable);
                } catch (Exception ignore) {
                }
            }
            // 表切换前失败时尝试恢复旧表。
            if (!tablesSwitched) {
                for (String replacedTable : replacedTables) {
                    try {
                        datasourceSyncManage.restoreEngineTable(replacedTable);
                    } catch (Exception ignore) {
                    }
                }
            }
            throw e;
        }
    }

    private CoreDatasourceTask buildTask(DatasourceDTO dto, CoreDatasource coreDatasource) {
        CoreDatasourceTask coreDatasourceTask = new CoreDatasourceTask();
        BeanUtils.copyBean(coreDatasourceTask, dto.getSyncSetting());
        coreDatasourceTask.setName(coreDatasource.getName() + "-task");
        coreDatasourceTask.setDsId(coreDatasource.getId());
        if (StringUtils.equalsIgnoreCase(coreDatasourceTask.getSyncRate(), DatasourceTaskServer.ScheduleType.RIGHTNOW.toString())) {
            coreDatasourceTask.setStartTime(System.currentTimeMillis() + 2 * 1000);
            coreDatasourceTask.setCron(null);
        } else {
            if (coreDatasourceTask.getStartTime() == null) {
                coreDatasourceTask.setStartTime(System.currentTimeMillis() - 20 * 1000);
            }
        }
        coreDatasourceTask.setTaskStatus("WaitingForExecution");
        return coreDatasourceTask;
    }
}
