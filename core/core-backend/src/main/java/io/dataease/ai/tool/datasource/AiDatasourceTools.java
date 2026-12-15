package io.dataease.ai.tool.datasource;

import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.AiTool;

import io.dataease.api.ds.DatasourceApi;
import io.dataease.datasource.provider.DatasourceExecutionVersion;
import io.dataease.ai.dialect.AiQueryDialect.Execution;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.datasource.server.DatasourceMetadataSource;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldRequest;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.result.ResultCode;
import io.dataease.system.manage.CorePermissionManage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Shared authorized metadata operations and explicit model tools. No candidate SQL or data rows. */
@Component
public class AiDatasourceTools {
    public record Resource(String id, String name) { }
    public static final class Scope {
        private final String resourceId, revision;
        private final String dialectFingerprint;
        private final boolean isCross;
        private final TurnCatalog turnCatalog;
        private final DatasourceExecutionVersion executionVersion;

        public Scope(String resourceId, String revision) { this(resourceId, revision, false); }
        public Scope(String resourceId, String revision, boolean isCross) { this(resourceId, revision, isCross, null, null, null); }
        private Scope(String resourceId, String revision, boolean isCross, TurnCatalog turnCatalog, DatasourceExecutionVersion executionVersion, String dialectFingerprint) {
            this.resourceId = resourceId;
            this.revision = revision;
            this.isCross = isCross;
            this.turnCatalog = turnCatalog;
            this.executionVersion = executionVersion;
            this.dialectFingerprint = dialectFingerprint;
        }
        public static Scope editor(String id, String revision, boolean cross) {
            return new Scope(id, revision, cross, new TurnCatalog(), null, null);
        }
        public static Scope editor(String id, String revision, boolean cross, @Nullable DatasourceExecutionVersion executionVersion, String dialectFingerprint) {
            return new Scope(id, revision, cross, new TurnCatalog(), executionVersion, dialectFingerprint);
        }
        public String resourceId() { return resourceId; }
        public String revision() { return revision; }
        @Nullable public String dialectFingerprint() { return dialectFingerprint; }
        public boolean isCross() { return isCross; }
        @Nullable public DatasourceExecutionVersion executionVersion() { return executionVersion; }

        public boolean isCandidate(String table) { return turnCatalog.candidates.contains(table); }
        RepeatedSearch repeatedSearch(TableSearch search) { return turnCatalog.repeatedSearches.get(search); }
        void recordSearch(TableSearch search, List<String> shown, String repeatedResult, boolean more) {
            turnCatalog.candidates.addAll(shown);
            turnCatalog.repeatedSearches.put(search, new RepeatedSearch(repeatedResult, more, turnCatalog.candidates.size()));
        }

        /** A physical object only enters proposal scope after an authorized, current-turn field read. */
        public void recordChecked(TableFields physical, boolean full, List<String> requested) {
            var previous = turnCatalog.checked.get(physical.table());
            var known = new LinkedHashMap<String, Field>();
            if (!full && previous != null) previous.fields().forEach(field -> known.put(field.name(), field));
            var observed = physical.fields().stream().map(Field::name).collect(java.util.stream.Collectors.toSet());
            requested.stream().filter(name -> !observed.contains(name)).forEach(known::remove);
            boolean unique = physical.fields().stream().map(Field::name).distinct().count() == physical.fields().size();
            physical.fields().forEach(field -> known.put(field.name(), field));
            boolean complete = full || previous != null && previous.complete()
                    && previous.fields().stream().map(Field::name).toList().equals(List.copyOf(known.keySet()));
            var directory = turnCatalog.directory;
            boolean ambiguous = !unique || !full && previous != null && previous.ambiguous()
                    || directory != null && directory.ambiguous(physical.table(), false);
            boolean foldedAmbiguous = ambiguous || directory != null && directory.ambiguous(physical.table(), true);
            turnCatalog.checked.put(physical.table(), new CheckedTable(directory == null ? null : directory.namespace(),
                    complete, ambiguous, foldedAmbiguous, turnCatalog.ambiguousFields.getOrDefault(physical.table(), Set.of()),
                    List.copyOf(known.values())));
        }

        public CheckedTable checkedTable(String name) {
            return turnCatalog.checked.get(name);
        }

        public List<String> executionNamespace(String table) {
            var checked = checkedTable(table);
            return isCross || checked == null || checked.namespace() == null || checked.namespace().isBlank()
                    ? List.of() : List.of(checked.namespace());
        }

        public String knownTable(String reference) {
            return turnCatalog.directory == null ? null : turnCatalog.directory.resolveTable(reference);
        }
    }

    record TableSearch(String tool, Set<String> terms) {
        TableSearch(String tool, List<String> terms) {
            this(tool, Set.copyOf(terms.stream().map(term -> term.toLowerCase(Locale.ROOT)).toList()));
        }
    }
    record RepeatedSearch(String result, boolean more, int candidateCount) {
        // Other clues may have revealed more matches since a truncated search. Recount without paging.
        boolean current(Scope scope) { return !more || candidateCount == scope.turnCatalog.candidates.size(); }
    }

    private static final class TurnCatalog {
        private PhysicalTableCatalog directory;
        private final Set<String> candidates = new HashSet<>();
        private final Map<TableSearch, RepeatedSearch> repeatedSearches = new HashMap<>();
        private final Map<String, TableFields> fields = new HashMap<>();
        private final Map<String, CheckedTable> checked = new HashMap<>();
        private final Map<String, Set<String>> ambiguousFields = new HashMap<>();
    }
    public record CheckedTable(String namespace, boolean complete, boolean ambiguous, boolean foldedAmbiguous,
                               Set<String> ambiguousFields, List<Field> fields) {}
    public record Datasource(String id, String name, String revision, String type) { }
    public record Table(String name, String comment) { }
    public record Field(String name, String type, String comment) { }
    public record TableFields(String table, List<Field> fields) {
        /** Preserve the canonical projection used by persisted structure snapshots. */
        public Map<String, Object> projection() {
            var result = new TreeMap<String, Object>();
            result.put("table", table);
            result.put("fields", fields.stream().map(field -> new TreeMap<>(Map.of(
                    "name", field.name(), "type", field.type(), "comment", field.comment()))).toList());
            return result;
        }
    }
    public record Selection(Scope datasource, List<String> tables) {
        public Selection { tables = List.copyOf(tables); }
    }
    @org.springframework.beans.factory.annotation.Autowired
    private io.dataease.datasource.manage.DatasourceSemanticManage semantics;
    @org.springframework.beans.factory.annotation.Autowired
    private DatasourceMetadataSource physical;
    protected PhysicalTableCatalog openCatalog(long id) { return physical.openCatalog(id); }

    // A blocked driver must not queue additional editor opens or consume every request thread.
    private final ThreadPoolExecutor versionReaders = new ThreadPoolExecutor(0, 4, 10, TimeUnit.SECONDS,
            new SynchronousQueue<>(), Thread.ofPlatform().daemon().inheritInheritableThreadLocals(false)
                    .name("ai-datasource-version-", 0).factory());

    @jakarta.annotation.PreDestroy
    public void closeVersionReaders() { versionReaders.shutdownNow(); }

    protected DatasourceExecutionVersion readExecutionVersion(long id, String expectedType, Consumer<DatasourceExecutionVersion> onPartial) {
        return physical == null ? DatasourceExecutionVersion.unknown() : physical.executionVersion(id, expectedType, onPartial);
    }

    protected DatasourceExecutionVersion readEngineVersion(long id, String type, Consumer<DatasourceExecutionVersion> onPartial) {
        return physical == null ? DatasourceExecutionVersion.unknown() : physical.engineExecutionVersion(id, type, onPartial);
    }

    /** The selected resource grants access to its execution version, including for an imported table. */
    @Nullable
    public DatasourceExecutionVersion editorDatabaseVersion(Datasource source, Execution execution) {
        if (execution.cross()) return null;
        var scope = new Scope(source.id(), source.revision());
        authorize(scope);
        var version = probeVersion(source, execution);
        authorize(scope);
        return version;
    }

    public static String addEditorDatabaseVersion(Map<String, Object> context, String executionType, @Nullable DatasourceExecutionVersion version) {
        if (version == null) return "";
        context.put("databaseVersion", version.version());
        if ("sqlServer".equals(executionType)) context.put("databaseCompatibilityLevel", version.compatibilityLevel());
        String guidance = "\n" + AiPromptResources.section("conversation.md", "singleSourceDatabaseVersion");
        // Provider.getDialect renders both connectors with PostgresqlSqlDialect.DEFAULT, regardless of the instance mode.
        if ("kingbase".equals(executionType) || "gaussdb".equals(executionType)) {
            guidance += "\n" + AiPromptResources.read("dialects/shared/pg/postgresql-first.md");
        }
        return guidance;
    }

    private DatasourceExecutionVersion probeVersion(Datasource source, Execution execution) {
        // SQL Server can return its version before the current database's compatibility query completes.
        var confirmed = new AtomicReference<>(DatasourceExecutionVersion.unknown());
        Future<DatasourceExecutionVersion> read;
        try {
            if (DatasourceConfiguration.usesDeEngine(source.type())) {
                if (execution.engineId() == null) return DatasourceExecutionVersion.unknown();
                read = versionReaders.submit(() -> readEngineVersion(execution.engineId(), execution.type(), confirmed::set));
            } else {
                long id = Long.parseLong(source.id());
                read = versionReaders.submit(() -> readExecutionVersion(id, source.type(), confirmed::set));
            }
        } catch (RejectedExecutionException busy) {
            return DatasourceExecutionVersion.unknown();
        }
        try {
            return read.get(2, TimeUnit.SECONDS);
        } catch (TimeoutException timeout) {
            var observed = confirmed.get();
            read.cancel(true);
            return observed;
        } catch (InterruptedException interrupted) {
            read.cancel(true);
            Thread.currentThread().interrupt();
            throw AiErrors.error("upstream_failed");
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof RuntimeException cause) throw cause;
            if (failed.getCause() instanceof Error error) throw error;
            throw AiErrors.error("upstream_failed");
        }
    }

    private PhysicalTableCatalog directory(Scope scope) {
        authorize(scope);
        var turn = Objects.requireNonNull(scope.turnCatalog);
        if (turn.directory == null) {
            var catalog = openCatalog(Long.parseLong(scope.resourceId()));
            authorize(scope);
            turn.directory = catalog;
        }
        return turn.directory;
    }

    public boolean hasPhysicalTable(Scope scope, String table) {
        return directory(scope).labels().containsKey(table);
    }

    private final DatasourceApi datasources;
    private final ObjectProvider<InteractiveAuthApi> authorization;
    private final AiAccess access;
    private final CorePermissionManage permissions;
    public AiDatasourceTools(DatasourceApi datasources, ObjectProvider<InteractiveAuthApi> authorization,
                             AiAccess access, CorePermissionManage permissions) {
        this.datasources = datasources; this.authorization = authorization;
        this.access = access; this.permissions = permissions;
    }
    public List<Resource> resources() {
        var request = new BusiNodeRequest(); request.setBusiFlag("datasource"); request.setWeight(AuthEnum.READ.getWeight());
        var result = new ArrayList<Resource>(); collect(datasources.tree(request), result); return result;
    }
    private void collect(List<BusiNodeVO> nodes, List<Resource> result) {
        if (nodes == null) return;
        for (var node : nodes) {
            if (!node.isOrgRoot() && Boolean.TRUE.equals(node.getLeaf()) && node.getId() != null && node.getId() > 0)
                result.add(new Resource(node.getId().toString(), node.getName()));
            collect(node.getChildren(), result);
        }
    }
    /** Current tree labels for selected resources that still grant READ. */
    public Map<String, String> readableNames(Set<String> resourceIds) {
        var identity = access.capture();
        access.verify(identity, false);
        var names = new HashMap<String, String>();
        for (var resource : resources()) {
            if (!resourceIds.contains(resource.id()) || resource.name() == null || resource.name().isBlank()) continue;
            try {
                requireRead(identity, Long.parseLong(resource.id()));
                names.put(resource.id(), resource.name());
            } catch (DEException denied) {
                if (!unavailableName(denied)) throw denied;
            }
        }
        access.verify(identity, false);
        return names;
    }

    private boolean unavailableName(DEException denied) {
        if (denied.getCode() == ResultCode.RESOURCE_NOT_EXIST.code()) return true;
        for (Throwable cause = denied; cause != null; cause = cause.getCause()) {
            if (cause instanceof DEException error
                    && (error.getCategory() == ErrorCategory.FORBIDDEN || error.getCategory() == ErrorCategory.NOT_FOUND))
                return true;
        }
        return false;
    }

    public Datasource resolve(String resourceId) {
        var source = load(resourceId);
        return new Datasource(resourceId, source.getName(), revision(source), source.getType());
    }
    public Datasource authorize(Scope scope) {
        var source = resolve(scope.resourceId());
        if (!Objects.equals(source.revision(), scope.revision())) throw AiErrors.error("scope_changed");
        return source;
    }
    public void authorizeUnbound() { var identity = access.capture(); access.verify(identity, false); }

    private List<DatasetTableDTO> authorizedTables(Scope scope) {
        authorize(scope);
        var request = new DatasetTableDTO(); request.setDatasourceId(Long.valueOf(scope.resourceId()));
        var result = datasources.getTables(request);
        if (result == null) throw AiErrors.error("upstream_failed");
        if (result.size() > 256) throw AiErrors.error("tool_result_limit");
        authorize(scope);
        return result;
    }
    public List<Table> tables(Scope scope) {
        if (scope.turnCatalog != null)
            return editorTableLabels(scope).entrySet().stream().map(e -> new Table(e.getKey(), e.getValue())).toList();
        return authorizedTables(scope).stream().map(table -> new Table(safe(table.getTableName(), 256), safe(table.getName(), 512))).toList();
    }
    Map<String, String> editorTableLabels(Scope scope) {
        var catalog = directory(scope);
        return catalog.systemNamespace() ? Map.of() : catalog.labels();
    }
    /** Preserve validator semantics: absent exact table is null; ambiguous case is an empty list. */
    public List<String> validationFields(Scope scope, String table, Runnable active) {
        active.run();
        var tables = authorizedTables(scope);
        active.run();
        if (tables.stream().noneMatch(value -> Objects.equals(table, value.getTableName()))) {
            if (tables.stream().anyMatch(value -> table.equalsIgnoreCase(value.getTableName()))) return List.of();
            return null;
        }
        // authorizedTables already rechecked authority after metadata IO.
        var fields = datasources.getTableField(new DatasetTableFieldRequest(Long.valueOf(scope.resourceId()), table));
        active.run();
        authorize(scope);
        if (fields == null) throw AiErrors.error("upstream_failed");
        if (fields.size() > 256) throw AiErrors.error("tool_result_limit");
        return fields.stream().map(field -> safe(field.getOriginName() == null ? field.getName() : field.getOriginName(), 256)).toList();
    }
    public TableFields fields(Scope scope, String table) {
        return fields(scope, table, false);
    }

    public TableFields editorFields(Scope scope, String reference) {
        var catalog = directory(scope);
        if (catalog.systemNamespace()) return null;
        String name = catalog.resolveTable(reference);
        return name == null ? null : readCachedFields(scope, catalog, name);
    }

    private TableFields readCachedFields(Scope scope, PhysicalTableCatalog catalog, String table) {
        var current = scope.turnCatalog.fields.get(table);
        if (current == null) {
            var fields = catalog.fields(table);
            current = projectPhysicalFields(table, fields);
            authorize(scope);
            scope.turnCatalog.ambiguousFields.put(table, foldedColumnCollisions(fields));
            scope.turnCatalog.fields.put(table, current);
        }
        return current;
    }

    public TableFields fields(Scope scope, String table, boolean nativeType) {
        if (scope.turnCatalog != null && nativeType) {
            var catalog = directory(scope);
            if (catalog.systemNamespace() || !catalog.labels().containsKey(table)) throw AiErrors.error("forbidden");
            return readCachedFields(scope, catalog, table);
        }
        if (table == null || table.length() > 256 || authorizedTables(scope).stream().noneMatch(value -> Objects.equals(table, value.getTableName())))
            throw AiErrors.error("forbidden");
        // authorizedTables already rechecked authority after metadata IO.
        var fields = datasources.getTableField(new DatasetTableFieldRequest(Long.valueOf(scope.resourceId()), table));
        var projection = projectFields(table, fields, nativeType);
        authorize(scope);
        return projection;
    }

    public TableFields namedFields(Scope scope, String table, List<String> names) {
        var catalog = directory(scope);
        if (catalog.systemNamespace()) return null;
        table = catalog.resolveTable(table);
        if (table == null) return null;
        if (names.isEmpty()) return new TableFields(table, List.of());
        scope.turnCatalog.fields.remove(table);
        var fields = catalog.fields(table);
        authorize(scope);
        requirePhysicalNames(fields);
        scope.turnCatalog.ambiguousFields.put(table, foldedColumnCollisions(fields));
        var selected = fields.stream().filter(field -> names.contains(field.getOriginName())).toList();
        return projectFields(table, selected, true);
    }

    private Set<String> foldedColumnCollisions(List<TableField> fields) {
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var duplicates = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (var field : fields) {
            String name = field.getOriginName();
            if (name != null && !names.add(name)) duplicates.add(name);
        }
        return Collections.unmodifiableSet(duplicates);
    }

    private static void requirePhysicalNames(List<TableField> fields) {
        if (fields == null || fields.stream().anyMatch(field -> field == null
                || field.getOriginName() == null || field.getOriginName().isBlank()))
            throw AiErrors.error("physical_fields_incomplete");
    }

    private TableFields projectPhysicalFields(String table, List<TableField> fields) {
        requirePhysicalNames(fields);
        return projectFields(table, fields, true);
    }

    private TableFields projectFields(String table, List<TableField> fields, boolean nativeType) {
        if (fields == null) throw AiErrors.error("upstream_failed");
        if (fields.size() > 256) throw AiErrors.error("tool_result_limit");
        return new TableFields(table, fields.stream().map(field -> new Field(
                safe(field.getOriginName() == null ? field.getName() : field.getOriginName(), 256),
                safe(nativeType && field.getFieldType() != null && !field.getFieldType().isBlank() ? field.getFieldType() : field.getType(), 128), safe(field.getName(), 512))).toList());
    }
    public String structures(Selection selection, Runnable active) {
        if (selection.tables().isEmpty() || selection.tables().size() > 32) throw AiErrors.error("invalid");
        var result = new TreeMap<String, String>();
        for (String name : selection.tables()) {
            active.run();
            result.put(name, AiToolProtocol.result(fields(selection.datasource(), name).projection()));
            active.run();
        }
        return AiToolProtocol.result(result);
    }
    public AiTool<Scope> listTables() {
        return new AiTool<>(AiTool.readOnly("tools/datasource.md", "list_tables"),
                (scope, arguments, active, deadline) -> AiToolProtocol.result(Map.of("tables", tables(scope))));
    }
    private Object semanticFields(Scope scope, String table) {
        var physical = fields(scope, table);
        if (semantics == null) return physical;
        var selected = semantics.list(Long.valueOf(scope.resourceId())).tables().stream()
                .filter(value -> value.active() && value.available() && table.equals(value.tableName()))
                .findFirst();
        if (selected.isEmpty()) return physical;
        var names = physical.fields().stream().map(Field::name).collect(java.util.stream.Collectors.toSet());
        var meanings = semantics.detail(Long.valueOf(scope.resourceId()), selected.get().id()).fields().stream()
                .filter(value -> names.contains(value.fieldName())).toList();
        authorize(scope);
        return Map.of("structure", physical, "fieldSemantics", meanings);
    }

    public AiTool<Scope> getTableFields() {
        return new AiTool<>(AiTool.readOnly("tools/datasource.md", "get_table_fields", "table"),
                (scope, arguments, active, deadline) -> AiToolProtocol.result(semanticFields(scope, arguments.get("table"))));
    }
    public AiTool<Selection> inspectStructure() {
        return new AiTool<>(AiTool.readOnly("tools/datasource.md", "inspect_structure"),
                (selection, arguments, active, deadline) -> structures(selection, active));
    }
    private String safe(String value, int limit) {
        if (value == null) return "";
        if (value.length() > limit) throw AiErrors.error("tool_result_limit");
        return value;
    }
    private DatasourceDTO load(String resourceId) {
        if (resourceId == null || !resourceId.matches("[0-9]{1,20}")) throw AiErrors.error("invalid");
        long id;
        try { id = Long.parseLong(resourceId); } catch (NumberFormatException e) { throw AiErrors.error("invalid"); }
        var identity = access.capture();
        access.verify(identity, false);
        // tree 沿原业务路径取得当前工作空间范围；可见不代替对应操作授权。
        try {
            if (resources().stream().noneMatch(resource -> resource.id().equals(resourceId))) throw AiErrors.error("forbidden");
            requireRead(identity, id);
        } catch (RuntimeException failure) {
            throw AiErrors.editorPermissionFailure(failure);
        }
        access.verify(identity, false);
        // 操作授权必须显式执行：内部 Java 调用不触发 HTTP DePermit 拦截。
        var resource = datasources.getSimpleDs(id);
        if (resource == null || !Objects.equals(resource.getId(), id)) throw AiErrors.error("forbidden");
        access.verify(identity, false);
        return resource;
    }
    private void requireRead(AiAccess.Identity identity, long id) {
        var request = new BusiPerCheckDTO(id, BusiResourceEnum.DATASOURCE, AuthEnum.READ);
        if (identity.deployment().organizations()) {
            // 许可模式仍要求真实权限提供者；缺失或拒绝不能落入社区默认实现。
            var auth = authorization.getIfAvailable();
            if (auth == null) throw AiErrors.error("permission_unconfirmed");
            auth.checkAuth(request);
        } else if (!permissions.checkAuth(request)) {
            // 已验证的社区身份沿用 SQL 业务的模式感知授权入口；不调用仅许可模式可用的端点。
            throw AiErrors.error("forbidden");
        }
    }
    private String revision(DatasourceDTO resource) {
        return AiPromptFingerprint.of(new Prompt(resource.getId() + ":" + resource.getUpdateTime() + ":" + resource.getDsVersion()
                + ":" + resource.getType() + ":" + resource.getName()));
    }
}
