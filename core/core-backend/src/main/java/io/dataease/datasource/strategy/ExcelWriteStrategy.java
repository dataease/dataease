package io.dataease.datasource.strategy;

import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.CommonThreadPool;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Excel 策略：建表与导入幂等，replace 全量导入后 mergeSheets，add_scope 追加导入后 mergeSheets。
 */
@Component
public class ExcelWriteStrategy implements DatasourceWriteStrategy {

    private static final Integer REPLACE = 0;

    @Resource
    private DatasourceSyncManage datasourceSyncManage;
    @Resource
    private DatasourceSaveOrchestrator orchestrator;
    @Resource
    private CommonThreadPool commonThreadPool;

    private record TableImport(String tableName, List<TableField> fields) {
    }

    @Override
    public boolean supports(String type) {
        return DatasourceConfiguration.DatasourceType.Excel.name().equals(type);
    }

    @Override
    public void executeCreate(DatasourceDTO dto, CoreDatasource coreDatasource, Long executionId, DatasourceCreateReceipt receipt) throws Exception {
        DatasourceRequest request = new DatasourceRequest();
        request.setDatasource(dto);
        List<DatasetTableDTO> tables = ExcelUtils.getTables(request);
        if (!tables.isEmpty()) {
            var engine = datasourceSyncManage.captureCreationEngine();
            List<TableImport> imports = new ArrayList<>();
            for (DatasetTableDTO table : tables) {
                request.setTable(table.getTableName());
                List<TableField> fields = ExcelUtils.getTableFields(request);
                engine.create(table.getTableName(), fields, receipt);
                imports.add(new TableImport(table.getTableName(), fields));
            }
            commonThreadPool.addTask(() -> {
                for (TableImport item : imports) {
                    request.setTable(item.tableName());
                    try {
                        datasourceSyncManage.importCreatedExcelTable(request, item.fields(), engine);
                    } catch (Exception e) {
                        LogUtil.error("async excel import failed, table: " + item.tableName(), e);
                    }
                }
            });
        }
        orchestrator.mark(executionId, "IMPORT", DatasourceSaveOrchestrator.STATUS_PENDING, null);
    }

    @Override
    public void executeUpdate(DatasourceDTO dto, DatasourceDTO sourceData, CoreDatasource requestDatasource,
                              DatasourceSaveOrchestrator.EditExecution execution) throws Exception {
        Long executionId = execution.id();
        requestDatasource.setEnableDataFill(null);
        boolean replace = Objects.equals(dto.getEditType(), REPLACE);
        commonThreadPool.addTask(() -> {
            try {
                if (replace) {
                    datasourceSyncManage.extractExcelData(requestDatasource, "all_scope");
                } else {
                    datasourceSyncManage.extractExcelData(requestDatasource, "add_scope");
                }
            } catch (Exception e) {
                LogUtil.error("async excel extract failed", e);
            }
        });
        orchestrator.mark(executionId, "IMPORT", DatasourceSaveOrchestrator.STATUS_PENDING, null);
    }

}
