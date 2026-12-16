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
        verifyOracleProposal();
        verifyDialectBindingAndProjection();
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
                    for (String name : List.of("per_user_a", "per_user_b", "users", "per_username", "superuser")) {
                        var table = new DatasetTableDTO();
                        table.setTableName(name);
                        tables.add(table);
                    }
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
        var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null), new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()), DatasetSqlRelationRegression.registry(java.util.List.of()), DatasetSqlPreviewRegression.assistantPreview());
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
        var plural = json.readTree(call(turn, "search_physical_tables", "terms", "users"));
        if (!plural.path("candidates").findValuesAsText("table").equals(List.of("users", "per_user_a", "per_user_b"))
                || !"users".equals(plural.at("/candidates/1/matchedTerms/0").asText()) || plural.path("more").asBoolean())
            throw new AssertionError("A literal plural precedes complete singular identifier parts: " + plural);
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
        String sql = "SELECT c.channel_id FROM `sales-test`.`Channel_Live` c";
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

    private static void verifyOracleProposal() throws Exception {
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", "oracle"); }
            @Override public Datasource authorize(Scope scope) { return resolve(scope.resourceId()); }
            @Override protected PhysicalTableCatalog openCatalog(long id) {
                var table = new DatasetTableDTO();
                table.setTableName("order.items");
                return new PhysicalTableCatalog("Sales", List.of(table), name -> {
                    var field = new TableField();
                    field.setOriginName("net.amount");
                    field.setFieldType("INTEGER");
                    return List.of(field);
                });
            }
        };
        var preview = new io.dataease.dataset.manage.DatasetDataManage() {
            boolean allowed;
            @Override public String previewAssistantSql(io.dataease.api.dataset.dto.PreviewSqlDTO request, long deadline) {
                if (!allowed) throw new AssertionError("Rejected SQL reached preview");
                return "PREVIEW_PASS";
            }
        };
        var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null),
                new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()), preview);
        var context = scene.resolve("11", "");
        var turn = scene.beginTurn(context);
        var json = new ObjectMapper();
        String qualified = "SELECT o.\"net.amount\" FROM \"Sales\".\"order.items\" o";
        for (var rejected : List.of(Map.entry(qualified, "table_unchecked"),
                Map.entry(qualified.replace("Sales", "Other"), "namespace"),
                Map.entry(qualified.replace("\"Sales\".", ""), "namespace"), Map.entry("SELECT broken FROM", "parse"),
                Map.entry("SELECT aBoRt_SeSsIoN(1)", "read_query"), Map.entry("SELECT CANCEL_SESSION(1)", "read_query"))) {
            var params = Map.of("sql", rejected.getKey());
            String payload = turn.execute("propose_sql", params, () -> {}, Long.MAX_VALUE);
            var verdict = json.readTree(payload);
            var step = new io.dataease.api.ai.conversation.AiConversationDtos.Tool("p", "propose_sql", "SUCCEEDED", params, payload);
            if (!"INVALID".equals(verdict.path("status").asText()) || !rejected.getValue().equals(verdict.path("code").asText())
                    || scene.applicable(scene.result(context, "", List.of(step), "node", "draft")))
                throw new AssertionError("Expected rejection " + rejected.getValue() + ": " + payload);
            if (rejected.getKey().equals(qualified)) call(turn, "get_table_fields", "table", "order.items");
        }
        preview.allowed = true;
        var verified = json.readTree(call(turn, "propose_sql", "sql", qualified));
        if (!"PREVIEW_PASS".equals(verified.path("status").asText())
                || !List.of("net.amount").equals(json.convertValue(verified.at("/references/order.items"), List.class)))
            throw new AssertionError("Quoted names with dots must remain individual physical identifiers: " + verified);
        assertStatus(turn, "propose_sql", "sql", qualified + " LIMIT 10", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", qualified.replace("SELECT", "SELECT TOP 10"), "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", qualified + " FETCH FIRST 10 ROWS ONLY", "PREVIEW_PASS");
    }

    private static void verifyDialectBindingAndProjection() throws Exception {
        var source = new java.util.concurrent.atomic.AtomicReference<>("pg");
        var reads = new ArrayList<String>();
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", source.get()); }
            @Override public Datasource authorize(Scope scope) { return resolve(scope.resourceId()); }
            @Override protected PhysicalTableCatalog openCatalog(long id) {
                var tables = new ArrayList<DatasetTableDTO>();
                for (String name : List.of("Orders", "History", "Order]Headers", "Order`Headers", "other.per_user")) {
                    var table = new DatasetTableDTO();
                    table.setTableName(name);
                    table.setName("Orders".equals(name) ? "Active sales" : "");
                    tables.add(table);
                }
                return new PhysicalTableCatalog("Sales", "Sales", tables, name -> {
                    reads.add(name);
                    if ("History".equals(name)) return List.of(field("NetAmount"), field("netamount"));
                    return List.of(field("NetAmount"), field("Label]Text"), field("Label`Text"));
                });
            }
        };
        var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null),
                new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()), DatasetSqlPreviewRegression.assistantPreview());
        var context = scene.resolve("11", "");
        var discoveryTurn = scene.beginTurn(context, "查询所有用户");
        call(discoveryTurn, "search_registered_tables", "terms", "user");
        // The catalog contains a literal dotted name. Finding per_user must not authorize that separate table.
        assertStatus(discoveryTurn, "get_table_fields", "table", "other.per_user", "table_outside_task");
        var turn = scene.beginTurn(context, "Summarize active sales");
        assertStatus(turn, "search_physical_tables", "terms", "query,表", "CLARIFY_SEARCH_TERM");
        assertStatus(turn, "get_table_fields", "table", "History", "table_outside_task");
        if (!reads.isEmpty()) throw new AssertionError("A read outside task scope reached the driver: " + reads);
        var choice = scene.beginTurn(context, "1", List.of("Orders"));
        assertStatus(choice, "propose_sql", "sql", "SELECT COUNT(*) FROM \"Sales\".\"Orders\"", "PREVIEW_PASS");
        assertStatus(choice, "propose_sql", "sql", "SELECT COUNT(*) FROM \"Orders\"", "PREVIEW_PASS");
        if (!reads.isEmpty()) throw new AssertionError("A catalog check should not read every field");
        assertStatus(choice, "propose_sql", "sql", "SELECT * FROM \"Sales\".\"History\"", "table_unchecked");
        String discovery = call(turn, "search_physical_tables", "terms", "active sales");
        if (!discovery.contains("Orders")) throw new AssertionError(discovery);
        turn.execute("get_named_table_fields", Map.of("table", "Orders", "fields", "NetAmount"), () -> {}, Long.MAX_VALUE);
        assertStatus(turn, "propose_sql", "sql", "SELECT o.* FROM \"Sales\".\"Orders\" o", "PREVIEW_PASS");
        call(turn, "get_table_fields", "table", "Orders");
        assertStatus(turn, "propose_sql", "sql", "SELECT o.* FROM \"Sales\".\"Orders\" o", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "SELECT COUNT(*) FROM \"Sales\".\"Orders\"", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "SELECT NetAmount FROM \"Sales\".\"Orders\"", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "SELECT \"NetAmount\" FROM \"Catalog\".\"Sales\".\"Orders\"", "namespace");
        assertStatus(turn, "propose_sql", "sql", "SELECT \"NetAmount\" FROM \"Sales\".\"Orders\" LIMIT 1, 10", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "SELECT \"NetAmount\" FROM \"Sales\".\"Orders\" LIMIT 10 OFFSET 1", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "WITH x AS (SELECT \"NetAmount\" AS \"Total\" FROM \"Sales\".\"Orders\") "
                + "SELECT x.\"Total\" AS sales FROM x ORDER BY sales", "PREVIEW_PASS");
        assertStatus(turn, "propose_sql", "sql", "SELECT \"NetAmount\" FROM \"Sales\".\"Orders\" "
                + "WHERE $DE_PARAM{\"NetAmount\" = $[amount]} AND \"NetAmount\" > ${minimum} "
                + "AND \"NetAmount\" <> $f2cde[visible]", "MANUAL_VALIDATION_REQUIRED");

        String draft = "SELECT \"NetAmount\" AS subtotal FROM \"Sales\".\"Orders\"";
        var editing = scene.resolve("11", draft);
        var cte = scene.resolve("11", "WITH \"History\" AS (SELECT \"NetAmount\" FROM \"Sales\".\"Orders\") SELECT \"NetAmount\" FROM \"History\"");
        var cteTurn = scene.beginTurn(cte, "Repair this draft");
        assertStatus(cteTurn, "get_table_fields", "table", "History", "table_outside_task");
        var revision = scene.beginTurn(editing, "rename subtotal");
        call(revision, "get_table_fields", "table", "Orders");
        String changed = "SELECT \"NetAmount\" AS total FROM \"Sales\".\"Orders\"";
        assertStatus(revision, "propose_sql", "sql", changed, "PREVIEW_PASS");
        assertStatus(revision, "propose_sql", "sql", changed.replace(" AS total", " AS another"), "PREVIEW_PASS");

        var joined = scene.beginTurn(editing, "Compare the draft with History");
        call(joined, "get_table_fields", "table", "Orders");
        call(joined, "get_table_fields", "table", "History");
        String join = " FROM \"Sales\".\"Orders\" o JOIN \"Sales\".\"History\" h ON o.\"NetAmount\" = h.\"NetAmount\"";
        String report = "SELECT o.\"Label]Text\", COUNT(*)" + join + " WHERE h.netamount > 0 GROUP BY o.\"Label]Text\"";
        var json = new ObjectMapper();
        var verified = json.readTree(call(joined, "propose_sql", "sql", report));
        if (!"PREVIEW_PASS".equals(verified.path("status").asText())
                || !java.util.Set.of("NetAmount", "Label]Text").equals(json.convertValue(verified.at("/references/Orders"), java.util.Set.class))
                || !java.util.Set.of("NetAmount", "netamount").equals(json.convertValue(verified.at("/references/History"), java.util.Set.class)))
            throw new AssertionError("Record the fields used in projection, joins, filters and grouping against their own tables: " + verified);
        // The engine resolves missing names; the assistant must not invent evidence for them.
        var unresolved = json.readTree(call(joined, "propose_sql", "sql", report.replace("WHERE h.netamount", "WHERE o.netamount")));
        if (!"PREVIEW_PASS".equals(unresolved.path("status").asText())
                || unresolved.at("/references/Orders").toString().contains("netamount"))
            throw new AssertionError("Unexpected field evidence: " + unresolved);

        source.set("sqlServer");
        var brackets = scene.beginTurn(scene.resolve("11", ""), "Show Label]Text in Order]Headers");
        call(brackets, "get_table_fields", "table", "Order]Headers");
        assertStatus(brackets, "propose_sql", "sql", "SELECT [Label]]Text] FROM [Sales].[Order]]Headers]", "PREVIEW_PASS");
        assertStatus(brackets, "propose_sql", "sql", "SELECT \"Label]Text\" FROM [Sales].[Order]]Headers]", "identifier");

        source.set("mysql");
        var ticks = scene.beginTurn(scene.resolve("11", ""), "Show Label`Text in Order`Headers");
        call(ticks, "get_table_fields", "table", "Order`Headers");
        assertStatus(ticks, "propose_sql", "sql", "SELECT `Label``Text` FROM `Order``Headers`", "PREVIEW_PASS");
        var wrong = json.readTree(call(ticks, "propose_sql", "sql", "SELECT `Label``Text` FROM `Other`.`Order``Headers`"));
        if (!"namespace".equals(wrong.path("code").asText())) throw new AssertionError(wrong);
        String reference = wrong.path("expectedTableReference").asText();
        if (!"`Sales`.`Order``Headers`".equals(reference)) throw new AssertionError(wrong);
        assertStatus(ticks, "propose_sql", "sql", "SELECT `Label``Text` FROM " + reference, "PREVIEW_PASS");
        assertStatus(ticks, "propose_sql", "sql", "SELECT `Label``Text` FROM `Sales`.`Order``Headers` LIMIT 10 OFFSET 1", "PREVIEW_PASS");
        var ambiguous = scene.beginTurn(scene.resolve("11", ""), "Show History");
        ambiguous.execute("get_named_table_fields", Map.of("table", "History", "fields", "NetAmount"), () -> {}, Long.MAX_VALUE);
        assertStatus(ambiguous, "propose_sql", "sql", "SELECT `NetAmount` FROM `Sales`.`History`", "PREVIEW_PASS");

        var cross = scene.resolve(new io.dataease.api.ai.conversation.AiConversationDtos.Open(
                "dataset-sql", "11", "node", "", null, null, true));
        var calcite = scene.beginTurn(cross, "Show NetAmount in Orders");
        call(calcite, "get_table_fields", "table", "Orders");
        assertStatus(calcite, "propose_sql", "sql", "SELECT `NetAmount` FROM `Orders`", "PREVIEW_PASS");
        var qualified = json.readTree(call(calcite, "propose_sql", "sql", "SELECT `NetAmount` FROM `Sales`.`Orders`"));
        if (!"namespace".equals(qualified.path("code").asText()) || !"`Orders`".equals(qualified.path("expectedTableReference").asText()))
            throw new AssertionError("A cross-source correction must keep the physical name without the source schema: " + qualified);
    }

    private static TableField field(String name) {
        var field = new TableField();
        field.setOriginName(name);
        field.setFieldType("INTEGER");
        return field;
    }

    private static void assertStatus(AiConversationScene.ToolExecution turn, String name, String key, String value, String expected)
            throws Exception {
        var result = new ObjectMapper().readTree(call(turn, name, key, value));
        String actual = result.path("code").asText(result.path("status").asText());
        if (!expected.equals(actual)) throw new AssertionError(value + " expected " + expected + " but got " + result);
    }

    private static void verifyQuotedNames() {
        var table = new DatasetTableDTO();
        table.setTableName("Order.\"Items");
        String schema = PhysicalTableCatalog.configuredNamespace("dm", "{\"schema\":\"wei.test\",\"customDriver\":{}}");
        var catalog = new PhysicalTableCatalog(schema, List.of(table), name -> { throw new AssertionError(name); });
        if (catalog.isDefaultNamespace() || !table.getTableName().equals(catalog.resolveTable("\"wei.test\".\"Order.\"\"Items\""))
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
            @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", "mysql"); }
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
        var refined = json.readTree(search.execute(scope, Map.of("terms", "用户,PER_USER,USER"), () -> {}, Long.MAX_VALUE));
        var additions = refined.path("candidates").findValuesAsText("table");
        if (additions.size() != 5 || !Collections.disjoint(candidates.findValuesAsText("table"), additions)
                || refined.path("previouslyReturned").asInt() == 0 || opens.get() != 1) {
            throw new AssertionError("A different clue set must fill its five places with unseen matches using the same directory: " + refined);
        }
        var fresh = AiDatasourceTools.Scope.editor("11", "1", false);
        var exact = json.readTree(search.execute(fresh, Map.of("terms", "用户,PER_USER,USER"), () -> {}, Long.MAX_VALUE));
        if (!"per_user".equals(exact.at("/candidates/0/table").asText()))
            throw new AssertionError("Exact physical names should rank first in a fresh turn: " + exact);
        if (size == 591) {
            var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null),
                    new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                    DatasetSqlRelationRegression.registry(List.of()), DatasetSqlPreviewRegression.assistantPreview());
            var turn = scene.beginTurn(scene.resolve("11", ""), "查询所有用户");
            var translated = json.readTree(call(turn, "search_physical_tables", "terms", "user"));
            var returned = translated.path("candidates").findValuesAsText("table");
            if (!translated.path("more").asBoolean() || !returned.containsAll(List.of("per_user", "per_user_role")))
                throw new AssertionError("English clues from a Chinese question must reach physical search: " + translated);
            var omitted = List.of("per_auth_busi_user", "per_user_role", "per_user_variable",
                    "per_user_platform", "per_user_mfa", "per_user").stream().filter(name -> !returned.contains(name)).findFirst().orElseThrow();
            var repeated = json.readTree(call(turn, "search_physical_tables", "terms", "USER， user"));
            if (!repeated.path("candidates").isEmpty() || !repeated.path("more").asBoolean()
                    || repeated.path("previouslyReturned").asInt() != returned.size())
                throw new AssertionError("An equivalent clue must not turn the omitted physical table into the next page: " + repeated);
            assertStatus(turn, "get_table_fields", "table", omitted, "table_outside_task");
            var narrowed = json.readTree(call(turn, "search_physical_tables", "terms", "user," + omitted));
            var revisited = json.readTree(call(turn, "search_physical_tables", "terms", "user"));
            if (!narrowed.path("candidates").findValuesAsText("table").equals(List.of(omitted))
                    || !revisited.path("candidates").isEmpty() || revisited.path("more").asBoolean()
                    || revisited.path("previouslyReturned").asInt() != returned.size() + 1)
                throw new AssertionError("A repeated clue must account for intervening discoveries without paging: " + narrowed + revisited);
        }
    }

    private static String call(AiConversationScene.ToolExecution turn, String name, String key, String value) {
        return turn.execute(name, Map.of(key, value), () -> {}, System.currentTimeMillis() + 10000);
    }
}
