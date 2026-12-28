package io.dataease.api.sync.datasource.api;

/**
 * 同进程审计查询，不声明 HTTP 路由
 */
public interface SyncDatasourceAuditLookup {
    String queryLogNodes(Long resourceId);

    Long getLogResourceId(String datasourceId);
}
