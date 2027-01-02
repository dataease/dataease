package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.support.AiErrors;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.datasource.provider.DatasourceExecutionVersion;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration.DatasourceType;
import io.dataease.i18n.Translator;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import org.springframework.context.support.StaticMessageSource;

import java.sql.DriverManager;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Open multiple editor contexts on the same source revision and interleave model-facing tool calls. */
public final class EditorDialectProfileRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern NUMBERED_PAGE = Pattern.compile("(?i)ROW_NUMBER\\s*\\(\\s*\\)\\s*OVER\\s*\\(");
    private static final Pattern OFFSET_PAGE = Pattern.compile("(?i)OFFSET\\s+2\\s+ROWS\\s+FETCH\\s+NEXT\\s+2\\s+ROWS\\s+ONLY");
    private static final Pattern SQL_EXAMPLE = Pattern.compile("(?is)```sql\\s+(SELECT\\b.*?)```");
    private static final Pattern DISTINCT_ON_EXAMPLE = Pattern.compile("SELECT DISTINCT ON \\([^`;]+");

    private static final class Source extends AiDatasourceTools {
        final AtomicInteger probes = new AtomicInteger();
        DatasourceType connector;
        DatasourceExecutionVersion version;
        final CoreDatasource engine = new CoreDatasource();
        boolean engineConfigured = true;

        Source() {
            super(null, null, null, null);
            engine.setId(91L);
        }

        @Override public Datasource resolve(String id) {
            check("11".equals(id), "Metadata must stay on the selected datasource");
            return new Datasource(id, "Orders", "1", connector.getType());
        }

        @Override public TableFields fields(Scope scope, String table, boolean nativeType) {
            authorize(scope);
            if (DatasourceConfiguration.usesDeEngine(connector.getType())) {
                if (!"Sales (Q1)".equals(table)) throw AiErrors.error("forbidden");
                return new TableFields(table, List.of(new Field("Margin (%)", "INTEGER", "Margin (%)")));
            }
            return new TableFields(table, List.of(new Field("ID", "INTEGER", "Order identifier")));
        }

        @Override protected DatasourceExecutionVersion readExecutionVersion(long id, String type,
                Consumer<DatasourceExecutionVersion> onPartial) {
            check(id == 11 && type.equals(connector.getType()), "Unexpected version probe for " + type + "/" + id);
            probes.incrementAndGet();
            return version;
        }

        @Override protected DatasourceExecutionVersion readEngineVersion(long id, String type, Consumer<DatasourceExecutionVersion> onPartial) {
            check(id == 91 && type.equals(engine.getType()), "Expected the configured import engine");
            probes.incrementAndGet();
            return version;
        }

        Editor open(AiConversationScene scene, String databaseVersion, Integer level, boolean cross) throws Exception {
            version = new DatasourceExecutionVersion(databaseVersion, level);
            int before = probes.get();
            var request = request(scene, cross);
            Context context = scene.resolve(request);
            boolean imported = DatasourceConfiguration.usesDeEngine(connector.getType());
            int expected = cross || imported && !engineConfigured ? 0 : 1;
            check(probes.get() == before + expected, "Unexpected probe count opening " + scene.code() + "/" + version);
            String dialect = imported ? DatasourceType.valueOf(engine.getType()).getName() : connector.getName();
            return new Editor(scene, context, cross ? "Apache Calcite" : dialect);
        }

        Open request(AiConversationScene scene, boolean cross) throws Exception {
            if (scene.code().equals("dataset-sql")) return new Open(scene.code(), "11", "orders", "", null, null, cross);
            var request = JSON.readValue(CalcFieldRegression.opening().replace("\"isCross\":false", "\"isCross\":" + cross), Open.class);
            if (DatasourceConfiguration.usesDeEngine(connector.getType())) {
                var dataset = request.calcField().dataset();
                var node = dataset.getUnion().getFirst();
                var table = node.getCurrentDs();
                table.setType(connector == DatasourceType.API ? "db" : null);
                table.setTableName("Sales (Q1)");
                table.setInfo("{\"table\":\"Sales (Q1)\",\"sql\":\"\"}");
                for (var field : List.of(node.getCurrentDsFields().getFirst(), dataset.getAllFields().getFirst())) {
                    field.setName("Margin (%)");
                    field.setOriginName("Margin (%)");
                }
            }
            return request;
        }
    }

    private record Editor(AiConversationScene scene, Context context, String dialect) {
        JsonNode call(String tool, Map<String, String> args) throws Exception {
            JsonNode result = JSON.readTree(scene.beginTurn(context).execute(tool, args, () -> {}, Long.MAX_VALUE));
            check(dialect.equals(result.path("dialect").asText()), scene.code() + " returned a different dialect: " + result);
            return result;
        }

        List<String> firstPage(String query) throws Exception {
            return call("list_dialect_topics", Map.of("query", query, "offset", "0")).path("topics").findValuesAsText("id");
        }

        Set<String> topics(String query) throws Exception {
            var ids = new HashSet<String>();
            int offset = 0;
            while (true) {
                var page = call("list_dialect_topics", Map.of("query", query, "offset", Integer.toString(offset)));
                var topics = page.path("topics");
                check(topics.isArray() && topics.size() <= 8, "Invalid topic page: " + page);
                for (var topic : topics) {
                    String id = topic.path("id").asText();
                    check(!id.isBlank() && ids.add(id) && !topic.path("whenToRead").asText().isBlank(),
                            "Duplicate or incomplete topic: " + topic);
                }
                if (!page.has("nextOffset")) return ids;
                int next = page.path("nextOffset").asInt();
                check(next > offset && next == ids.size(), "Invalid nextOffset: " + page);
                offset = next;
            }
        }

        String article(String id) throws Exception {
            var args = Map.of("topic", id);
            var guide = call("read_dialect_guide", args);
            var key = "date".equals(id) ? "date" : "body";
            String body = guide.path(key).asText();
            check(id.equals(guide.path("topic").asText()) && !body.isBlank(), "Missing article: " + guide);
            check(!body.contains("{{shared") && !body.contains("{{month_bucket}}"),
                    dialect + "/" + id + " exposed an unexpanded reference");
            if ("dataset-sql".equals(scene.code())) {
                var legacy = call("read_sql_guide", args);
                String legacyKey = "identifiers".equals(id) ? id : key;
                check(body.equals(legacy.path(legacyKey).asText()), "Legacy SQL guide selected a different " + id + " article");
                if ("date".equals(id)) {
                    var monthly = call("read_sql_guide", Map.of("topic", "monthly"));
                    check(body.equals(monthly.path("date").asText()) && monthly.path("example").asText().contains("GROUP BY"),
                            "Legacy monthly SQL example lost the editor's date article or month bucket");
                }
            }
            return body;
        }

        String discover(String query, String id) throws Exception {
            check(topics(query).contains(id), scene.code() + " could not find " + id + " for " + query + " in " + dialect);
            return article(id);
        }

        void expectExample(String id, String example) throws Exception {
            check(discover(example, id).contains(example), dialect + "/" + id + " lost the example " + example);
        }
    }

    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        var source = new Source();
        var engine = new EngineManage() {
            @Override public CoreDatasource deEngine() { return source.engineConfigured ? source.engine : null; }
        };
        var dialects = new AiQueryDialect(engine, null);
        sharedStringLengthResources(dialects);
        var sql = new AiDatasetSqlScene(source, dialects, new DatasetSqlSemanticTools(source, DatasetSqlSemanticRegression.registry()), null, DatasetSqlPreviewRegression.assistantPreview());
        var calc = new CalcFieldRegression().scene(source, dialects);
        try {
            for (var scene : List.<AiConversationScene>of(sql, calc)) {
                stringLength(source, scene);
                guideLookup(source, scene);
                imports(source, scene);
                oracle(source, scene);
                sqlServer(source, scene);
                clickHouse(source, scene);
                mongo(source, scene);
                mysqlQueryTopics(source, scene);
                postgresqlProvider(source, scene);
                postgresqlQueryTopics(source, scene);
            }
        } finally {
            calc.close();
            source.closeVersionReaders();
        }
    }

    private static void sharedStringLengthResources(AiQueryDialect dialects) {
        for (var type : List.of(DatasourceType.mysql, DatasourceType.TiDB)) {
            var dialect = dialects.resolve(type.getType(), false);
            String adapter = dialect.adapter();
            String declaration = AiPromptResources.read("dialects/" + adapter + "/topics/string-length.md");
            check("{{shared}}".equals(declaration), adapter + " must explicitly select the shared string-length guide");
            var topic = dialect.topics().get("string-length");
            check(topic != null && topic.title().equals("文本字符数与字节数") && topic.whenToRead().contains("CHARACTER_LENGTH"),
                    adapter + " must publish the shared guide's original title and reading condition");
        }
    }

    private static void stringLength(Source source, AiConversationScene scene) throws Exception {
        for (var type : List.of(DatasourceType.mysql, DatasourceType.TiDB)) {
            source.connector = type;
            String version = type == DatasourceType.mysql ? "8.0.46" : "8.5.3";
            var known = source.open(scene, version, null, false);
            var unknown = source.open(scene, null, null, false);
            String body = known.discover("字符长度", "string-length");
            check(known.firstPage("字节 长度 字符串").contains("string-length"), "Missing length guide on the first page");
            check(known.firstPage("LENGTH").getFirst().equals("string-length"), "Prefer the LENGTH definition to a nested call");
            for (String query : List.of("字符长度", "字符串字节长度", "字符数", "CHARACTER_LENGTH", "OCTET_LENGTH")) {
                check(known.discover(query, "string-length").equals(body) && unknown.discover(query, "string-length").equals(body),
                        type + " returned a different length guide for " + query);
            }
            check(body.contains("CHAR_LENGTH('订单'), LENGTH('订单')` 返回 2 和 6")
                            && body.contains("BIT_LENGTH('月')` 为 24") && body.contains("NULL"),
                    type + " lost its utf8mb4 examples or NULL behavior");
            var cross = source.open(scene, version, null, true);
            check(!cross.topics("OCTET_LENGTH").contains("string-length") && "UNKNOWN_TOPIC".equals(
                    cross.call("read_dialect_guide", Map.of("topic", "string-length")).path("status").asText()),
                    "Cross-source Calcite exposed " + type + "'s length guide");
        }
        for (var type : List.of(DatasourceType.mariadb, DatasourceType.StarRocks, DatasourceType.mongo)) {
            source.connector = type;
            var editor = source.open(scene, null, null, false);
            String id = type == DatasourceType.mongo ? "ref-string-functions" : "ref-string-functions-1";
            check(editor.discover("字符长度", id).equals(editor.discover("CHARACTER_LENGTH", id)),
                    type + " returned different articles for the business term and the function name");
        }
        System.out.println("PASS " + scene.code() + " five product-specific length searches, MySQL/TiDB aliases and Calcite isolation");
    }

    private static void guideLookup(Source source, AiConversationScene scene) throws Exception {
        source.connector = DatasourceType.mysql;
        var mysql = source.open(scene, "8.0.46", null, false);
        check(mysql.firstPage("LEFT RIGHT").getFirst().equals("text-transform"), "Prefer string functions to JOIN examples");
        check(mysql.firstPage("LEFT JOIN").getFirst().equals("query-blocks"), "Prefer the JOIN phrase to the LEFT function");
        check(mysql.firstPage("RLIKE TRIM").containsAll(List.of("text-search", "text-transform")),
                "An infix operator can be in a different topic from the function");
        check(mysql.firstPage("ST_Intersects ST_GeometryFromText").containsAll(List.of("spatial-analysis", "spatial-format")),
                "Missing names in a table or alias list");
        check(mysql.firstPage("SUBSTR CURRENT_DATE DATE_FORMAT").containsAll(List.of("text-transform", "datetime-arithmetic", "calendar")),
                "Missing a standalone alias or optional signature");
        source.connector = DatasourceType.TiDB;
        var tidb = source.open(scene, null, null, false);
        check(tidb.firstPage("计算 DATEDIFF").contains("datetime-arithmetic"), "Missing date arithmetic");
        check(tidb.firstPage("计算 WEIGHT_STRING").contains("text-encoding"), "Nested parameters should not hide a function");
        source.connector = DatasourceType.h2;
        var h2 = source.open(scene, null, null, false);
        check(h2.firstPage("LEFT RIGHT").getFirst().equals("string-upper"), "Prefer headings to JOIN options");
        check(h2.firstPage("CAST SUBSTRING").containsAll(List.of("grammar-simple-case", "string-stringencode")),
                "Examples should not displace function definitions");
        check(h2.firstPage("TIMESTAMPADD TIMESTAMPDIFF").containsAll(List.of("datetime-current-date", "datetime-datediff")),
                "Missing alternative function names from grammar signatures");
        check(h2.firstPage("UNION ALL").getFirst().equals("queries-select"),
                "A comparison with ALL should not displace the UNION ALL syntax");
    }

    private static void imports(Source source, AiConversationScene scene) throws Exception {
        for (var type : List.of(DatasourceType.API, DatasourceType.Excel, DatasourceType.ExcelRemote)) {
            source.connector = type;
            source.engine.setType("sqlServer");
            source.engine.setUpdateTime(1L);
            var imported = source.open(scene, "16.0.4140.3", 160, false);
            var partial = source.open(scene, null, 120, false);
            var cross = source.open(scene, null, null, true);
            check(hasFrom(imported.discover("GENERATE_SERIES", "compatibility"), "GENERATE_SERIES"), "Missing level 160 article");
            check(partial.discover("兼容", "compatibility").contains("UNION ALL"), "Missing level 120 article");
            check(imported.topics("*").contains("compatibility") && !cross.topics("*").contains("compatibility"),
                    "Paged directory does not match the execution engine");
            check(OFFSET_PAGE.matcher(imported.discover("OFFSET", "pagination")).find(), "Expected SQL Server 2012+ paging");
            check(cross.discover("分页", "pagination").contains("Calcite"), "Expected bundled Calcite paging");

            check(imported.discover("自然年月", "date").contains("CONVERT(char(7)"), "Expected SQL Server month expression");
            if (scene instanceof AiDatasetSqlScene) {
                var restored = JSON.readValue(JSON.writeValueAsString(imported.context()), Context.class);
                check(imported.article("compatibility").equals(new Editor(scene, restored, imported.dialect()).article("compatibility")),
                        "Restored SQL context lost its engine or observed version");
            } else {
                var result = JSON.readTree(scene.beginTurn(imported.context()).execute("propose_calc_field",
                        Map.of("name", "Double margin", "expression", "[Margin (%)] * 2", "deType", "2", "groupType", "q"),
                        () -> {}, Long.MAX_VALUE));
                check("DETAIL_PASS".equals(result.path("status").asText())
                        && "[102] * 2".equals(result.path("boundExpression").asText()), "Imported formula lost its selected field");
                if (type == DatasourceType.Excel) checkImportedScope(source, scene);
            }
            source.engine.setUpdateTime(2L);
            expectScopeChange(imported);
            source.engine.setType("pg");
            expectScopeChange(partial);
            var postgres = source.open(scene, "17.4", null, false);
            check(postgres.discover("自然年月", "date").contains("date_trunc"), "Expected PostgreSQL month expression");
            check(cross.article("pagination").contains("Calcite"), "Changing the engine invalidated cross-source editing");
        }
        source.engineConfigured = false;
        try {
            if (scene instanceof AiDatasetSqlScene) {
                var unconfigured = scene.resolve(source.request(scene, false));
                check(unconfigured.instruction().contains("\"sqlGenerationSupported\":false"), "Unconfigured engine allowed SQL generation");
            } else {
                try {
                    scene.resolve(source.request(scene, false));
                    throw new AssertionError("Unconfigured engine allowed formula generation");
                } catch (AiErrors.Failure failure) {
                    check("calc_dialect_manual".equals(failure.safeCode()), "Missing manual-validation guidance");
                }
            }
        } finally {
            source.engineConfigured = true;
        }
        System.out.println("PASS " + scene.code() + " API/local/remote imports, versioned SQL Server and PostgreSQL articles, Calcite, engine replacement and unconfigured engine");
    }

    private static void checkImportedScope(Source source, AiConversationScene scene) throws Exception {
        var request = source.request(scene, false);
        var node = request.calcField().dataset().getUnion().getFirst();
        node.getCurrentDs().setTableName("Sales (Q2)");
        node.getCurrentDs().setInfo("{\"table\":\"Sales (Q2)\"}");
        expectOpenFailure(scene, request, "forbidden");

        request = source.request(scene, false);
        node = request.calcField().dataset().getUnion().getFirst();
        node.getCurrentDsFields().getFirst().setOriginName("Cost (%)");
        expectOpenFailure(scene, request, "calc_fields_invalid");

        request = source.request(scene, false);
        node = request.calcField().dataset().getUnion().getFirst();
        node.getCurrentDs().setTableName("A".repeat(65));
        node.getCurrentDs().setInfo(JSON.writeValueAsString(Map.of("table", "A".repeat(65))));
        expectOpenFailure(scene, request, "calc_table_invalid");

        request = source.request(scene, false);
        request.calcField().dataset().getUnion().getFirst().getCurrentDs().setType("db");
        source.connector = DatasourceType.mysql;
        try {
            expectOpenFailure(scene, request, "calc_table_invalid");
        } finally {
            source.connector = DatasourceType.Excel;
        }
    }

    private static void expectOpenFailure(AiConversationScene scene, Open request, String code) {
        try {
            scene.resolve(request);
            throw new AssertionError("Expected opening to fail with " + code);
        } catch (AiErrors.Failure failure) {
            check(code.equals(failure.safeCode()), "Expected " + code + " but got " + failure.safeCode());
        }
    }

    private static void expectScopeChange(Editor previous) throws Exception {
        try {
            previous.article("pagination");
            throw new AssertionError("Reconfigured engine allowed a tool read in the previous context");
        } catch (AiErrors.Failure failure) {
            check("scope_changed".equals(failure.safeCode()), "Expected scope_changed");
        }
    }

    private static void oracle(Source source, AiConversationScene scene) throws Exception {
        source.connector = DatasourceType.oracle;
        var old = source.open(scene, "11.2.0.4.0", null, false);
        var modern = source.open(scene, "19.23.0.0.0", null, false);
        var unknown = source.open(scene, null, null, false);
        var cross = source.open(scene, "11.2.0.4.0", null, true);
        int before = source.probes.get();

        pagination(modern, true);
        pagination(old, false);
        check(modern.firstPage("REF").contains("ref-reference-6"), "Topic ID prefixes displaced the REF definition");
        String safe = unknown.discover("分页", "pagination");
        check(NUMBERED_PAGE.matcher(safe).find() && safe.contains("12c"), "Unknown Oracle needs portable paging and the 12c boundary");
        check(cross.article("pagination").contains("Calcite"), "Cross-source pagination leaked Oracle");
        check(old.topics("*").equals(modern.topics("*")), "Versioned articles changed the paged catalog's stable IDs");

        if (scene instanceof AiDatasetSqlScene) {
            ObjectNode snapshot = JSON.valueToTree(old.context());
            var restored = new Editor(scene, JSON.treeToValue(snapshot, Context.class), old.dialect());
            pagination(restored, false);
            snapshot.remove("executionVersion");
            var historical = new Editor(scene, JSON.treeToValue(snapshot, Context.class), old.dialect());
            check(safe.equals(historical.article("pagination")), "SQL task snapshots saved without version metadata need the base article");
        }
        check(before == source.probes.get(), "Oracle discovery, authorization or direct reads probed again");
        System.out.println("PASS " + scene.code() + " Oracle 11.2, 19c, unknown and cross-source paging");
    }

    private static void pagination(Editor editor, boolean modern) throws Exception {
        String body = editor.discover(modern ? "OFFSET" : "ROW_NUMBER", "pagination");
        String query = firstExample(body);
        check((modern ? OFFSET_PAGE : NUMBERED_PAGE).matcher(query).find(), editor.scene().code() + " wrong pagination example: " + query);
        // H2 checks the selected article's row order and values on shuffled inputs, independently of vendor version selection.
        boolean oracle = editor.dialect().equals(DatasourceType.oracle.getName());
        try (var db = DriverManager.getConnection("jdbc:h2:mem:orders;MODE=" + (oracle ? "Oracle" : "MSSQLServer"));
             var statement = db.createStatement()) {
            statement.execute("CREATE TABLE orders(order_id INT PRIMARY KEY, amount INT)");
            statement.execute("INSERT INTO orders VALUES (4,7), (1,10), (3,20), (2,5)");
            try (var rows = statement.executeQuery(query)) {
                boolean runningTotal = !oracle && modern;
                check(rows.next() && rows.getInt(1) == 3 && rows.getInt(2) == (runningTotal ? 35 : 20)
                        && rows.next() && rows.getInt(1) == 4 && rows.getInt(2) == (runningTotal ? 42 : 7) && !rows.next(),
                        "Wrong second page for " + editor.dialect() + ": " + query);
            }
        }
        // Search must use the same profile as the directly readable article.
        check(editor.topics("OFFSET 2 ROWS").contains("pagination") == modern, "Pagination search indexed a different version");
    }

    private static void sqlServer(Source source, AiConversationScene scene) throws Exception {
        source.connector = DatasourceType.sqlServer;
        var old = source.open(scene, "10.50.6560.0", 100, false);
        var firstOffset = source.open(scene, "11.0.7462.6", 110, false);
        var level120 = source.open(scene, "16.0.4140.3", 120, false);
        var level130 = source.open(scene, "16.0.4140.3", 130, false);
        var level150 = source.open(scene, "16.0.4140.3", 150, false);
        var level160 = source.open(scene, "16.0.4140.3", 160, false);
        var azure = source.open(scene, "12.0.2000.8", 160, false);
        var unknownLevel = source.open(scene, "16.0.4140.3", null, false);
        var unknownEngine = source.open(scene, null, 160, false);
        var unknown = source.open(scene, null, null, false);
        var cross = source.open(scene, "16.0.4140.3", 160, true);
        int before = source.probes.get();

        pagination(firstOffset, true);
        pagination(old, false);
        pagination(level120, true);
        pagination(unknownLevel, true);
        String portable = unknownEngine.discover("分页", "pagination");
        check(portable.contains("SELECT TOP 2") && portable.contains("2012"), "Unknown SQL Server needs portable paging and the 2012 boundary");
        check(portable.equals(unknown.article("pagination")), "Compatibility level supplied the engine version for pagination");

        String low = level120.discover("兼容", "compatibility");
        String middle = level150.discover("兼容", "compatibility");
        String high = level160.discover("兼容", "compatibility");
        check(low.contains("UNION ALL") && !hasFrom(low, "OPENJSON") && !hasFrom(low, "GENERATE_SERIES"), "Level 120 needs a portable row source");
        check(hasFrom(middle, "OPENJSON") && !hasFrom(middle, "GENERATE_SERIES"), "Level 150 should use OPENJSON");
        check(middle.equals(level130.article("compatibility")), "OPENJSON should become available at level 130");
        check(hasFrom(high, "GENERATE_SERIES"), "Level 160 should show GENERATE_SERIES");
        check(high.equals(azure.article("compatibility")) && high.equals(unknownEngine.article("compatibility")),
                "Engine version changed the observed compatibility profile");
        check(!hasFrom(level120.article("sources"), "GENERATE_SERIES") && !hasFrom(level150.article("sources"), "GENERATE_SERIES")
                && hasFrom(level160.discover("GENERATE_SERIES", "sources"), "GENERATE_SERIES"), "Row source example ignored compatibility");
        check(!hasFrom(level120.discover("OPENJSON", "json-xml"), "OPENJSON") && hasFrom(level130.article("json-xml"), "OPENJSON"),
                "JSON row source example ignored the level 130 threshold");
        check(level120.discover("XSINIL", "json-xml").contains("FOR XML")
                        && level120.topics("sql:column").contains("json-xml"),
                "A lower compatibility level hid supported XML guidance");
        String fallback = unknownLevel.discover("兼容", "compatibility");
        check(fallback.contains("130") && fallback.contains("160") && fallback.equals(unknown.article("compatibility")),
                "Unknown SQL Server compatibility needs explicit prerequisites");
        check(cross.article("pagination").contains("Calcite") && !cross.topics("*").contains("compatibility"),
                "Cross-source catalog inherited SQL Server compatibility articles");
        // The SQL preview wraps these queries in a derived table. The ORDER BY inside OVER is legal.
        for (String guide : List.of(old.article("pagination"), firstOffset.article("pagination"), low, high, fallback,
                level160.article("sources"), level160.article("text"))) {
            String example = firstExample(guide);
            var select = (Select) CCJSqlParserUtil.parse(example);
            boolean hasTop = select instanceof PlainSelect plain && plain.getTop() != null;
            check(select.getOrderByElements() == null || hasTop || select.getOffset() != null,
                    "SQL Server cannot preview this derived table with a bare ORDER BY: " + example);
            if (select instanceof PlainSelect plain) {
                for (var item : plain.getSelectItems()) {
                    check(item.getExpression() instanceof Column || item.getAlias() != null,
                            "SQL Server derived table needs a column name for " + item + " in " + example);
                }
            }
        }
        check(before == source.probes.get(), "SQL Server discovery, authorization or direct reads probed again");
        System.out.println("PASS " + scene.code() + " SQL Server 10.50/11+ paging, independent levels 120/150/160, Azure 12, unknown and Calcite");
    }

    private static boolean hasFrom(String body, String function) {
        return Pattern.compile("(?i)\\bFROM\\s+" + function + "\\s*\\(").matcher(body).find();
    }

    private static void postgresqlProvider(Source source, AiConversationScene scene) throws Exception {
        String rule = AiPromptResources.read("dialects/shared/pg/postgresql-first.md");
        check(rule.contains("PostgreSQL") && rule.contains("兼容模式不改变"),
                "The provider rule must keep PostgreSQL syntax independently of the instance compatibility mode");
        int pgAlternative = rule.indexOf("等价的 PostgreSQL 写法");
        int modeFallback = rule.indexOf("兼容模式的专用写法");
        check(pgAlternative >= 0 && modeFallback > pgAlternative && rule.contains("仍无法解决"),
                "Both editors must exhaust suitable PostgreSQL syntax before trying a confirmed mode-specific expression");
        for (var connector : List.of(DatasourceType.kingbase, DatasourceType.gaussdb)) {
            source.connector = connector;
            String topic = connector == DatasourceType.kingbase ? "ref-oracle" : "connection";
            var known = source.open(scene, "8.0", null, false);
            var unknown = source.open(scene, null, null, false);
            var cross = source.open(scene, "8.0", null, true);
            check(known.context().instruction().contains(rule) && unknown.context().instruction().contains(rule),
                    scene.code() + " needs the PostgreSQL provider rule on its first turn for " + connector);
            check(!cross.context().instruction().contains(rule) && cross.article("pagination").contains("Calcite"),
                    scene.code() + " inherited the native provider rule in cross-source " + connector);
            known.article(topic);
            String reshape = known.article(connector == DatasourceType.kingbase ? "grammar-query" : "advanced")
                    .replaceAll("\\s+", " ");
            int conditionalSum = reshape.indexOf("SUM(CASE WHEN");
            int nativePivot = reshape.indexOf("PIVOT (");
            int unionAll = reshape.indexOf("UNION ALL SELECT shop");
            var nativeUnpivot = Pattern.compile("\\bUNPIVOT (?:INCLUDE NULLS )?\\(").matcher(reshape);
            check(conditionalSum >= 0 && nativePivot > conditionalSum && unionAll >= 0
                            && nativeUnpivot.find() && nativeUnpivot.start() > unionAll,
                    connector + " should offer conditional aggregation and UNION ALL before mode-specific row transforms");
            check(!cross.topics("*").contains(topic), "Cross-source editor exposed the " + connector + " topic " + topic);
        }
        source.connector = DatasourceType.sqlServer;
        check(!source.open(scene, "16.0", 160, false).context().instruction().contains(rule),
                scene.code() + " inherited the PostgreSQL provider rule in SQL Server");
        System.out.println("PASS " + scene.code() + " native Kingbase/GaussDB PostgreSQL guidance and dedicated catalogs, isolated from Calcite and SQL Server");
    }

    private static void mysqlQueryTopics(Source source, AiConversationScene scene) throws Exception {
        for (var type : List.of(DatasourceType.mysql, DatasourceType.mariadb, DatasourceType.TiDB,
                DatasourceType.StarRocks, DatasourceType.mongo)) {
            source.connector = type;
            var editor = source.open(scene, null, null, false);
            editor.expectExample("identifiers", "`sales`.`order lines`.`order`");
            editor.expectExample(type == DatasourceType.TiDB ? "select-pages" : "pagination", "ORDER BY order_id LIMIT 2 OFFSET 2");
            editor.expectExample("date", type == DatasourceType.StarRocks
                    ? "DATE_TRUNC('month', date_column)" : "DATE_FORMAT(date_column, '%Y-%m')");
            switch (type) {
                case mysql, TiDB -> {
                    String date = editor.discover("2025-00-10", "date");
                    check(date.contains("'2025-00'") == (type == DatasourceType.mysql)
                                    && date.contains("均得到 NULL") == (type == DatasourceType.TiDB),
                            type + " lost its zero-month result or inherited the other product's result");
                }
                case mariadb -> editor.expectExample("ref-string-functions-1", "Oracle 模式按字符计数");
                case mongo -> editor.expectExample("identifiers", "o.`address.city`");
                case StarRocks -> editor.expectExample("identifiers", "`default_catalog`.`sales`.`orders`");
            }
        }
    }

    private static void postgresqlQueryTopics(Source source, AiConversationScene scene) throws Exception {
        for (var type : List.of(DatasourceType.pg, DatasourceType.kingbase, DatasourceType.gaussdb)) {
            source.connector = type;
            var editor = source.open(scene, null, null, false);
            editor.expectExample("identifiers", "\"sales\".\"Orders\"");
            editor.expectExample("date", "TO_CHAR(date_column, 'YYYY-MM')");
            String date = editor.article("date");
            check(date.contains("SQL Server 兼容模式") == (type == DatasourceType.kingbase)
                            && date.contains("openGauss 5.0.0 A") == (type == DatasourceType.gaussdb),
                    type + " must keep its own date restrictions alongside the PostgreSQL example");
            String pagingTopic = type == DatasourceType.pg ? "paging" : "pagination";
            if (type == DatasourceType.gaussdb)
                check(editor.firstPage("日期 格式化").contains("cast-2"), "Missing guide matching both business keywords");
            String page = editor.discover("第二页", pagingTopic);
            check(page.contains("ORDER BY order_id LIMIT 2 OFFSET 2"), type + " needs a unique order for the second page");
            if (type == DatasourceType.pg)
                check(page.contains("PostgreSQL 13") && page.contains("WITH TIES"), "Keep the PostgreSQL version boundary");
            String firstRow = editor.discover("每组首行", type == DatasourceType.gaussdb ? "select-clauses" : pagingTopic);
            var example = DISTINCT_ON_EXAMPLE.matcher(firstRow);
            check(example.find() && example.group().startsWith("SELECT DISTINCT ON (customer_id)")
                            && example.group().contains("ORDER BY customer_id, sold_at DESC NULLS LAST, order_id DESC"),
                    type + " needs one example ordering each customer's latest order by time and unique ID");
        }
    }

    private static String firstExample(String body) {
        var sample = SQL_EXAMPLE.matcher(body);
        check(sample.find(), "Missing SQL example in " + body.lines().findFirst().orElse(""));
        return sample.group(1).trim();
    }

    private static void mongo(Source source, AiConversationScene scene) throws Exception {
        source.connector = DatasourceType.mongo;
        var editor = source.open(scene, null, null, false);
        editor.expectExample("identifiers", "o.`address.city`");
        String topic = "ref-information-functions";
        for (String query : List.of("BI Connector 产品版本", "协议兼容号")) {
            check(editor.firstPage(query).contains(topic),
                    scene.code() + " could not find MongoDB BI version information on the first page for " + query);
        }
        String body = editor.article(topic);
        String example = firstExample(body).toUpperCase(Locale.ROOT);
        check(example.contains("VERSION()") && example.contains("@@VERSION_COMMENT"),
                "MongoDB BI needs both the compatibility version and the connector's version comment in its example");
        check(body.contains("5.7.12") && body.contains("mongosqld v2.14.28") && body.contains("MongoDB Server"),
                "MongoDB BI guide must distinguish the two SQL results from the backend server version");
        System.out.println("PASS " + scene.code() + " MongoDB BI connector and MySQL compatibility versions");
    }

    private static void clickHouse(Source source, AiConversationScene scene) throws Exception {
        source.connector = DatasourceType.ck;
        var old = source.open(scene, "23.3.8.21", null, false);
        var modern = source.open(scene, "23.4.1.1943", null, false);
        var later = source.open(scene, "23.10.6.3", null, false);
        var unknown = source.open(scene, null, null, false);
        var cross = source.open(scene, "23.4.1.1943", null, true);
        int before = source.probes.get();

        check(unknown.firstPage("SUM IF").containsAll(List.of("ref-aggregate-functions-5", "ref-conditional-functions")),
                "Substrings should not displace SUM and IF");
        String current = modern.discover("formatDateTime", "date");
        String previous = old.discover("formatDateTime", "date");
        String fallback = unknown.discover("formatDateTime", "date");
        check(previous.contains("'%M'") && previous.contains("42") && !previous.contains("'%i'"),
                "ClickHouse before 23.4 needs the minute interpretation of %M");
        check(current.contains("'%i'") && current.contains("'%M'") && current.contains("42") && current.contains("January"),
                "ClickHouse 23.4 needs distinct minute and full month examples");
        check(current.equals(later.article("date")), "ClickHouse 23.10 must be newer than 23.4");
        check(!previous.equals(current) && fallback.contains("23.4") && fallback.contains("toMinute("),
                "ClickHouse unknown version needs a portable minute expression and the 23.4 boundary");
        String calcite = cross.discover("自然年月", "date");
        check(calcite.contains("FLOOR(") && !calcite.toLowerCase(Locale.ROOT).contains("formatdatetime"),
                "Cross-source date guide inherited ClickHouse tokens");
        check(before == source.probes.get(), "ClickHouse discovery, authorization or direct reads probed again");
        System.out.println("PASS " + scene.code() + " ClickHouse 23.3/23.4 minute and month tokens, unknown and Calcite");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
