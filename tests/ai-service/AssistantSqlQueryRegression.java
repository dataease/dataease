package io.dataease.ai;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.EsProvider;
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

import static java.nio.charset.StandardCharsets.UTF_8;

/** H2 executes the editor SQL and Calcite pushdown. Vendor transaction commands and external services are fixtures. */
public final class AssistantSqlQueryRegression {
    private static final String SQL = "SELECT ID FROM ORDERS";
    private static final String FILTER = SQL + " WHERE ID = ${id}";
    private static final String MANUAL = "MANUAL_VALIDATION_REQUIRED";

    private static final class Pool extends BasicDataSource {
        int borrows, rollbacks, restored;
        boolean unsupported;
        String guard, prepared;
        @Override public Connection getConnection() throws SQLException {
            borrows++;
            return new DelegatingConnection<>(super.getConnection()) {
                boolean guarded;
                @Override public Statement createStatement() throws SQLException {
                    return new DelegatingStatement(this, super.createStatement()) {
                        @Override public boolean execute(String sql) throws SQLException {
                            if (!guarded) {
                                require(!getConnection().getAutoCommit() && getQueryTimeout() > 0 && getQueryTimeout() <= 7, "transaction setup");
                                guard = sql;
                                if (unsupported) throw new SQLFeatureNotSupportedException();
                                guarded = true;
                                return false;
                            }
                            return super.execute(sql);
                        }
                        @Override public ResultSet executeQuery(String sql) throws SQLException {
                            require(guarded && getMaxRows() == 1 && getQueryTimeout() > 0 && getQueryTimeout() <= 7, "unguarded query");
                            return super.executeQuery(sql);
                        }
                    };
                }
                @Override public PreparedStatement prepareStatement(String sql) throws SQLException {
                    require(guarded, "prepared before guard");
                    prepared = sql;
                    return super.prepareStatement(sql);
                }
                @Override public void rollback() throws SQLException { super.rollback(); rollbacks++; }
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
        source.setConfiguration("{\"dataBase\":\"PUBLIC\",\"schema\":\"PUBLIC\",\"queryTimeout\":7}");
        var data = new DatasetDataManage();
        ReflectionTestUtils.setField(data, "dataSourceManage", new DataSourceManage(null) {
            @Override public CoreDatasource getCoreDatasource(Long id) { return source; }
        });
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public String subPrefixSuffixChar(String sql) { return sql; }
            @Override public String putObj2Map(Map<Long, DatasourceSchemaDTO> map, DatasetTableDTO dto, boolean cross) {
                return map.get(dto.getDatasourceId()).getSchemaAlias();
            }
        });
        var url = "jdbc:h2:mem:assistant_sql;MODE=MySQL";
        try (var context = new GenericApplicationContext(); var pool = new Pool(); var generic = new BasicDataSource();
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
                    return !List.of("h2", "sqlServer").contains(source.getType()) && !DatasourceConfiguration.usesDeEngine(source.getType());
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
                    if (io.dataease.engine.utils.Utils.isNeedOrder(List.of(source.getType()))) {
                        require(probeDeadline != null && probeDeadline.equals(request.getExecutionDeadline())
                                && request.getQuery().contains("ORDER BY"), "missing bounded ordering probe");
                    }
                    if (simulatedDialect()) {
                        String query = request.getQuery();
                        require(request.getFetchSize() == 1 && request.getExecutionDeadline() > System.currentTimeMillis()
                                && query.contains("ORDERS") && query.matches("(?is).*\\b1\\b.*") && !query.contains("100"),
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
                expect(data, FILTER, false, "PREVIEW_PASS");
                require(pool.prepared.contains("?") && !pool.prepared.contains("42")
                        && pool.prepared.matches("(?is).*(LIMIT (0, )?1|FETCH (NEXT|FIRST) 1 ROWS ONLY).*"), "parameterized wrapper");
                String transaction = List.of("mysql", "mariadb").contains(type) ? "START TRANSACTION" : "SET TRANSACTION";
                require((transaction + " READ ONLY").equals(pool.guard), "incorrect guard for " + type);
                expect(data, SQL + " WHERE ID = 0", false, "NO_PREVIEW_ROWS");
            }
            source.setType("mysql");
            expect(data, SQL + " WHERE $DE_PARAM{ID = $[id]}", false, "PREVIEW_PASS");
            require(pool.prepared.contains("?") && !pool.prepared.contains("42"), "optional predicate binding");
            expect(data, SQL, true, "PREVIEW_PASS");
            expect(data, SQL + " WHERE ID = 0", true, "NO_PREVIEW_ROWS");
            pool.unsupported = true;
            expect(data, SQL, false, MANUAL);
            pool.unsupported = false;
            failure(data, "SELECT MISSING FROM ORDERS", Long.MAX_VALUE, SQLException.class);
            require(pool.borrows == pool.restored && pool.borrows == pool.rollbacks && pool.getNumActive() == 0, "leaked transaction");

            int before = pool.borrows;
            failure(data, SQL, System.currentTimeMillis() - 1, SQLTimeoutException.class);
            for (String suffix : List.of("; SELECT 2", " FOR NO KEY UPDATE", " FOR SHARE", " LOCK IN SHARE MODE")) {
                try {
                    data.previewAssistantSql(request(SQL + suffix, false), Long.MAX_VALUE);
                    throw new AssertionError("unsafe statement accepted");
                } catch (DatasetDataManage.UnsafePreviewQuery expected) {}
            }
            require(pool.borrows == before, "unsafe or expired preview touched a pool");
            source.setType("h2");
            for (boolean cross : List.of(false, true)) {
                expect(data, SQL, cross, "PREVIEW_PASS");
                expect(data, SQL + " WHERE ID = 0", cross, "NO_PREVIEW_ROWS");
            }
            failure(data, "SELECT MISSING FROM ORDERS", Long.MAX_VALUE, SQLException.class);
            var manual = data.previewSql(request(SQL, false));
            require(((List<?>) ((Map<?, ?>) manual.get("data")).get("data")).size() == 2
                    && new String(Base64.getDecoder().decode((String) manual.get("sql")), UTF_8).contains("100"),
                    "manual preview must keep the editor's 100-row limit");
            checkBuiltIns(data, source, init);
            checkPlugin(data, source);
            checkEs(data, source);
            System.out.println("PASS assistant SQL JDBC, read-only transaction, Calcite, ordering, plugin, ES and manual preview");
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
            var plugin = new PluginJarDialectRegression.OrdersPlugin() {
                int calls;
                @Override public DataEasePluginVO getPluginMetadata() {
                    var metadata = new DataEasePluginVO();
                    metadata.setModuleName("externalPlugin");
                    metadata.setConfig("{\"name\":\"Orders\",\"type\":\"externalPlugin\",\"prefix\":\"`\",\"suffix\":\"`\"}");
                    return metadata;
                }
                @Override public String transSqlDialect(String sql, Map<Long, DatasourceSchemaDTO> sources) {
                    return sql.replace("LIMIT 1 OFFSET 0", "FETCH FIRST 1 ROWS ONLY");
                }
                @Override public Map<String, Object> fetchResultField(DatasourceRequest request) {
                    boolean cross = request.getIsCross();
                    require(request.getFetchSize() == 1 && request.getExecutionDeadline() > System.currentTimeMillis()
                            && request.getQuery().endsWith(cross ? "LIMIT 1 OFFSET 0" : "FETCH FIRST 1 ROWS ONLY"), "plugin limits or dialect");
                    if (!cross && !request.getQuery().contains("vendorDate")) require(request.getQuery().contains("?") && request.getTableFieldWithValues().size() == 1,
                            "missing plugin parameter");
                    switch (++calls) {
                        case 3 -> throw DEException.of(ErrorCategory.UPSTREAM, "i18n_error_internal")
                                .causedBy(new SQLInvalidAuthorizationSpecException(null, "28000"));
                        case 4 -> throw DEException.of(ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(new SQLTimeoutException());
                        case 6 -> { return Map.of("fields", List.of(), "data", List.of()); }
                        case 7 -> { return Map.of("fields", List.of(new TableField()), "data", List.of(new String[]{"1"}, new String[]{"2"})); }
                        case 8 -> { return Map.of("fields", List.of(new TableField()), "data", List.of("not a row")); }
                        case 9 -> throw DEException.of(ErrorCategory.UPSTREAM, "i18n_error_internal")
                                .causedBy(new SQLSyntaxErrorException("private-driver-message", "42601"));
                        default -> {
                            var field = new TableField();
                            field.setOriginName("ID");
                            field.setType("INTEGER");
                            return Map.of("fields", List.of(field), "data", calls == 2 ? List.of() : List.<String[]>of(new String[]{"42"}));
                        }
                    }
                }
            };
            ProviderFactory.loadPlugin(source.getType(), plugin);
            expect(data, FILTER, false, "PREVIEW_PASS");
            expect(data, FILTER, false, "NO_PREVIEW_ROWS");
            failure(data, FILTER, Long.MAX_VALUE, SQLInvalidAuthorizationSpecException.class);
            failure(data, FILTER, Long.MAX_VALUE, SQLTimeoutException.class);
            expect(data, SQL, true, "PREVIEW_PASS");
            for (int invalid = 0; invalid < 3; invalid++) expect(data, FILTER, false, MANUAL);

            // No AI topic, base dialect or custom preview method. Only the existing plugin query API is implemented.
            var metadata = new AiDatasourceTools(null, null, null, null) {
                @Override public Datasource resolve(String id) { return new Datasource(id, "orders", "1", source.getType()); }
                @Override public TableFields editorFields(Scope scope, String table) {
                    authorize(scope);
                    return new TableFields(table, List.of(new Field("ID", "INTEGER", "")));
                }
            };
            var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(null, plugins),
                    new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()),
                    DatasetSqlRelationRegression.registry(List.of()), data);
            var editor = scene.resolve("11", "");
            var turn = scene.beginTurn(editor, "Show ID in ORDERS");
            turn.execute("get_table_fields", Map.of("table", "ORDERS"), () -> {}, Long.MAX_VALUE);
            var args = Map.of("sql", "SELECT vendorDate(`ID`) FROM `ORDERS`");
            String rejected = turn.execute("propose_sql", args, () -> {}, Long.MAX_VALUE);
            require(rejected.contains("INVALID") && rejected.contains("SYNTAX") && !rejected.contains("private-driver-message"),
                    "plugin SQL error classification: " + rejected);
            String result = turn.execute("propose_sql", args, () -> {}, Long.MAX_VALUE);
            var step = new AiConversationDtos.Tool("offer", "propose_sql", "SUCCEEDED", args, result);
            var card = scene.result(editor, "", List.of(step), "node", "v1");
            require(plugin.calls == 10 && "PREVIEW_PASS".equals(card.sqlValidation()) && !result.contains("42"),
                    "the registered plugin must handle editor proposals without exposing rows: " + result);
        } finally {
            LicenseUtil.set(previous);
        }
    }

    private static void checkEs(DatasetDataManage data, CoreDatasource source) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var requests = new AtomicInteger();
        server.createContext("/_sql", exchange -> {
            try (exchange) {
                var body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), UTF_8)).getAsJsonObject();
                require(body.get("fetch_size").getAsInt() == 1 && body.get("query").getAsString().contains("LIMIT 1"), "ES limit");
                int n = requests.incrementAndGet();
                int status = switch (n) {
                    case 3, 6 -> 400;
                    case 4 -> 403;
                    case 5 -> 504;
                    default -> 200;
                };
                var rows = n == 1 ? "[[42]]" : "[]";
                var response = (status == 200 ? "{\"columns\":[{\"name\":\"ID\",\"type\":\"integer\"}],\"rows\":" + rows + "}"
                        : "{\"error\":{\"type\":\"parsing_exception\",\"reason\":\"MISSING\"}}").getBytes(UTF_8);
                if (n == 6) response = "{\"error\":{\"type\":\"verification_exception\",\"reason\":\"MISSING\"}}".getBytes(UTF_8);
                exchange.sendResponseHeaders(status, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            source.setType("es");
            source.setConfiguration("{\"url\":\"http://127.0.0.1:" + server.getAddress().getPort() + "\",\"uri\":\"_sql\"}");
            expect(data, SQL, false, "PREVIEW_PASS");
            expect(data, SQL, false, "NO_PREVIEW_ROWS");
            failure(data, SQL, Long.MAX_VALUE, SQLSyntaxErrorException.class);
            failure(data, SQL, Long.MAX_VALUE, SQLInvalidAuthorizationSpecException.class);
            failure(data, SQL, Long.MAX_VALUE, SQLTimeoutException.class);
            failure(data, SQL, Long.MAX_VALUE, SQLSyntaxErrorException.class);
            expect(data, FILTER, false, MANUAL);
            expect(data, SQL, true, MANUAL);
            source.setConfiguration(source.getConfiguration().replace("_sql", "_bulk"));
            expect(data, SQL, false, MANUAL);
            require(requests.get() == 6, "unexpected ES requests");
        } finally {
            server.stop(0);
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
        require(expected.equals(actual), "expected " + expected + ", received " + actual);
    }

    private static void failure(DatasetDataManage data, String sql, long deadline, Class<?> expected) throws Exception {
        try {
            data.previewAssistantSql(request(sql, false), deadline);
            throw new AssertionError("query failure passed");
        } catch (DatasetDataManage.PreviewQueryFailure failure) {
            require(expected.isInstance(failure.getCause().getCause()) && !failure.getMessage().contains("MISSING"), "lost or exposed driver error");
        }
    }

    private static void require(boolean satisfied, String message) {
        if (!satisfied) throw new AssertionError(message);
    }
}
