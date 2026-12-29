package io.dataease.ai;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPreviewFailure;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.engine.conversation.AiConversationScene.ToolExecution;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.manage.DatasetSqlCompiler;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.EsProvider;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.utils.SpringContextUtil;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.i18n.Translator;
import io.dataease.license.bo.F2CLicResult;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.plugins.vo.DataEasePluginVO;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.commons.dbcp2.BasicDataSource;
import org.apache.commons.dbcp2.DelegatingConnection;
import org.apache.commons.dbcp2.DelegatingStatement;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.net.InetSocketAddress;
import java.sql.*;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static java.nio.charset.StandardCharsets.UTF_8;

/** H2 executes the editor SQL and Calcite pushdown. Vendor transaction commands and external services are fixtures. */
public final class AssistantSqlQueryRegression {
    private static final String SQL = "SELECT ID FROM ORDERS";
    private static final String FILTER = SQL + " WHERE ID = ${id}";
    private static final String UNAVAILABLE = "PREVIEW_UNAVAILABLE";

    private static boolean hasLimit(String sql, int rows) {
        return sql.matches("(?is).*\\b(?:LIMIT\\s+(?:0,\\s*)?|FETCH\\s+(?:NEXT|FIRST)\\s+"
                + "|ROWNUM\\s*(?:<=\\s*|BETWEEN\\s+1\\s+AND\\s+))" + rows + "\\b.*");
    }

    static class Pool extends BasicDataSource {
        int borrows, rollbacks, restored, failFromBorrow;
        SQLException guardFailure, timeoutSetupFailure;
        String guard, prepared;
        @Override public Connection getConnection() throws SQLException {
            borrows++;
            return new DelegatingConnection<>(super.getConnection()) {
                boolean guarded, rolledBack;
                @Override public Statement createStatement() throws SQLException {
                    return new DelegatingStatement(this, super.createStatement()) {
                        @Override public void setQueryTimeout(int seconds) throws SQLException {
                            if (guarded && timeoutSetupFailure != null) throw timeoutSetupFailure;
                            super.setQueryTimeout(seconds);
                        }
                        @Override public boolean execute(String sql) throws SQLException {
                            if (!guarded && !rolledBack) {
                                require(!getConnection().getAutoCommit() && getQueryTimeout() > 0 && getQueryTimeout() <= 7, "transaction setup");
                                guard = sql;
                                if (guardFailure != null && borrows >= failFromBorrow) throw guardFailure;
                                guarded = true;
                                return false;
                            }
                            return super.execute(sql);
                        }
                        @Override public ResultSet executeQuery(String sql) throws SQLException {
                            require((guarded || rolledBack) && getMaxRows() == 1 && getQueryTimeout() > 0 && getQueryTimeout() <= 7, "unbounded query");
                            return super.executeQuery(sql);
                        }
                    };
                }
                @Override public PreparedStatement prepareStatement(String sql) throws SQLException {
                    require(guarded || rolledBack, "prepared before guard or recovery");
                    prepared = sql;
                    return super.prepareStatement(sql);
                }
                @Override public void rollback() throws SQLException {
                    super.rollback();
                    if (!rolledBack) rollbacks++;
                    rolledBack = true;
                }
                @Override public void setAutoCommit(boolean value) throws SQLException {
                    if (value) require(rollbacks == ++restored, "returned before rollback");
                    super.setAutoCommit(value);
                }
            };
        }
    }

    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        var source = new CoreDatasource();
        source.setId(11L);
        source.setName("Orders");
        source.setConfiguration("{\"dataBase\":\"PUBLIC\",\"schema\":\"PUBLIC\",\"queryTimeout\":7}");
        var data = new DatasetDataManage();
        ReflectionTestUtils.setField(data, "datasetSqlCompiler", new DatasetSqlCompiler());
        ReflectionTestUtils.setField(data, "dataSourceManage", new DataSourceManage(null) {
            @Override public CoreDatasource getCoreDatasource(Long id) { return source; }
        });
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public String subPrefixSuffixChar(String sql) { return sql; }
            @Override public String putObj2Map(Map<Long, DatasourceSchemaDTO> map, DatasetTableDTO dto, boolean cross) {
                return map.values().iterator().next().getSchemaAlias();
            }
        });
        var url = "jdbc:h2:mem:assistant_sql;MODE=MySQL";
        try (var context = new GenericApplicationContext(); var pool = new Pool(); var generic = new BasicDataSource() {
                 SQLException failure;
                 String sessionSchema = "PUBLIC";
                 int borrows, hints, resets, failFromBorrow;
                 boolean unsupported, probeUnsupported;
                 @Override public Connection getConnection() throws SQLException {
                     borrows++;
                     if (failure != null && borrows >= failFromBorrow) throw failure;
                     var connection = super.getConnection();
                     connection.setSchema(sessionSchema);
                     return new DelegatingConnection<>(connection) {
                         @Override public boolean isReadOnly() throws SQLException {
                             if (probeUnsupported) throw new SQLFeatureNotSupportedException();
                             return super.isReadOnly();
                         }
                         @Override public void setReadOnly(boolean value) throws SQLException {
                             require(!"impala".equals(source.getType()), "Impala preview changed the read-only state");
                             if (unsupported) throw new SQLException("Enabling read-only mode not supported");
                             if (value) hints++; else resets++;
                             super.setReadOnly(value);
                         }
                     };
                 }
             };
             var db = DriverManager.getConnection(url); var init = db.createStatement();
             var calcite = DriverManager.getConnection("jdbc:calcite:lex=JAVA;caseSensitive=false;fun=all")) {
            pool.setUrl(url);
            init.execute("CREATE TABLE ORDERS (ID INT)");
            init.execute("INSERT INTO ORDERS VALUES (41), (42)");
            // H2 reserves the ROWNUM alias used by the SQL Server pre-2012 paging dialect.
            generic.setUrl(url + ";NON_KEYWORDS=ROWNUM");
            var root = calcite.unwrap(CalciteConnection.class).getRootSchema();
            root.add("s_a_11", JdbcSchema.create(root, "s_a_11", generic, null, "PUBLIC"));
            context.getBeanFactory().registerSingleton("calciteProvider", new CalciteProvider() {
                private Long probeDeadline;
                private boolean simulatedDialect() {
                    // Other vendors' SQL is rendered by the real dialect, but only H2 can execute in this fixture.
                    return !List.of("h2", "sqlServer", "impala").contains(source.getType()) && !DatasourceConfiguration.usesDeEngine(source.getType());
                }
                @Override public Connection take() { return calcite; }
                @Override public DataSource captureEngineDataSource(DatasourceDTO expected) {
                    return List.of("h2", "sqlServer").contains(expected.getType()) ? generic : pool;
                }
                @Override public List<TableField> fetchTableField(DatasourceRequest request) {
                    probeDeadline = request.getExecutionDeadline();
                    require(probeDeadline != null && request.getFetchSize() == 1, "unbounded field probe");
                    if (simulatedDialect()) {
                        var field = new TableField();
                        field.setOriginName("ID");
                        return List.of(field);
                    }
                    return super.fetchTableField(request);
                }
                @Override public Map<String, Object> fetchResultField(DatasourceRequest request) {
                    if (request.getExpectedPreviewColumns() == null && io.dataease.engine.utils.Utils.isNeedOrder(List.of(source.getType()))) {
                        require(probeDeadline != null && probeDeadline.equals(request.getExecutionDeadline())
                                && request.getQuery().contains("ORDER BY"), "missing bounded ordering probe");
                        probeDeadline = null;
                    }
                    if (simulatedDialect()) {
                        String query = request.getQuery();
                        require(request.getFetchSize() == 1 && request.getExecutionDeadline() > System.currentTimeMillis()
                                && query.contains("ORDERS") && hasLimit(query, 1),
                                "missing single-row limit for " + source.getType() + ": " + query);
                        return Map.of("fields", List.of(new TableField()), "data", List.<String[]>of(new String[]{"41"}));
                    }
                    var result = super.fetchResultField(request);
                    if (request.getExecutionDeadline() != null)
                        require(request.getFetchSize() == 1 && ((List<?>) result.get("data")).size() <= 1, "unbounded query");
                    return result;
                }
            });
            context.getBeanFactory().registerSingleton("esProvider", new EsProvider());
            context.refresh();
            new SpringContextUtil().setApplicationContext(context);
            new io.dataease.license.utils.CommonBeanFactory().setApplicationContext(context);

            for (String type : List.of("mysql", "mariadb", "pg", "kingbase", "gaussdb")) {
                source.setType(type);
                pool.prepared = pool.guard = null;
                expect(data, FILTER, false, "PREVIEW_PASS");
                require(pool.prepared != null && pool.prepared.contains("?") && !pool.prepared.contains("42")
                        && hasLimit(pool.prepared, 1), "parameterized wrapper");
                String transaction = List.of("mysql", "mariadb").contains(type) ? "START TRANSACTION" : "SET TRANSACTION";
                require((transaction + " READ ONLY").equals(pool.guard), "incorrect guard for " + type);
                expect(data, SQL + " WHERE ID = 0", false, "NO_PREVIEW_ROWS");
            }
            source.setType("mysql");
            pool.prepared = null;
            expect(data, SQL + " WHERE $DE_PARAM{ID > $[id]}", false, "NO_PREVIEW_ROWS");
            require(pool.prepared != null && pool.prepared.contains("?") && !pool.prepared.contains("42"), "optional predicate binding");
            expect(data, "SELECT TIMESTAMPDIFF(MONTH, DATE '2025-01-01', DATE '2025-04-01'), CAST(ID AS DECIMAL(12,2)) FROM ORDERS",
                    false, "PREVIEW_PASS");
            expect(data, SQL, true, "PREVIEW_PASS");
            expect(data, SQL + " WHERE ID = 0", true, "NO_PREVIEW_ROWS");
            try {
                data.previewAssistantSql(request("SELECT FROM", true), Long.MAX_VALUE);
                throw new AssertionError("Cross-source syntax error accepted");
            } catch (DEException invalid) {
                require(invalid.getCause() instanceof org.apache.calcite.sql.parser.SqlParseException, "lost Calcite parse failure");
            }
            var validator = new org.apache.calcite.sql.validate.SqlValidatorException("Object 's_a_11' not found", null);
            var wrapped = new SQLException("Error while executing SQL \"SELECT ID FROM s_a_11.ORDERS\"", validator);
            var diagnostic = AiPreviewFailure.diagnose(wrapped, "calcite");
            require(diagnostic.reason() == AiPreviewFailure.SYNTAX && "Object '<schema>' not found".equals(diagnostic.databaseError()),
                    "keep the Calcite cause without generated SQL or the internal schema");
            var scene = scene(data, source, null);
            var turn = scene.beginTurn(scene.resolve("11", ""));
            pool.timeoutSetupFailure = new SQLFeatureNotSupportedException("driver setup", "0A000");
            String setup = propose(turn, "SELECT 1");
            require(setup.contains("preview_failed") && !setup.contains("databaseError"), setup);
            pool.timeoutSetupFailure = null;
            pool.guardFailure = new SQLFeatureNotSupportedException();
            require(propose(turn, "SELECT 1").contains("PREVIEW_PASS"), "unsupported transaction blocked preview");
            for (var denial : List.of(new SQLSyntaxErrorException("private-access", "42501"), new SQLException("Permission denied"))) {
                pool.guardFailure = denial;
                requireDenied(turn, "SELECT 1");
            }
            // The import connector and its underlying MySQL engine have different identities.
            source.setType("Excel");
            ReflectionTestUtils.setField(data, "engineConfigManage", new EngineConfigManage() {
                @Override public CoreDatasource getDeEngine() {
                    var engine = new CoreDatasource();
                    engine.setId(22L);
                    engine.setType("mysql");
                    engine.setConfiguration(source.getConfiguration());
                    return engine;
                }
            });
            pool.guardFailure = new SQLSyntaxErrorException("private-engine-error", "42000", 1142);
            var imported = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, true));
            var importedTurn = scene.beginTurn(imported);
            importedTurn.execute("get_table_fields", Map.of("table", "ORDERS"), () -> {}, Long.MAX_VALUE);
            requireDenied(importedTurn, SQL);
            source.setType("mysql");
            pool.guardFailure = null;
            failure(data, "SELECT MISSING FROM ORDERS", Long.MAX_VALUE, SQLException.class);
            try {
                data.previewAssistantSql(request("SELECT MISSING FROM ORDERS WHERE ID = ${id}", false), Long.MAX_VALUE);
                throw new AssertionError("invalid parameterized preview passed");
            } catch (DatasetDataManage.PreviewQueryFailure failure) {
                var diagnosis = AiPreviewFailure.diagnose(failure, "mysql");
                require(diagnosis.reason() == AiPreviewFailure.UNKNOWN_COLUMN && diagnosis.databaseError().contains("MISSING"),
                        "lost the column error during statement preparation");
            }
            var joined = new DatasourceRequest();
            joined.setIsCross(true);
            joined.setExecutionDeadline(Long.MAX_VALUE);
            joined.setFetchSize(1);
            joined.setExpectedPreviewColumns(1);
            var schemas = new java.util.LinkedHashMap<Long, DatasourceSchemaDTO>();
            for (long id : List.of(11L, 22L)) {
                var schema = new DatasourceSchemaDTO();
                schema.setId(id);
                schema.setSchemaAlias("s_a_" + id);
                schema.setType("mysql");
                schema.setConfiguration(source.getConfiguration());
                schemas.put(id, schema);
            }
            joined.setDsList(schemas);
            joined.setQuery("SELECT a.ID FROM s_a_11.ORDERS a JOIN s_a_22.ORDERS b ON a.ID = b.ID LIMIT 1");
            int prior = pool.borrows;
            require(context.getBean(CalciteProvider.class).previewSingleRow(joined).orElseThrow() && pool.borrows == prior + 2,
                    "both physical sources must use a protected connection");
            pool.failFromBorrow = pool.borrows + 2;
            pool.guardFailure = new SQLException("Read-only transaction not supported");
            require(context.getBean(CalciteProvider.class).previewSingleRow(joined).orElseThrow(), "second source blocked preview");
            pool.failFromBorrow = pool.borrows + 2;
            pool.guardFailure = new SQLSyntaxErrorException("private-second-source", "42000", 1142);
            try {
                context.getBean(CalciteProvider.class).previewSingleRow(joined);
                throw new AssertionError("second source refused the transaction");
            } catch (DEException denied) {
                require(AiPreviewFailure.classify(denied, "calcite") == AiPreviewFailure.PERMISSION,
                        "lost the failing physical source when opening the second transaction");
            }
            pool.guardFailure = null;
            require(pool.borrows == pool.restored && pool.borrows == pool.rollbacks && pool.getNumActive() == 0, "leaked transaction");

            int before = pool.borrows + generic.borrows;
            failure(data, SQL, System.currentTimeMillis() - 1, SQLTimeoutException.class);
            for (String suffix : List.of("; SELECT 2", " FOR NO KEY UPDATE", " FOR SHARE", " LOCK IN SHARE MODE")) {
                try {
                    data.previewAssistantSql(request(SQL + suffix, false), Long.MAX_VALUE);
                    throw new AssertionError("unsafe statement accepted");
                } catch (DatasetDataManage.UnsafePreviewQuery expected) {}
            }
            require(pool.borrows + generic.borrows == before, "unsafe or expired preview touched a pool");
            source.setType("h2");
            generic.failure = new SQLException("private-pool-error", "08001");
            require(failure(data, SQL, Long.MAX_VALUE, SQLException.class) == generic.failure, "lost connection error in dialect conversion");
            try {
                data.previewSql(request(SQL, false));
                throw new AssertionError("manual connection failure passed");
            } catch (DEException manualFailure) {
                require(manualFailure.getMessage().contains("private-pool-error"),
                        "manual dialect error changed");
            }
            // Let dialect rendering borrow a connection, then fail when the editor runs its query.
            generic.failure = new SQLException("Cannot connect to db-internal:5432");
            generic.failFromBorrow = generic.borrows + 2;
            var versioned = request(SQL, false);
            versioned.setDraftRevision(1);
            try {
                data.previewSql(versioned);
                throw new AssertionError("manual connection failure passed");
            } catch (DatasetDataManage.PreviewQueryFailure failure) {
                var diagnosis = AiPreviewFailure.diagnose(failure, "h2");
                require(failure.getMessage().contains(generic.failure.getMessage())
                        && diagnosis.reason() == AiPreviewFailure.CONNECTION && diagnosis.databaseError() == null,
                        "keep the editor error without signing connection details");
            }
            var h2 = scene(data, source, null);
            var h2Turn = h2.beginTurn(h2.resolve("11", ""));
            for (int code : List.of(90040, 90096)) {
                generic.failure = new SQLNonTransientException("private-denial", Integer.toString(code), code);
                requireDenied(h2Turn, "SELECT 1");
            }
            init.execute("CREATE SCHEMA ARCHIVE");
            init.execute("CREATE TABLE ARCHIVE.ORDERS (ID INT)");
            // Applying the candidate retains only exact names, even though the JDBC binder ignores case.
            var scoped = h2.beginTurn(h2.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null,
                    false, List.of(), null, null, null, null, null, """
                    [{"variableName":"ID","deType":2,"operator":"eq","defaultValue":"0"}]
                    """)), "Show ORDERS");
            String missing = SQL + " WHERE ID = ${id}";
            for (var reason : List.of("CONNECTION", "TIMEOUT")) {
                boolean timeout = "TIMEOUT".equals(reason);
                generic.failure = timeout ? new SQLTimeoutException("private-timeout") : new SQLException("private-pool", "08001");
                String response = propose(scoped, timeout ? missing : SQL);
                var verdict = JsonParser.parseString(response).getAsJsonObject();
                String visible = h2.visibleToolResult("propose_sql", response, java.util.Locale.US);
                require("INVALID".equals(verdict.get("status").getAsString()) && "namespace".equals(verdict.get("code").getAsString())
                        && verdict.has("reason") && reason.equals(verdict.get("reason").getAsString()) && !verdict.has("referencesVerified")
                        && "\"PUBLIC\".\"ORDERS\"".equals(verdict.get("expectedTableReference").getAsString())
                        && "tool_execution_failed".equals(h2.invalidToolResultCode("propose_sql", response))
                        && visible.contains(reason) && !visible.contains("private-") && !response.contains("private-"),
                        "lost the cause of an unverified table: " + response);
            }
            generic.failure = null;
            require(propose(scoped, SQL).contains("PREVIEW_PASS"), "current schema should allow ORDERS");
            require(propose(scoped, SQL + " WHERE ID = ${ID}").contains("NO_PREVIEW_ROWS"), "exact default was ignored");
            for (var sql : List.of(missing, SQL + " WHERE $DE_PARAM{ID = $[id] AND ID = $f2cde[sysParams.userId]}")) {
                var verdict = JsonParser.parseString(propose(scoped, sql)).getAsJsonObject();
                require("PREVIEW_PASS".equals(verdict.get("status").getAsString()) && verdict.get("referencesVerified").getAsBoolean()
                        && "parameters_skipped".equals(verdict.get("reason").getAsString()), "unbound predicate: " + verdict);
            }
            generic.sessionSchema = "ARCHIVE";
            for (var candidate : List.of(SQL, missing)) {
                var verdict = JsonParser.parseString(propose(scoped, candidate)).getAsJsonObject();
                require("namespace".equals(verdict.get("code").getAsString())
                        && "\"PUBLIC\".\"ORDERS\"".equals(verdict.get("expectedTableReference").getAsString())
                        && !verdict.has("referencesVerified"), "same name in another session schema: " + verdict);
            }
            require(propose(scoped, "SELECT ID FROM PUBLIC.ORDERS").contains("PREVIEW_PASS"), "explicit table");
            generic.sessionSchema = "PUBLIC";
            generic.unsupported = true;
            expect(data, SQL, false, "PREVIEW_PASS");
            generic.unsupported = false;
            generic.probeUnsupported = true;
            expect(data, SQL, false, "PREVIEW_PASS");
            generic.probeUnsupported = false;
            int previousHints = generic.hints;
            for (boolean cross : List.of(false, true)) {
                expect(data, SQL, cross, "PREVIEW_PASS");
                expect(data, SQL + " WHERE ID = 0", cross, "NO_PREVIEW_ROWS");
                if (!cross) require(generic.hints > previousHints && generic.resets == generic.hints,
                        "successful direct previews must restore read-only state");
            }
            previousHints = generic.hints;
            failure(data, "SELECT MISSING FROM ORDERS", Long.MAX_VALUE, SQLException.class);
            require(generic.hints > previousHints && generic.resets == generic.hints && generic.getNumActive() == 0,
                    "failed direct previews must restore read-only state");
            int beforeManual = generic.hints;
            var manual = data.previewSql(request(SQL, false));
            require(generic.hints == beforeManual, "manual preview changed the read-only state");
            require(((List<?>) ((Map<?, ?>) manual.get("data")).get("data")).size() == 2
                    && hasLimit(new String(Base64.getDecoder().decode((String) manual.get("sql")), UTF_8), 100),
                    "manual preview must keep the editor's 100-row limit");
            checkEditor(data, source, init);
            checkBuiltIns(data, source, init);
            checkPlugin(data, source);
            checkEs(data, source);
            System.out.println("PASS assistant SQL JDBC, read-only transaction, Calcite, ordering, plugin, ES and manual preview");
        }
    }

    private static AiDatasetSqlScene scene(DatasetDataManage data, CoreDatasource source, PluginManageApi plugins) {
        var metadata = new AiDatasourceTools(null, null, null, null) {
            @Override public Datasource resolve(String id) { return new Datasource(id, "orders", "1", source.getType()); }
            @Override protected PhysicalTableCatalog openCatalog(long id) {
                var table = new DatasetTableDTO();
                table.setTableName("ORDERS");
                return new PhysicalTableCatalog("PUBLIC", List.of(table), name -> List.of());
            }
            @Override public TableFields editorFields(Scope scope, String table) {
                authorize(scope);
                return new TableFields(table, List.of(new Field("ID", "INTEGER", "")));
            }
        };
        return new AiDatasetSqlScene(metadata, new AiQueryDialect(null, plugins),
                new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                DatasetSqlRelationRegression.registry(List.of()), data);
    }

    private static String propose(ToolExecution turn, String sql) {
        return turn.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE);
    }

    private static void requirePreviewFailed(String response, String reason) {
        var verdict = JsonParser.parseString(response).getAsJsonObject();
        require("INVALID".equals(verdict.get("status").getAsString()) && "preview_failed".equals(verdict.get("code").getAsString())
                && reason.equals(verdict.get("reason").getAsString()) && !verdict.has("databaseError"), response);
    }

    private static void requireDenied(ToolExecution turn, String sql) {
        try {
            String result = propose(turn, sql);
            throw new AssertionError("Expected access denial, got " + result);
        } catch (AiErrors.Failure denied) {
            if (!"forbidden".equals(denied.safeCode())) throw denied;
        }
    }

    private static void checkEditor(DatasetDataManage data, CoreDatasource source, Statement init) throws Exception {
        init.execute("CREATE TABLE ORDERS_SYMMETRIC_2025 AS SELECT 41 AS ID");
        init.execute("CREATE TABLE ORDERS__2025 AS SELECT 42 AS ID");
        String original = "SELECT ID FROM ORDERS_SYMMETRIC_2025 WHERE ID = 41 AND 'ASYMMETRIC' <> ''";
        var scene = scene(data, source, null);
        var editor = scene.resolve("11", "");
        var turn = scene.beginTurn(editor, "Read ORDERS_SYMMETRIC_2025");
        turn.execute("get_table_fields", Map.of("table", "ORDERS_SYMMETRIC_2025"), () -> {}, Long.MAX_VALUE);
        String rejected = propose(turn, original.replace("SELECT ID", "SELECT MISSING"));
        require(rejected.contains("INVALID") && rejected.contains("UNKNOWN_COLUMN") && rejected.contains("MISSING") && !rejected.contains("ASYMMETRIC"), rejected);
        for (var sample : Map.of(original, "PREVIEW_PASS", original + " AND ID < 0", "NO_PREVIEW_ROWS",
                "SELECT CARDINALITY(ARRAY[7,8]) AS n", "PREVIEW_PASS").entrySet()) {
            String result = propose(turn, sample.getKey());
            var step = new AiConversationDtos.Tool("p", "propose_sql", "SUCCEEDED", Map.of("sql", sample.getKey()), result);
            var card = scene.result(editor, "", List.of(step), "node", "draft");
            require(sample.getValue().equals(card.sqlValidation()) && sample.getKey().equals(card.sql()), result);
        }
        var cross = scene.resolve(new AiConversationDtos.Open("dataset-sql", "11", "node", "", null, null, true));
        require(propose(scene.beginTurn(cross), "SELECT 1").contains("PREVIEW_PASS"), "table-free cross-source suggestion");
        var constant = data.previewSql(request("SELECT 1", true));
        require(((List<?>) ((Map<?, ?>) constant.get("data")).get("data")).size() == 1, "table-free manual query");
        var manual = data.previewSql(request(original, false));
        require(new String(Base64.getDecoder().decode((String) manual.get("sql")), UTF_8).contains(original),
                "manual preview rewrote the original SQL");

        init.execute("CREATE TABLE \"Order  Lines\" AS SELECT 41 AS ID");
        init.execute("CREATE TABLE \"Order Lines\" AS SELECT 42 AS ID");
        var quoted = scene.beginTurn(editor, "Read Order  Lines");
        quoted.execute("get_table_fields", Map.of("table", "Order  Lines"), () -> {}, Long.MAX_VALUE);
        String cte = "WITH items AS (SELECT ID, 'A  B' AS TXT FROM \"Order  Lines\") "
                + "SELECT ID FROM items WHERE ID = 41 AND CHAR_LENGTH(TXT) = 4";
        require(propose(quoted, cte).contains("PREVIEW_PASS"), "WITH changed the authorized name or literal");
        var rows = (List<?>) ((Map<?, ?>) data.previewSql(request(cte, false)).get("data")).get("data");
        require(rows.size() == 1 && ((Map<?, ?>) rows.getFirst()).containsValue("41"), "manual WITH changed the selected row");

        // Both parameter syntaxes must translate identifier quotes without rewriting literal backticks.
        for (String condition : List.of("ID = ${id}", "$DE_PARAM{ID = $[id]}")) {
            String text = "SELECT `ID`, 'a''`x`$1' AS TXT FROM ORDERS WHERE " + condition + " AND ASCII('`x`') = 96";
            expect(data, text, false, "PREVIEW_PASS");
            var values = (List<?>) ((Map<?, ?>) data.previewSql(request(text, false)).get("data")).get("data");
            require(values.size() == 1 && ((Map<?, ?>) values.getFirst()).containsValue("a'`x`$1"), "rewrote literal backticks");
        }
    }

    private static void checkBuiltIns(DatasetDataManage data, CoreDatasource source, Statement init) throws Exception {
        ReflectionTestUtils.setField(data, "engineConfigManage", new EngineConfigManage() {
            @Override public CoreDatasource getDeEngine() {
                var engine = new CoreDatasource();
                engine.setId(11L);
                engine.setType("h2");
                engine.setConfiguration(source.getConfiguration());
                return engine;
            }
        });
        for (var type : DatasourceConfiguration.DatasourceType.values()) {
            // The dedicated HTTP fixture exercises ES. A folder is not a queryable source.
            if (type == DatasourceConfiguration.DatasourceType.folder || type == DatasourceConfiguration.DatasourceType.es) continue;
            source.setType(type.getType());
            init.execute(type == DatasourceConfiguration.DatasourceType.sqlServer ? "SET MODE MSSQLServer" : "SET MODE MySQL");
            for (boolean cross : List.of(false, true)) {
                expect(data, SQL, cross, "PREVIEW_PASS");
            }
            if (type == DatasourceConfiguration.DatasourceType.impala) {
                var schema = new DatasourceSchemaDTO();
                schema.setId(source.getId());
                schema.setType(source.getType());
                schema.setConfiguration(source.getConfiguration());
                var formula = new DatasourceRequest();
                formula.setDsList(Map.of(schema.getId(), schema));
                formula.setIsCross(false);
                formula.setExecutionDeadline(Long.MAX_VALUE);
                formula.setFetchSize(1);
                formula.setRetainSqlFailureCause(true);
                formula.setExpectedPreviewColumns(1);
                formula.setQuery("SELECT ID + 1 FROM ORDERS LIMIT 1");
                require(ProviderFactory.getProvider(source.getType()).previewSingleRow(formula).orElseThrow(), "Impala formula preview");
            }
        }
        System.out.println("PASS single-row routing and dialect rendering for built-in JDBC and imported sources");
    }

    private static void checkPlugin(DatasetDataManage data, CoreDatasource source) throws Exception {
        var previous = LicenseUtil.get();
        var licensed = new F2CLicResult();
        licensed.setStatus(F2CLicResult.Status.valid);
        LicenseUtil.set(licensed);
        try {
            source.setType("externalPlugin");
            PluginManageApi plugins = ProviderFactory::getDsConfigList;
            ReflectionTestUtils.setField(data, "pluginManage", plugins);
            var fields = List.of(new TableField());
            var row = Map.<String, Object>of("fields", fields, "data", List.<String[]>of(new String[]{"42"}));
            var plugin = new PluginJarDialectRegression.OrdersPlugin() {
                Map<String, Object> result = row;
                Exception failure;
                SQLException templateFailure;
                @Override public DataEasePluginVO getPluginMetadata() {
                    var metadata = new DataEasePluginVO();
                    metadata.setModuleName("externalPlugin");
                    metadata.setConfig("{\"name\":\"Orders\",\"type\":\"externalPlugin\",\"prefix\":\"`\",\"suffix\":\"`\"}");
                    return metadata;
                }
                @Override public String transSqlDialect(String sql, Map<Long, DatasourceSchemaDTO> sources) {
                    if (templateFailure != null)
                        throw DEException.of(ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(templateFailure);
                    return sql.replace("LIMIT 1 OFFSET 0", "FETCH FIRST 1 ROWS ONLY");
                }
                @Override public Map<String, Object> fetchResultField(DatasourceRequest request) {
                    require(!request.getIsCross(), "unsupported cross-source query reached the plugin");
                    require(request.getFetchSize() == 1 && request.getExecutionDeadline() > System.currentTimeMillis()
                            && request.getQuery().endsWith("FETCH FIRST 1 ROWS ONLY"), "plugin limits or dialect");
                    if (!request.getQuery().contains("vendorDate")) require(request.getQuery().contains("?") && request.getTableFieldWithValues().size() == 1,
                            "missing plugin parameter");
                    if (failure instanceof DEException legacy) throw legacy;
                    if (failure != null) throw DEException.of(ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(failure);
                    return result;
                }
            };
            ProviderFactory.loadPlugin(source.getType(), plugin);
            expect(data, FILTER, false, "PREVIEW_PASS");
            checkUnsupportedCrossSql(data);
            plugin.result = Map.of("fields", fields, "data", List.of());
            expect(data, FILTER, false, "NO_PREVIEW_ROWS");
            plugin.failure = new SQLInvalidAuthorizationSpecException(null, "28000");
            failure(data, FILTER, Long.MAX_VALUE, SQLInvalidAuthorizationSpecException.class);
            plugin.failure = new SQLTimeoutException();
            failure(data, FILTER, Long.MAX_VALUE, SQLTimeoutException.class);
            plugin.failure = null;
            var formula = new DatasourceRequest();
            formula.setExecutionDeadline(Long.MAX_VALUE);
            formula.setIsCross(false);
            formula.setFetchSize(1);
            formula.setQuery("SELECT vendorDate(ID) FROM ORDERS FETCH FIRST 1 ROWS ONLY");
            formula.setExpectedPreviewColumns(1);
            for (var invalid : List.<Map<String, Object>>of(Map.of("fields", List.of(), "data", List.of()),
                    Map.of("fields", fields, "data", List.<String[]>of(new String[0])),
                    Map.of("fields", fields, "data", List.of(new String[]{"1"}, new String[]{"2"})),
                    Map.of("fields", fields, "data", List.of("not a row")))) {
                plugin.result = invalid;
                expect(data, FILTER, false, UNAVAILABLE);
                try {
                    plugin.previewSingleRow(formula);
                    throw new AssertionError("Invalid plugin projection passed formula validation");
                } catch (DEException expected) {
                    require(expected.getCategory() == ErrorCategory.UPSTREAM, "wrong projection failure");
                }
            }

            // No AI topic, base dialect or custom preview method. Only the existing plugin query API is implemented.
            var scene = scene(data, source, plugins);
            var editor = scene.resolve("11", "");
            var turn = scene.beginTurn(editor, "Show ID in ORDERS");
            turn.execute("get_table_fields", Map.of("table", "ORDERS"), () -> {}, Long.MAX_VALUE);
            var args = Map.of("sql", "SELECT vendorDate(`ID`) FROM `ORDERS`");
            // The plugin's invalid projection above cannot become a draft when no parameters are missing.
            requirePreviewFailed(propose(turn, args.get("sql")), "PREVIEW_UNAVAILABLE");
            plugin.templateFailure = new SQLSyntaxErrorException("Unknown function [vendorDate]", "42601");
            String template = propose(turn, args.get("sql"));
            require(template.contains("INVALID") && template.contains("preview_failed") && !template.contains("databaseError"),
                    "host preview failure must not produce a draft or blame the SQL: " + template);
            plugin.templateFailure = new SQLException("private-access", "42501");
            requireDenied(turn, args.get("sql"));
            plugin.templateFailure = null;
            plugin.failure = new DEException(70001, "private-plugin-error");
            requireDenied(turn, args.get("sql"));
            var connection = new SQLException("private-pool", "08001");
            connection.setNextException(new SQLException(new SQLException("private-driver", "42501")));
            plugin.failure = connection;
            requireDenied(turn, args.get("sql"));
            var error = new SQLException("jdbc:plugin://private-driver-message");
            error.setNextException(new SQLSyntaxErrorException("password=private-driver-message", "42601"));
            plugin.failure = error;
            String rejected = turn.execute("propose_sql", args, () -> {}, Long.MAX_VALUE);
            require(rejected.contains("INVALID") && rejected.contains("SYNTAX") && !rejected.contains("private-driver-message"),
                    "plugin SQL error classification: " + rejected);
            error.setNextException(new SQLSyntaxErrorException("Unknown function [vendorDate]\nPWD=private-driver-message", "42601"));
            String diagnosis = propose(turn, args.get("sql"));
            require(diagnosis.contains("Unknown function [vendorDate]") && !diagnosis.contains("private-driver-message"),
                    "plugin next exception lost the query error: " + diagnosis);
            var batch = new SQLException("'ABSS' is not a recognized built-in function name.", "S0001", 195);
            batch.setNextException(new SQLException("Incorrect syntax near 'AS'.", "S0001", 156));
            batch.setNextException(new SQLException("Invalid usage of NEXT in the FETCH statement.", "S0002", 153));
            plugin.failure = batch;
            var related = JsonParser.parseString(propose(turn, args.get("sql"))).getAsJsonObject();
            require(("'ABSS' is not a recognized built-in function name.\nIncorrect syntax near 'AS'.\n"
                            + "Invalid usage of NEXT in the FETCH statement.").equals(related.get("databaseError").getAsString()),
                    "preserve the first and related errors in driver order: " + related);
            var alias = new SQLException("Invalid table\nObject 's_a_11' not found", "42S02");
            require("Invalid table\nObject '<schema>' not found".equals(AiPreviewFailure.diagnose(alias, "plugin", true).databaseError())
                            && alias.getMessage().equals(AiPreviewFailure.diagnose(alias, "plugin", false).databaseError()),
                    "hide generated schema aliases only in cross-source diagnostics");
            var plain = new SQLException("Bad value", new NumberFormatException());
            plain.setNextException(new SQLException("Expected integer"));
            var wrapper = new SQLException("db-internal", new IllegalStateException(plain));
            require("Bad value\nExpected integer".equals(AiPreviewFailure.diagnose(wrapper, "plugin").databaseError()),
                    "retain driver errors without codes and skip the enclosing wrapper");
            // A plugin may preserve only the exception text returned by its SQL compiler.
            String compiler = "SQL ERROR: Error while compiling statement: FAILED: SemanticException [Error 10011]: ";
            plugin.failure = new DEException(40001, compiler + "Invalid function vendorDate");
            require(propose(turn, args.get("sql")).contains("Invalid function vendorDate"), "missing plugin compiler error");
            for (var denial : List.of("Permission denied", "User lacks privileges on table ORDERS")) {
                plugin.failure = new DEException(40001, compiler + denial);
                String fallback = propose(turn, args.get("sql"));
                require(fallback.contains("INVALID") && fallback.contains("preview_failed") && !fallback.contains("databaseError"),
                        "unverified plugin denial must not produce a draft or blame the SQL: " + fallback);
            }
            String syntax = "SQL ERROR: line 1, column 22, nearby [`] has error: Syntax error";
            plugin.failure = new DEException(40001, syntax);
            var failureResult = propose(turn, args.get("sql"));
            require(failureResult.contains("INVALID") && failureResult.contains(syntax), "lost plugin diagnosis: " + failureResult);
            for (var failure : List.of(new SQLDataException("invalid input: \"O'Reilly\"", "22018"),
                    new DEException(40001, "SQL ERROR: 第1 行附近出现错误:\n无法解析的成员访问表达式[ABSS]"),
                    new SQLException("Unknown column 'OLD_ID' in 'where clause'", "42S22"),
                    new SQLException("无法将客户值 张三 转换为整数", "XX000"),
                    new SQLDataException("Cannot convert 张三 to integer", "22018", new SQLException()),
                    new SQLException("Cannot convert Acme Holdings to integer", "HY000"))) {
                plugin.failure = failure;
                var feedback = JsonParser.parseString(propose(turn, args.get("sql"))).getAsJsonObject();
                require(failure.getMessage().equals(feedback.get("databaseError").getAsString()), "lost engine diagnostic");
            }
            for (var unsafe : List.of("failed at SELECT ID FROM ORDERS", "password: private", "jdbc:postgresql://internal",
                    "host=db-internal", "Driver options {UID=demo;PWD=fixture}", "at org.example.Driver.query(Driver.java:15)",
                    "Stack trace:\n0. DB::Exception::Exception(...)")) {
                require(AiPreviewFailure.diagnose(new SQLException(unsafe), "plugin").databaseError() == null, "unexpected driver detail");
                var appended = new SQLException("Invalid expression\n" + unsafe + "\nprivate-driver-message");
                require("Invalid expression".equals(AiPreviewFailure.diagnose(appended, "plugin").databaseError()),
                        "driver context appended after the query error");
            }
            plugin.failure = new SQLTransientConnectionException("Cannot connect to db-internal:5432");
            String unavailable = propose(turn, args.get("sql"));
            requirePreviewFailed(unavailable, "CONNECTION");
            require(!unavailable.contains("db-internal"), unavailable);
            for (String state : List.of("42501", "28000", "08001", "HYT00")) {
                var failure = new SQLSyntaxErrorException("Unknown function [vendorDate]", "42601");
                failure.setNextException(new SQLException("private-driver-message", state));
                require(AiPreviewFailure.diagnose(failure, "plugin").databaseError() == null,
                        "access and transport errors must take precedence");
            }
            plugin.failure = null;
            plugin.result = row;
            String result = turn.execute("propose_sql", args, () -> {}, Long.MAX_VALUE);
            var step = new AiConversationDtos.Tool("offer", "propose_sql", "SUCCEEDED", args, result);
            var card = scene.result(editor, "", List.of(step), "node", "v1");
            require("PREVIEW_PASS".equals(card.sqlValidation()) && !result.contains("42"),
                    "the registered plugin must handle editor proposals without exposing rows: " + result);
        } finally {
            LicenseUtil.set(previous);
        }
    }

    private static void checkEs(DatasetDataManage data, CoreDatasource source) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        record Reply(int status, String json, boolean manual) {
            Reply(int status, String json) { this(status, json, false); }
        }
        var reply = new AtomicReference<Reply>();
        var requests = new AtomicInteger();
        server.createContext("/_sql", exchange -> {
            try (exchange) {
                var body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), UTF_8)).getAsJsonObject();
                var current = reply.getAndSet(null);
                if (!current.manual()) require(body.get("fetch_size").getAsInt() == 1, "assistant ES fetch size");
                require(hasLimit(body.get("query").getAsString(), current.manual() ? 100 : 1), "ES limit");
                requests.incrementAndGet();
                var response = current.json().getBytes(UTF_8);
                // A truncated error body must not mask the authorization or timeout status.
                exchange.sendResponseHeaders(current.status(), current.json().isEmpty() ? 1 : response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            source.setType("es");
            source.setConfiguration("{\"url\":\"http://127.0.0.1:" + server.getAddress().getPort() + "\",\"uri\":\"_sql\"}");
            reply.set(new Reply(200, "{\"columns\":[{\"name\":\"ID\",\"type\":\"integer\"}],\"rows\":[[42]]}"));
            expect(data, SQL, false, "PREVIEW_PASS");
            reply.set(new Reply(200, "{\"columns\":[{\"name\":\"ID\",\"type\":\"integer\"}],\"rows\":[]}"));
            expect(data, SQL, false, "NO_PREVIEW_ROWS");
            reply.set(new Reply(400, "{\"error\":{\"type\":\"parsing_exception\",\"reason\":\"MISSING\"}}"));
            require("42601".equals(failure(data, SQL, Long.MAX_VALUE, SQLSyntaxErrorException.class).getSQLState()), "ES syntax error");
            reply.set(new Reply(400, "{\"error\":{\"type\":\"verification_exception\",\"reason\":\"MISSING\"}}"));
            require("42000".equals(failure(data, SQL, Long.MAX_VALUE, SQLSyntaxErrorException.class).getSQLState()), "ES validation error");
            String concat = "SELECT CONCAT('2026', '-', '12') FROM ORDERS";
            String detail = "line 1:8: error building [CONCAT]: expects exactly two arguments";
            var invalid = new Reply(400, "{\"status\":400,\"error\":{\"type\":\"query_exception\",\"reason\":\"" + detail + "\"}}");
            reply.set(invalid);
            var error = failure(data, concat, Long.MAX_VALUE, SQLException.class);
            require(detail.equals(AiPreviewFailure.diagnose(error, "es").databaseError()), "ES CONCAT diagnostic");
            reply.set(new Reply(400, "{\"error\":{\"type\":\"verification_exception\",\"reason\":\"Found 1 problem\\nline 1:8: Unknown function [UPPER], did you mean [USER]?\"}}"));
            String bad = "SELECT UPPER(ID) FROM ORDERS";
            var unknown = failure(data, bad, Long.MAX_VALUE, SQLSyntaxErrorException.class);
            require("line 1:8: Unknown function [UPPER], did you mean [USER]?".equals(AiPreviewFailure.diagnose(unknown, "es").databaseError()),
                    "keep the ES diagnostic and suggested function");
            var manual = request(concat, false);
            manual.setDraftRevision(1);
            reply.set(new Reply(invalid.status(), invalid.json(), true));
            try {
                data.previewSql(manual);
                throw new AssertionError("invalid manual ES query passed");
            } catch (DatasetDataManage.PreviewQueryFailure rejected) {
                require(rejected.getMessage().contains(detail)
                        && detail.equals(AiPreviewFailure.diagnose(rejected, "es").databaseError()),
                        "manual ES error must retain its public message and query cause");
            }
            for (int status : List.of(401, 403)) {
                reply.set(new Reply(status, ""));
                var reason = AiPreviewFailure.classify(failure(data, SQL, Long.MAX_VALUE, SQLException.class), "es");
                require(reason == (status == 401 ? AiPreviewFailure.AUTHENTICATION : AiPreviewFailure.PERMISSION),
                        "wrong ES rejection category for " + status);
            }
            reply.set(new Reply(504, ""));
            failure(data, SQL, Long.MAX_VALUE, SQLTimeoutException.class);
            int before = requests.get();
            expect(data, FILTER, false, UNAVAILABLE);
            checkUnsupportedCrossSql(data);
            source.setConfiguration(source.getConfiguration().replace("_sql", "_bulk"));
            expect(data, SQL, false, UNAVAILABLE);
            require(requests.get() == before, "unexpected ES requests");
        } finally {
            server.stop(0);
        }
        source.setConfiguration(source.getConfiguration().replace("_bulk", "_sql"));
        try {
            data.previewAssistantSql(request(SQL, false), System.currentTimeMillis() + 15_000);
            throw new AssertionError("ES preview passed after the server stopped");
        } catch (DatasetDataManage.PreviewQueryFailure failure) {
            var diagnosis = AiPreviewFailure.diagnose(failure, "es");
            require(diagnosis.reason() == AiPreviewFailure.CONNECTION && diagnosis.databaseError() == null,
                    "ES refusal must not expose the endpoint or implicate the SQL");
        }
    }

    private static void checkUnsupportedCrossSql(DatasetDataManage data) throws Exception {
        expectUnsupportedCross(() -> data.previewSqlWithLog(request(SQL, true), failure -> {
            throw new AssertionError("Unsupported cross-source SQL produced preview evidence");
        }), "i18n_ds_cross_error", "Orders");
        expectUnsupportedCross(() -> data.previewAssistantSql(request(SQL, true), Long.MAX_VALUE), "i18n_ds_cross_error", "Orders");
    }

    static void expectUnsupportedCross(java.util.concurrent.Callable<?> preview, String key, String name) throws Exception {
        try {
            preview.call();
            throw new AssertionError("Unsupported cross-source preview accepted");
        } catch (DEException rejected) {
            if (rejected.getCategory() != ErrorCategory.VALIDATION || rejected.getCode() != ErrorCategory.VALIDATION.code()
                    || !key.equals(rejected.getMessageKey())
                    || !java.util.Arrays.equals(rejected.getArgs(), new Object[]{name}) || rejected.getErrorData() != null) throw rejected;
        }
    }

    private static PreviewSqlDTO request(String sql, boolean cross) {
        var dto = new PreviewSqlDTO();
        dto.setDatasourceId(11L);
        dto.setIsCross(cross);
        dto.setSql(Base64.getEncoder().encodeToString(sql.getBytes(UTF_8)));
        dto.setSqlVariableDetails("[{\"variableName\":\"id\",\"deType\":2,\"operator\":\"eq\",\"defaultValue\":\"42\"}]");
        return dto;
    }

    private static void expect(DatasetDataManage data, String sql, boolean cross, String expected) throws Exception {
        var actual = data.previewAssistantSql(request(sql, cross), System.currentTimeMillis() + 15_000);
        require(expected.equals(actual.status()) && !actual.parametersSkipped(), "expected " + expected + ", received " + actual);
    }

    private static SQLException failure(DatasetDataManage data, String sql, long deadline, Class<? extends SQLException> expected) throws Exception {
        try {
            data.previewAssistantSql(request(sql, false), deadline);
            throw new AssertionError("query failure passed");
        } catch (DatasetDataManage.PreviewQueryFailure failure) {
            require(!failure.getMessage().contains("MISSING") && !failure.getMessage().contains("private-"), "exposed driver error");
            for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
                if (expected.isInstance(cause)) return expected.cast(cause);
            }
            throw new AssertionError("missing cause " + expected.getSimpleName(), failure);
        }
    }

    private static void require(boolean satisfied, String message) {
        if (!satisfied) throw new AssertionError(message);
    }
}
