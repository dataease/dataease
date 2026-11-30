package io.dataease.ai.dialect;

import io.dataease.ai.support.AiPromptResources;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** Selects the query reference for the engine that executes a dataset query. */
@Component
public final class AiQueryDialect {
    private static final Set<String> ADAPTERS = Set.of("mysql", "calcite", "pg");
    private final EngineManage engines;
    private final PluginManageApi plugins;

    public AiQueryDialect(EngineManage engines, @Nullable PluginManageApi plugins) {
        this.engines = engines;
        this.plugins = plugins;
    }

    public Dialect resolve(String sourceType, boolean isCross) {
        if (isCross) return new Dialect("Apache Calcite", "calcite");
        String executionType = DatasourceConfiguration.usesDeEngine(sourceType) ? engines.getDeEngine().getType() : sourceType;
        return connector(executionType);
    }

    public String connectorName(String type) {
        return connector(type).displayName();
    }

    private Dialect connector(String type) {
        for (var connector : DatasourceConfiguration.DatasourceType.values()) {
            if (connector.getType().equals(type)) {
                return new Dialect(connector.getName(), adapter(connector.getType()));
            }
        }
        if (plugins != null) {
            for (var config : plugins.queryPluginDs()) {
                if (type.equals(config.getType())) {
                    var name = config.getName();
                    return new Dialect(name == null || name.isBlank() ? type : name.strip(), adapter(config.getAiSqlBaseDialect()));
                }
            }
        }
        return new Dialect("Unspecified plugin dialect", null);
    }

    private static String adapter(String type) {
        if (type == null) return null;
        String key = type.strip().toLowerCase(Locale.ROOT);
        return ADAPTERS.contains(key) ? key : null;
    }

    public record Dialect(String displayName, @Nullable String adapter) {
        public boolean supported() { return adapter != null; }

        public String identifiers() { return section("identifiers"); }

        public String date() { return section("date").replace("{{month_bucket}}", monthBucket()); }

        /** A standalone expression for the SQL example's SELECT and GROUP BY clauses. */
        public String monthBucket() { return section("month_bucket"); }

        private String section(String key) {
            return AiPromptResources.section("dialects/" + adapter + "/reference.md", key);
        }
    }
}
