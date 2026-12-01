package io.dataease.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.ai.tool.datasource.DatasetSqlTableSearch;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.ai.engine.conversation.AiConversationScene;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.*;

public final class DatasetSqlPhysicalRegression {
    public static void main(String[] args) throws Exception {
        new io.dataease.i18n.Translator().setMessageSource(new org.springframework.context.support.StaticMessageSource());
        var reads = new ArrayList<String>();
        var allowed = new AtomicBoolean(true);
        var empty = new AtomicBoolean(false);
        var json = new ObjectMapper();
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", "mysql"); }
            @Override public Datasource authorize(Scope scope) {
                if (!allowed.get()) throw new SecurityException("revoked");
                return resolve(scope.resourceId());
            }
            @Override protected PhysicalTableCatalog openCatalog(long id) {
                if (id != 11L) throw new AssertionError(id);
                reads.add("directory");
                var tables = new ArrayList<DatasetTableDTO>();
                if (!empty.get()) {
                    for (int n = 0; n < 305; n++) {
                        var t = new DatasetTableDTO(); t.setTableName("T" + n);
                        t.setName(n < 9 ? "历史渠道" : "无关"); tables.add(t);
                    }
                    var current = new DatasetTableDTO();
                    current.setTableName("Channel_Live");
                    current.setName("当前渠道" + "注".repeat(40000));
                    tables.add(current);
                }
                return new PhysicalTableCatalog("sales-test", tables, name -> {
                    reads.add(name);
                    if ("T304".equals(name)) {
                        var fields = new ArrayList<TableField>();
                        for (int n = 0; n <= 256; n++) {
                            var column = new TableField();
                            column.setOriginName("column_" + n);
                            column.setFieldType("INT");
                            fields.add(column);
                        }
                        return fields;
                    }
                    var f = new TableField(); f.setOriginName("channel_id"); f.setFieldType("INT"); return List.of(f);
                });
            }
        };
        var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null), new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()), DatasetSqlRelationRegression.registry(java.util.List.of()));
        var tools = scene.tools(scene.resolve("11", "")).stream().map(t -> t.name()).toList();
        if (tools.contains("list_tables") || !tools.contains("search_physical_tables"))
            throw new AssertionError("Editor must expose targeted discovery instead of a complete table list: " + tools);
        var turn = scene.beginTurn(scene.resolve("11", ""));
        var found = json.readTree(call(turn, "search_physical_tables", "terms", "渠道"));
        if (found.path("candidates").size() != 5 || !found.path("more").asBoolean()
                || !found.path("candidates").get(0).path("table").asText().equals("Channel_Live")
                || found.toString().length() > 4000 || !reads.equals(List.of("directory"))) throw new AssertionError(found + " " + reads);
        if (!call(turn, "search_physical_tables", "terms", "xxx").contains("NO_MATCH"))
            throw new AssertionError("no match must distinguish an empty catalog");
        String fields = call(turn, "get_table_fields", "table", "Channel_Live");
        if (!fields.contains("channel_id")) throw new AssertionError(fields);
        call(turn, "get_table_fields", "table", "T300");
        call(turn, "get_table_fields", "table", "Channel_Live");
        if (!reads.equals(List.of("directory", "Channel_Live", "T300"))) throw new AssertionError(reads);
        var selected = json.readTree(turn.execute("get_named_table_fields", Map.of("table", "T304", "fields", "column_256"),
                () -> {}, Long.MAX_VALUE));
        if (selected.path("fields").size() != 1 || !"column_256".equals(selected.at("/fields/0/name").asText()))
            throw new AssertionError("A table with more than 256 columns must still allow a bounded projection: " + selected);
        var miss = json.readTree(call(turn, "get_table_fields", "table", "channel_live"));
        if (!"NO_MATCH".equals(miss.path("status").asText()) || miss.has("fields"))
            throw new AssertionError("A missing exact name should allow a new directory search: " + miss);
        String qualified = "\"sales-test\".\"Channel_Live\"";
        var bound = json.readTree(call(turn, "get_table_fields", "table", qualified));
        if (!"Channel_Live".equals(bound.path("table").asText()) || !bound.equals(json.readTree(fields)))
            throw new AssertionError("Quoted and catalog names must yield the same authorized fields: " + bound);
        int before = reads.size();
        for (String invalid : List.of("\"foreign\".\"Channel_Live\"", "\"SALES-TEST\".\"Channel_Live\"",
                "\"sales-test\".\"channel_live\"", "db.\"sales-test\".\"Channel_Live\"", "\"Channel_Live\"; SELECT 1")) {
            var missing = json.readTree(turn.execute("get_named_table_fields", Map.of("table", invalid, "fields", "channel_id"), () -> {}, Long.MAX_VALUE));
            if (!missing.equals(miss) || reads.size() != before) throw new AssertionError("Out-of-catalog read: " + missing);
        }
        var names = Map.of("table", qualified, "fields", "channel_id");
        var detail = turn.execute("get_named_table_fields", names, () -> {}, Long.MAX_VALUE);
        String sql = "SELECT c.channel_id FROM " + qualified + " c";
        var proposal = call(turn, "propose_sql", "sql", sql);
        var context = scene.resolve("11", "");
        var evidence = scene.result(context, "", List.of(
                new io.dataease.api.ai.conversation.AiConversationDtos.Tool("read", "get_named_table_fields", "SUCCEEDED", names, detail),
                new io.dataease.api.ai.conversation.AiConversationDtos.Tool("sql", "propose_sql", "SUCCEEDED", Map.of("sql", sql), proposal)),
                "editor", "1").evidence();
        if (evidence.size() != 1 || !evidence.getFirst().table().equals("Channel_Live")
                || evidence.getFirst().fields().size() != 1) throw new AssertionError(evidence);
        var history = scene.historicalEvidence(context, new AiConversationScene.HistoricalStep(1, "read", "get_named_table_fields",
                "SUCCEEDED", names, detail, null), new AiConversationScene.HistoricalFields(List.of(), false, false, true));
        if (!List.of("channel_id").equals(history.get("fieldNames"))) throw new AssertionError(history);
        allowed.set(false);
        try { call(turn, "get_table_fields", "table", "Channel_Live"); throw new AssertionError("returned revoked cache"); }
        catch (SecurityException expected) {}
        allowed.set(true);
        empty.set(true);
        var next = scene.beginTurn(scene.resolve("11", ""));
        if (!call(next, "search_physical_tables", "terms", "渠道").contains("EMPTY_CATALOG")
                || !reads.equals(List.of("directory", "Channel_Live", "T300", "T304", "Channel_Live", "directory"))) throw new AssertionError(reads);
        verifyQuotedNames();
        for (int size : List.of(591, 10_000, 100_000)) verifyBusinessAndPhysicalNames(size);
    }

    private static void verifyQuotedNames() {
        var table = new DatasetTableDTO();
        table.setTableName("Order.\"Items");
        String schema = PhysicalTableCatalog.configuredNamespace("dm", "{\"schema\":\"wei.test\",\"customDriver\":{}}");
        var catalog = new PhysicalTableCatalog(schema, List.of(table), name -> { throw new AssertionError(name); });
        if (!table.getTableName().equals(catalog.resolveTable("\"wei.test\".\"Order.\"\"Items\""))
                || !table.getTableName().equals(catalog.resolveTable("[wei.test].[Order.\"Items]"))
                || catalog.resolveTable("\"other\".\"Order.\"\"Items\"") != null
                || PhysicalTableCatalog.configuredNamespace("custom", "opaque") != null
                || PhysicalTableCatalog.configuredNamespace("pg", "{\"dataBase\":\"postgres\"}") != null
                || !"sales".equals(PhysicalTableCatalog.configuredNamespace("mysql", "{\"dataBase\":\"sales\"}"))
                || !"actual".equals(PhysicalTableCatalog.configuredNamespace("mysql",
                "{\"urlType\":\"jdbcUrl\",\"jdbcUrl\":\"jdbc:mysql://localhost:3306/actual?ssl=false\",\"dataBase\":\"stale\"}")))
            throw new AssertionError("Qualifier and identifier escaping must bind to the selected namespace");
    }

    private static void verifyBusinessAndPhysicalNames(int size) throws Exception {
        var opens = new AtomicInteger();
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource authorize(Scope scope) { return new Datasource("11", "fixture", "1", "mysql"); }
            @Override protected PhysicalTableCatalog openCatalog(long id) {
                opens.incrementAndGet();
                var tables = new ArrayList<DatasetTableDTO>(size);
                for (int index = 0; index < size - 6; index++) {
                    var table = new DatasetTableDTO();
                    table.setTableName("api_组织" + index + "_用户表");
                    tables.add(table);
                }
                for (var name : List.of("per_auth_busi_user", "per_user_role", "per_user_variable",
                        "per_user_platform", "per_user_mfa", "per_user")) {
                    var table = new DatasetTableDTO();
                    table.setTableName(name);
                    tables.add(table);
                }
                return new PhysicalTableCatalog(tables, name -> { throw new AssertionError("Discovery read fields: " + name); });
            }
        };
        var scope = AiDatasourceTools.Scope.editor("11", "1", false);
        var search = DatasetSqlTableSearch.tool(metadata);
        var json = new ObjectMapper();
        var result = json.readTree(search.execute(scope, Map.of("terms", "用户,用户表,user,users,账号"),
                () -> {}, Long.MAX_VALUE));
        var candidates = result.path("candidates");
        if (candidates.size() != 5 || !result.path("more").asBoolean()
                || !candidates.findValuesAsText("table").contains("per_user")
                || candidates.findValuesAsText("table").stream().noneMatch(name -> name.contains("用户表"))) {
            throw new AssertionError("Expected both physical and business-name candidates in " + size + " tables: " + result);
        }
        var exact = json.readTree(search.execute(scope, Map.of("terms", "用户,PER_USER,USER"), () -> {}, Long.MAX_VALUE));
        if (!"per_user".equals(exact.at("/candidates/0/table").asText()) || opens.get() != 1) {
            throw new AssertionError("Expected an exact physical name and one authorized directory read: " + exact);
        }
    }

    private static String call(AiConversationScene.ToolExecution turn, String name, String key, String value) {
        return turn.execute(name, Map.of(key, value), () -> {}, System.currentTimeMillis() + 10000);
    }
}
