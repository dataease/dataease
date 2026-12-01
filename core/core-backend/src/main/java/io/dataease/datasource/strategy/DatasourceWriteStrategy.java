package io.dataease.datasource.strategy;

import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.extensions.datasource.dto.DatasourceDTO;

/**
 * 数据源写入策略：按类型执行建表、导入、调度及连接池更新。
 * 新建只执行一次，逐项登记已确认的外部副作用。
 */
public interface DatasourceWriteStrategy {

    boolean supports(String type);

    void executeCreate(DatasourceDTO dto, CoreDatasource coreDatasource, Long executionId, DatasourceCreateReceipt receipt) throws Exception;

    void executeUpdate(DatasourceDTO dto, DatasourceDTO sourceData, CoreDatasource requestDatasource,
                              DatasourceSaveOrchestrator.EditExecution execution) throws Exception;

}
