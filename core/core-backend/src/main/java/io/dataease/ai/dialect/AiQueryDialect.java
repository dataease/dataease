package io.dataease.ai.dialect;

import io.dataease.extensions.datasource.vo.DatasourceAiTopic;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceAiTopicCatalog;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.provider.DatasourceExecutionVersion;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.JsonUtil;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** Selects the query reference for the engine that executes a dataset query. */
@Component
public final class AiQueryDialect {
    public static final String INDEPENDENT_PLUGIN = "plugin";
    private record Registration(DatasourceAiTopicCatalog source, IdentifierDelimiters delimiters, Dialect dialect) { }
    private record TopicProfiles(String type, List<String> profiles) { }
    private final Map<String, Registration> registered = new ConcurrentHashMap<>();
    private final Map<String, Dialect> builtIns = new ConcurrentHashMap<>();
    private final Map<TopicProfiles, Dialect> versioned = new ConcurrentHashMap<>();
    private static final Dialect CALCITE = new Dialect("Apache Calcite", "calcite");
    private static final Dialect UNSPECIFIED = new Dialect("Unspecified plugin dialect", null);
    private static final Dialect UNKNOWN_ENGINE = new Dialect("Unknown DE data engine", null);
    private final EngineManage engines;
    private final PluginManageApi plugins;

    public AiQueryDialect(EngineManage engines, @Nullable PluginManageApi plugins) {
        this.engines = engines;
        this.plugins = plugins;
    }

    /** The import connection belongs to the host. Only its dialect and observed version enter the model request. */
    public record Execution(String type, Dialect base, boolean cross, Long engineId, String engineRevision) {
        public String fingerprint(Dialect dialect) {
            return engineRevision == null ? dialect.fingerprint()
                    : AiPromptFingerprint.of(new Prompt(engineRevision + ":" + dialect.fingerprint()));
        }
    }

    public Execution execution(String sourceType, boolean cross) {
        if (cross) return new Execution("calcite", CALCITE, true, null, null);
        if (!DatasourceConfiguration.usesDeEngine(sourceType))
            return new Execution(sourceType, connector(sourceType), false, null, null);
        var engine = engines.deEngine();
        if (engine == null || engine.getType() == null || engine.getType().isBlank())
            return new Execution("", UNKNOWN_ENGINE, false, null, "unconfigured");
        String revision = engine.getType() + ":" + engine.getId() + ":" + engine.getUpdateTime();
        return new Execution(engine.getType(), connector(engine.getType()), false, engine.getId(), revision);
    }

    public Dialect resolve(String sourceType, boolean isCross) {
        return execution(sourceType, isCross).base();
    }

    public Dialect withVersion(Execution execution, @Nullable DatasourceExecutionVersion version) {
        var base = execution.base();
        String sourceType = execution.type();
        if (version == null || version.equals(DatasourceExecutionVersion.unknown()) || base != builtIns.get(sourceType))
            return base;
        var selected = profiles(sourceType, version);
        if (selected.isEmpty()) return base;
        return versioned.computeIfAbsent(new TopicProfiles(sourceType, selected), key ->
                new Dialect(base.displayName(), base.adapter(), Map.of(), false, key.profiles()));
    }

    public String connectorName(String type) {
        return connector(type).displayName();
    }

    private Dialect connector(String type) {
        for (var connector : DatasourceConfiguration.DatasourceType.values()) {
            if (connector.getType().equals(type)) {
                return builtIns.computeIfAbsent(type, ignored -> new Dialect(connector.getName(), adapter(type)));
            }
        }
        var plugin = plugins == null ? null : plugins.queryAiTopicCatalog(type);
        if (plugin == null) {
            registered.remove(type);
            return UNSPECIFIED;
        }
        var delimiters = pluginIdentifierDelimiters(type);
        return registered.compute(type, (key, previous) -> previous != null && previous.source().equals(plugin)
                && Objects.equals(previous.delimiters(), delimiters)
                ? previous : new Registration(plugin, delimiters, pluginDialect(type, plugin, delimiters))).dialect();
    }

    public record IdentifierDelimiters(String prefix, String suffix) { }

    @Nullable private IdentifierDelimiters pluginIdentifierDelimiters(String type) {
        for (var config : plugins.queryPluginDs()) {
            if (!type.equals(config.getType())) continue;
            String prefix = config.getPrefix();
            String suffix = config.getSuffix();
            if (("\"".equals(prefix) || "`".equals(prefix)) && prefix.equals(suffix)
                    || "[".equals(prefix) && "]".equals(suffix)) return new IdentifierDelimiters(prefix, suffix);
            return null;
        }
        return null;
    }

    /** Only the host's finite set of resource directories can enter the cache key. */
    private static List<String> profiles(String type, DatasourceExecutionVersion version) {
        // DatasourceExecutionVersion admits only dotted numeric versions with bounded components.
        String[] parts = version.version() == null ? new String[0] : version.version().split("\\.", 3);
        int major = parts.length == 0 ? 0 : Integer.parseInt(parts[0]);
        if ("sqlServer".equals(type)) return sqlServerProfiles(major, version.compatibilityLevel());
        if (major == 0) return List.of();
        return switch (type) {
            case "oracle" -> List.of(major < 12 ? "pre-12" : "v12-plus");
            case "ck" -> List.of(major < 23 || (major == 23 && Integer.parseInt(parts[1]) < 4)
                    ? "pre-23.4" : "v23.4-plus");
            default -> List.of();
        };
    }

    private static List<String> sqlServerProfiles(int major, @Nullable Integer compatibility) {
        var profiles = new ArrayList<String>(2);
        if (major > 0) profiles.add(major < 11 ? "pre-2012" : "v2012-plus");
        if (compatibility != null) {
            // The connection reports its current database's compatibility independently of the product version.
            if (compatibility < 130) profiles.add("compat-lt130");
            else if (compatibility < 160) profiles.add("compat-130-159");
            else profiles.add("compat-160-plus");
        }
        return List.copyOf(profiles);
    }

    private static Dialect pluginDialect(String type, DatasourceAiTopicCatalog catalog, @Nullable IdentifierDelimiters delimiters) {
        var plugin = catalog.dialect();
        String name = plugin.displayName() == null || plugin.displayName().isBlank() ? type : plugin.displayName().strip();
        if (!plugin.valid()) return new Dialect(name, null);
        String base = adapter(plugin.baseDialect());
        if (base == null) {
            if (plugin.baseDialect() != null && !plugin.baseDialect().isBlank()) return new Dialect(name, null);
            if (!catalog.supportsIndependentDialect()) {
                boolean noReference = plugin.identifiers() == null && plugin.date() == null;
                return new Dialect(name, null, Map.of(), noReference, List.of(), delimiters);
            }
            base = INDEPENDENT_PLUGIN;
        }
        return new Dialect(name, base, catalog.topics(), false, List.of(), delimiters);
    }

    private static String adapter(String type) {
        if (type == null) return null;
        String key = type.strip().toLowerCase(Locale.ROOT);
        boolean builtIn = "calcite".equals(key) || Arrays.stream(DatasourceConfiguration.DatasourceType.values())
                .anyMatch(connector -> connector.getType().equalsIgnoreCase(key));
        return builtIn && !DialectTopics.builtIn(key).isEmpty() ? key : null;
    }

    public static final class Dialect {
        private final String displayName;
        private final String adapter;
        private final String fingerprint;
        private final boolean hasDateOverride;
        private final boolean overridesIdentifiers;
        private final boolean modelOnly;
        private final IdentifierDelimiters pluginIdentifierDelimiters;
        private final Map<String, DatasourceAiTopic> topics;

        public Dialect(String displayName, @Nullable String adapter, Map<String, DatasourceAiTopic> pluginTopics) {
            this(displayName, adapter, pluginTopics, false);
        }

        private Dialect(String displayName, @Nullable String adapter, Map<String, DatasourceAiTopic> pluginTopics, boolean modelOnly) {
            this(displayName, adapter, pluginTopics, modelOnly, List.of());
        }

        private Dialect(String displayName, @Nullable String adapter, Map<String, DatasourceAiTopic> pluginTopics,
                        boolean modelOnly, List<String> profiles) {
            this(displayName, adapter, pluginTopics, modelOnly, profiles, null);
        }

        private Dialect(String displayName, @Nullable String adapter, Map<String, DatasourceAiTopic> pluginTopics,
                        boolean modelOnly, List<String> profiles, @Nullable IdentifierDelimiters pluginIdentifierDelimiters) {
            this.displayName = displayName;
            this.adapter = adapter;
            this.modelOnly = modelOnly;
            this.pluginIdentifierDelimiters = pluginIdentifierDelimiters;
            var overrides = new TreeMap<>(pluginTopics);
            this.hasDateOverride = overrides.containsKey("date");
            this.overridesIdentifiers = overrides.containsKey("identifiers");
            var base = adapter == null || INDEPENDENT_PLUGIN.equals(adapter) ? Map.<String, DatasourceAiTopic>of()
                    : DialectTopics.builtIn(adapter, profiles);
            if (overrides.isEmpty()) {
                this.topics = base;
            } else {
                var effective = new TreeMap<>(base);
                effective.putAll(overrides);
                this.topics = Collections.unmodifiableSortedMap(effective);
            }
            // Each installed registration is resolved once. Subsequent authorization compares only its digest.
            var scope = new ArrayList<>(Arrays.asList(displayName, adapter, topics, hasDateOverride, modelOnly));
            if (overridesIdentifiers || pluginIdentifierDelimiters != null) {
                scope.add(overridesIdentifiers);
                scope.add(pluginIdentifierDelimiters);
            }
            this.fingerprint = AiPromptFingerprint.of(new Prompt(JsonUtil.toJSONString(scope).toString()));
        }

        public String displayName() { return displayName; }
        @Nullable public String adapter() { return adapter; }
        public String fingerprint() { return fingerprint; }
        public Map<String, DatasourceAiTopic> topics() { return topics; }
        public boolean overridesIdentifiers() { return overridesIdentifiers; }
        @Nullable public IdentifierDelimiters pluginIdentifierDelimiters() { return pluginIdentifierDelimiters; }

        private Dialect(String displayName, @Nullable String adapter) {
            this(displayName, adapter, Map.of());
        }

        public Dialect(String displayName, @Nullable String adapter, @Nullable String identifiers, @Nullable String date) {
            this(displayName, adapter, DatasourceAiTopicCatalog.legacy(new DatasourceAiDialect(displayName, adapter, identifiers, date, true)).topics());
        }

        public boolean supported() { return adapter != null; }
        public boolean modelOnly() { return modelOnly; }
        public boolean canGenerateDraft() { return supported() || modelOnly; }

        public boolean rejectsFunction(String function) {
            return NativeSqlDialect.rejectsFunction(adapter, function, hasDateOverride);
        }

        @Nullable public String identifiers() { return body(topics(), "identifiers"); }

        @Nullable public String date() { return body(topics(), "date"); }

        @Nullable public String pluginDate() { return hasDateOverride ? date() : null; }

        private static String body(Map<String, DatasourceAiTopic> topics, String id) {
            var topic = topics.get(id);
            return topic == null ? null : topic.body();
        }

        /** Only the built-in date reference provides an expression for the host's monthly SQL template. */
        @Nullable public String monthBucket() {
            return pluginDate() == null && adapter != null && !INDEPENDENT_PLUGIN.equals(adapter) ? DialectTopics.monthBucket(adapter) : null;
        }
    }
}
