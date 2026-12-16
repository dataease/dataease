package io.dataease.ai;

import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.ai.tool.datasource.DatasetSqlSemanticTools;
import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.extensions.datasource.dto.*;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.commons.dbcp2.BasicDataSource;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Count the actual built-in provider enumerations and JDBC column probes for a whole editor turn. */
public final class DatasetSqlProviderRegression {
    private static final class ObservedPool extends BasicDataSource {
        int catalogs, types;

        @Override public Connection getConnection() throws SQLException {
            var connection = super.getConnection();
            return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        try {
                            var value = method.invoke(connection, args);
                            if (method.getName().equals("createStatement")) return observe((Statement) value, null);
                            if (method.getName().equals("prepareStatement")) return observe((Statement) value, (String) args[0]);
                            return value;
                        } catch (InvocationTargetException wrapped) { throw wrapped.getCause(); }
                    });
        }

        private Statement observe(Statement stmt, String preparedSql) {
            Class<?> api = preparedSql == null ? Statement.class : PreparedStatement.class;
            return (Statement) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{api}, (proxy, method, args) -> {
                try {
                    var value = method.invoke(stmt, args);
                    if (method.getName().equals("executeQuery")) {
                        var query = (preparedSql == null ? (String) args[0] : preparedSql).toUpperCase(Locale.ROOT);
                        if (query.contains("INFORMATION_SCHEMA.COLUMNS")) catalogs++;
                        if (query.contains("ZZ_CHANNEL_") && (query.contains("LIMIT 0") || query.contains("FETCH NEXT 0")
                                || query.contains("FETCH FIRST 0"))) types++;
                    }
                    return value;
                } catch (InvocationTargetException wrapped) { throw wrapped.getCause(); }
            });
        }
    }

    public static void main(String[] args) throws Exception {
        boolean mysql = Arrays.asList(args).contains("--mysql");
        try (var pool = new ObservedPool();
             var calcite = DriverManager.getConnection("jdbc:calcite:lex=MYSQL").unwrap(CalciteConnection.class)) {
            if (mysql) {
                int port = Integer.parseInt(System.getenv("FIXTURE_MYSQL_PORT"));
                pool.setUrl("jdbc:mysql://127.0.0.1:" + port + "/physical_1022981?useSSL=false&allowPublicKeyRetrieval=true");
                pool.setUsername("fixture"); pool.setPassword(System.getenv("MYSQL_PASSWORD"));
            } else {
                pool.setUrl("jdbc:h2:mem:physical_" + UUID.randomUUID());
            }
            try (var anchor = pool.getConnection(); var statement = anchor.createStatement()) {
                if (!mysql) {
                    for (int n = 0; n < 300; n++) statement.execute("CREATE TABLE T" + n + "(ID INT)");
                    statement.execute("CREATE TABLE \"ZZ_Channel_Live\"(CHANNEL_ID INT)");
                    statement.execute("CREATE TABLE \"ZZ_Channel_Archive\"(CHANNEL_ID INT)");
                    statement.execute("CREATE SCHEMA OTHER_SCOPE");
                    statement.execute("CREATE TABLE OTHER_SCOPE.\"ZZ_Channel_Live\"(OUTSIDE_SCOPE INT)");
                    statement.execute("INSERT INTO \"ZZ_Channel_Live\" VALUES (42)");
                    statement.execute("INSERT INTO OTHER_SCOPE.\"ZZ_Channel_Live\" VALUES (7)");
                }
                var root = calcite.getRootSchema();
                root.add("s_a_11", JdbcSchema.create(root, "s_a_11", pool, null, null));
                var enumerations = new AtomicInteger();
                var provider = new CalciteProvider() {
                    @Override public Connection take() { return calcite; }
                    @Override public List<DatasetTableDTO> getTables(DatasourceRequest request) {
                        enumerations.incrementAndGet();
                        return super.getTables(request);
                    }
                };
                var schema = new DatasourceSchemaDTO();
                schema.setId(11L); schema.setSchemaAlias("s_a_11"); schema.setType(mysql ? "mysql" : "h2");
                schema.setConfiguration(mysql ? "{\"dataBase\":\"physical_1022981\"}" : "{\"schema\":\"PUBLIC\"}");
                var metadata = new AiDatasourceTools(null, null, null, null) {
                    @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", "1", schema.getType()); }
                    @Override public Datasource authorize(Scope scope) { return resolve(scope.resourceId()); }
                    @Override protected PhysicalTableCatalog openCatalog(long id) { return provider.openCatalog(schema, (name, label) -> true); }
                };
                var scene = new AiDatasetSqlScene(metadata, new AiQueryDialect(new EngineManage(), null), new DatasetSqlSemanticTools(metadata, DatasetSqlSemanticRegression.registry()), DatasetSqlRelationRegression.registry(java.util.List.of()), DatasetSqlPreviewRegression.assistantPreview());
                var turn = scene.beginTurn(scene.resolve("11", ""));
                var candidates = turn.execute("search_physical_tables", Map.of("terms", "Channel"), () -> {}, Long.MAX_VALUE);
                if (!candidates.contains("ZZ_Channel_Live") || !candidates.contains("ZZ_Channel_Archive") || pool.catalogs != 0 || pool.types != 0)
                    throw new AssertionError(candidates);
                for (String table : List.of("ZZ_Channel_Live", "ZZ_Channel_Archive", "ZZ_Channel_Live")) {
                    String evidence = turn.execute("get_table_fields", Map.of("table", table), () -> {}, Long.MAX_VALUE);
                    if (!evidence.contains("CHANNEL_ID") || evidence.contains("OUTSIDE_SCOPE")) throw new AssertionError(evidence);
                }
                if (enumerations.get() != 1 || pool.catalogs != 2 || pool.types != 2)
                    throw new AssertionError("Provider.getTables=" + enumerations + " column-catalog reads=" + pool.catalogs + " zero-row type reads=" + pool.types);
                System.out.println("PASS " + schema.getType() + " 302-table catalog; 2 candidates, 1 Provider.getTables, 2 column-catalog queries + 2 zero-row type queries for 2 distinct tables");

                if (!mysql) statement.execute("ALTER TABLE \"ZZ_Channel_Live\" ADD COLUMN PAID_AT TIMESTAMP");
                var missing = mysql ? List.of("OUTSIDE_SCOPE") : List.of("PAID_ON", "OUTSIDE_SCOPE");
                var requested = Map.of("table", "ZZ_Channel_Live", "fields", "CHANNEL_ID," + String.join(",", missing));
                var result = turn.execute("get_named_table_fields", requested, () -> {}, Long.MAX_VALUE);
                var projected = ToolConversationRegression.JSON.readTree(result);
                if (enumerations.get() != 1 || pool.catalogs != 3 || pool.types != 3
                        || projected.path("fields").size() != 1 || !projected.at("/fields/0/name").asText().equals("CHANNEL_ID")
                        || !projected.path("absentFields").equals(ToolConversationRegression.JSON.valueToTree(missing)))
                    throw new AssertionError("Explicit refresh must read current table metadata again and return only requested fields: " + projected);

                if (!mysql) {
                    var discovery = ToolConversationRegression.JSON.readTree(
                            turn.execute("get_table_fields", Map.of("table", "ZZ_Channel_Live"), () -> {}, Long.MAX_VALUE));
                    if (!discovery.path("fields").findValuesAsText("name").contains("PAID_AT") || discovery.toString().contains("OUTSIDE_SCOPE"))
                        throw new AssertionError("Full authorized structure must reveal the real spelling after an exact-name miss: " + discovery);
                }
                System.out.println("PASS explicit refresh read the authorized table through the ordinary catalog and zero-row type queries; projected only requested fields");
                if (!mysql) {
                    executeCheckedCrossProposal(scene, calcite);
                    statement.execute("CREATE TABLE \"CaseColumns\"(\"NetAmount\" INT, \"netamount\" VARCHAR(12))");
                    var catalog = provider.openCatalog(schema, (name, label) -> true);
                    verifyCaseDistinctFields(catalog);
                    if (!catalog.isDefaultNamespace()) throw new AssertionError("Expected PUBLIC as the JDBC default");
                    schema.setConfiguration("{\"schema\":\"OTHER_SCOPE\"}");
                    var other = scene.beginTurn(scene.resolve("11", ""), "Show ZZ_Channel_Live");
                    String sql = "SELECT * FROM \"ZZ_Channel_Live\"";
                    var rejected = ToolConversationRegression.JSON.readTree(other.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE));
                    if (!"namespace".equals(rejected.path("code").asText())
                            || !"\"OTHER_SCOPE\".\"ZZ_Channel_Live\"".equals(rejected.path("expectedTableReference").asText()))
                        throw new AssertionError("Do not preview a same-named table in PUBLIC: " + rejected);
                }
            }
        }
    }

    private static void verifyCaseDistinctFields(PhysicalTableCatalog catalog) {
        List<TableField> fields = catalog.fields("CaseColumns");
        var names = fields.stream().map(TableField::getOriginName).toList();
        var types = fields.stream().map(TableField::getTypeNumber).toList();
        if (!names.equals(List.of("NetAmount", "netamount")) || !types.equals(List.of(Types.INTEGER, Types.VARCHAR))) {
            throw new AssertionError("Expected both physical fields in column order with their own JDBC types: " + names + " " + types);
        }
        System.out.println("PASS physical catalog preserves case-distinct column names, order and JDBC types");
    }

    private static void executeCheckedCrossProposal(AiDatasetSqlScene scene, CalciteConnection calcite) throws Exception {
        var editor = scene.resolve(new io.dataease.api.ai.conversation.AiConversationDtos.Open(
                "dataset-sql", "11", "node", "", null, null, true));
        var turn = scene.beginTurn(editor, "Show CHANNEL_ID from ZZ_Channel_Live");
        turn.execute("get_table_fields", Map.of("table", "ZZ_Channel_Live"), () -> {}, Long.MAX_VALUE);
        String sql = "SELECT `CHANNEL_ID` FROM `ZZ_Channel_Live`";
        var verdict = ToolConversationRegression.JSON.readTree(
                turn.execute("propose_sql", Map.of("sql", sql), () -> {}, Long.MAX_VALUE));
        if (!"PREVIEW_PASS".equals(verdict.path("status").asText())
                || !"CHANNEL_ID".equals(verdict.at("/references/ZZ_Channel_Live/0").asText()))
            throw new AssertionError("Expected a verified Calcite proposal: " + verdict);
        try (var query = calcite.createStatement();
             var rows = query.executeQuery(io.dataease.dataset.utils.SqlUtils.addSchema(sql, "s_a_11"))) {
            if (!rows.next() || rows.getInt(1) != 42 || !"CHANNEL_ID".equals(rows.getMetaData().getColumnLabel(1)) || rows.next())
                throw new AssertionError("Cross-source schema insertion must preserve the checked target, label and result");
        }
        System.out.println("PASS checked cross-source proposal binds the selected Calcite schema and returns CHANNEL_ID=42");
    }
}
