package io.dataease.ai;

import io.dataease.ai.support.AiPreviewFailure;
import io.dataease.api.chart.dto.DeSortField;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.dataset.union.UnionDTO;
import io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.manage.DatasetCacheManage;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.dataset.manage.DatasetSqlCompiler;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.system.manage.SysParameterManage;
import io.dataease.dataset.manage.DatasetSQLManage;
import io.dataease.dataset.manage.DatasetTableFieldManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.EsProvider;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.engine.sql.SQLProvider;
import io.dataease.engine.trans.CustomWhere2Str;
import io.dataease.engine.trans.ExtWhere2Str;
import io.dataease.engine.trans.Field2SQLObj;
import io.dataease.engine.trans.Table2SQLObj;
import io.dataease.engine.trans.Order2SQLObj;
import io.dataease.engine.trans.WhereTree2Str;
import io.dataease.extensions.view.dto.DatasetRowPermissionsTreeItem;
import io.dataease.extensions.view.dto.DatasetRowPermissionsTreeObj;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.extensions.datasource.dto.ConnectionObj;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.utils.SpringContextUtil;
import io.dataease.extensions.view.dto.ChartExtRequest;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.filter.FilterTreeItem;
import io.dataease.extensions.view.filter.FilterTreeObj;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.commons.dbcp2.BasicDataSource;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static io.dataease.ai.AssistantSqlQueryRegression.expectUnsupportedCross;
import static io.dataease.engine.calc.CalcFieldValidator.bind;

/** Exercise the built-in provider and Calcite against the same synthetic dates.
 * --mysql uses the read-only fixture_orders.orders fixture on FIXTURE_MYSQL_PORT (user previewer, MYSQL_PASSWORD).
 */
public final class CalcFieldPreviewRegression {
    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        for (String formula : List.of("MONTH([Order date])", "EXTRACT(MONTH FROM [Order date])",
                "EXTRACT(MICROSECOND FROM [Order date])", "CAST([Order date] AS BINARY(2))",
                "CAST([Order date] AS vendorType(8, 2))", "CAST([Order date] AS VARCHAR(10, 2))",
                "if([Order date] > 0, left('abc', 1), right('abc', 1))",
                "vendorMonth([Order date])", "FLOOR([Order date] TO MONTH)",
                "TO_CHAR([Order date], 'YYYY', 'NLS_DATE_LANGUAGE=American')",
                "FROM_UNIXTIME([Order date])", "PG_COLUMN_SIZE([Order date])", "CAST([Order date] AS BIGINT)",
                "formatDateTime(toStartOfMonth([Order date]), '%Y-%m')",
                "sum(cast([Order date] as DECIMAL(8,2)))",
                "case when [Order date] is null or [Order date] in (1,2) then 0 " +
                        "when [Order date] between 3 and 5 then 1 else 2 end",
                "CURRENT_USER_FN()")) {
            String bound = bind(formula, name -> "Order date".equals(name) ? "102" : null);
            if (!bound.equals(formula.replace("[Order date]", "[102]"))) throw new AssertionError(bound);
            CalcFieldValidator.validate(bound, Set.of("102"), Set.of());
        }
        for (String formula : List.of("TO_CHAR([Order date], )", "TO_CHAR([Order date], 'YYYY', [Hidden])", "MONTH([Order date], )",
                "CAST([Order date] AS DECIMAL(10,))", "CAST([Order date] AS DECIMAL([Order date], 2))",
                "CAST([Order date] AS vendorType(ABS(1)))", "CAST([Order date] AS SlEeP(1))",
                "EXTRACT(YEAR FROM [Hidden])", "EXTRACT(DAY, [Order date])", "EXTRACT(SELECT FROM [Order date])",
                "IFNULL([Order date], PG_SLEEP(1))", "(SELECT(1))", "nextval('sample_sequence')",
                "CASE WHEN [Order date] IN (SELECT 1) THEN 1 END",
                "CASE WHEN [Hidden] LIKE 'VIP%' THEN 1 END")) {
            assertRejectedFormula(formula);
        }
        for (String function : List.of("dbLink", "dblink_exec", "lo_get", "lowrite", "nextval", "setVal", "set_config",
                "pg_advisory_xact_lock", "pg_try_advisory_lock_shared", "query_to_xmlschema", "table_to_xml",
                "pg_sleep_until", "pg_file_write", "pg_notify", "crosstab", "ts_stat")) {
            assertRejectedFormula(function + "([Order date])");
        }
        verifyEsPreviewProjection();
        boolean mysql = List.of(args).contains("--mysql");
        var data = new DatasetDataManage();
        var schema = new DatasourceSchemaDTO();
        schema.setId(11L);
        schema.setType("mysql");
        schema.setSchemaAlias("s_a_11");
        String database = mysql ? "fixture_orders" : "public";
        schema.setConfiguration("{\"dataBase\":\"" + database + "\",\"queryTimeout\":7}");
        var raw = field(101, 0, "price");
        raw.setDataeaseName("price");
        var text = field(102, 0, "label");
        text.setDataeaseName("label");
        text.setDeType(0);
        text.setDeExtractType(0);
        var total = field(201, 2, "SUM([101])");
        var candidate = field(202, 2, "[201] + 1");
        var draft = new DatasetGroupInfoDTO();
        draft.setIsCross(false);
        draft.setAllFields(List.of(raw, text, total, candidate));

        ReflectionTestUtils.setField(data, "datasetTableFieldManage", new DatasetTableFieldManage(null) {
            @Override public DatasetTableFieldDTO selectById(Long id) { return null; }
        });
        var empty = new java.util.concurrent.atomic.AtomicBoolean();
        var compiler = new DatasetSqlCompiler();
        ReflectionTestUtils.setField(compiler, "corePermissionManage", new CorePermissionManage());
        ReflectionTestUtils.setField(compiler, "dataSourceManage", new DataSourceManage(null) {
            @Override public CoreDatasource getCoreDatasource(Long id) {
                var ds = new CoreDatasource();
                ds.setId(id);
                ds.setConfiguration("{}");
                ds.setType(id == 11L ? "mysql" : "es");
                ds.setName(id == 11L ? "Orders" : "Logs");
                return ds;
            }
        });
        var sqlManage = new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                if (dto.getUnion() != null) throw new AssertionError("Unsupported preview reached compilation");
                return Map.of("sql", "SELECT 7 AS price, '-' AS label WHERE 'SYMMETRIC' <> ''" + (empty.get() ? " AND 1 = 0" : ""), "field", List.of(raw, text),
                        "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        };
        ReflectionTestUtils.setField(sqlManage, "datasetSqlCompiler", compiler);
        ReflectionTestUtils.setField(data, "datasetSQLManage", sqlManage);

        // The ES child must be rejected before the compiler loads the index list.
        draft.setIsCross(true);
        var rootNode = new UnionDTO();
        rootNode.setCurrentDs(new DatasetTableDTO());
        rootNode.getCurrentDs().setDatasourceId(11L);
        rootNode.getCurrentDs().setType("db");
        var index = new UnionDTO();
        index.setCurrentDs(new DatasetTableDTO());
        index.getCurrentDs().setType("es");
        index.getCurrentDs().setDatasourceId(12L);
        rootNode.setChildrenDs(List.of(index));
        draft.setUnion(List.of(rootNode));
        String key = "i18n_ds_cross_error_multiple";
        expectUnsupportedCross(() -> data.previewDataWithLimit(draft, 0, 100, false, false), key, "Logs");
        draft.setPreviewFieldId(201L);
        expectUnsupportedCross(() -> data.previewDataWithLimit(draft, 0, 100, false, false), key, "Logs");
        expectUnsupportedCross(() -> data.previewCalcField(draft, 201, Long.MAX_VALUE), key, "Logs");
        draft.setUnion(null);
        draft.setIsCross(false);
        verifyCompiledNames(compiler, rootNode, index);

        var failOnBorrow = new java.util.concurrent.atomic.AtomicInteger();
        try (var context = new GenericApplicationContext();
             var protectedQueries = new AssistantSqlQueryRegression.Pool();
             var pool = new BasicDataSource() {
                 @Override public Connection getConnection() throws SQLException {
                     if (failOnBorrow.get() > 0 && failOnBorrow.decrementAndGet() == 0) throw new SQLException("Cannot connect to db-internal:5432");
                     return super.getConnection();
                 }
             };
             var calcite = DriverManager.getConnection("jdbc:calcite:lex=JAVA;caseSensitive=false;fun=all").unwrap(CalciteConnection.class)) {
            if (mysql) {
                int port = Integer.parseInt(System.getenv("FIXTURE_MYSQL_PORT"));
                pool.setUrl("jdbc:mariadb://127.0.0.1:" + port + "/fixture_orders?allowPublicKeyRetrieval=true");
                pool.setUsername("previewer");
                pool.setPassword(System.getenv("MYSQL_PASSWORD"));
            } else {
                pool.setUrl("jdbc:h2:mem:test;MODE=MySQL;DATABASE_TO_LOWER=TRUE");
                protectedQueries.setUrl(pool.getUrl());
                try (var conn = pool.getConnection(); var statement = conn.createStatement()) {
                    statement.execute("CREATE TABLE orders (order_day DATE)");
                    statement.execute("INSERT INTO orders VALUES (DATE '2026-02-22'), (DATE '2026-11-03')");
                }
            }
            var root = calcite.getRootSchema();
            root.add("s_a_11", JdbcSchema.create(root, "s_a_11", pool, mysql ? database : null, null));
            context.getBeanFactory().registerSingleton("calciteProvider", new CalciteProvider() {
                @Override public Connection take() { return calcite; }
                @Override public javax.sql.DataSource captureEngineDataSource(DatasourceDTO expected) throws SQLException {
                    if (mysql) return pool;
                    if (failOnBorrow.get() > 0 && failOnBorrow.decrementAndGet() == 0) throw new SQLException("private-pool-error", "08001");
                    return protectedQueries;
                }
                @Override public ConnectionObj getConnection(DatasourceDTO ignored) throws SQLException {
                    var borrowed = new ConnectionObj();
                    borrowed.setConnection(pool.getConnection());
                    return borrowed;
                }
            });
            context.refresh();
            new SpringContextUtil().setApplicationContext(context);
            verifySavedAlias(compiler, rootNode);
            var expired = new DatasourceRequest();
            expired.setIsCross(true);
            expired.setQuery("VALUES (1)");
            expired.setExecutionDeadline(System.currentTimeMillis() - 1);
            try {
                context.getBean(CalciteProvider.class).fetchResultField(expired);
                throw new AssertionError("Calcite executed an expired preview");
            } catch (DEException expected) {
                if (!(expected.getCause() instanceof java.sql.SQLTimeoutException)) throw expected;
            }
            if (!"AGGREGATE_PLACEHOLDER".equals(data.previewDataWithLimit(draft, 0, 100, false, false).get("validation")))
                throw new AssertionError("The manual preview must identify the selected aggregate");
            draft.setPreviewFieldId(null);
            assertVerdict(data, draft, 201, "AGGREGATE_PLACEHOLDER");
            assertVerdict(data, draft, 202, "AGGREGATE_PLACEHOLDER");

            String scalar = mysql ? "BIT_COUNT" : "bitCount";
            // A sibling native aggregate must keep its normal placeholder while we check the scalar.
            total.setOriginName("argMax([101], [101])");
            candidate.setOriginName(bind(scalar + "([Price])", name -> "101"));
            draft.setPreviewFieldId(202L);
            verifyPreviewRows(data, draft, candidate, "DETAIL_PASS", List.of("3"));
            total.setOriginName("SUM([101])");
            candidate.setOriginName(bind(scalar + "([Price], 2)", name -> "101"));
            try {
                data.previewCalcField(draft, 202, System.currentTimeMillis() + 10000);
                throw new AssertionError("Wrong scalar arity bypassed the database");
            } catch (DatasetDataManage.PreviewQueryFailure expected) {
                driverCause(expected);
            }
            candidate.setOriginName("CoUnT(" + scalar + "([101]))");
            verifyPreviewRows(data, draft, candidate, "AGGREGATE_PLACEHOLDER", List.of("-"));
            draft.setPreviewFieldId(null);
            System.out.println("PASS manual and assistant previews execute " + scalar + " and preserve COUNT");

            candidate.setOriginName("[102]");
            candidate.setDeType(0);
            empty.set(true);
            assertVerdict(data, draft, 202, "NO_PREVIEW_ROWS");
            empty.set(false);
            assertVerdict(data, draft, 202, "DETAIL_PASS");
            var result = data.previewDataWithLimit(draft, 0, 1, false, false);
            var page = (Map<?, ?>) result.get("data");
            var row = (Map<?, ?>) ((List<?>) page.get("data")).getFirst();
            if (!"-".equals(row.get(candidate.getDataeaseName()))) throw new AssertionError("ordinary dash fixture");

            var divisor = new io.dataease.extensions.datasource.dto.CalParam();
            divisor.setId("params_9210000000000000003"); divisor.setName("Scale"); divisor.setValue("100.0");
            var converted = field(203, 2, "[101] / [params_9210000000000000003]");
            converted.setParams(List.of(divisor));
            var rate = new io.dataease.extensions.datasource.dto.CalParam();
            rate.setId("params_9210000000000000004"); rate.setName("Rate"); rate.setValue("2.0");
            candidate.setParams(List.of(rate));
            candidate.setDeType(3);
            draft.setAllFields(List.of(raw, text, total, converted, candidate));
            for (var unit : Map.of("[101] / 100.0 * [params_9210000000000000004]", "0.14",
                    "[101] * [params_9210000000000000004]", "14",
                    "[203] * [params_9210000000000000004]", "0.14").entrySet()) {
                candidate.setOriginName(unit.getKey());
                assertVerdict(data, draft, 202, "DETAIL_PASS");
                var preview = (Map<?, ?>) data.previewDataWithLimit(draft, 0, 1, false, false).get("data");
                var projected = (Map<?, ?>) ((List<?>) preview.get("data")).getFirst();
                var value = new java.math.BigDecimal(projected.get(candidate.getDataeaseName()).toString());
                if (value.compareTo(new java.math.BigDecimal(unit.getValue())) != 0)
                    throw new AssertionError("Unit conversion produced " + value + " for " + unit.getKey());
            }
            System.out.println("PASS JDBC cents, yuan and already-converted amount with two independent calculation parameters");

            candidate.setOriginName("UNKNOWN_FUNCTION([101])");
            try {
                data.previewCalcField(draft, 201, System.currentTimeMillis() + 10000);
                throw new AssertionError("failed query accepted an aggregate placeholder");
            } catch (DatasetDataManage.PreviewQueryFailure expected) {
                driverCause(expected);
                if (expected.getMessage().contains("UNKNOWN_FUNCTION"))
                    throw new AssertionError("preview must preserve a typed driver cause and expose a safe message", expected);
            }
            // The first borrow discovers the database version. The second executes the preview.
            for (int borrow : List.of(1, 2)) {
                failOnBorrow.set(borrow);
                try {
                    data.previewCalcField(draft, 201, System.currentTimeMillis() + 10000);
                    throw new AssertionError("Preview accepted an unavailable connection");
                } catch (DatasetDataManage.PreviewQueryFailure expected) {
                    var diagnosis = AiPreviewFailure.diagnose(expected, schema.getType());
                    if (diagnosis.reason() != AiPreviewFailure.CONNECTION || diagnosis.databaseError() != null
                            || expected.getMessage().contains(driverCause(expected).getMessage()))
                        throw new AssertionError("Borrow " + borrow + " must not implicate the formula or expose connection details", expected);
                }
            }
            if (!mysql && (protectedQueries.guard == null || protectedQueries.rollbacks != protectedQueries.borrows))
                throw new AssertionError("The formula and its sibling must execute in a protected transaction");
            verifyAmountPreviews(data, schema);
            verifyMonths(data, schema);
            verifyCalculatedFilters(context.getBean(CalciteProvider.class), schema, calcite);
            verifyEpochTimestamps(data, schema);
            verifyPhoneMask(data, schema);
            verifyTextPreviews(data, schema);
            verifyTemporalFormatting(data, schema, mysql);
            verifyNativeArguments(data, schema);
            System.out.println("PASS " + (mysql ? "MySQL" : "H2 MySQL mode") + " and Calcite return months 2 and 11");
            System.out.println("PASS manual and assistant previews convert Unix seconds and milliseconds on the single-source MySQL path");
            System.out.println("PASS " + (mysql ? "MySQL" : "H2 MySQL mode") + " and Calcite preview the expected masked phone");
            System.out.println("PASS JDBC and Calcite distinguish NULL, empty text, zero rows and query errors in both preview paths");
            System.out.println("PASS JDBC preview distinguishes direct/indirect aggregates, ordinary dash and failed query");
        }
    }

    private static void verifyAmountPreviews(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var cents = field(101, 0, "cents");
        cents.setDataeaseName("cents");
        var tier = field(102, 0, "tier");
        tier.setDataeaseName("tier");
        tier.setDeType(0);
        tier.setDeExtractType(0);
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT 12341 AS cents, 'VIP1' AS tier UNION ALL SELECT 500, 'BASE' " +
                                "UNION ALL SELECT -50, 'BASE' UNION ALL SELECT NULL, 'BASE'",
                        "field", List.of(cents, tier), "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        String formula = "round(cast(GREATEST(COALESCE([金额], 0), 0) as DECIMAL(12,2)) / 100 " +
                "* case when [等级] like 'VIP%' then 0.9 else 1.0 end, 2)";
        var target = field(202, 2, bind(formula, Map.of("金额", "101", "等级", "102")::get));
        target.setDeType(3);
        var draft = new DatasetGroupInfoDTO();
        draft.setPreviewFieldId(target.getId());
        draft.setAllFields(List.of(cents, tier, target));
        for (boolean cross : List.of(false, true)) {
            draft.setIsCross(cross);
            assertVerdict(data, draft, target.getId(), "DETAIL_PASS");
            var manual = data.previewDataWithLimit(draft, 0, 4, false, false);
            if (!"DETAIL_PASS".equals(manual.get("validation"))) throw new AssertionError("Manual amount validation failed");
            var rows = (List<?>) ((Map<?, ?>) manual.get("data")).get("data");
            var values = rows.stream().map(row -> ((Map<?, ?>) row).get(target.getDataeaseName()))
                    .map(value -> new java.math.BigDecimal(value.toString()).stripTrailingZeros()).sorted()
                    .map(java.math.BigDecimal::toPlainString).toList();
            if (!values.equals(List.of("0", "0", "5", "111.07"))) throw new AssertionError("Preview amounts: " + values);
        }
        System.out.println("PASS JDBC and Calcite amount previews apply discounts, rounding, NULL handling and a zero floor");
    }

    private static void verifyCompiledNames(DatasetSqlCompiler compiler, UnionDTO table, UnionDTO index) throws Exception {
        ReflectionTestUtils.setField(compiler, "sysParameterManage", new SysParameterManage() {
            @Override public String singleVal(String key) { return "false"; }
        });
        ReflectionTestUtils.setField(compiler, "datasetCacheManage", new DatasetCacheManage() {
            @Override public List<String> getCachedTablesByDatasource(Long id) { return List.of("events"); }
            @Override public List<String> getCachedFieldsByTable(Long id, String table) {
                return List.of("amount", "mode", "ignored", "private_code");
            }
        });
        var draft = new DatasetGroupInfoDTO();
        draft.setIsCross(false);
        var value = field(101, 0, "amount");
        value.setDataeaseName("f_amount");
        var other = field(102, 0, "mode");
        other.setDataeaseName("f_mode");
        var skipped = field(103, 0, "ignored");
        skipped.setChecked(false);
        draft.setAllFields(List.of(value, other, skipped));
        for (var node : List.of(table, index)) {
            node.setChildrenDs(List.of());
            node.getCurrentDs().setId(1L);
            node.getCurrentDs().setInfo("{\"table\":\"events\"}");
            node.setCurrentDsFields(draft.getAllFields());
            draft.setUnion(List.of(node));
            var compiled = compiler.getUnionSQLForEdit(draft, null);
            var expected = node == index ? List.of("amount", "mode") : List.of("f_amount", "f_mode");
            if (!expected.equals(compiled.get("projectedColumns"))) throw new AssertionError("Wrong output names: " + compiled.get("sql"));
            Table2SQLObj.validateArguments(compiled, Set.of("INTEGER", "IGNORED"));
            try {
                Table2SQLObj.validateArguments(compiled, Set.of("MODE"));
                if (node == index) throw new AssertionError("Physical column accepted as a bare argument");
            } catch (DEException conflict) {
                if (node != index) throw conflict;
            }
        }
    }

    private static void verifySavedAlias(DatasetSqlCompiler compiler, UnionDTO table) throws Exception {
        var data = new DatasetDataManage();
        var sql = new DatasetSQLManage();
        ReflectionTestUtils.setField(sql, "datasetSqlCompiler", compiler);
        ReflectionTestUtils.setField(data, "datasetSQLManage", sql);
        var saved = field(102, 0, "private_code");
        saved.setDataeaseName("hour");
        var reads = new java.util.concurrent.atomic.AtomicInteger();
        ReflectionTestUtils.setField(data, "datasetTableFieldManage", new DatasetTableFieldManage(null) {
            @Override public DatasetTableFieldDTO selectById(Long id) {
                if (id != 102L) return null;
                reads.incrementAndGet();
                return saved;
            }
        });
        for (boolean save : List.of(false, true)) {
            reads.set(0);
            var draft = new DatasetGroupInfoDTO();
            draft.setIsCross(false);
            table.setCurrentDsFields(List.of(field(102, 0, "private_code")));
            draft.setUnion(List.of(table));
            draft.setAllFields(List.of(field(102, 0, "private_code"), field(202, 2, CalcFieldCorrectionBatchRegression.HOURS)));
            draft.setPreviewFieldId(202L);
            try {
                if (save) ReflectionTestUtils.invokeMethod(data, "validateForSave", draft);
                else data.previewDataWithLimit(draft, 0, 1, false, false);
                throw new AssertionError("Missing alias bypassed the saved output name");
            } catch (Table2SQLObj.ArgumentConflict conflict) {
                if (!conflict.belongsTo(202L) || reads.get() != 1) throw new AssertionError("Wrong owner or redundant read", conflict);
            }
        }
        System.out.println("PASS manual preview and save compile with the saved alias even when the draft omits it");
    }

    private static void verifyNativeArguments(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var start = field(101, 0, "started_at");
        var end = field(102, 0, "ended_at");
        for (var date : List.of(start, end)) {
            date.setDataeaseName(date.getOriginName());
            date.setDeType(1);
            date.setDeExtractType(1);
        }
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT TIMESTAMP '2026-02-21 23:00:00' AS started_at, "
                                + "TIMESTAMP '2026-02-22 01:00:00' AS ended_at",
                        "field", List.of(start, end), "projectedColumns", List.of("started_at", "ended_at"),
                        "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        var hours = field(201, 2, "TIMESTAMPDIFF(HOUR, [101], [102])");
        var days = field(202, 2, "CASE WHEN [102] > [101] THEN [201] / 24.0 END");
        days.setDeType(3);
        var draft = new DatasetGroupInfoDTO();
        draft.setAllFields(List.of(start, end, hours, days));
        draft.setPreviewFieldId(days.getId());
        for (boolean cross : List.of(false, true)) {
            draft.setIsCross(cross);
            // Exercise the hand-written formula and save check before any assistant call.
            var page = (Map<?, ?>) data.previewDataWithLimit(draft, 0, 1, false, false).get("data");
            var row = (Map<?, ?>) ((List<?>) page.get("data")).getFirst();
            double duration = Double.parseDouble(row.get(days.getDataeaseName()).toString());
            if (new java.math.BigDecimal(row.get(hours.getDataeaseName()).toString()).intValueExact() != 2
                    || Math.abs(duration - 2.0 / 24) > 0.00001) throw new AssertionError("Incorrect overnight duration: " + duration);
            ReflectionTestUtils.invokeMethod(data, "validateForSave", draft);
            assertVerdict(data, draft, days.getId(), "DETAIL_PASS");
        }
        System.out.println("PASS JDBC and Calcite preserve native arguments in manual preview, save validation and assistant preview");
    }

    private static void verifyTemporalFormatting(DatasetDataManage data, DatasourceSchemaDTO schema, boolean mysql) throws Exception {
        var source = field(101, 0, "created_at");
        source.setDataeaseName("created_at");
        source.setDeType(1);
        source.setDeExtractType(1);
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT TIMESTAMP '2026-02-22 14:30:59' AS created_at",
                        "field", List.of(source), "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        var target = field(202, 2, "");
        var draft = new DatasetGroupInfoDTO();
        draft.setPreviewFieldId(target.getId());
        draft.setAllFields(List.of(source, target));
        for (boolean cross : mysql ? List.of(true) : List.of(true, false)) {
            draft.setIsCross(cross);
            target.setDeType(0);
            for (String formula : List.of("TO_CHAR([created_at], 'YYYY-MM-DD HH24:MI:SS')",
                    "CONCAT(CAST([created_at] AS DATE), ' ', CAST([created_at] AS TIME))")) {
                target.setOriginName(bind(formula, name -> "created_at".equals(name) ? "101" : null));
                verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of("2026-02-22 14:30:59"));
            }
            target.setDeType(3);
            target.setOriginName(bind("CAST(EXTRACT(DAY FROM [created_at]) AS DECIMAL(8,2))",
                    name -> "created_at".equals(name) ? "101" : null));
            assertVerdict(data, draft, target.getId(), "DETAIL_PASS");
            var preview = (Map<?, ?>) data.previewDataWithLimit(draft, 0, 1, false, false).get("data");
            var row = (Map<?, ?>) ((List<?>) preview.get("data")).getFirst();
            if (new java.math.BigDecimal(row.get(target.getDataeaseName()).toString()).intValueExact() != 22)
                throw new AssertionError("DAY and decimal precision must survive the editor preview");
        }
        System.out.println("PASS " + (mysql ? "Calcite" : "H2 MySQL mode and Calcite") + " TO_CHAR, EXTRACT, temporal and decimal CAST in manual and assistant previews");
    }

    private static void verifyTextPreviews(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var source = field(101, 0, "label");
        source.setDataeaseName("label");
        source.setDeType(0);
        source.setDeExtractType(0);
        var emptyDataset = new java.util.concurrent.atomic.AtomicBoolean();
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT label FROM (SELECT 'ABCD' AS label) AS fixture" + (emptyDataset.get() ? " WHERE 1 = 0" : ""),
                        "field", List.of(source), "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        for (boolean cross : List.of(false, true)) {
            var target = field(202, 2, bind("''", name -> null));
            target.setDeType(0);
            var draft = new DatasetGroupInfoDTO();
            draft.setIsCross(cross);
            draft.setPreviewFieldId(target.getId());
            draft.setAllFields(List.of(source, target));
            emptyDataset.set(false);
            verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of(""));
            target.setOriginName("NULLIF([101], [101])");
            verifyPreviewRows(data, draft, target, "DETAIL_PASS", Collections.singletonList(null));
            String label = bind("CONCAT(LEFT([标签], 2), '工单''s-', LOWER(SUBSTRING([标签], 3, 2)))",
                    name -> "标签".equals(name) ? "101" : null);
            target.setOriginName(label);
            verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of("AB工单's-cd"));
            target.setOriginName(bind("'Customer''s order reference for quarterly reporting'", name -> null));
            verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of("Customer's order reference for quarterly reporting"));
            for (String invalid : List.of("'['", "']'", "'\\'", "'$'", "'('", "')'", "'\n'",
                    "'DE_CALC_FIELD_PLACEHOLDER_101'", "'-DENS-'", "'unfinished")) {
                assertRejectedFormula(invalid);
            }
            target.setOriginName(bind("CASE WHEN CURRENT_DATE() IS NULL THEN 'no' " +
                    "WHEN [标签] IN ('ABCD', 'XYZ') AND LENGTH([标签]) BETWEEN 3 AND 5 THEN 'ok' END",
                    name -> "标签".equals(name) ? "101" : null));
            verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of("ok"));
            emptyDataset.set(true);
            verifyPreviewRows(data, draft, target, "NO_PREVIEW_ROWS", List.of());
            for (String call : List.of("UNKNOWN_FUNCTION([标签])", "abs()", "LEFT([标签])", "RIGHT([标签], 3, 4)")) {
                target.setOriginName(bind(call, name -> "标签".equals(name) ? "101" : null));
                CalcFieldValidator.validate(target.getOriginName(), Set.of("101"), Set.of());
                try {
                    data.previewCalcField(draft, target.getId(), System.currentTimeMillis() + 10000);
                    throw new AssertionError("Assistant preview accepted " + call + " on an empty dataset");
                } catch (DatasetDataManage.PreviewQueryFailure expected) {
                    driverCause(expected);
                }
                try {
                    data.previewDataWithLimit(draft, 0, 1, false, false);
                    throw new AssertionError("Manual preview accepted " + call + " on an empty dataset");
                } catch (DEException expected) {
                    // The manual provider exposes a query error without retaining the driver exception.
                }
            }
        }
    }

    private static void verifyPreviewRows(DatasetDataManage data, DatasetGroupInfoDTO draft, DatasetTableFieldDTO target,
                                          String verdict, List<String> values) throws Exception {
        assertVerdict(data, draft, target.getId(), verdict);
        var manual = data.previewDataWithLimit(draft, 0, 1, false, false);
        if (!verdict.equals(manual.get("validation"))) throw new AssertionError("Manual verdict: " + manual.get("validation"));
        var rows = (List<?>) ((Map<?, ?>) manual.get("data")).get("data");
        var alias = target.getDataeaseName();
        if (rows.size() != values.size()) throw new AssertionError("Wrong manual preview row count");
        for (int i = 0; i < rows.size(); i++) {
            var row = (Map<?, ?>) rows.get(i);
            if (!row.containsKey(alias) || !Objects.equals(values.get(i), row.get(alias)))
                throw new AssertionError("Expected " + values.get(i) + " in " + alias + ", got " + row);
        }
    }

    private static void verifyPhoneMask(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var phone = field(101, 0, "phone");
        phone.setDataeaseName("phone");
        phone.setDeType(0);
        phone.setDeExtractType(0);
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT '12345678901' AS phone", "field", List.of(phone),
                        "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        for (boolean cross : List.of(false, true)) {
            String expression = bind("concat(left([手机号],3),'****',right([手机号],4))",
                    name -> "手机号".equals(name) ? "101" : null);
            var mask = field(202, 2, expression);
            mask.setDeType(0);
            mask.setDeExtractType(0);
            var draft = new DatasetGroupInfoDTO();
            draft.setIsCross(cross);
            draft.setAllFields(List.of(phone, mask));
            assertVerdict(data, draft, 202, "DETAIL_PASS");
            var page = (Map<?, ?>) data.previewDataWithLimit(draft, 0, 1, false, false).get("data");
            var row = (Map<?, ?>) ((List<?>) page.get("data")).getFirst();
            if (!"123****8901".equals(row.get(mask.getDataeaseName())))
                throw new AssertionError("Wrong phone mask for " + (cross ? "Calcite" : "MySQL"));
        }
    }

    private static void verifyEpochTimestamps(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var seconds = field(101, 0, "epoch_s");
        seconds.setDataeaseName("epoch_s");
        var millis = field(102, 0, "epoch_ms");
        millis.setDataeaseName("epoch_ms");
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                return Map.of("sql", "SELECT 1718452800 AS epoch_s, 1718452800000 AS epoch_ms", "field", List.of(seconds, millis),
                        "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        var target = field(202, 2, "");
        target.setDeType(1);
        target.setDeExtractType(1);
        var draft = new DatasetGroupInfoDTO();
        draft.setIsCross(false);
        draft.setPreviewFieldId(target.getId());
        draft.setAllFields(List.of(seconds, millis, target));
        String datetime = null;
        var ids = Map.of("秒", "101", "毫秒", "102");
        for (String formula : List.of("FROM_UNIXTIME([秒])", "FROM_UNIXTIME([毫秒] / 1000)")) {
            target.setOriginName(bind(formula, ids::get));
            assertVerdict(data, draft, target.getId(), "DETAIL_PASS");
            var manual = data.previewDataWithLimit(draft, 0, 1, false, false);
            if (!"DETAIL_PASS".equals(manual.get("validation"))) throw new AssertionError("Manual timestamp validation failed");
            var rows = (List<?>) ((Map<?, ?>) manual.get("data")).get("data");
            String value = (String) ((Map<?, ?>) rows.getFirst()).get(target.getDataeaseName());
            if (value == null || !value.startsWith("2024-06-") || value.length() < 19
                    || datetime != null && !value.startsWith(datetime))
                throw new AssertionError("Wrong timestamp conversion for " + formula + ": " + value);
            datetime = value.substring(0, 19); // Fractional precision varies between integer and decimal arguments in MySQL.
        }
        target.setDeType(0);
        target.setDeExtractType(0);
        target.setOriginName(bind("FROM_UNIXTIME([秒], '%Y')", ids::get));
        verifyPreviewRows(data, draft, target, "DETAIL_PASS", List.of("2024"));
        assertRejectedFormula("FROM_UNIXTIME([秒], [Hidden])");
        assertRejectedFormula("FROM_UNIXTIME([秒], SlEeP(1))");
    }

    private static void assertRejectedFormula(String formula) {
        try {
            bind(formula, Map.of("Order date", "101", "秒", "101")::get);
            throw new AssertionError("Invalid formula passed binding: " + formula);
        } catch (IllegalArgumentException expected) {
            if (!"invalid_formula".equals(expected.getMessage())) throw expected;
        }
        try {
            String manual = formula.replace("[Order date]", "[101]").replace("[秒]", "[101]").replace("[Hidden]", "[999]");
            CalcFieldValidator.validate(manual, Set.of("101"), Set.of());
            throw new AssertionError("Invalid formula passed editor validation: " + manual);
        } catch (DEException expected) {
            // Reject both entries before any call reaches the data source.
        }
    }

    private static SQLException driverCause(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause())
            if (cause instanceof SQLException sql) return sql;
        throw failure;
    }

    private static void verifyMonths(DatasetDataManage data, DatasourceSchemaDTO schema) throws Exception {
        var date = field(101, 0, "order_day");
        date.setDeType(1);
        date.setDeExtractType(1);
        date.setDataeaseName("order_day");
        ReflectionTestUtils.setField(data, "datasetSQLManage", new DatasetSQLManage() {
            @Override public Map<String, Object> getUnionSQLForEdit(DatasetGroupInfoDTO dto, ChartExtRequest request) {
                String table = dto.getIsCross() ? "`s_a_11`.`orders`" : "`orders`";
                return Map.of("sql", "SELECT order_day FROM " + table, "field", List.of(date),
                        "dsMap", Map.of(11L, schema), "isFullJoin", false);
            }
        });
        for (boolean cross : List.of(false, true)) {
            var draft = new DatasetGroupInfoDTO();
            draft.setIsCross(cross);
            String bound = bind("EXTRACT(MONTH FROM [Order date])", label -> "Order date".equals(label) ? "101" : null);
            var month = field(202, 2, bound);
            draft.setAllFields(List.of(date, month));
            assertVerdict(data, draft, 202, "DETAIL_PASS");
            var result = data.previewDataWithLimit(draft, 0, 100, false, false);
            var rows = (List<?>) ((Map<?, ?>) result.get("data")).get("data");
            var values = rows.stream().map(row -> ((Map<?, ?>) row).get(month.getDataeaseName()))
                    .map(value -> new java.math.BigDecimal(value.toString()).intValueExact()).sorted().toList();
            if (!values.equals(List.of(2, 11))) throw new AssertionError("preview month values: " + values);
        }
    }

    private static void assertVerdict(DatasetDataManage data, DatasetGroupInfoDTO draft,
                                      long fieldId, String expected) throws Exception {
        String verdict = data.previewCalcField(draft, fieldId, System.currentTimeMillis() + 10000);
        if (!expected.equals(verdict)) throw new AssertionError("field " + fieldId + ": " + verdict);
    }

    private static void verifyEsPreviewProjection() {
        var source = new DatasourceSchemaDTO();
        source.setType("es");
        var sources = Map.of(11L, source);
        var amount = field(101, 0, "amount");
        amount.setType("LONG");
        amount.setDataeaseName("f_amount");
        var absolute = field(102, 2, "ABS([101])");
        absolute.setDeType(3);
        var asInteger = field(103, 2, "ABS([101])");
        var converted = field(104, 0, "text_amount");
        converted.setDeExtractType(0);
        converted.setDeType(3);
        converted.setDataeaseName("f_text_amount");
        var fields = List.of(amount, absolute, asInteger, converted);
        var sort = new DeSortField();
        org.springframework.beans.BeanUtils.copyProperties(converted, sort);
        sort.setOrderDirection("asc");
        var permission = rowPermission(amount, "eq", "9007199254740993");
        for (boolean cross : List.of(false, true)) {
            var meta = new SQLMeta();
            Table2SQLObj.table2sqlobj(meta, null, "(SELECT amount, text_amount FROM orders)", cross);
            Field2SQLObj.field2sqlObj(meta, fields, fields, cross, sources, null, null, null);
            Order2SQLObj.getOrders(meta, List.of(sort), fields, cross, sources, null, null, null);
            WhereTree2Str.transFilterTrees(meta, List.of(permission), fields, cross, sources, null, null, null);
            String query = SQLProvider.createQuerySQLWithLimit(meta, false, false, false, 0, 4);
            query = new EsProvider().rebuildSQL(query, meta, cross, sources);
            if (cross) {
                if (!query.contains("DECIMAL(31,8)") || !query.contains("DECIMAL(31,0)") || !query.contains("t_a_0.`f_amount`")) {
                    throw new AssertionError("Cross-source projection lost its Calcite field binding or precision: " + query);
                }
            } else if (!query.startsWith("SELECT \"t_a_0\".\"amount\" AS") || query.contains("DECIMAL") || query.contains("f_amount") || !query.contains("ABS(\"t_a_0\".\"amount\")")
                    || !query.contains("ORDER BY CAST(t_a_0.text_amount AS DOUBLE)") || !query.contains("WHERE \"t_a_0\".\"amount\" = '9007199254740993'")
                    || !query.contains(" AS DOUBLE)") || !query.contains(" AS BIGINT)")) {
                throw new AssertionError("ES preview cannot execute the projected numeric fields: " + query);
            }
        }
        // A text field shown as a number must not acquire an approximate floating-point row permission comparison.
        permission = rowPermission(converted, "eq", "9007199254740993");
        var restricted = new SQLMeta();
        Table2SQLObj.table2sqlobj(restricted, null, "(SELECT text_amount FROM orders)", false);
        WhereTree2Str.transFilterTrees(restricted, List.of(permission), fields, false, sources, null, null, null);
        if (!restricted.getWhereTrees().contains("DECIMAL(31,8)") || !restricted.getWhereTrees().contains("9007199254740993")) {
            throw new AssertionError("ES row permission changed or omitted the exact comparison: " + restricted.getWhereTrees());
        }
    }

    private static DataSetRowPermissionsTreeDTO rowPermission(DatasetTableFieldDTO field, String term, String value) {
        var item = new DatasetRowPermissionsTreeItem();
        item.setType("item");
        item.setField(field);
        item.setFilterType("logic");
        item.setTerm(term);
        item.setValue(value);
        var tree = new DatasetRowPermissionsTreeObj();
        tree.setItems(List.of(item));
        tree.setLogic("and");
        var permission = new DataSetRowPermissionsTreeDTO();
        permission.setTree(tree);
        return permission;
    }

    private static void verifyCalculatedFilters(CalciteProvider provider, DatasourceSchemaDTO schema, Connection calcite) throws Exception {
        var sources = Map.of(schema.getId(), schema);
        var amount = field(101, 0, "amount");
        amount.setDataeaseName("amount");
        var predicate = field(105, 2, "[101] > 0 OR [101] < 0");
        predicate.setDeType(0);
        predicate.setDeExtractType(0);
        var permission = rowPermission(predicate, "null", null);
        var customItem = new FilterTreeItem();
        customItem.setType("item");
        customItem.setField(predicate);
        customItem.setFilterType("logic");
        customItem.setTerm("null");
        var custom = new FilterTreeObj();
        custom.setLogic("and");
        custom.setItems(List.of(customItem));
        var external = new ChartExtFilterDTO();
        external.setDatasetTableField(predicate);
        external.setOperator("null");
        var inputs = List.of(amount, predicate);
        // Each filter must stand alone: the provider merges replacements by field id.
        try (var direct = provider.getConnection(schema)) {
            for (boolean cross : List.of(false, true)) {
                for (String filter : List.of("permission", "custom", "external")) {
                    var meta = new SQLMeta();
                    Table2SQLObj.table2sqlobj(meta, null, "(SELECT 1 AS amount UNION ALL SELECT NULL)", cross);
                    switch (filter) {
                        case "permission" -> WhereTree2Str.transFilterTrees(meta, List.of(permission), inputs, cross, sources, null, null, null);
                        case "custom" -> CustomWhere2Str.customWhere2sqlObj(meta, custom, inputs, cross, sources, null, null, null);
                        case "external" -> ExtWhere2Str.extWhere2sqlOjb(meta, List.of(external), inputs, cross, sources, null, null, null);
                    }
                    String query = provider.rebuildSQL(SQLProvider.createQuerySQL(meta, false, false, false), meta, cross, sources);
                    try (var statement = (cross ? calcite : direct.getConnection()).createStatement();
                         var rows = statement.executeQuery(query)) {
                        if (!rows.next() || rows.getObject(1) != null || rows.next())
                            throw new AssertionError(filter + " must only admit the NULL row: " + query);
                    }
                }
            }
        }
    }

    private static DatasetTableFieldDTO field(long id, int extField, String expression) {
        var f = new DatasetTableFieldDTO();
        f.setId(id);
        f.setDatasetTableId(1L);
        f.setOriginName(expression);
        f.setExtField(extField);
        f.setChecked(true);
        f.setDeType(2);
        f.setDeExtractType(2);
        return f;
    }
}
