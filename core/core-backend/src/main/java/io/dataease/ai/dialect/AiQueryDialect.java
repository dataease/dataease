package io.dataease.ai.dialect;

import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.JsonUtil;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** Selects the query reference for the engine that executes a dataset query. */
@Component
public final class AiQueryDialect {
    public static final String INDEPENDENT_PLUGIN = "plugin";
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
        var plugin = plugins == null ? null : plugins.queryAiDialect(type);
        if (plugin == null) return new Dialect("Unspecified plugin dialect", null);
        String name = plugin.displayName() == null || plugin.displayName().isBlank() ? type : plugin.displayName().strip();
        if (!plugin.valid()) return new Dialect(name, null);
        String base = adapter(plugin.baseDialect());
        if (base == null) {
            if ((plugin.baseDialect() != null && !plugin.baseDialect().isBlank())
                    || plugin.identifiers() == null || plugin.date() == null) return new Dialect(name, null);
            base = INDEPENDENT_PLUGIN;
        }
        return new Dialect(name, base, plugin.identifiers(), plugin.date());
    }

    private static String adapter(String type) {
        if (type == null) return null;
        String key = type.strip().toLowerCase(Locale.ROOT);
        return ADAPTERS.contains(key) ? key : null;
    }

    public record Dialect(String displayName, @Nullable String adapter, @Nullable String pluginIdentifiers,
                          @Nullable String pluginDate) {
        private Dialect(String displayName, @Nullable String adapter) {
            this(displayName, adapter, null, null);
        }

        public boolean supported() { return adapter != null; }

        public String fingerprint() { return AiPromptFingerprint.of(new Prompt(JsonUtil.toJSONString(this).toString())); }

        public String identifiers() { return pluginIdentifiers == null ? section("identifiers") : pluginIdentifiers; }

        public String date() {
            return pluginDate == null ? section("date").replace("{{month_bucket}}", monthBucket()) : pluginDate;
        }

        /** Only the built-in date reference provides an expression for the host's monthly SQL template. */
        @Nullable public String monthBucket() { return pluginDate == null ? section("month_bucket") : null; }

        private String section(String key) {
            return AiPromptResources.section("dialects/" + adapter + "/reference.md", key);
        }
    }
}
