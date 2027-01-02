package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.HistoricalFields;
import io.dataease.ai.engine.conversation.AiConversationScene.ToolExecution;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos.Open;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.ServletUtils;
import org.apache.commons.dbcp2.BasicDataSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/** Real SQL field tools. H2 evaluates the generated aggregates, with controlled native catalog and transaction responses. */
public final class DatasetSqlStatisticsRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ALL = "get_table_fields", NAMED = "get_named_table_fields";
    private static final Map<String, String> TABLE = Map.of("table", "orders");

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Metadata extends AiDatasourceTools {
        String engine = "pg", revision = "r1", columnName = "code";
        boolean revoked, wide, sensitive;
        int directories;
        Metadata() { super(null, null, null, null); }
        @Override public Datasource resolve(String id) { return new Datasource(id, "fixture", revision, engine); }
        @Override public Datasource authorize(Scope scope) {
            if (revoked || !revision.equals(scope.revision())) throw new SecurityException("revoked");
            return resolve(scope.resourceId());
        }
        @Override protected PhysicalTableCatalog openCatalog(long id) {
            directories++;
            var table = new DatasetTableDTO();
            table.setTableName("orders");
            return new PhysicalTableCatalog("biz", List.of(table), name -> {
                if (wide) return java.util.stream.IntStream.range(0, 52).mapToObj(i -> {
                    var field = column("col" + i, "VARCHAR");
                    field.setName("c".repeat(510));
                    return field;
                }).toList();
                var code = column(columnName, "VARCHAR");
                if (sensitive) code.setName("认证令牌");
                return List.of(column("id", "pg".equals(engine) ? "INT8" : "BIGINT"), column("day_key", "DATE"),
                        code, column("price", "pg".equals(engine) ? "NUMERIC" : "DECIMAL"));
            });
        }
        private static TableField column(String name, String type) {
            var field = new TableField();
            field.setOriginName(name);
            field.setFieldType(type);
            return field;
        }
    }

    private static final class Access extends AiAccess {
        StateFixture state = new StateFixture(1L, null, null, "first");
        boolean enabled = true;
        private record StateFixture(Long user, Long org, Long proxy, String revision) {}
        Access() { this(new StaticListableBeanFactory()); }
        private Access(StaticListableBeanFactory beans) {
            super(beans.getBeanProvider(InteractiveAuthApi.class), null);
            beans.addBean("auth", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{InteractiveAuthApi.class},
                    (proxy, method, args) -> {
                        if ("checkAiAllowed".equals(method.getName())) return enabled;
                        throw new AssertionError(method.getName());
                    }));
        }
        @Override public AiDeploymentMode.State mode() {
            return new AiDeploymentMode.State(AiDeploymentMode.Mode.LICENSED, state.revision);
        }
        @Override public Identity capture() {
            return new Identity(state.user, state.org, state.proxy, mode());
        }
        @Override public <T> T inDeploymentScope(Identity owner, Supplier<T> operation) { return operation.get(); }
        <T> T call(Supplier<T> operation) { return new AiIdentityScope(this).call(capture(), operation); }
    }

    public static void verify(Function<AiDatasourceTools, AiDatasetSqlScene> factory) throws Exception {
        var metadata = new Metadata();
        var access = new Access();
        var scene = factory.apply(metadata);
        try (var pool = new Pool()) {
            pool.setUrl("jdbc:h2:mem:sql_profile;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
            try (var connection = pool.getConnection(); var statement = connection.createStatement()) {
                statement.execute("CREATE SCHEMA biz");
                statement.execute("CREATE TABLE biz.orders(id BIGINT, day_key DATE, code VARCHAR, price DECIMAL)");
                statement.execute("""
                        INSERT INTO biz.orders SELECT x, CASE WHEN x=5001 THEN DATE '2099-11-29'
                        WHEN x=1 THEN DATE '2024-01-17' ELSE DATE '2024-03-15' END,
                        CASE WHEN x=1 THEN NULL WHEN x<=501 THEN '' WHEN x<1000 THEN 'A-17' ELSE 'Blue, 𠮷安' END,
                        x%2 FROM system_range(1,5001) AS seq(x)
                        """);
            }
            var physical = new DataSourceManage(null) {
                Runnable onSnapshot = () -> {};
                @Override public CoreDatasource getCoreDatasource(Long id) {
                    check(Long.valueOf(1L).equals(V3UserUtil.getUid()) && RequestContextHolder.getRequestAttributes() == null,
                            "snapshot needs the verified owner without servlet state");
                    onSnapshot.run();
                    var source = new CoreDatasource();
                    source.setId(id);
                    source.setType(metadata.engine);
                    source.setConfiguration("{\"schema\":\"biz\",\"dataBase\":\"biz\"}");
                    return source;
                }
            };
            var provider = new CalciteProvider() {
                @Override public javax.sql.DataSource captureEngineDataSource(DatasourceDTO expected) {
                    check(expected.getId() == 11L && expected.getType().equals(metadata.engine), "wrong pool");
                    check(V3UserUtil.getUid() == null && RequestContextHolder.getRequestAttributes() == null, "leaked caller");
                    pool.product = switch (expected.getType()) {
                        case "pg" -> "PostgreSQL";
                        case "mysql" -> "MySQL";
                        case "mariadb" -> "MariaDB";
                        default -> throw new AssertionError(expected.getType());
                    };
                    return pool;
                }
            };
            var stats = new DatasetSqlStatistics(access, metadata, physical, provider);
            ReflectionTestUtils.setField(scene, "statistics", stats);
            var previous = RequestContextHolder.getRequestAttributes();
            var request = new MockHttpServletRequest();
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            try {
                Function<Boolean, ToolExecution> open = cross -> access.call(() -> scene.beginTurn(scene.resolve(
                        new Open("dataset-sql", "11", "node", "", null, null, cross)), "查询 orders"));
                Supplier<ToolExecution> turn = () -> open.apply(false);
                Function<ToolExecution, String> all = tools -> access.call(() -> tools.execute(ALL, TABLE, () -> {}, Long.MAX_VALUE));
                var first = turn.get();
                Function<String, String> search = name -> access.call(() -> turn.get().execute(name,
                        Map.of("terms", "orders"), () -> {}, Long.MAX_VALUE));
                String registered = "search_registered_tables", physicalSearch = "search_physical_tables";
                String cold = search.apply(registered);
                check(cold.contains("orders") && !cold.contains("tableCoverage") && pool.guard.isEmpty(), "sampled cold search");
                check(metadata.directories == 0 && pool.reads == 0, "open queried physical metadata or statistics");
                check(!all.apply(open.apply(true)).contains("sampleProfile") && pool.reads == 0, "cross-source read");
                String result = all.apply(first);
                var profile = JSON.readTree(result).path("sampleProfile");
                check(profile.path("sampleRows").asText().startsWith("5000") && result.contains("2024-01至2024-03")
                        && result.contains("空值<1%") && result.contains("空串10%") && result.contains("含逗号89%")
                        && !result.contains("竖线") && result.contains("低基数") && result.contains("零值较多")
                        && result.contains("非空值未见重复") && !result.contains("Blue") && !result.contains("2099")
                        && !result.contains("2024-01-17"), "missing bounded aggregate or exposed detail: " + profile);
                check(pool.rollbacks == 1 && pool.restores == 1 && pool.getNumActive() == 0, "transaction not restored");
                check(pool.sql.contains("FROM ONLY \"biz\".\"orders\" LIMIT 5000") && pool.guard.equals(List.of(
                                "SET TRANSACTION READ ONLY", "SET LOCAL statement_timeout = 750", "SET LOCAL search_path = pg_catalog")),
                        "expected guarded PG read");
                check(!scene.visibleToolResult(ALL, result, Locale.ROOT).contains("sampleProfile"), "author projection leaked");
                var history = DatasetSqlEvidence.historicalFields("orders", result, new HistoricalFields(List.of("code"), false, true, true));
                check(history.get("fieldCount").equals(4) && !history.toString().contains("sampleProfile"), "history changed");
                check(all.apply(turn.get()).equals(result) && pool.reads == 1, "identical authorized read should hit cache");
                for (String name : List.of(registered, physicalSearch)) {
                    int before = pool.rollbacks;
                    String warm = search.apply(name);
                    var coverage = JSON.readTree(warm).path("tableCoverage").path("orders");
                    check(coverage.path("months").path("day_key").asText().equals("2024-01至2024-03")
                            && coverage.has("sampleRows") && !coverage.has("columns") && pool.reads == 1
                            && pool.rollbacks == before + 1 && !scene.visibleToolResult(name, warm, Locale.ROOT).contains("2024-01"),
                            "search did not safely reuse bounded coverage");
                }
                var accepted = access.acceptUsage(access.capture());
                var acceptedTurn = turn.get();
                access.enabled = false;
                try {
                    check(access.withAcceptedUsage(accepted, () -> all.apply(acceptedTurn)).equals(result),
                            "sampling rechecked accepted user enablement");
                } finally {
                    access.enabled = true;
                }
                var opened = access.call(() -> scene.resolve(new Open("dataset-sql", "11", "node", "", null, null, false)));
                var embedded = new MockHttpServletRequest();
                ServletUtils.markEmbeddedRequest(embedded);
                RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(embedded));
                var restricted = access.call(() -> scene.beginTurn(opened, "查询 orders"));
                RequestContextHolder.resetRequestAttributes();
                var detached = scene.beginTurn(opened, "查询 orders");
                RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
                int guards = pool.guard.size();
                String plain = all.apply(restricted);
                check(!plain.contains("sampleProfile") && plain.equals(all.apply(detached)) && pool.guard.size() == guards,
                        "embedded or unverifiable turn reused direct open");
                physical.onSnapshot = () -> { throw new CannotCreateTransactionException("unavailable"); };
                check(plain.equals(all.apply(turn.get())), "optional snapshot failure changed field result");
                var blocked = new CountDownLatch(1);
                var interrupted = new CountDownLatch(1);
                physical.onSnapshot = () -> {
                    try { blocked.await(3, TimeUnit.SECONDS); }
                    catch (InterruptedException cancelled) {
                        Thread.currentThread().interrupt();
                        interrupted.countDown();
                    }
                };
                long started = System.nanoTime();
                try {
                    check(plain.equals(all.apply(turn.get())) && System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2),
                            "optional snapshot exceeded the field tool wait budget");
                    check(interrupted.await(1, TimeUnit.SECONDS) && pool.guard.size() == guards, "late snapshot reached JDBC");
                } finally {
                    blocked.countDown();
                    physical.onSnapshot = () -> {};
                }
                pool.baseTable = false;
                check(cold.equals(search.apply(registered)), "returned search coverage after database denial");
                check(!all.apply(turn.get()).contains("sampleProfile") && pool.reads == 1, "cached profile bypassed database check");
                pool.baseTable = true;
                check(cold.equals(search.apply(registered)), "reinstated a revoked profile");
                var named = access.call(() -> first.execute(NAMED, Map.of("table", "orders", "fields", "code,missing"),
                        () -> {}, Long.MAX_VALUE));
                check(named.contains("sampleProfile") && named.contains("missing") && !named.contains("day_key")
                        && !pool.sql.contains("day_key") && !pool.sql.contains("missing,") && pool.reads == 2, "named read widened");
                var missing = access.call(() -> first.execute(NAMED, Map.of("table", "orders", "fields", "absent"),
                        () -> {}, Long.MAX_VALUE));
                check(!missing.contains("sampleProfile") && pool.reads == 2, "empty field read probed source");
                var outside = access.call(() -> first.execute(ALL, Map.of("table", "not_admitted"), () -> {}, Long.MAX_VALUE));
                check(outside.contains("table_outside_task") && pool.reads == 2, "unconfirmed table");
                var shape = access.call(() -> first.execute("propose_sql", Map.of("sql", "SELECT * FROM unnest(array[1,2])"),
                        () -> {}, Long.MAX_VALUE));
                check(shape.contains("unsupported_shape") && shape.contains("CTE") && shape.contains("FROM")
                        && shape.contains("表函数") && shape.contains("unnest"), "shape repair guidance");
                var repaired = access.call(() -> first.execute("propose_sql", Map.of("sql",
                        "WITH parts AS (SELECT id, unnest(string_to_array(code, ',')) AS item FROM biz.orders) SELECT id, item FROM parts"),
                        () -> {}, Long.MAX_VALUE));
                check(repaired.contains("PREVIEW_PASS"), "suggested CTE could not reach the controlled preview");
                access.state = new Access.StateFixture(2L, 8L, null, "first");
                check(cold.equals(search.apply(registered)), "ordinary user received cached coverage");
                check(!all.apply(turn.get()).contains("sampleProfile") && pool.reads == 2, "ordinary datasource READ");
                access.state = new Access.StateFixture(1L, 8L, 8L, "first");
                check(!all.apply(turn.get()).contains("sampleProfile") && pool.reads == 2, "proxy read");
                access.state = new Access.StateFixture(1L, null, null, "second");
                check(cold.equals(search.apply(registered)), "search crossed deployment versions");
                check(all.apply(turn.get()).contains("sampleProfile") && pool.reads == 3, "deployment cache collision");
                metadata.revision = "r2";
                check(all.apply(turn.get()).contains("sampleProfile") && pool.reads == 4, "revision cache collision");
                for (String engine : List.of("mysql", "mariadb")) {
                    metadata.engine = engine;
                    check(all.apply(turn.get()).contains("2024-01至2024-03") && pool.guard.contains("START TRANSACTION READ ONLY")
                            && pool.sql.contains("FROM `biz`.") && pool.sql.contains(" REGEXP "),
                            "missing native MySQL-family aggregate");
                }
                int before = pool.reads;
                metadata.engine = "h2";
                check(!all.apply(turn.get()).contains("sampleProfile"), "unsupported connector");
                metadata.engine = "pg";
                metadata.columnName = "bad\";--";
                check(!all.apply(turn.get()).contains("sampleProfile"), "unsafe name");
                metadata.columnName = "code";
                metadata.revision = "r3";
                metadata.wide = true;
                String wide = all.apply(turn.get());
                check(wide.length() > 30720 && !wide.contains("sampleProfile") && JSON.readTree(wide).path("fields").size() == 52
                        && pool.reads == before, "statistics displaced original fields, length=" + wide.length());
                metadata.wide = false;
                pool.setMaxTotal(1);
                check(!all.apply(turn.get()).contains("sampleProfile"), "borrowed last slot");
                pool.setMaxTotal(8);
                pool.failGuard = true;
                check(!all.apply(turn.get()).contains("sampleProfile") && pool.getNumActive() == 0, "failed read-only guard");
                pool.failGuard = false;
                pool.baseTable = false;
                check(!all.apply(turn.get()).contains("sampleProfile") && pool.reads == before, "view or changed column");
                pool.baseTable = true;
                pool.onRead = () -> metadata.revoked = true;
                try {
                    all.apply(turn.get());
                    throw new AssertionError("delivered after revocation");
                } catch (SecurityException expected) {
                    metadata.revoked = false;
                }
                pool.onRead = () -> {};
                check(all.apply(turn.get()).contains("sampleProfile") && pool.reads == before + 2, "cached revoked result");
                Function<String, ToolExecution> ask = text -> access.call(() -> scene.beginTurn(scene.resolve(
                        new Open("dataset-sql", "11", "node", "", null, null, false)), text));
                int baseline = pool.reads;
                String question = "🧭查询“𠮷安”，编码为“A-17”，金额为1.0";
                check(result.equals(all.apply(ask.apply(question))) && pool.reads == baseline, "default matching enabled");
                ReflectionTestUtils.setField(scene, "literalMatch", true);
                for (String text : List.of("", "２", "邮箱为“A-17”", "username is Blue", "Blue 123-456-7890", "Blue%",
                        "用户名为“Blue”", "passcode is Blue", "回答 1，选项 2 · Blue", "Answer 1, option 2 · Blue"))
                    check(result.equals(all.apply(ask.apply(text))) && pool.reads == baseline, "unsafe literal request");
                metadata.sensitive = true;
                check(!all.apply(ask.apply("Blue")).contains("literalSupport") && pool.reads == baseline,
                        "sensitive physical column probed");
                metadata.sensitive = false;
                String matched = all.apply(ask.apply(question));
                var support = JSON.readTree(matched).path("literalSupport");
                check(support.path("code").size() == 2 && support.path("code").get(0).path("start").asInt() == 5
                        && support.path("code").get(0).path("length").asInt() == 2
                        && support.path("code").get(1).path("start").asInt() == 13
                        && support.path("code").toString().contains("item") && support.path("price").toString().contains("equal")
                        && !matched.contains("𠮷安") && !matched.contains("A-17") && !pool.sql.contains("A-17")
                        && pool.sql.contains("?") && !pool.sql.contains("day_key") && pool.reads == baseline + 1,
                        "missing or unsafe literal support: " + support);
                check(!scene.visibleToolResult(ALL, matched, Locale.ROOT).contains("literalSupport")
                        && !DatasetSqlEvidence.historicalFields("orders", matched, new HistoricalFields(List.of("code"), false, true, true))
                        .toString().contains("literalSupport") && result.equals(all.apply(turn.get())),
                        "question-specific support escaped the turn");
                var onlyCode = access.call(() -> ask.apply("Blue 1.0").execute(NAMED,
                        Map.of("table", "orders", "fields", "code"), () -> {}, Long.MAX_VALUE));
                check(onlyCode.contains("literalSupport") && !pool.sql.contains("price") && !onlyCode.contains("Blue"),
                        "matching widened named fields");
                check(result.equals(all.apply(ask.apply("查询“Bl”"))) && result.equals(all.apply(ask.apply("查询“blue”"))),
                        "matched a substring or another case");
                int prior = pool.reads;
                pool.matchFailure = new SQLException("private driver details");
                check(result.equals(all.apply(ask.apply(question))) && pool.reads == prior + 1, "failed match changed P0 evidence");
                pool.matchFailure = new SQLException("private driver details", "42501");
                check(plain.equals(all.apply(ask.apply(question))) && cold.equals(search.apply(registered)),
                        "database permission failure retained the profile");
                pool.matchFailure = null;
                all.apply(turn.get());
                pool.onRead = () -> pool.revokedDate = true;
                check(plain.equals(all.apply(ask.apply(question))), "matched after database grant changed");
                pool.revokedDate = false;
                pool.onRead = () -> {};
                check(cold.equals(search.apply(registered)) && result.equals(all.apply(turn.get())), "reused revoked profile");
                pool.onRead = () -> metadata.revoked = true;
                try {
                    all.apply(ask.apply(question));
                    throw new AssertionError("match bypassed revocation");
                } catch (SecurityException expected) {
                    metadata.revoked = false;
                    pool.onRead = () -> {};
                }
                check(cold.equals(search.apply(registered)), "retained cached match source after revocation");
                var nearDeadline = access.call(() -> turn.get().execute(ALL, TABLE, () -> {}, System.currentTimeMillis() + 2000));
                check(!nearDeadline.contains("sampleProfile"), "spent preview reserve");
                metadata.revision = "r4";
                pool.block = true;
                try {
                    access.call(() -> turn.get().execute(ALL, TABLE, () -> {
                        if (pool.started.getCount() == 0) throw new SecurityException("cancelled");
                    }, Long.MAX_VALUE));
                    throw new AssertionError("swallowed foreground cancellation");
                } catch (SecurityException expected) {
                    check(pool.cancelled.await(2, TimeUnit.SECONDS), "JDBC cancellation not attempted");
                }
                ServletUtils.markEmbeddedRequest(request);
                check(!all.apply(turn.get()).contains("sampleProfile"), "embedded read");
                System.out.println("PASS dataset-sql search coverage, bounded profiles, literal matches, isolation, revocation and cancellation");
            } finally {
                stats.close();
                RequestContextHolder.setRequestAttributes(previous);
            }
        }
    }

    private static final class Pool extends BasicDataSource {
        String product, sql;
        final List<String> guard = new ArrayList<>();
        int reads, rollbacks, restores;
        boolean baseTable = true, failGuard, block, revokedDate;
        SQLException matchFailure;
        Runnable onRead = () -> {};
        final CountDownLatch started = new CountDownLatch(1), cancelled = new CountDownLatch(1);

        @Override public Connection getConnection() throws SQLException {
            var raw = super.getConnection();
            if (product == null) return raw;
            return proxy(Connection.class, raw, (method, args) -> {
                switch (method) {
                    case "getMetaData" -> { return proxy(DatabaseMetaData.class, raw.getMetaData(),
                            (name, values) -> "getDatabaseProductName".equals(name) ? product : null); }
                    case "rollback" -> rollbacks++;
                    case "setAutoCommit" -> { if (Boolean.TRUE.equals(args[0])) restores++; }
                    case "createStatement" -> {
                        var stmt = raw.createStatement();
                        var batch = new ArrayList<String>();
                        return proxy(Statement.class, stmt, (name, values) -> {
                            if ("addBatch".equals(name)) return batch.add((String) values[0]);
                            if (!"execute".equals(name) && !"executeBatch".equals(name)) return null;
                            check(stmt.getQueryTimeout() == 1 && !raw.getAutoCommit(), "unguarded transaction");
                            if (failGuard) throw new SQLException("read-only unavailable");
                            if ("executeBatch".equals(name)) {
                                check("PostgreSQL".equals(product) && batch.size() == 3, "unexpected guard batch");
                                guard.addAll(batch);
                                return new int[]{0, Statement.SUCCESS_NO_INFO, 0};
                            }
                            check(!"PostgreSQL".equals(product), "PG guard should execute as one batch");
                            guard.add((String) values[0]);
                            return false;
                        });
                    }
                    case "prepareStatement" -> {
                        String query = (String) args[0];
                        if (query.contains("pg_catalog.pg_class") || query.contains("information_schema.tables")) {
                            check(!query.contains("orders") && !query.contains("biz"), "catalog identifiers not bound");
                            var params = new TreeMap<Integer, String>();
                            var stmt = raw.prepareStatement("SELECT 1");
                            return proxy(PreparedStatement.class, stmt, (name, values) -> {
                                if ("setString".equals(name)) {
                                    params.put((Integer) values[0], (String) values[1]);
                                    return true;
                                }
                                if (!"executeQuery".equals(name)) return null;
                                check("biz".equals(params.get(1)) && "orders".equals(params.get(2)), "wrong table");
                                var result = new org.h2.tools.SimpleResultSet();
                                result.addColumn("n", Types.INTEGER, 10, 0);
                                int fixed = query.contains("pg_catalog.pg_class") ? 2 : 4;
                                int count = baseTable ? (params.size() - fixed) / 2 : 0;
                                result.addRow(revokedDate && params.containsValue("day_key") ? count - 1 : count);
                                return result;
                            });
                        }
                        sql = query;
                        var stmt = raw.prepareStatement(query.replace("FROM ONLY ", "FROM "));
                        return proxy(PreparedStatement.class, stmt, (name, values) -> {
                            if ("cancel".equals(name)) cancelled.countDown();
                            if (!"executeQuery".equals(name)) return null;
                            check(stmt.getQueryTimeout() == 1 && !raw.getAutoCommit(), "missing query bound");
                            reads++;
                            onRead.run();
                            if (matchFailure != null && query.contains("?")) throw matchFailure;
                            if (block) {
                                started.countDown();
                                Thread.interrupted();
                                try { cancelled.await(2, TimeUnit.SECONDS); }
                                catch (InterruptedException ignored) { cancelled.await(2, TimeUnit.SECONDS); }
                                throw new SQLTimeoutException();
                            }
                            return null;
                        });
                    }
                }
                return null;
            });
        }

        @FunctionalInterface interface Intercept { Object call(String name, Object[] args) throws Throwable; }
        private static <T> T proxy(Class<T> type, T target, Intercept intercept) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
                Object value = intercept.call(method.getName(), args);
                if (value != null) return value;
                try { return method.invoke(target, args); }
                catch (InvocationTargetException failure) { throw failure.getCause(); }
            }));
        }
    }
}
