package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.engine.conversation.AiConversationScene.HistoricalFields;
import io.dataease.ai.engine.conversation.AiConversationScene.HistoricalStep;
import io.dataease.ai.engine.conversation.AiConversationScene.ToolExecution;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.commons.utils.SqlparserUtils;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.vo.DatasourceAiDialect;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration.DatasourceType;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.license.utils.JsonUtil;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.config.Lex;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.sql.parser.SqlParser;
import org.h2.jdbcx.JdbcDataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/** Model-facing guide for the formal editor. The datasource metadata boundary is controlled. */
public final class DatasetSqlDialectRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String UNSUPPORTED = "UNSUPPORTED_DIALECT";
    private static final Map<String, String> PROPOSAL = Map.of("sql", "SELECT oid FROM orders");

    // Exercise the preview dispatch for every built-in, imported source and registered plugin profile.
    private static final DatasetDataManage PREVIEW = new DatasetDataManage() {
        @Override public String previewAssistantSql(PreviewSqlDTO request, long deadline) {
            if (request.getDatasourceId() != 11L || request.getIsCross() == null || request.getSql().isBlank())
                throw new AssertionError("Invalid preview target");
            return "PREVIEW_PASS";
        }
    };

    public static void main(String[] args) throws Exception {
        Regression.initializeMessages();
        var connector = new AtomicReference<>("mysql");
        var authorized = new AtomicBoolean(true);
        var source = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) {
                if (!authorized.get()) throw AiErrors.error("forbidden");
                return new Datasource(id, "orders", "1", connector.get());
            }
            @Override public TableFields fields(Scope scope, String table, boolean nativeType) {
                authorize(scope);
                return new TableFields(table, List.of(new Field("ID", "INTEGER", "")));
            }
            @Override public TableFields editorFields(Scope scope, String table) {
                authorize(scope);
                return "orders".equals(table) ? new TableFields(table,
                        List.of(new Field("oid", "INT", "order id"), new Field("created_at", "TIMESTAMP", ""))) : null;
            }
        };
        var engineType = new AtomicReference<>("pg");
        var engine = new EngineManage() {
            @Override public CoreDatasource deEngine() {
                var ds = new CoreDatasource();
                ds.setType(engineType.get());
                return ds;
            }
        };
        String oldConfig = """
                {"type":"MySQL","name":"MySQL","prefix":"`","suffix":"`"}
                """;
        var plugin = JsonUtil.parseObject(oldConfig, XpackPluginsDatasourceVO.class);
        var registeredPlugin = new AtomicReference<>(plugin);
        var compatible = new XpackPluginsDatasourceVO();
        compatible.setType("sqlServerCompat");
        compatible.setAiSqlBaseDialect("sqlServer");
        var dialects = new AiQueryDialect(engine, () -> List.of(registeredPlugin.get(), compatible));
        var scene = new AiDatasetSqlScene(source, dialects, new io.dataease.ai.tool.datasource.DatasetSqlSemanticTools(source, DatasetSqlSemanticRegression.registry()), DatasetSqlRelationRegression.registry(List.of()), PREVIEW);
        checkPreview(source, dialects, connector, authorized);
        var unselected = scene.resolve("", "");
        if (!unselected.instruction().contains("\"selection\":\"NONE\"")
                || !unselected.instruction().contains("\"sqlGenerationSupported\":false") || !scene.tools(unselected).isEmpty())
            throw new AssertionError("An editor without a datasource cannot offer SQL generation");
        var context = scene.resolve("11", PROPOSAL.get("sql"));
        var cross = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, true));
        for (String query : List.of("字符数", "character_length")) {
            var directory = JSON.readTree(scene.execute(context, "list_dialect_topics", Map.of("query", query, "offset", "0")));
            var items = directory.path("topics");
            if (items.size() != 1 || !"string-length".equals(items.get(0).path("id").asText())
                    || items.get(0).path("title").asText().isBlank() || items.get(0).path("whenToRead").asText().isBlank()
                    || items.get(0).size() != 3 || directory.toString().contains("CHAR_LENGTH('"))
                throw new AssertionError("Search should return the matching topic metadata: " + directory);
        }
        var article = JSON.readTree(scene.execute(context, "read_dialect_guide", Map.of("topic", "string-length")));
        if (!article.path("body").asText().contains("CHAR_LENGTH(") || article.toString().contains("DATE_FORMAT("))
            throw new AssertionError("Read only the selected MySQL article: " + article);
        if (!"UNKNOWN_TOPIC".equals(JSON.readTree(scene.execute(cross, "read_dialect_guide", Map.of("topic", "string-length"))).path("status").asText()))
            throw new AssertionError("Cross-source queries must read the Calcite directory");
        var mysql = monthlyGuide(scene, context);
        var calcite = monthlyGuide(scene, cross);
        checkDateReference(scene, context, "DATE_FORMAT(date_column, '%Y-%m')", "MONTH(date_column)");
        checkDateReference(scene, cross, "FLOOR(date_column TO MONTH)", "EXTRACT(MONTH FROM date_column)");
        if (!mysql.path("example").asText().contains("DATE_FORMAT(date_column, '%Y-%m')")
                || !calcite.path("example").asText().contains("FLOOR(date_column TO MONTH)")
                || !calcite.path("rules").asText().contains("画布"))
            throw new AssertionError("MySQL and Calcite must receive their own monthly expression");
        checkTopics(scene, context, DatasourceType.mysql.getName());
        checkTopics(scene, cross, "Apache Calcite");
        authorized.set(false);
        try {
            scene.execute(context, "read_sql_guide", Map.of("topic", "date"));
            throw new AssertionError("Reading dialect knowledge must recheck the editor's datasource access");
        } catch (AiErrors.Failure error) {
            if (!"forbidden".equals(error.safeCode())) throw error;
        }
        authorized.set(true);

        try {
            scene.execute(context, "read_sql_guide", Map.of("topic", "unknown"));
            throw new AssertionError("An unknown topic must be rejected");
        } catch (AiErrors.Failure error) {
            if (!"tool_arguments_invalid".equals(error.safeCode())) throw error;
        }
        connector.set(DatasourceType.pg.getType());
        var pgEditor = scene.resolve("11", "");
        var postgres = monthlyGuide(scene, pgEditor);
        String pgMonth = "TO_CHAR(date_column, 'YYYY-MM')";
        checkDateReference(scene, pgEditor, pgMonth, "EXTRACT(MONTH FROM date_column)");
        String pgExample = postgres.path("example").asText();
        if (!postgres.path("identifiers").asText().contains("\"OrderDate\"")
                || !pgExample.contains("SELECT " + pgMonth) || !pgExample.contains("GROUP BY " + pgMonth))
            throw new AssertionError("PostgreSQL needs quoted identifiers and the same calendar month in SELECT and GROUP BY: " + postgres);
        checkNativeEditorTopics(source, dialects, connector, scene);
        var nativeGuides = new java.util.EnumMap<DatasourceType, JsonNode>(DatasourceType.class);
        nativeGuides.put(DatasourceType.mysql, mysql);
        nativeGuides.put(DatasourceType.pg, postgres);
        for (var type : DatasourceType.values()) {
            if (type == DatasourceType.folder) continue;
            connector.set(type.getType());
            boolean imported = List.of(DatasourceType.API, DatasourceType.Excel, DatasourceType.ExcelRemote).contains(type);
            var execution = imported ? DatasourceType.pg : type;
            if (!imported && !nativeGuides.containsKey(type)) {
                var direct = scene.resolve("11", "");
                var guide = monthlyGuide(scene, direct);
                if (guide.path("identifiers").asText().isBlank() || guide.path("date").asText().isBlank()
                        || !guide.path("example").asText().contains("GROUP BY"))
                    throw new AssertionError("Missing native monthly or identifier reference for " + type);
                nativeGuides.put(type, guide);
            }
            checkBinding(scene, false, type.getName(), execution.getName(), nativeGuides.get(execution));
            if (type == DatasourceType.es) expectCrossUnsupported(scene);
            else checkBinding(scene, true, type.getName(), "Apache Calcite", calcite);
        }
        engineType.set("mysql");
        for (var imported : List.of(DatasourceType.API, DatasourceType.Excel, DatasourceType.ExcelRemote)) {
            connector.set(imported.getType());
            checkBinding(scene, false, imported.getName(), DatasourceType.mysql.getName(), mysql);
        }

        pluginReferences(source, engine, connector, authorized, mysql);
        connector.set("unregistered_mysql");
        checkBinding(scene, false, "Unspecified plugin dialect", "Unspecified plugin dialect", null);
        connector.set(plugin.getType());
        checkModelOnly(scene, plugin.getName());
        plugin.setAiSqlBaseDialect("pg");
        checkBinding(scene, false, plugin.getName(), plugin.getName(), postgres);
        plugin.setAiSqlBaseDialect("unknown");
        checkBinding(scene, false, plugin.getName(), plugin.getName(), null);
        plugin.setAiSqlBaseDialect("calcite");
        checkBinding(scene, false, plugin.getName(), plugin.getName(), calcite);
        var config = JSON.readValue(oldConfig, ObjectNode.class).put("aiSqlBaseDialect", "mysql");
        registeredPlugin.set(JsonUtil.parseObject(config.toString(), XpackPluginsDatasourceVO.class));
        var enabledEditor = checkBinding(scene, false, plugin.getName(), plugin.getName(), mysql);
        connector.set("MYSQL");
        checkBinding(scene, false, "Unspecified plugin dialect", "Unspecified plugin dialect", null);
        connector.set(plugin.getType());
        registeredPlugin.set(JsonUtil.parseObject(oldConfig, XpackPluginsDatasourceVO.class));
        try {
            scene.authorize(enabledEditor);
            throw new AssertionError("Removing a plugin reference must invalidate proposals from the former scope");
        } catch (AiErrors.Failure changed) {
            if (!"scope_changed".equals(changed.safeCode())) throw changed;
        }
        expectCrossUnsupported(scene);
    }

    private static void expectCrossUnsupported(AiDatasetSqlScene scene) {
        try {
            scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, true));
            throw new AssertionError("Unsupported cross-source SQL editor opened");
        } catch (AiErrors.Failure failure) {
            if (!"cross_unsupported".equals(failure.safeCode()) || !"i18n_ai_cross_unsupported".equals(failure.getMessageKey())
                    || failure.getCategory() != io.dataease.exception.ErrorCategory.VALIDATION
                    || !failure.getMessage().contains("orders")) throw failure;
        }
    }

    private static void checkPreview(AiDatasourceTools metadata, AiQueryDialect dialects,
                                     AtomicReference<String> connector, AtomicBoolean authorized) throws Exception {
        String variables = """
                [{"variableName":"start_date","defaultValue":"private-value","deType":0}]
                """;
        class Preview extends DatasetDataManage {
            int calls;
            String outcome = "PREVIEW_PASS";
            Exception failure;
            boolean revoke;
            boolean cross;
            @Override public String previewAssistantSql(PreviewSqlDTO dto, long deadline) throws Exception {
                calls++;
                if (!variables.equals(dto.getSqlVariableDetails()) || dto.getDatasourceId() != 11L || dto.getIsCross() != cross
                        || deadline != Long.MAX_VALUE || dto.getSql().isEmpty()) throw new AssertionError("Preview scope");
                if (revoke) authorized.set(false);
                if (failure != null) throw failure;
                return outcome;
            }
        }
        var preview = new Preview();
        var scene = new AiDatasetSqlScene(metadata, dialects,
                new io.dataease.ai.tool.datasource.DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()), preview);
        var queries = Map.of(
                "mysql", """
                    SELECT x.mon, x.total FROM (
                      SELECT DATE_FORMAT(STR_TO_DATE(created_at, '%Y-%m-%d'), '%Y-%m') AS mon, SUM(oid) AS total
                      FROM orders WHERE $DE_PARAM{created_at < DATE_ADD(STR_TO_DATE(CONCAT('$[start_date]', '-01'), '%Y-%m-%d'), INTERVAL 1 MONTH)}
                      GROUP BY DATE_FORMAT(STR_TO_DATE(created_at, '%Y-%m-%d'), '%Y-%m')
                    ) x ORDER BY x.mon, x.total DESC
                    """,
                "pg", """
                    SELECT TO_CHAR(TO_DATE(created_at, 'YYYYMMDD'), 'YYYY-MM') AS mon,
                           SUM(CAST(REPLACE(oid, ',', '') AS DECIMAL(18,2))) AS total
                    FROM orders GROUP BY TO_CHAR(TO_DATE(created_at, 'YYYYMMDD'), 'YYYY-MM')
                    """,
                "es", "SELECT SUBSTRING(created_at, 1, 6) AS mon, SUM(CAST(oid AS LONG)) AS total FROM orders GROUP BY SUBSTRING(created_at, 1, 6)");
        for (var entry : queries.entrySet()) {
            connector.set(entry.getKey());
            var context = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, false,
                    List.of(), null, null, null, null, null, variables));
            if (context.instruction().contains("private-value") || JSON.writeValueAsString(context).contains("private-value"))
                throw new AssertionError("Leaked preview defaults");
            var turn = scene.beginTurn(context, "Show monthly totals from orders");
            turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
            var params = Map.of("sql", entry.getValue());
            for (String status : "mysql".equals(entry.getKey())
                    ? List.of("PREVIEW_PASS", "NO_PREVIEW_ROWS", "MANUAL_VALIDATION_REQUIRED") : List.of("PREVIEW_PASS")) {
                preview.outcome = status;
                int before = preview.calls;
                var payload = turn.execute("propose_sql", params, () -> {}, Long.MAX_VALUE);
                var step = new AiConversationDtos.Tool("p", "propose_sql", "SUCCEEDED", params, payload);
                var card = scene.result(context, "", List.of(step), "node", "v1").asCandidate("1", "");
                if (preview.calls != before + 1 || !status.equals(card.sqlValidation()) || !entry.getValue().equals(card.sql())
                        || payload.contains("private-value") || card.evidence().size() != 1
                        || !scene.visibleToolResult("propose_sql", payload, java.util.Locale.US).contains(status))
                    throw new AssertionError(entry.getKey() + " " + status + " " + payload);
            }
            if ("pg".equals(entry.getKey()))
                checkOutcome(turn, "SELECT DISTINCT ON (created_at) created_at FROM orders ORDER BY created_at", "PREVIEW_PASS");
        }
        connector.set("sqlServer");
        preview.outcome = "PREVIEW_PASS";
        var request = new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, false,
                List.of(), null, null, null, null, null, variables);
        var server = scene.resolve(request);
        var crossServer = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, true,
                List.of(), null, null, null, null, null, variables));
        String ordering = AiPromptResources.section("tools/dataset-sql.md", "sqlserver.ordering");
        if (!server.instruction().contains(ordering) || crossServer.instruction().contains(ordering)
                || !ordering.contains("read_dialect_guide") || !ordering.contains("query") || !ordering.contains("pagination")
                || !ordering.contains("propose_sql"))
            throw new AssertionError("SQL Server ordering guidance must follow the execution dialect");
        preview.cross = true;
        var cross = scene.beginTurn(crossServer, "Show orders by oid");
        cross.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        preview.outcome = "MANUAL_VALIDATION_REQUIRED";
        checkOutcome(cross, "SELECT oid FROM orders", "preview_failed");
        preview.outcome = "PREVIEW_PASS";
        checkOutcome(cross, "SELECT oid FROM orders", "PREVIEW_PASS");
        preview.cross = false;
        var ordered = scene.beginTurn(server, "Show orders by oid");
        ordered.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        var bare = Map.of("sql", "SELECT [oid] FROM [orders] ORDER BY [oid] ASC");
        var orderFailure = new DatasetDataManage.PreviewQueryFailure(
                new IllegalStateException(new java.sql.SQLException("password=private-value", "S0001", 1033)));
        preview.failure = orderFailure;
        String invalid = ordered.execute("propose_sql", bare, () -> {}, Long.MAX_VALUE);
        var rejectedStep = new AiConversationDtos.Tool("p", "propose_sql", "SUCCEEDED", bare, invalid);
        var verdict = JSON.readTree(invalid);
        if (!"INVALID".equals(verdict.path("status").asText()) || !"native_syntax".equals(verdict.path("code").asText())
                || !"SYNTAX".equals(verdict.path("reason").asText()) || invalid.contains("private-value")
                || !verdict.path("message").asText().contains("ORDER BY")
                || !verdict.path("message").asText().contains("query") || !verdict.path("message").asText().contains("propose_sql")
                || scene.result(server, "", List.of(rejectedStep), "node", "draft").sql() != null)
            throw new AssertionError("SQL Server 1033 must not produce an applicable draft: " + invalid);
        var batch = new java.sql.SQLException("private-value");
        batch.setNextException(new java.sql.SQLException(new java.sql.SQLException("private-value", "42000", 1033)));
        preview.failure = batch;
        checkOutcome(ordered, bare.get("sql"), "native_syntax");
        String detail = "The ltrim function requires 1 to 2 arguments.";
        preview.failure = new java.sql.SQLException(detail, "S0001", 9999);
        var failed = JSON.readTree(ordered.execute("propose_sql", bare, () -> {}, Long.MAX_VALUE));
        if (!"INVALID".equals(failed.path("status").asText()) || !detail.equals(failed.path("databaseError").asText()))
            throw new AssertionError("An unknown driver code must retain its explanation: " + failed);
        preview.failure = null;
        var fixed = Map.of("sql", bare.get("sql") + " OFFSET 0 ROWS");
        String valid = ordered.execute("propose_sql", fixed, () -> {}, Long.MAX_VALUE);
        var corrected = new AiConversationDtos.Tool("p2", "propose_sql", "SUCCEEDED", fixed, valid);
        var correctedCard = scene.result(server, "", List.of(rejectedStep, corrected), "node", "draft");
        if (!fixed.get("sql").equals(correctedCard.sql()) || !"PREVIEW_PASS".equals(correctedCard.sqlValidation()))
            throw new AssertionError("Only the corrected SQL Server proposal can be applied");
        connector.set("sqlServerCompat");
        var compatible = scene.beginTurn(scene.resolve(request), "Show orders by oid");
        compatible.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        preview.failure = orderFailure;
        checkOutcome(compatible, bare.get("sql"), "native_syntax");
        connector.set("mysql");
        var context = scene.resolve(request);
        var turn = scene.beginTurn(context, "Show orders");
        turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        checkOutcome(turn, "SELECT oid FROM orders ORDER BY oid", "native_syntax");
        preview.failure = null;
        preview.outcome = "PREVIEW_PASS";
        for (String expression : List.of("JSON_EXTRACT(oid, '$[0]')", "TIMESTAMPDIFF(DAY, created_at, NOW())",
                "GROUP_CONCAT(oid ORDER BY created_at SEPARATOR ',')")) {
            var result = turn.execute("propose_sql", Map.of("sql", "SELECT " + expression + " FROM orders"), () -> {}, Long.MAX_VALUE);
            if (!result.contains("PREVIEW_PASS")) throw new AssertionError(expression + " " + result);
        }
        int before = preview.calls;
        for (String rejected : List.of("SELECT SLEEP(1)", "SELECT NEXT VALUE FOR sequence_id", "SELECT lowEr(LOAD_FILE('x'))", "SELECT PG_ADVISORY_LOCK(1) OVER ()",
                "UPDATE orders SET oid = 1", "SELECT 1; SELECT 2", "SELECT oid FROM orders FOR UPDATE",
                "SELECT custom_fn(oid) FROM unknown_table")) {
            String result = turn.execute("propose_sql", Map.of("sql", rejected), () -> {}, Long.MAX_VALUE);
            if (!"INVALID".equals(JSON.readTree(result).path("status").asText())) throw new AssertionError(result);
        }
        for (String sql : List.of(queries.get("mysql").replace("start_date", "end_date"),
                queries.get("mysql").replace("start_date", "START_DATE"),
                "SELECT oid FROM orders WHERE created_at >= ${START_DATE}")) {
            checkMissingBinding(turn, sql);
        }
        for (String details : List.of("""
                [{"variableName":"start_date","defaultValue":""}]
                """, """
                [{"variableName":"start_date","defaultValue":"a"},{"variableName":"START_DATE","defaultValue":"b"}]
                """)) {
            var draft = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, false,
                    List.of(), null, null, null, null, null, details));
            var candidate = scene.beginTurn(draft, "Show orders");
            candidate.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
            checkMissingBinding(candidate, queries.get("mysql"));
        }
        if (preview.calls != before) throw new AssertionError("A rejected or unbound proposal reached the preview engine");
        for (var entry : Map.of("42883", "FUNCTION", "42803", "GROUPING", "42601", "SYNTAX", "42S22", "UNKNOWN_COLUMN", "08001", "CONNECTION", "HYT00", "TIMEOUT").entrySet()) {
            preview.failure = "HYT00".equals(entry.getKey()) ? new java.sql.SQLTimeoutException("private-value")
                    : new java.sql.SQLException("password=private-value", entry.getKey());
            var proposal = "42S22".equals(entry.getKey())
                    ? Map.of("sql", "SELECT TIMESTAMPDIFF(MONTH, created_at, not_preloaded) FROM orders") : PROPOSAL;
            String payload = turn.execute("propose_sql", proposal, () -> {}, Long.MAX_VALUE);
            boolean manualOnly = List.of("CONNECTION", "TIMEOUT").contains(entry.getValue());
            if (manualOnly) {
                var tool = new AiConversationDtos.Tool("p", "propose_sql", "SUCCEEDED", proposal, payload);
                var card = scene.result(context, "", List.of(tool), "node", "draft").asCandidate("1", "");
                if (!entry.getValue().equals(card.sqlValidationReason())
                        || !scene.visibleToolResult("propose_sql", payload, java.util.Locale.US).contains(entry.getValue()))
                    throw new AssertionError("Missing preview failure category");
            }
            if (payload.contains("private-value") || !payload.contains(entry.getValue())
                    || !payload.contains(manualOnly ? "MANUAL_VALIDATION_REQUIRED" : "INVALID")) throw new AssertionError(payload);
        }
        preview.failure = new DatasetDataManage.UnsafePreviewQuery();
        if (!turn.execute("propose_sql", PROPOSAL, () -> {}, Long.MAX_VALUE).contains("read_query"))
            throw new AssertionError("Unsafe expansion must not become an applicable draft");
        for (boolean revoke : List.of(false, true)) {
            preview.revoke = revoke;
            preview.failure = revoke ? null : new java.sql.SQLException("connection", "08001", new java.sql.SQLException("private-value", "42501"));
            try {
                turn.execute("propose_sql", PROPOSAL, () -> {}, Long.MAX_VALUE);
                throw new AssertionError("Lost access must stop the proposal");
            } catch (AiErrors.Failure denied) {
                if (!"forbidden".equals(denied.safeCode())) throw denied;
            } finally {
                authorized.set(true);
            }
        }
        System.out.println("PASS SQL preview verdicts, parameter isolation, engine errors, guards and access recheck");
    }

    private static void checkMissingBinding(ToolExecution turn, String sql) throws Exception {
        var verdict = JSON.readTree(turn.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE));
        if (!"INVALID".equals(verdict.path("status").asText()) || !"parameters_required".equals(verdict.path("code").asText())
                || verdict.has("referencesVerified") || verdict.toString().contains("private-value")) throw new AssertionError(verdict);
    }

    private static void checkNativeEditorTopics(AiDatasourceTools metadata, AiQueryDialect dialects,
                                               AtomicReference<String> source, AiDatasetSqlScene sql) throws Exception {
        // Use source-specific spelling so an accidental fallback to MySQL or Calcite fails.
        var probes = Map.ofEntries(
                Map.entry(DatasourceType.mariadb, "VEC_DISTANCE_EUCLIDEAN"), Map.entry(DatasourceType.TiDB, "VEC_COSINE_DISTANCE"),
                Map.entry(DatasourceType.oracle, "NVL"), Map.entry(DatasourceType.sqlServer, "DATEFROMPARTS"),
                Map.entry(DatasourceType.db2, "VARCHAR_FORMAT"), Map.entry(DatasourceType.kingbase, "DATE_TRUNC"),
                Map.entry(DatasourceType.gaussdb, "DATE_TRUNC"), Map.entry(DatasourceType.mongo, "DATE_FORMAT"),
                Map.entry(DatasourceType.doris, "BITMAP_UNION_COUNT"), Map.entry(DatasourceType.impala, "NDV"),
                Map.entry(DatasourceType.StarRocks, "BITMAP_UNION_COUNT"), Map.entry(DatasourceType.ck, "argMax"),
                Map.entry(DatasourceType.es, "HISTOGRAM"), Map.entry(DatasourceType.redshift, "CONVERT_TIMEZONE"),
                Map.entry(DatasourceType.h2, "CHARACTER_LENGTH"));
        var fixture = new CalcFieldRegression();
        var calculated = fixture.scene(metadata, dialects);
        try {
            for (var probe : probes.entrySet()) {
                var type = probe.getKey();
                source.set(type.getType());
                fixture.connector = type.getType();
                var sqlContext = sql.resolve("11", "");
                var fieldContext = calculated.resolve(JSON.readValue(CalcFieldRegression.opening(), AiConversationDtos.Open.class));
                var fieldTurn = calculated.beginTurn(fieldContext);
                for (var query : List.of(probe.getValue(), "自然年月")) {
                    var search = Map.of("query", query, "offset", "0");
                    var listing = JSON.readTree(sql.execute(sqlContext, "list_dialect_topics", search));
                    var second = JSON.readTree(fieldTurn.execute("list_dialect_topics", search, () -> {}, Long.MAX_VALUE));
                    var topics = listing.path("topics");
                    var id = topics.path(0).path("id").asText();
                    if (query.equals("自然年月")) {
                        id = "";
                        for (var topic : topics) {
                            if ("date".equals(topic.path("id").asText())) {
                                id = "date";
                                break;
                            }
                        }
                    }
                    if (id.isBlank() || !listing.equals(second) || !type.getName().equals(listing.path("dialect").asText()))
                        throw new AssertionError(type + " failed source-specific discovery for " + query);
                    var read = Map.of("topic", id);
                    var article = JSON.readTree(sql.execute(sqlContext, "read_dialect_guide", read));
                    second = JSON.readTree(fieldTurn.execute("read_dialect_guide", read, () -> {}, Long.MAX_VALUE));
                    String body = article.path("date".equals(id) ? "date" : "body").asText();
                    boolean expectedTopic = query.equals("自然年月")
                            ? "date".equals(id) && body.contains(dialects.resolve(type.getType(), false).monthBucket())
                            : body.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT));
                    if (!article.equals(second) || body.isBlank() || !expectedTopic)
                        throw new AssertionError(type + " failed source-specific reading for " + query + " (" + id + ")");
                }
                var proposal = JSON.readTree(fieldTurn.execute("propose_calc_field",
                        Map.of("expression", "[Price] * 2", "name", "Double price", "groupType", "q", "deType", "2"), () -> {}, Long.MAX_VALUE));
                if (!"DETAIL_PASS".equals(proposal.path("status").asText()))
                    throw new AssertionError(type + " failed a supported calculated field: " + proposal);
                System.out.println("PASS native SQL and calculated-field discovery, reading and bound proposal: " + type);
            }
        } finally {
            calculated.close();
        }
    }

    private static void pluginReferences(AiDatasourceTools source, EngineManage engine, AtomicReference<String> connector,
                                         AtomicBoolean authorized, JsonNode mysql) throws Exception {
        connector.set("warehouse");
        String name = "Warehouse";
        String identifiers = "Quote physical names with backticks, for example `OrderDate`.";
        String date = "Group by YEAR(date_column), MONTH(date_column). MONTH(date_column) returns 1 to 12.";
        var active = new AtomicReference<>(new DatasourceAiDialect(name, null, identifiers, date, true));
        var config = new XpackPluginsDatasourceVO();
        config.setType("warehouse");
        var plugins = new PluginManageApi() {
            @Override public List<XpackPluginsDatasourceVO> queryPluginDs() { return List.of(config); }
            @Override public DatasourceAiDialect queryAiDialect(String type) {
                return "warehouse".equals(type) ? active.get() : null;
            }
        };
        var scene = new AiDatasetSqlScene(source, new AiQueryDialect(engine, plugins),
                new io.dataease.ai.tool.datasource.DatasetSqlSemanticTools(source, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()), PREVIEW);
        var direct = scene.resolve("11", "");
        var guide = monthlyGuide(scene, direct);
        if (!date.equals(guide.path("date").asText()) || !identifiers.equals(guide.path("identifiers").asText())
                || guide.has("example"))
            throw new AssertionError("An independent reference must supply both topics without a built-in monthly query: " + guide);
        checkProposal(scene, direct, false);
        expectCrossUnsupported(scene);
        config.setPrefix("`");
        config.setSuffix("`");
        var quoted = scene.resolve("11", "");
        if (!quoted.instruction().contains("\"sqlGenerationSupported\":true")
                || !quoted.instruction().contains("\"physicalIdentifiersRequireQuoting\":true")
                || !quoted.instruction().contains("\"physicalIdentifierExample\":\"`Physical.Name`\""))
            throw new AssertionError("Independent plugin quoting should come from the registered configuration");
        checkProposal(scene, quoted, true);
        var turn = scene.beginTurn(quoted, "Show oid from orders");
        turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        checkOutcome(turn, "SELECT `o`.`oid` AS `order_key` FROM `orders` AS `o` ORDER BY `order_key`", "PREVIEW_PASS");
        checkOutcome(turn, "SELECT `not_checked` FROM `orders`", "PREVIEW_PASS");
        checkOutcome(turn, "SELECT `OID` FROM `orders`", "PREVIEW_PASS");
        checkOutcome(turn, "SELECT `oid` FROM `ORDERS`", "table_unchecked");
        checkOutcome(turn, "SELECT `oid` FROM `foreign_schema`.`orders`", "namespace");
        checkOutcome(turn, "SELECT * FROM `orders`", "PREVIEW_PASS");
        checkOutcome(turn, "SELECT `oid` FROM orders", "identifier");
        checkOutcome(turn, "SELECT \"oid\" FROM \"orders\"", "identifier");
        checkOutcome(turn, "UPDATE `orders` SET `oid` = 1", "read_query");
        var continuation = scene.beginTurn(scene.resolve("11", "SELECT oid FROM orders"), "继续改写");
        var wrongCase = JSON.readTree(continuation.execute("get_table_fields", Map.of("table", "ORDERS"), () -> {}, Long.MAX_VALUE));
        var exact = JSON.readTree(continuation.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE));
        if (!"table_outside_task".equals(wrongCase.path("code").asText()) || !"orders".equals(exact.path("table").asText()))
            throw new AssertionError("An unquoted legacy draft must only allow the exact spelling as a metadata candidate: " + wrongCase + exact);
        checkOutcome(continuation, "SELECT oid FROM orders", "identifier");
        checkOutcome(continuation, "SELECT `oid` FROM `orders`", "PREVIEW_PASS");
        config.setPrefix("\"");
        config.setSuffix("\"");
        try {
            scene.authorize(quoted);
            throw new AssertionError("A changed registered delimiter must invalidate earlier proposals");
        } catch (AiErrors.Failure changed) {
            if (!"scope_changed".equals(changed.safeCode())) throw changed;
        }
        checkProposal(scene, scene.resolve("11", ""), true);
        System.out.println("PASS independent SQL uses registered table quotes and delegates column resolution to preview");

        active.set(new DatasourceAiDialect(name, "mysql", null, date, true));
        var hybrid = scene.resolve("11", "");
        var override = monthlyGuide(scene, hybrid);
        if (!date.equals(override.path("date").asText()) || !mysql.get("identifiers").equals(override.get("identifiers"))
                || override.has("example"))
            throw new AssertionError("A date override must replace both the base date text and its SQL example: " + override);
        var dateOnly = JSON.readTree(scene.execute(hybrid, "read_sql_guide", Map.of("topic", "date")));
        var namesOnly = JSON.readTree(scene.execute(hybrid, "read_sql_guide", Map.of("topic", "identifiers")));
        if (!date.equals(dateOnly.path("date").asText()) || dateOnly.has("identifiers")
                || !mysql.get("identifiers").equals(namesOnly.get("identifiers")) || namesOnly.has("date"))
            throw new AssertionError("Each requested dialect topic must contain only its effective reference");
        active.set(new DatasourceAiDialect(name, "mysql", null, date + " Revised reference.", true));
        try {
            scene.authorize(hybrid);
            throw new AssertionError("A changed topic must invalidate the earlier SQL suggestion even with the same base");
        } catch (AiErrors.Failure changed) {
            if (!"scope_changed".equals(changed.safeCode())) throw changed;
        }
        active.set(new DatasourceAiDialect(name, "mysql", identifiers, null, true));
        var inherited = monthlyGuide(scene, scene.resolve("11", ""));
        if (!identifiers.equals(inherited.path("identifiers").asText()) || !mysql.get("date").equals(inherited.get("date"))
                || !mysql.get("example").equals(inherited.get("example")))
            throw new AssertionError("An identifier override must preserve the base date and monthly query: " + inherited);
        checkProposal(scene, scene.resolve("11", ""), true);
        config.setPrefix("<");
        config.setSuffix(">");
        checkProposal(scene, scene.resolve("11", ""), false);
        for (var invalid : List.of(new DatasourceAiDialect(name, null, null, date, true),
                new DatasourceAiDialect(name, "unregistered", identifiers, date, true),
                new DatasourceAiDialect(name, "mysql", null, null, false))) {
            active.set(invalid);
            checkBinding(scene, false, name, name, null);
        }
        active.set(new DatasourceAiDialect(name, null, identifiers, date, true));
        authorized.set(false);
        try {
            monthlyGuide(scene, direct);
            throw new AssertionError("Plugin knowledge requires the selected datasource grant");
        } catch (AiErrors.Failure denied) {
            if (!"forbidden".equals(denied.safeCode())) throw denied;
        } finally { authorized.set(true); }
    }

    private static void checkDateReference(AiDatasetSqlScene scene, Context editor, String yearMonth, String monthNumber) throws Exception {
        var guide = JSON.readTree(scene.execute(editor, "read_sql_guide", Map.of("topic", "date")));
        String date = guide.path("date").asText();
        if (!date.contains(yearMonth) || !date.contains(monthNumber) || !date.equals(monthlyGuide(scene, editor).path("date").asText()))
            throw new AssertionError("The date topic must distinguish grouping across years from extracting the month number: " + guide);
    }

    private static void checkTopics(AiDatasetSqlScene scene, Context context, String dialect) throws Exception {
        var examples = Map.of("projection", "SELECT column_name", "monthly", context.isCross() ? "TO MONTH" : "DATE_FORMAT(",
                "aggregate", "GROUP BY dimension", "join", "LEFT JOIN", "parameters", "$DE_PARAM{");
        for (var topic : examples.keySet()) {
            var guide = JSON.readTree(scene.execute(context, "read_sql_guide", Map.of("topic", topic)));
            if (!topic.equals(guide.path("topic").asText()) || !dialect.equals(guide.path("dialect").asText())
                    || guide.has("date") != topic.equals("monthly"))
                throw new AssertionError("Wrong guide for " + topic + ": " + guide);
            String example = guide.path("example").asText();
            for (var entry : examples.entrySet()) {
                if (example.contains(entry.getValue()) != entry.getKey().equals(topic))
                    throw new AssertionError("Wrong SQL example in " + topic + " guide: " + entry.getValue());
            }
            var queries = Pattern.compile("(?ms)^```sql\\s*\\R(.*?)^```").matcher(example).results()
                    .map(match -> match.group(1).strip()).toList();
            if (queries.isEmpty()) throw new AssertionError("Missing SQL sample for " + topic);
            if (topic.equals("parameters")) {
                checkParameterExamples(queries, context.isCross());
            } else {
                for (var query : queries) {
                    if (context.isCross()) SqlParser.create(query, SqlParser.config().withLex(Lex.JAVA)).parseQuery();
                    else CCJSqlParserUtil.parse(query);
                }
            }
        }
    }

    private static JsonNode monthlyGuide(AiDatasetSqlScene scene, Context editor) throws Exception {
        return JSON.readTree(scene.execute(editor, "read_sql_guide", Map.of("topic", "monthly")));
    }

    private static Context checkBinding(AiDatasetSqlScene scene, boolean cross, String source, String dialect,
                                        JsonNode template) throws Exception {
        var editor = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, cross));
        boolean supported = template != null;
        if (!editor.instruction().contains("\"selection\":\"SELECTED\"")
                || !editor.instruction().contains("\"sourceConnector\":" + JSON.writeValueAsString(source))
                || !editor.instruction().contains("\"executionDialect\":" + JSON.writeValueAsString(dialect))
                || !editor.instruction().contains("\"dialectReferenceAvailable\":" + supported)
                || !editor.instruction().contains("\"sqlGenerationSupported\":" + supported))
            throw new AssertionError("Wrong model context for " + source + " (cross=" + cross + ", supported=" + supported + ")");
        var guide = monthlyGuide(scene, editor);
        if (!dialect.equals(guide.path("dialect").asText())) throw new AssertionError("Wrong dialect: " + guide);
        if (supported) {
            if (guide.path("identifiers").asText().isBlank() || !template.path("identifiers").equals(guide.path("identifiers"))
                    || !template.path("example").equals(guide.path("example")))
                throw new AssertionError("Expected the declared base dialect's identifiers and example: " + guide);
        } else {
            checkUnsupportedGuide(guide);
        }
        checkProposal(scene, editor, supported);
        return editor;
    }

    private static void checkModelOnly(AiDatasetSqlScene scene, String connectorName) throws Exception {
        var editor = scene.resolve("11", "");
        if (!editor.instruction().contains("\"sourceConnector\":" + JSON.writeValueAsString(connectorName))
                || !editor.instruction().contains("\"resourceName\":\"orders\"")
                || !editor.instruction().contains("\"dialectReferenceAvailable\":false")
                || !editor.instruction().contains("\"sqlGenerationSupported\":true"))
            throw new AssertionError("A legacy connector declaring delimiters should support checked SQL without a guide");
        for (var topic : List.of("monthly", "identifiers", "date", "parameters")) {
            var guide = JSON.readTree(scene.execute(editor, "read_sql_guide", Map.of("topic", topic)));
            if (!"NO_DIALECT_REFERENCE".equals(guide.path("status").asText()) || !connectorName.equals(guide.path("dialect").asText())
                    || guide.has("identifiers") || guide.has("date") || guide.has("example") != "parameters".equals(topic))
                throw new AssertionError("Legacy connectors must only receive host-supplied editing guidance: " + guide);
            if ("parameters".equals(topic) && !guide.path("example").asText().contains("$DE_PARAM{"))
                throw new AssertionError("DataEase parameter syntax must remain available: " + guide);
        }
        checkProposal(scene, editor, true);
    }

    private static void checkOutcome(ToolExecution turn, String sql, String expected) throws Exception {
        var verdict = JSON.readTree(turn.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE));
        if (!expected.equals(verdict.path("code").asText(verdict.path("status").asText())))
            throw new AssertionError(sql + ": " + verdict);
    }

    private static void checkUnsupportedGuide(JsonNode guide) {
        if (!UNSUPPORTED.equals(guide.path("status").asText()) || guide.has("example") || guide.has("identifiers") || guide.has("date"))
            throw new AssertionError("Unsupported guides must omit SQL and identifier examples: " + guide);
    }

    private static void checkProposal(AiDatasetSqlScene scene, Context editor, boolean supported) throws Exception {
        var turn = scene.beginTurn(editor, "Show oid from orders");
        var args = PROPOSAL;
        if (supported) {
            String line = editor.instruction().lines().filter(value -> value.startsWith("{") && value.contains("physicalIdentifierExample"))
                    .findFirst().orElseThrow();
            String example = JSON.readTree(line).path("physicalIdentifierExample").asText();
            char open = example.charAt(0);
            char close = example.charAt(example.length() - 1);
            args = Map.of("sql", "SELECT " + open + "oid" + close + " FROM " + open + "orders" + close);
            turn.execute("get_table_fields", Map.of("table", "orders"), () -> {}, Long.MAX_VALUE);
        }
        var payload = turn.execute("propose_sql", args, () -> {}, Long.MAX_VALUE);
        var proposal = JSON.readTree(payload);
        var tool = new AiConversationDtos.Tool("offer", "propose_sql", "SUCCEEDED", args, payload);
        var result = scene.result(editor, "", List.of(tool), "node", "draft");
        if (supported) {
            if (!"PREVIEW_PASS".equals(proposal.path("status").asText()) || !"PREVIEW_PASS".equals(result.sqlValidation())
                    || !args.get("sql").equals(result.sql()))
                throw new AssertionError("A supported proposal must reach the preview engine: " + proposal);
        } else {
            var step = new HistoricalStep(1, "offer", "propose_sql", "SUCCEEDED", PROPOSAL, payload, null);
            var history = scene.historicalEvidence(editor, step, new HistoricalFields(List.of(), false, false, false));
            if (!UNSUPPORTED.equals(proposal.path("status").asText()) || proposal.has("sql")
                    || !"EXPLANATION".equals(result.type()) || result.sql() != null || !UNSUPPORTED.equals(history.get("status")))
                throw new AssertionError("Unsupported proposals must stay explanatory in the editor and history: " + proposal);
        }
    }

    private static void checkParameterExamples(List<String> queries, boolean cross) throws Exception {
        var datasource = new DatasourceSchemaDTO();
        datasource.setType("mysql");
        var user = new UserFormVO();
        user.setAccount("current-user");
        String settings = """
                [{"variableName":"account","type":["TEXT"],"defaultValue":"dashboard-user","defaultValueScope":"EDIT"}]
                """;
        var expectedAccounts = Map.of("$[account]", "dashboard-user", "${account}", "dashboard-user",
                "$f2cde[账号]", "current-user");
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:dataset_sql_guide;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
        try (var db = source.getConnection(); var setup = db.createStatement();
             var execution = cross ? calcite(source) : source.getConnection()) {
            setup.execute("CREATE TABLE users (account VARCHAR(32))");
            setup.execute("INSERT INTO users VALUES ('current-user'), ('dashboard-user')");
            for (var example : expectedAccounts.entrySet()) {
                String queryExample = queries.stream().filter(sql -> sql.contains(example.getKey()))
                        .findFirst().orElseThrow(() -> new AssertionError("Missing query example for " + example.getKey()));
                // The editor sends the built-in account ID for the visible label.
                String sql = queryExample.replace("$f2cde[账号]", "$f2cde[sysParams.userId]");
                var preview = new SqlparserUtils().handleVariableDefaultValueWithPreparedParams(
                        sql, settings, true, true, null, cross, Map.of(1L, datasource), null, user);
                var bindings = preview.getTableFieldWithValues();
                if (bindings.size() != 1) throw new AssertionError("Expected one bound account for " + sql);
                try (var query = execution.prepareStatement(preview.getSql())) {
                    query.setObject(1, bindings.getFirst().getValue());
                    try (var rows = query.executeQuery()) {
                        if (!rows.next() || !example.getValue().equals(rows.getString(1)) || rows.next())
                            throw new AssertionError("Expected only " + example.getValue() + " for " + sql);
                    }
                }
            }
        }
    }

    private static Connection calcite(JdbcDataSource source) throws Exception {
        var calcite = DriverManager.getConnection("jdbc:calcite:lex=JAVA;caseSensitive=false").unwrap(CalciteConnection.class);
        var schema = calcite.getRootSchema();
        schema.add("fixture", JdbcSchema.create(schema, "fixture", source, null, "public"));
        calcite.setSchema("fixture");
        return calcite;
    }
}
