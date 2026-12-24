package io.dataease.extensions.datasource.plugin;

import io.dataease.extensions.datasource.dto.DatasourceDTO;

/**
 * 支持连接池的数据源插件。核心在数据源删除、编辑等场景下通过该接口通知插件关闭或重建连接池。
 */
public interface PooledDatasourceProvider {

    /**
     * 关闭指定数据源的连接池。数据源删除、插件卸载时应调用。
     */
    void closePool(Long datasourceId);

    /**
     * 按最新配置重建连接池。默认实现为关闭旧池，插件可覆写为立即按新配置建池。
     */
    default void rebuildPool(DatasourceDTO datasource) {
        if (datasource != null && datasource.getId() != null) {
            closePool(datasource.getId());
        }
    }
}
