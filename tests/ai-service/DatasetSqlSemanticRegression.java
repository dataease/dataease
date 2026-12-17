package io.dataease.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.RegisteredTableHistoryRegression;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ds.DatasourceSemanticApi.*;
import io.dataease.api.ai.conversation.AiConversationDtos.Tool;
import io.dataease.datasource.manage.DatasourceSemanticManage;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Real editor scene and tool protocol with a synthetic registry and a controlled live metadata boundary. */
public final class DatasetSqlSemanticRegression {
    public static void main(String[] args) throws Exception {
        var json = new ObjectMapper();
        var allowed = new AtomicBoolean(true);
        var revokeAfterRead = new AtomicBoolean();
        var source = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", "pg"); }
            @Override public Datasource authorize(Scope scope) {
                if (!allowed.get()) throw new SecurityException("READ revoked");
                return resolve(scope.resourceId());
            }
            @Override public List<Table> tables(Scope scope) { throw new AssertionError("search accessed remote catalog"); }
            @Override public TableFields fields(Scope scope, String table) {
                return new TableFields(table, List.of(new Field("actual_amt", "DECIMAL", ""), new Field("pending", "CHAR", "")));
            }
            @Override public TableFields namedFields(Scope scope, String table, List<String> names) {
                if (names.equals(List.of("pending"))) return new TableFields(table, List.of(new Field("pending", "CHAR", "")));
                return new TableFields(table, List.of(new Field("actual_amt", "BIGINT", "latest amount")));
            }
            @Override public TableFields editorFields(Scope scope, String table) {
                if (revokeAfterRead.get()) allowed.set(false);
                return new TableFields(table, List.of(new Field("actual_amt", "DECIMAL", ""),
                        new Field("pay_code", "CHAR", ""), new Field("due_amt", "DECIMAL", ""),
                        new Field("changed", "INT", ""), new Field("pending", "CHAR", "")));
            }
        };
        var registry = registry();
        ReflectionTestUtils.setField(source, "semantics", registry);
        var scope = new AiDatasourceTools.Scope("11", "1");
        var registered = json.readTree(source.getTableFields().execute(scope, Map.of("table", "orders"), () -> {}, Long.MAX_VALUE));
        var meanings = registered.path("fieldSemantics");
        if (meanings.size() != 2 || !meanings.get(0).path("confirmed").asBoolean()
                || meanings.get(1).path("confirmed").asBoolean(true) || !"待结算说明".equals(meanings.get(1).path("description").asText())
                || registered.has("confirmedFieldSemantics"))
            throw new AssertionError("The datasource tool must keep both origins for current field names: " + registered);
        var unavailable = json.readTree(source.getTableFields().execute(scope, Map.of("table", "old_orders"), () -> {}, Long.MAX_VALUE));
        if (!unavailable.has("fields") || unavailable.has("fieldSemantics"))
            throw new AssertionError("Unavailable registrations must return physical structure only: " + unavailable);
        var scene = new AiDatasetSqlScene(source, new AiQueryDialect(new io.dataease.datasource.manage.EngineManage(), null), new DatasetSqlSemanticTools(source, registry), DatasetSqlRelationRegression.registry(List.of()), DatasetSqlPreviewRegression.assistantPreview());
        var context = scene.resolve("11", "");
        RegisteredTableHistoryRegression.verify(scene, context);
        if (scene.tools(context).stream().anyMatch(tool -> tool.name().equals("search_semantics")))
            throw new AssertionError("Historical tool name was advertised for new searches");
        var found = json.readTree(scene.execute(context, "search_registered_tables", Map.of("terms", "订单,已支付,实付金额")));
        if (found.path("tables").size() != 1 || !found.path("tables").toString().contains("orders")) throw new AssertionError(found);
        var suggested = json.readTree(scene.execute(context, "search_registered_tables",
                Map.of("terms", "销售订单,待结算说明"))).path("tables");
        if (suggested.size() != 1 || !"orders".equals(suggested.get(0).path("table").asText())
                || !suggested.get(0).path("matchedTerms").equals(json.valueToTree(List.of("销售订单", "待结算说明"))))
            throw new AssertionError("Both generated table and field descriptions must be searchable: " + suggested);
        var users = scene.beginTurn(scene.resolve("12", ""), "查询所有用户");
        var hits = json.readTree(users.execute("search_registered_tables", Map.of("terms", "用户,member"), () -> {}, Long.MAX_VALUE));
        var names = hits.findValuesAsText("table");
        if (!hits.path("more").asBoolean() || !names.contains("members") || names.stream().noneMatch(n -> n.startsWith("archive_"))
                || names.contains("per_user"))
            throw new AssertionError("A short result must cover both clues in the selected source: " + hits);
        var visible = users.execute("get_table_fields", Map.of("table", "members"), () -> {}, Long.MAX_VALUE);
        var omitted = registry.list(12L).tables().stream().map(TableSemantic::tableName).filter(n -> !names.contains(n)).findFirst().orElseThrow();
        var hidden = users.execute("get_table_fields", Map.of("table", omitted), () -> {}, Long.MAX_VALUE);
        if (!json.readTree(visible).has("fields") || !"table_outside_task".equals(json.readTree(hidden).path("code").asText()))
            throw new AssertionError("Only returned candidates may be inspected after truncation");
        var repeat = json.readTree(users.execute("search_registered_tables", Map.of("terms", "member， 用户,member"), () -> {}, Long.MAX_VALUE));
        if (!repeat.path("tables").isEmpty() || repeat.path("previouslyReturned").asInt() != names.size())
            throw new AssertionError("Reordering and duplicating the same clues must not page through more registered tables: " + repeat);
        var refined = json.readTree(users.execute("search_registered_tables", Map.of("terms", "用户快照,member"), () -> {}, Long.MAX_VALUE));
        var additions = refined.path("tables").findValuesAsText("table");
        if (!additions.contains(omitted) || !java.util.Collections.disjoint(names, additions)
                || json.readTree(users.execute("get_table_fields", Map.of("table", omitted), () -> {}, Long.MAX_VALUE)).path("fields").isEmpty())
            throw new AssertionError("A refined search must expose newly matched registrations for field inspection: " + refined);
        var fullTurn = scene.beginTurn(context, "Query orders with all columns and a constant column quoted");
        var details = fullTurn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        if (!details.contains("实付金额") || !details.contains("已支付") || !details.contains("每订单一行")
                || !details.contains("销售订单") || !details.contains("待结算说明")
                || details.contains("obsolete-") || details.contains("example-only")) {
            throw new AssertionError("Return registered meanings for matching live columns and actual value mappings: " + details);
        }
        var targeted = json.readTree(scene.execute(context, "get_named_table_fields", Map.of("table", "orders", "fields", "pending")));
        if (targeted.path("fields").size() != 1 || !"待结算说明".equals(targeted.at("/fields/0/description").asText()))
            throw new AssertionError("Named reads must expose the requested field's generated description: " + targeted);
        String sql = "SELECT o.actual_amt, 'due_amt' AS quoted FROM orders o WHERE o.pay_code = 'P'";
        var proposal = fullTurn.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE);
        var tools = List.of(new io.dataease.api.ai.conversation.AiConversationDtos.Tool("read", "get_table_fields", "SUCCEEDED", Map.of("table", "orders"), details),
                new io.dataease.api.ai.conversation.AiConversationDtos.Tool("proposal", "propose_sql", "SUCCEEDED", Map.of("sql", sql), proposal));
        var result = json.valueToTree(scene.result(context, "examined due_amt too", tools, "node", "1"));
        String evidence = result.path("evidence").toString();
        if (!evidence.contains("orders") || !evidence.contains("actual_amt") || !evidence.contains("已支付")
                || evidence.contains("due_amt") || evidence.contains("changed") || evidence.contains("待结算说明"))
            throw new AssertionError("wrong proposal evidence: " + result);
        var namedArgs = Map.of("table", "orders", "fields", "actual_amt");
        var namedTurn = scene.beginTurn(context, "Read orders actual_amt");
        var named = new Tool("named", "get_named_table_fields", "SUCCEEDED", namedArgs,
                namedTurn.execute("get_named_table_fields", namedArgs, () -> {}, Long.MAX_VALUE));
        String selectedSql = "SELECT actual_amt FROM orders";
        var selected = new Tool("selected", "propose_sql", "SUCCEEDED", Map.of("sql", selectedSql),
                namedTurn.execute("propose_sql", Map.of("sql", selectedSql), () -> {}, Long.MAX_VALUE));
        var onlyNamed = scene.result(context, "", List.of(named, selected), "node", "1").evidence().getFirst();
        if (onlyNamed.inspected() || onlyNamed.fields().size() != 1
                || !"latest amount".equals(onlyNamed.fields().getFirst().comment()))
            throw new AssertionError("A named read verifies only its returned columns: " + onlyNamed);

        var allArgs = Map.of("sql", "SELECT * FROM orders");
        var updated = new Tool("updated", "get_named_table_fields", "SUCCEEDED", namedArgs,
                fullTurn.execute("get_named_table_fields", namedArgs, () -> {}, Long.MAX_VALUE));
        var all = new Tool("all", "propose_sql", "SUCCEEDED", allArgs,
                fullTurn.execute("propose_sql", allArgs, () -> {}, Long.MAX_VALUE));
        var combined = scene.result(context, "", List.of(tools.getFirst(), updated, all, tools.getFirst()), "node", "1").evidence().getFirst();
        if (!combined.inspected() || !combined.fields().stream().map(f -> f.name()).toList()
                .equals(List.of("actual_amt", "pay_code", "due_amt", "changed", "pending"))
                || !"latest amount".equals(combined.fields().getFirst().comment()) || !"每订单一行".equals(combined.grain())
                || !"销售订单".equals(combined.description()) || !"待结算说明".equals(combined.fields().getLast().description()))
            throw new AssertionError("A fresh named read updates its verified field without widening the expansion: " + combined);
        var replaced = scene.result(context, "", List.of(named, tools.getFirst(), all), "node", "1").evidence().getFirst();
        if (!replaced.inspected() || replaced.fields().size() != 5 || !"DECIMAL".equals(replaced.fields().getFirst().type()))
            throw new AssertionError("A later full structure replaces previous partial facts: " + replaced);
        revokeAfterRead.set(true);
        try {
            scene.execute(context, "get_table_fields", Map.of("table", "orders"));
            throw new AssertionError("returned metadata after revocation during read");
        } catch (SecurityException denied) { /* expected */ }
    }

    static DatasourceSemanticManage registry() {
        return registry(() -> false);
    }

    static DatasourceSemanticManage registry(java.util.function.BooleanSupplier empty) {
        return new DatasourceSemanticManage(null, null, null, null) {
            @Override public Semantics list(Long id) {
                if (empty.getAsBoolean()) return new Semantics(List.of());
                if (id == 12L) {
                    var tables = new java.util.ArrayList<TableSemantic>();
                    for (long i = 1; i <= 7; i++)
                        tables.add(new TableSemantic(i, "archive_" + i, "用户快照", "", true, "", true, true, 1, 0));
                    tables.add(new TableSemantic(8L, "members", "Accounts", "", true, "", true, true, 1, 0));
                    return new Semantics(tables);
                }
                return new Semantics(List.of(new TableSemantic(1L, "orders", "销售订单", "每订单一行",
                        true, "销售", true, false, 6, 5),
                        new TableSemantic(2L, "old_orders", "旧订单", "", true, "", false, true, 0, 0),
                        new TableSemantic(3L, "per_user", "平台用户表", "每个用户一行", true, "", true, true, 1, 0),
                        new TableSemantic(4L, "per_user_role", "角色分配", "每项授权一行", true, "", true, true, 1, 0),
                        new TableSemantic(5L, "channel_live", "当前渠道", "", true, "", true, true, 1, 0),
                        new TableSemantic(6L, "channel_archive", "历史归档", "", true, "", true, true, 1, 0),
                        new TableSemantic(7L, "customers", "客户", "", true, "", true, true, 1, 0)));
            }
            @Override public List<FieldSemantic> registeredFields(Long id) {
                if (empty.getAsBoolean()) return List.of();
                if (id == 12L) return java.util.stream.LongStream.rangeClosed(1, 7)
                        .mapToObj(i -> new FieldSemantic("archive_" + i, "member_id", "", "", "", false, "INT", "", List.of())).toList();
                return List.of(field("actual_amt", "实付金额", "DECIMAL", true, List.of()),
                        field("pay_code", "支付状态", "CHAR", true, List.of(new ValueReference("P", "已支付"), new ValueReference("example-only", ""))),
                        field("due_amt", "应收金额", "DECIMAL", true, List.of()),
                        field("changed", "obsolete-type-meaning", "CHAR", true, List.of()),
                        field("dropped", "obsolete-column-meaning", "CHAR", true, List.of()),
                        new FieldSemantic("orders", "pending", "", "待结算说明", "", false, "CHAR", "", List.of()));
            }
            @Override public TableDetails detail(Long id, Long tableId) { return new TableDetails(tableId == 1L ? registeredFields(id) : List.of(), 0); }
        };
    }

    private static FieldSemantic field(String name, String business, String type, boolean confirmed, List<ValueReference> values) {
        return new FieldSemantic("orders", name, business, "", "检索别名", confirmed, type, "", values);
    }
}
