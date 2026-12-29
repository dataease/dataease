package io.dataease.ai;

import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.scene.sql.ToolSceneFixture;
import io.dataease.ai.tool.AiTool;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.i18n.Translator;
import io.dataease.model.BusiNodeVO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.system.manage.CorePermissionManage;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.StaticMessageSource;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Exercise real datasource authorization and reproducible task snapshots across independent JVMs. */
public final class TaskStructureNodeRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private record Snapshot(AiConversationScene.Context sql, AiConversationScene.Context structure) { }

    /** One selected table is sufficient for exercising shared claims and stale-owner checks. */
    static final class SelectedFields implements AiConversationScene {
        private final AiDatasourceTools metadata;
        private final AiTool<Context> read = new AiTool<>(new AiToolProtocol.Definition("read_selection",
                "Read the selected test table", Map.of(), AiToolProtocol.RetrySafety.READ_ONLY),
                (context, args, active, deadline) -> {
                    authorize(context);
                    return context.instruction();
                });

        SelectedFields(AiDatasourceTools metadata) { this.metadata = metadata; }
        @Override public String code() { return "test-selected-fields"; }
        @Override public boolean backgroundOnly() { return true; }
        @Override public List<Resource> resources() { return List.of(); }
        @Override public Context resolve(String resourceId, String input) { throw AiErrors.error("unsupported"); }
        @Override public Context resolveTask(String id, String input, List<String> tables) {
            if (tables == null || tables.size() != 1) throw AiErrors.error("invalid");
            var source = metadata.resolve(id);
            var scope = AiDatasourceTools.Scope.editor(id, source.revision(), false);
            String fields = AiToolProtocol.result(metadata.fields(scope, tables.getFirst(), true));
            return new Context(id, source.name(), source.revision(), fields, tables);
        }
        @Override public void authorize(Context context) {
            var scope = AiDatasourceTools.Scope.editor(context.resourceId(), context.revision(), false);
            var table = context.selectedTables().getFirst();
            if (!metadata.hasPhysicalTable(scope, table)
                    || !context.instruction().equals(AiToolProtocol.result(metadata.fields(scope, table, true))))
                throw AiErrors.error("scope_changed");
        }
        @Override public List<ResourceClaim> resourceClaims(Context context) {
            return List.of(new ResourceClaim(context.resourceId(), context.selectedTables().getFirst(), code()));
        }
        @Override public List<AiToolProtocol.Definition> tools() { return List.of(read.definition()); }
        @Override public String execute(Context context, String name, Map<String, String> args, Runnable active, long deadline) {
            return AiTool.execute(List.of(read), context, name, args, active, deadline);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) { node(Path.of(args[0]), args[1]); return; }
        Path directory = Files.createTempDirectory("de-ai-structure-nodes-");
        try {
            var failures = new ArrayList<String>();
            for (int node = 0; node < 12; node++) {
                var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin/java").toString(),
                        "-cp", System.getProperty("java.class.path"), TaskStructureNodeRegression.class.getName(),
                        directory.toString(), node == 0 ? "create" : "read").redirectErrorStream(true).start();
                if (!process.waitFor(15, TimeUnit.SECONDS)) { process.destroyForcibly(); throw new AssertionError("structure fixture node timed out"); }
                String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                if (process.exitValue() != 0) failures.add(output);
            }
            if (!failures.isEmpty()) throw new AssertionError("Cross-process authorization failed: " + failures.getFirst());
            System.out.println("PASS dataset SQL authorization and selected-field snapshots across 12 independent JVMs");
            System.out.println("PASS changed metadata or revoked READ invalidates snapshots; tool scope, cancellation and deadlines enforced");
        } finally {
            try (var files = Files.list(directory)) { for (var file : files.toList()) Files.deleteIfExists(file); }
            Files.deleteIfExists(directory);
        }
    }

    private static void node(Path directory, String mode) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource()); V3UserUtil.setUid(1L);
        var changed = new AtomicReference<String>("");
        var fieldReads = new ArrayList<String>();
        var beans = new StaticListableBeanFactory();
        var access = new SyntheticAccess(null, null) {
            public AiDeploymentMode.State mode() { return new AiDeploymentMode.State(AiDeploymentMode.Mode.LICENSED, "structure-node-fixture"); }
            public Identity capture() { return new Identity(V3UserUtil.getUid(), null, null, mode()); }
            public void verify(Identity identity, boolean configuration) {
                if (!Objects.equals(identity.actor(), 1L) || !identity.deployment().equals(mode())) throw AiErrors.error("forbidden");
            }
        };
        beans.addBean("permission", (InteractiveAuthApi) Proxy.newProxyInstance(TaskStructureNodeRegression.class.getClassLoader(), new Class<?>[]{InteractiveAuthApi.class}, (proxy, method, arguments) -> {
            if (!method.getName().equals("checkAuth")) throw new AssertionError("unexpected permission operation");
            if (changed.get().equals("permission")) throw AiErrors.error("forbidden");
            return null;
        }));
        var datasource = (DatasourceApi) Proxy.newProxyInstance(TaskStructureNodeRegression.class.getClassLoader(), new Class<?>[]{DatasourceApi.class}, (proxy, method, arguments) -> {
            if (!Objects.equals(V3UserUtil.getUid(), 1L)) throw new AssertionError("metadata lost trusted identity");
            return switch (method.getName()) {
                case "tree" -> { var node = new BusiNodeVO(); node.setId(11L); node.setLeaf(true); node.setName("Probe"); yield List.of(node); }
                case "getSimpleDs" -> { var ds = new DatasourceDTO(); ds.setId(11L); ds.setName("Probe"); ds.setType("mysql"); ds.setUpdateTime(changed.get().equals("datasource") ? 2L : 1L); yield ds; }
                case "getTables" -> { var table = new DatasetTableDTO(); table.setTableName(changed.get().equals("table") ? "AI_OTHER" : "AI_PROBE"); table.setName("Probe");
                    var other = new DatasetTableDTO(); other.setTableName("UNSELECTED"); other.setName("Unselected"); yield List.of(table, other); }
                case "getTableField" -> {
                    fieldReads.add(((DatasetTableFieldRequest) arguments[0]).getTableName());
                    var field = new TableField(); field.setOriginName(changed.get().equals("field") ? "OTHER_ID" : "ID");
                    field.setName(changed.get().equals("comment") ? "changed comment" : "Identifier"); field.setType(changed.get().equals("type") ? "VARCHAR" : "BIGINT");
                    var second = new TableField(); second.setOriginName("LABEL"); second.setName("Label"); second.setType("VARCHAR");
                    var extra = new TableField(); extra.setOriginName("EXTRA"); extra.setName("Extra"); extra.setType("BIGINT");
                    yield switch (changed.get()) {
                        case "order" -> List.of(second, field);
                        case "added" -> List.of(field, second, extra);
                        case "removed" -> List.of(field);
                        default -> List.of(field, second);
                    };
                }
                default -> throw new AssertionError("unexpected datasource operation: " + method.getName());
            };
        });
        var metadata = new ToolSceneFixture.Metadata(datasource, beans.getBeanProvider(InteractiveAuthApi.class), access, new CorePermissionManage());
        try {
            var sql = DatasetSqlSemanticRegression.scene(metadata);
            var sqlContext = sql.resolve("11", "SELECT ID FROM AI_PROBE");
            var structure = new SelectedFields(metadata);
            var selected = structure.resolveTask("11", "", List.of("AI_PROBE"));
            var scope = AiDatasourceTools.Scope.editor("11", selected.revision(), false);
            var fields = new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()).fields();
            var args = Map.of("table", "AI_PROBE");
            fieldReads.clear();
            var direct = fields.execute(scope, args, () -> {}, Long.MAX_VALUE);
            var throughScene = sql.execute(sqlContext, "get_table_fields", args);
            var inspected = structure.execute(selected, "read_selection", Map.of(), () -> {}, Long.MAX_VALUE);
            if (!JSON.readTree(direct).equals(JSON.readTree(throughScene)) || !inspected.equals(selected.instruction())
                    || fieldReads.isEmpty() || fieldReads.stream().anyMatch(table -> !table.equals("AI_PROBE")))
                throw new AssertionError("Tool selection expanded the authorized table scope");
            fieldReads.clear();
            expectFailure("tool_configuration_invalid", () -> structure.execute(selected, "get_table_fields", args, () -> {}, Long.MAX_VALUE));
            expectFailure("tool_configuration_invalid", () -> sql.execute(sqlContext, "read_selection", Map.of()));
            expectFailure("tool_datasource_required", () -> sql.execute(sql.resolve("", ""), "search_physical_tables", Map.of("terms", "AI_PROBE")));
            expectFailure("tool_configuration_invalid", () -> structure.execute(selected, "read_selection", Map.of("table", "UNSELECTED"), () -> {}, Long.MAX_VALUE));
            expectFailure("execution_timeout", () -> fields.execute(scope, args, () -> {}, 0));
            expectFailure("cancelled", () -> fields.execute(scope, args, () -> { throw AiErrors.error("cancelled"); }, Long.MAX_VALUE));
            if (!fieldReads.isEmpty()) throw new AssertionError("refused tools performed metadata IO");

            Path snapshot = directory.resolve("context.json");
            if (mode.equals("create")) {
                JSON.writeValue(snapshot.toFile(), new Snapshot(sqlContext, selected));
                return;
            }
            var original = JSON.readValue(snapshot.toFile(), Snapshot.class);
            sql.authorize(original.sql());
            structure.authorize(original.structure());
            for (String mutation : List.of("field", "type", "comment", "order", "added", "removed", "table", "datasource", "permission")) {
                changed.set(mutation);
                String expected = mutation.equals("permission") ? "forbidden" : "scope_changed";
                expectFailure(expected, () -> structure.authorize(original.structure()));
                if (mutation.equals("datasource") || mutation.equals("permission"))
                    expectFailure(expected, () -> sql.authorize(original.sql()));
            }
        } finally { metadata.closeVersionReaders(); V3UserUtil.clear(); }
    }

    private static void expectFailure(String code, Runnable work) {
        try { work.run(); throw new AssertionError("expected refusal: " + code); }
        catch (AiErrors.Failure expected) { if (!expected.safeCode().equals(code)) throw expected; }
    }
}
