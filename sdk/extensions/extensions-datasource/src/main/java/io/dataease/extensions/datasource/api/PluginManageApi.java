package io.dataease.extensions.datasource.api;

import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceAiTopicCatalog;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;

import java.util.List;

/**
 * @Author Junjun
 */
public interface PluginManageApi {
    List<XpackPluginsDatasourceVO> queryPluginDs();

    /** Server-side lookup after the caller has authorized the datasource. */
    default DatasourceAiDialect queryAiDialect(String type) {
        for (var config : queryPluginDs()) {
            if (type.equals(config.getType())) {
                var registered = ProviderFactory.getRegisteredAiDialect(type);
                return registered != null ? registered : DatasourceAiDialect.fromConfig(config);
            }
        }
        return null;
    }

    default DatasourceAiTopicCatalog queryAiTopicCatalog(String type) {
        var selected = queryAiDialect(type);
        return selected == null ? null : ProviderFactory.aiTopicCatalog(type, selected);
    }
}
