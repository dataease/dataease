package io.dataease.datasource.provider;

import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.i18n.Translator;
import org.springframework.context.support.StaticMessageSource;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.commons.dbcp2.BasicDataSource;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class DatasourceExecutionVersionRegression {
    public static void main(String[] args) throws Exception {
        try (var pool = new BasicDataSource();
             var calcite = DriverManager.getConnection("jdbc:calcite:lex=MYSQL").unwrap(CalciteConnection.class)) {
            pool.setUrl("jdbc:h2:mem:version_probe;MODE=MySQL");
            var root = calcite.getRootSchema();
            root.add("s_a_11", JdbcSchema.create(root, "s_a_11", pool, null, null));
            var provider = new CalciteProvider() {
                @Override public Connection take() { return calcite; }
            };
            expect(provider.executionVersion(11L, "h2"), "2.2.220", null);
            if (pool.getNumActive() != 0) throw new AssertionError("Version probe leaked a connection");
        }

        enginePoolRefresh();

        String level = "SELECT compatibility_level FROM sys.databases WHERE database_id = DB_ID()";
        expect(jdbc("sqlServer", "16.00.1000", 16, 0, Map.of(level, "130")), "16.00.1000", 130);
        var progress = new ArrayList<String>();
        expect(jdbc("sqlServer", "16.00.1000", 16, 0, Map.of(level, "130"), progress, true), "16.00.1000", 130);
        var ordered = List.of("16.00.1000/null", "executeQuery", "16.00.1000/130", "closeResult", "closeStatement");
        if (!ordered.equals(progress)) throw new AssertionError("Late or missing version metadata: " + progress);
        System.out.println("PASS SQL Server version is visible before the compatibility query, both values survive a JDBC close failure");
        expect(jdbc("sqlServer", "16.00.1000", 16, 0, Map.of()), "16.00.1000", null);
        expect(jdbc("sqlServer", null, 16, 0, Map.of(level, "110")), "16.0", 110);
        expect(jdbc("sqlServer", null, 0, 0, Map.of(level, "110")), null, 110);
        String oracle = "Oracle Database 19c Release 19.0.0.0.0 - Production\nVersion 19.21.0.0.0";
        expect(jdbc("oracle", oracle, 19, 0, Map.of()), "19.21.0.0.0", null);
        expect(jdbc("oracle", "Oracle Database 11g Release 11.2.0.4.0 - 64bit Production", 11, 2, Map.of()), "11.2.0.4.0", null);
        for (String clickhouse : new String[]{"23.3.8.21", "23.4.1.2"}) {
            expect(jdbc("ck", "0.4.6", 0, 4, Map.of("SELECT version()", clickhouse)), clickhouse, null);
        }
        expect(jdbc("TiDB", "5.7.25", 5, 7, Map.of("SELECT tidb_version()", "Release Version: v8.5.3\nGit Commit: unknown")), "8.5.3", null);
        expect(jdbc("mariadb", "5.5.5", 5, 5, Map.of("SELECT version()", "5.5.5-10.11.7-MariaDB-1")), "10.11.7", null);
        expect(jdbc("StarRocks", "5.1.0", 5, 1, Map.of("SELECT current_version()", "3.5.21")), "3.5.21", null);
        expect(jdbc("doris", "5.7.99", 5, 7, Map.of("SELECT @@version_comment", "Doris version doris-3.0.3-rc03-43 demo")), "3.0.3", null);
        expect(jdbc("redshift", "8.0.2", 8, 0, Map.of("SELECT version()", "PostgreSQL 8.0.2, Redshift 1.0.63257")), "1.0.63257", null);
        expect(jdbc("TiDB", "5.7.25", 5, 7, Map.of()), null, null);
        expect(jdbc("mysql", "5.7.25-TiDB-v8.5.3", 5, 7, Map.of()), null, null);
        expect(jdbc("mysql", "5.5.5-10.11.7-MariaDB", 5, 5, Map.of()), null, null);
        expect(jdbc("pg", "PostgreSQL 8.0.2, Redshift 1.0.63257", 8, 0, Map.of()), null, null);
        expect(new DatasourceExecutionVersion("9.0 (internal-host)", 33100), null, null);
        System.out.println("PASS registered H2 2.2.220 connection, partial SQL Server metadata, Oracle release banners, ClickHouse minor versions, native and compatibility-protocol versions");
    }

    private static void enginePoolRefresh() throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        try (var calcite = DriverManager.getConnection("jdbc:calcite:lex=MYSQL").unwrap(CalciteConnection.class)) {
            var provider = new CalciteProvider() {
                @Override public Connection take() { return calcite; }
            };
            var engine = new DatasourceDTO();
            engine.setId(91L);
            engine.setType("h2");
            engine.setConfiguration("{\"jdbc\":\"jdbc:h2:mem:old_import\",\"dataBase\":\"PUBLIC\",\"initialPoolSize\":0}");
            var releaseOld = provider.registerForCreate(engine);
            try {
                expect(provider.engineExecutionVersion(engine, partial -> {}), "2.2.220", null);
                engine.setConfiguration(engine.getConfiguration().replace("old_import", "new_import"));
                expect(provider.engineExecutionVersion(engine, partial -> { throw new AssertionError("Stale pool observation"); }), null, null);
            } finally {
                releaseOld.run();
            }
            var releaseNew = provider.registerForCreate(engine);
            try {
                expect(provider.engineExecutionVersion(engine, partial -> {}), "2.2.220", null);
                var pool = (BasicDataSource) provider.captureEngineDataSource(engine);
                if (pool.getNumActive() != 0) throw new AssertionError("Import engine probe leaked a connection");
            } finally {
                releaseNew.run();
            }
        }
        System.out.println("PASS imported version is unknown during same-ID engine pool replacement, available after refresh");
    }

    private static DatasourceExecutionVersion jdbc(String type, String banner, int major, int minor, Map<String, String> answers) {
        return jdbc(type, banner, major, minor, answers, new ArrayList<>(), false);
    }

    private static DatasourceExecutionVersion jdbc(String type, String banner, int major, int minor, Map<String, String> answers,
                                                   List<String> progress, boolean failClosingResult) {
        DatabaseMetaData metadata = proxy(DatabaseMetaData.class, (object, method, args) -> switch (method.getName()) {
            case "getDatabaseProductVersion" -> {
                if (banner == null) throw new SQLException("Version unavailable");
                yield banner;
            }
            case "getDatabaseMajorVersion" -> major;
            case "getDatabaseMinorVersion" -> minor;
            default -> throw new AssertionError(method);
        });
        Statement statement = proxy(Statement.class, (object, method, args) -> switch (method.getName()) {
            case "setQueryTimeout" -> {
                if ((int) args[0] <= 0) throw new AssertionError("Unbounded metadata query");
                yield null;
            }
            case "executeQuery" -> {
                progress.add("executeQuery");
                if (!answers.containsKey(args[0])) throw new SQLException("Metadata unavailable");
                yield proxy(ResultSet.class, (row, operation, column) -> switch (operation.getName()) {
                    case "next" -> true;
                    case "getString" -> answers.get(args[0]);
                    case "close" -> {
                        progress.add("closeResult");
                        if (failClosingResult) throw new SQLException("Could not close result");
                        yield null;
                    }
                    default -> throw new AssertionError(operation);
                });
            }
            case "close" -> { progress.add("closeStatement"); yield null; }
            default -> throw new AssertionError(method);
        });
        Connection connection = proxy(Connection.class, (object, method, args) -> switch (method.getName()) {
            case "createStatement" -> statement;
            case "getMetaData" -> metadata;
            default -> throw new AssertionError(method);
        });
        return DatasourceExecutionVersion.readJdbc(connection, type,
                snapshot -> progress.add(snapshot.version() + "/" + snapshot.compatibilityLevel()));
    }

    private static <T> T proxy(Class<T> api, InvocationHandler handler) {
        return api.cast(Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[]{api}, handler));
    }

    private static void expect(DatasourceExecutionVersion actual, String version, Integer level) {
        if (!Objects.equals(version, actual.version()) || !Objects.equals(level, actual.compatibilityLevel())) {
            throw new AssertionError(actual + ", expected " + version + "/" + level);
        }
    }
}
