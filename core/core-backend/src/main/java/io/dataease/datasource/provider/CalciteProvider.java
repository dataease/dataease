package io.dataease.datasource.provider;

import java.util.Locale;
import io.dataease.utils.LogUtil;

import com.google.common.collect.MapMaker;
import com.jcraft.jsch.*;
import io.dataease.ai.support.AiPreviewFailure;
import io.dataease.constant.SQLConstants;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dataset.utils.FieldUtils;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.datasource.utils.JdbcParameterUtils;
import io.dataease.datasource.type.*;
import io.dataease.exception.DEException;
import io.dataease.result.ResultCode;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.DriverShim;
import io.dataease.extensions.datasource.provider.ExtendedJdbcClassLoader;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.i18n.Translator;
import io.dataease.utils.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.apache.calcite.adapter.jdbc.JdbcConvention;
import org.apache.calcite.adapter.jdbc.JdbcSchema;
import org.apache.calcite.config.CalciteConnectionProperty;
import org.apache.calcite.config.Lex;
import org.apache.calcite.config.NullCollation;
import org.apache.calcite.jdbc.CalciteConnection;
import org.apache.calcite.jdbc.CalciteSchema;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.schema.Schemas;
import org.apache.calcite.schema.impl.LongSchemaVersion;
import org.apache.calcite.sql.SqlNode;
import org.apache.calcite.sql.parser.SqlParser;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.dbcp2.BasicDataSource;
import org.apache.commons.dbcp2.DelegatingConnection;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.StampedLock;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.engine.utils.Utils.validateSqlInjectionRisk;


@Component("calciteProvider")
public class CalciteProvider extends Provider {

    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Resource
    private EngineConfigManage engineConfigManage;
    protected ExtendedJdbcClassLoader extendedJdbcClassLoader;
    private Map<Long, ExtendedJdbcClassLoader> customJdbcClassLoaders = new HashMap<>();
    // Only registry lookups and mutations hold this monitor. Never wait for a source or run SQL under it.
    private final Object schemaMonitor = new Object();
    private final ConcurrentMap<String, StampedLock> sourceLocks = new MapMaker().weakValues().makeMap();

    // 按连接池实例限流。更换数据源后，新池有自己的限额，旧池不再被强引用。
    private final ConcurrentMap<BasicDataSource, Semaphore> exportSlots = new MapMaker().weakKeys().makeMap();

    private static final class RegisteredPool extends BasicDataSource {
        private final String type;
        private final byte[] configDigest;
        private String databaseSchema;

        RegisteredPool(DatasourceDTO source) {
            type = source.getType();
            configDigest = DigestUtils.sha256(source.getConfiguration());
        }

        boolean matches(DatasourceDTO source) {
            return Objects.equals(type, source.getType())
                    && Arrays.equals(configDigest, DigestUtils.sha256(source.getConfiguration()));
        }
    }

    private StampedLock sourceLock(String alias) {
        return sourceLocks.computeIfAbsent(alias, ignored -> new StampedLock());
    }

    // Each lock view keeps its source lock alive until release, including across deletion/re-registration.
    private static final class SchemaAccess implements AutoCloseable {
        private final List<Lock> held = new ArrayList<>();

        void acquire(Lock lock) {
            lock.lock();
            held.add(lock);
        }

        @Override
        public void close() {
            held.reversed().forEach(Lock::unlock);
        }
    }

    @Value("${dataease.path.driver:/opt/dataease3.0/drivers}")
    private String FILE_PATH;
    @Value("${dataease.path.custom-drivers:/opt/dataease3.0/custom-drivers/}")
    private String CUSTOM_PATH;
    private static String split = "DE";

    private record QueryAndParams(String sql, List<String> params) {
    }

    private static final Pattern ILLEGAL_IDENTIFIER_CHAR = Pattern.compile("[\\u0000-\\u001f\"'`\\[\\];\\\\]");

    private String quoteName(String value, char quoteChar) {
        String name = StringUtils.defaultString(value);
        if (StringUtils.isBlank(name) || name.length() > 64 || ILLEGAL_IDENTIFIER_CHAR.matcher(name).find()) {
            DEException.throwException("Illegal identifier: " + value);
        }
        String quote = String.valueOf(quoteChar);
        return quote + name + quote;
    }

    private String bindQuery(String template, List<String> bindParams, String... values) {
        StringBuilder sql = new StringBuilder();
        int valueIndex = 0;
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c == '%' && i + 1 < template.length()) {
                char next = template.charAt(i + 1);
                if (next == 's') {
                    if (valueIndex >= values.length) {
                        DEException.throwException("SQL bind parameter mismatch");
                    }
                    sql.append('?');
                    bindParams.add(values[valueIndex++]);
                    i++;
                    continue;
                }
                if (next == '%') {
                    sql.append('%');
                    i++;
                    continue;
                }
            }
            sql.append(c);
        }
        if (valueIndex != values.length) {
            DEException.throwException("SQL bind parameter mismatch");
        }
        return sql.toString();
    }

    public DatasourceExecutionVersion engineExecutionVersion(DatasourceDTO engine, Consumer<DatasourceExecutionVersion> onProgress) {
        return executionVersion(engine.getId(), engine.getType(), engine, onProgress);
    }

    public DatasourceExecutionVersion executionVersion(long id, String type) {
        return executionVersion(id, type, snapshot -> {});
    }

    public DatasourceExecutionVersion executionVersion(long id, String type, Consumer<DatasourceExecutionVersion> onProgress) {
        return executionVersion(id, type, null, onProgress);
    }

    private DatasourceExecutionVersion executionVersion(long id, String type, DatasourceDTO expectedEngine,
                                                        Consumer<DatasourceExecutionVersion> onProgress) {
        // Their JDBC metadata reports protocol compatibility. Avoid opening a connection solely for that.
        if (Set.of("mongo", "kingbase", "gaussdb").contains(type)) {
            return DatasourceExecutionVersion.unknown();
        }
        var observed = DatasourceExecutionVersion.unknown();
        try (Connection connection = expectedEngine == null ? getConnectionFromPool(id)
                : captureEngineDataSource(expectedEngine).getConnection()) {
            observed = DatasourceExecutionVersion.readJdbc(connection, type, onProgress);
        } catch (SQLException | DEException unavailable) {
            // Preserve metadata obtained before a pool return failure.
        }
        return observed;
    }

    /**
     * 根据实际执行引擎和数据库版本判断是否可下推箱线图统计 SQL。
     * 跨数据源查询由内置 Calcite 执行，可直接使用窗口函数；单数据源查询读取 JDBC 版本后按保守白名单判断。
     * 无法识别能力时返回 false，由箱线图处理器切换到有样本上限的 Java 计算，不在这里吞掉后续查询异常。
     */
    @Override
    public boolean supportsWindowFunctions(DatasourceRequest datasourceRequest) {
        if (Boolean.TRUE.equals(datasourceRequest.getIsCross())) {
            // 跨数据源 SQL 由内置 Calcite 引擎执行，不依赖外部数据库的窗口函数版本。
            return true;
        }
        if (datasourceRequest.getDsList() == null || datasourceRequest.getDsList().size() != 1) {
            return false;
        }
        DatasourceSchemaDTO datasource = datasourceRequest.getDsList().values().iterator().next();
        try (Connection connection = getConnectionFromPool(datasource.getId())) {
            DatabaseMetaData metadata = connection.getMetaData();
            int major = metadata.getDatabaseMajorVersion();
            int minor = metadata.getDatabaseMinorVersion();
            datasource.setDsVersion(major);
            datasourceRequest.setDsVersion(major);
            return supportsWindowFunctions(datasource.getType(), major, minor);
        } catch (Exception e) {
            LogUtil.debug("无法识别数据源窗口函数能力，将由业务处理器执行兼容回退：" + e.getMessage());
            return false;
        }
    }

    /**
     * 窗口函数版本白名单只包含已确认能覆盖当前统计 SQL 的数据库版本，未知类型保守回退。
     */
    static boolean supportsWindowFunctions(String datasourceType, int major, int minor) {
        if (StringUtils.isBlank(datasourceType)) {
            return false;
        }
        return switch (datasourceType.toLowerCase(Locale.ROOT)) {
            case "mysql" -> major >= 8;
            case "mariadb" -> major > 10 || major == 10 && minor >= 2;
            case "oracle" -> major >= 9;
            case "pg" -> major > 8 || major == 8 && minor >= 4;
            case "kingbase" -> major >= 8;
            case "sqlserver" -> major >= 9;
            case "h2" -> major >= 2;
            case "tidb" -> major >= 3;
            default -> false;
        };
    }

    @Resource
    private CommonThreadPool commonThreadPool;

    @PostConstruct
    public void init() throws Exception {
        try {
            String jarPath = FILE_PATH;
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            extendedJdbcClassLoader = new ExtendedJdbcClassLoader(new URL[]{new File(jarPath).toURI().toURL()}, classLoader);
            File file = new File(jarPath);
            File[] array = file.listFiles();
            Optional.ofNullable(array).ifPresent(files -> {
                for (File tmp : array) {
                    if (tmp.getName().endsWith(".jar")) {
                        try {
                            extendedJdbcClassLoader.addFile(tmp);
                        } catch (IOException e) {
                            LogUtil.error(e);
                        }
                    }
                }
            });
        } catch (Exception e) {

        }
    }

    @Override
    public List<String> getSchema(DatasourceRequest datasourceRequest) {
        List<String> schemas = new ArrayList<>();
        String queryStr = getSchemaSql(datasourceRequest.getDatasource());
        if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("db2")) {
            Db2 db2 = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Db2.class);
            String username = resolveDb2Username(db2);
            try (ConnectionObj con = getConnection(datasourceRequest.getDatasource()); PreparedStatement statement = con.getConnection().prepareStatement(queryStr)) {
                statement.setString(1, username);
                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        schemas.add(resultSet.getString(1));
                    }
                }
            } catch (Exception e) {
                DEException.throwException(e.getMessage());
            }
        } else {
            try (ConnectionObj con = getConnection(datasourceRequest.getDatasource()); Statement statement = getStatement(con.getConnection(), 30); ResultSet resultSet = statement.executeQuery(queryStr)) {
                while (resultSet.next()) {
                    schemas.add(resultSet.getString(1));
                }
            } catch (Exception e) {
                DEException.throwException(e.getMessage());
            }
        }
        if (datasourceRequest.getDatasource().getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.pg.name())
                || datasourceRequest.getDatasource().getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.kingbase.name())
                || datasourceRequest.getDatasource().getType().equalsIgnoreCase(DatasourceConfiguration.DatasourceType.gaussdb.name())) {
            Set<String> SYSTEM_SCHEMAS = new HashSet<>(Arrays.asList("information_schema", "pg_catalog", "pg_temp_1", "pg_toast", "pg_toast_temp_1"));
            return schemas.stream().filter(schema -> !SYSTEM_SCHEMAS.contains(schema)).collect(Collectors.toList());
        }
        return schemas;
    }

    @Override
    public String checkStatus(DatasourceRequest datasourceRequest) throws Exception {
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(datasourceRequest.getDatasource().getType());
        switch (datasourceType) {
            case pg:
                DatasourceConfiguration configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Pg.class);
                List<String> schemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(schemas) || !schemas.contains(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case kingbase:
                DatasourceConfiguration kingbaseConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Kingbase.class);
                List<String> kingbaseSchemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(kingbaseSchemas) || !kingbaseSchemas.contains(kingbaseConfiguration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case gaussdb:
                DatasourceConfiguration gaussdbConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), GaussDB.class);
                List<String> gaussdbSchemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(gaussdbSchemas) || !gaussdbSchemas.contains(gaussdbConfiguration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case oracle:
                DatasourceConfiguration oracleConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Oracle.class);
                List<String> oracleSchemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(oracleSchemas) || !oracleSchemas.contains(oracleConfiguration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case db2:
                DatasourceConfiguration db2Configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Db2.class);
                List<String> db2Schemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(db2Schemas) || !db2Schemas.contains(db2Configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case sqlServer:
                DatasourceConfiguration sqlServerConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Sqlserver.class);
                List<String> sqlServerSchemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(sqlServerSchemas) || !sqlServerSchemas.contains(sqlServerConfiguration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            case redshift:
                DatasourceConfiguration redshiftConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Redshift.class);
                List<String> redshiftSchemas = getSchema(datasourceRequest);
                if (CollectionUtils.isEmpty(redshiftSchemas) || !redshiftSchemas.contains(redshiftConfiguration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_invalid"));
                }
                break;
            default:
                break;
        }

        try (ConnectionObj con = getConnection(datasourceRequest.getDatasource())) {
            datasourceRequest.setDsVersion(con.getConnection().getMetaData().getDatabaseMajorVersion());
            if (isDatabaseValidatedType(datasourceType)) {
                validateDatabaseExists(con.getConnection(), datasourceType, datasourceRequest.getDatasource());
            }
            for (QueryAndParams queryAndParams : getTablesSql(datasourceRequest)) {
                try (PreparedStatement statement = con.getConnection().prepareStatement(queryAndParams.sql())) {
                    statement.setQueryTimeout(30);
                    for (int i = 0; i < queryAndParams.params().size(); i++) {
                        statement.setString(i + 1, queryAndParams.params().get(i));
                    }
                    try (ResultSet resultSet = statement.executeQuery()) {
                        // 仅验证可执行，不消费结果集
                    }
                }
            }
        } catch (Exception e) {
            throw e;
        }
        return "Success";
    }

    private boolean isDatabaseValidatedType(DatasourceConfiguration.DatasourceType type) {
        return switch (type) {
            case mysql, mariadb, TiDB, StarRocks, doris, ck -> true;
            default -> false;
        };
    }

    private void validateDatabaseExists(Connection connection, DatasourceConfiguration.DatasourceType type,
                                        DatasourceDTO datasource) throws Exception {
        String database = null;
        String sql = null;
        switch (type) {
            case mysql, mariadb, TiDB, StarRocks, doris:
                Mysql mysql = JsonUtil.parseObject(datasource.getConfiguration(), Mysql.class);
                database = resolveDatabase(mysql);
                sql = "SELECT SCHEMA_NAME FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = ?";
                break;
            case ck:
                CK ck = JsonUtil.parseObject(datasource.getConfiguration(), CK.class);
                if (StringUtils.isEmpty(ck.getUrlType()) || ck.getUrlType().equalsIgnoreCase("hostName")) {
                    database = ck.getDataBase();
                } else {
                    Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:clickhouse://(.*):(\\d+)/(.*)");
                    Matcher matcher = WITH_SQL_FRAGMENT.matcher(ck.getJdbcUrl());
                    matcher.find();
                    database = matcher.group(3).split("\\?")[0];
                }
                sql = "SELECT name FROM system.databases WHERE name = ?";
                break;
            default:
                return;
        }
        if (StringUtils.isBlank(database) || StringUtils.isBlank(sql)) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, database);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    DEException.throwException(Translator.get("i18n_database_invalid"));
                }
            }
        }
    }

    @Override
    public List<DatasetTableDTO> getTables(DatasourceRequest datasourceRequest) {
        List<DatasetTableDTO> tables = new ArrayList<>();
        try (Connection con = getConnectionFromPool(datasourceRequest.getDatasource().getId())) {
            datasourceRequest.setDsVersion(con.getMetaData().getDatabaseMajorVersion());
            List<QueryAndParams> tablesSqls = getTablesSql(datasourceRequest);
            for (QueryAndParams tablesSql : tablesSqls) {
                try (PreparedStatement statement = con.prepareStatement(tablesSql.sql())) {
                    statement.setQueryTimeout(30);
                    for (int i = 0; i < tablesSql.params().size(); i++) {
                        statement.setString(i + 1, tablesSql.params().get(i));
                    }
                    try (ResultSet resultSet = statement.executeQuery()) {
                        while (resultSet.next()) {
                            tables.add(getTableDesc(datasourceRequest, resultSet));
                        }
                    }
                }
            }
        } catch (Exception e) {
            DEException.throwException(e.getMessage());
        }
        return tables;
    }

    @Override
    public Map<String, Object> fetchResultField(DatasourceRequest datasourceRequest) throws DEException {
        // 不跨数据源
        if (datasourceRequest.getIsCross() == null || !datasourceRequest.getIsCross()) {
            return jdbcFetchResultField(datasourceRequest);
        }

        try {
            return executeCrossQuery(datasourceRequest, rows -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("fields", crossFields(rows, datasourceRequest));
                result.put("data", getDataResult(rows, datasourceRequest));
                return result;
            });
        } catch (Exception | AssertionError e) {
            if (datasourceRequest.getExecutionDeadline() != null) {
                throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(e);
            }
            String msg = e.getMessage();
            // Row failures historically exposed just the read error, even when richer evidence is retained.
            if (!(e instanceof ManualRowFailure) && e.getCause() != null && e.getCause().getCause() != null) {
                msg += " [" + e.getCause().getCause().getMessage() + "]";
            }
            throw queryFailure(datasourceRequest, Translator.get("i18n_fetch_error") + msg, e);
        }
    }

    private static DEException queryFailure(DatasourceRequest request, String message, Throwable cause) {
        var failure = new DEException(ResultCode.SYSTEM_INNER_ERROR.code(), message);
        return request.isRetainSqlFailureCause() ? failure.causedBy(cause) : failure;
    }

    // Additional server-side protection for drivers with explicit read-only transaction syntax.
    // All other sources use the editor's regular parameterized query and dialect-specific row limit.
    private static final Map<String, String> READ_ONLY_TRANSACTION = Map.of(
            "mysql", "START TRANSACTION READ ONLY", "mariadb", "START TRANSACTION READ ONLY",
            "pg", "SET TRANSACTION READ ONLY", "kingbase", "SET TRANSACTION READ ONLY",
            "gaussdb", "SET TRANSACTION READ ONLY");

    /** A syntax error while enabling read-only mode says nothing about the proposed query. */
    public static final class ReadOnlySetupFailure extends RuntimeException {
        private final String executionType;
        private final boolean acquiringConnection;

        private ReadOnlySetupFailure(DatasourceDTO source, boolean acquiringConnection, Throwable cause) {
            super(null, cause);
            this.executionType = source.getType();
            this.acquiringConnection = acquiringConnection;
        }

        public String executionType() {
            return executionType;
        }

        public boolean acquiringConnection() {
            return acquiringConnection;
        }
    }

    /** A driver rejecting statement options has not rejected the query itself. */
    public static final class StatementSetupFailure extends RuntimeException {
        private StatementSetupFailure(Throwable cause) {
            super(cause.getMessage(), cause);
        }
    }

    @Override
    public Optional<Boolean> previewSingleRow(DatasourceRequest request) {
        if (request.getExecutionDeadline() == null || request.getDsList() == null || request.getDsList().isEmpty())
            return Optional.empty();
        boolean cross = Boolean.TRUE.equals(request.getIsCross());
        var sources = request.getDsList().values();
        if (!cross && sources.size() != 1) return Optional.empty();
        if (sources.stream().noneMatch(source -> READ_ONLY_TRANSACTION.containsKey(source.getType())))
            return super.previewSingleRow(request);
        ResultReader<Boolean> firstRow = rows -> {
            if (request.getExpectedPreviewColumns() != null && !matchesPreviewProjection(request, rows.getMetaData().getColumnCount()))
                throw new IllegalStateException();
            return rows.next();
        };
        try {
            return Optional.of(cross ? executeCrossQuery(request, firstRow)
                    : readOnlyQuery(request, sources.iterator(), null, firstRow));
        } catch (Exception | AssertionError failure) {
            throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(failure);
        }
    }

    private static void continueWithoutReadOnly(DatasourceDTO source, Exception failure, Connection transaction) {
        var setup = new ReadOnlySetupFailure(source, false, failure);
        // A driver can report unsupported read-only mode as a plain SQLException. Preserve access and transport failures.
        if (failure instanceof SecurityException || AiPreviewFailure.classify(setup, source.getType()) != AiPreviewFailure.READ_ONLY_SETUP)
            throw setup;
        if (transaction != null) {
            // PostgreSQL-like engines reject further statements until the failed transaction is rolled back.
            try {
                transaction.rollback();
            } catch (SQLException | RuntimeException recoveryFailure) {
                throw new ReadOnlySetupFailure(source, false, recoveryFailure);
            }
        }
        LogUtil.warn("Assistant preview continuing without read-only mode for " + source.getType()
                + " (" + failure.getClass().getSimpleName() + ")");
    }

    private static boolean beginPreviewTransaction(Connection connection, DatasourceDTO source) {
        try {
            if (!connection.getAutoCommit()) return false;
        } catch (SQLException | RuntimeException failure) {
            throw new ReadOnlySetupFailure(source, false, failure);
        }
        try {
            connection.setAutoCommit(false);
            return true;
        } catch (SQLException | RuntimeException failure) {
            continueWithoutReadOnly(source, failure, null);
            return false;
        }
    }

    // Nest the transactions in alias order so every physical connection stays pinned through Calcite execution.
    private <T> T readOnlyQuery(DatasourceRequest request, Iterator<DatasourceSchemaDTO> sources,
                                Connection calcite, ResultReader<T> reader) throws Exception {
        var source = sources.next();
        var config = JsonUtil.parseObject(source.getConfiguration(), DatasourceConfiguration.class);
        Long deadline = request.getExecutionDeadline();
        previewQueryTimeout(0, deadline);
        // Only tag errors from this source. The recursive call and the shared query can fail on another one.
        javax.sql.DataSource pool;
        Connection connection;
        try {
            pool = captureEngineDataSource(source);
            connection = pool.getConnection();
        } catch (SQLException | RuntimeException failure) {
            throw new ReadOnlySetupFailure(source, true, failure);
        }
        try (connection) {
            boolean started = beginPreviewTransaction(connection, source);
            try (AutoCloseable transaction = started ? () -> {
                try {
                    connection.rollback();
                    connection.setAutoCommit(true);
                } catch (SQLException | RuntimeException resetFailure) {
                    if (pool instanceof BasicDataSource dbcp) dbcp.invalidateConnection(connection);
                    throw new ReadOnlySetupFailure(source, false, resetFailure);
                }
            } : null) {
                if (started) {
                    try (Statement guard = connection.createStatement()) {
                        previewTimeout(guard, config.getQueryTimeout(), deadline);
                        try {
                            guard.execute(READ_ONLY_TRANSACTION.get(source.getType()));
                        } catch (SQLException | RuntimeException failure) {
                            continueWithoutReadOnly(source, failure, connection);
                        }
                    }
                }
                if (calcite != null) {
                    attachReadOnlySchema(request, calcite, connection, source, config);
                    return sources.hasNext() ? readOnlyQuery(request, sources, calcite, reader)
                            : readCrossQuery(request, calcite, reader);
                }
                if (request instanceof SqlPreviewRequest preview)
                    preview.verify(connection, source.getType(), previewQueryTimeout(config.getQueryTimeout(), deadline));
                String sql = request.getQuery();
                var values = request.getTableFieldWithValues();
                try (Statement query = getPreparedStatement(connection, null, sql, values, null)) {
                    try {
                        query.setMaxRows(1);
                    } catch (SQLException | RuntimeException failure) {
                        throw new StatementSetupFailure(failure);
                    }
                    bindPreparedStatementValues(query, request, DatasourceConfiguration.DatasourceType.valueOf(source.getType()), null, null);
                    previewTimeout(query, config.getQueryTimeout(), deadline);
                    try (ResultSet rows = executeQuery(query, sql)) {
                        return reader.read(rows);
                    }
                }
            }
        }
    }

    private void attachReadOnlySchema(DatasourceRequest request, Connection query, Connection connection,
                                      DatasourceSchemaDTO source, DatasourceConfiguration config) throws SQLException {
        // Calcite obtains connections for metadata and pushdown, including via Statement.getConnection().
        // Keep both on this transaction. Only its owner may return the connection to the shared pool.
        var pinned = new DelegatingConnection<>(connection) {
            @Override public void close() {}
        };
        pinned.setDefaultQueryTimeout(previewQueryTimeout(config.getQueryTimeout(), request.getExecutionDeadline()));
        var root = query.unwrap(CalciteConnection.class).getRootSchema();
        String alias = StringUtils.defaultIfBlank(source.getSchemaAlias(), String.format(SQLConstants.SCHEMA, source.getId()));
        String schema = StringUtils.equalsAny(source.getType(), "mysql", "mariadb") ? config.getDataBase() : config.getSchema();
        root.add(alias, JdbcSchema.create(root, alias, new SingleConnectionDataSource(pinned, false), null, schema));
    }

    @FunctionalInterface
    private interface ResultReader<T> {
        T read(ResultSet rows) throws SQLException;
    }

    private <T> T executeCrossQuery(DatasourceRequest request, ResultReader<T> reader) throws Exception {
        Long deadline = request.getExecutionDeadline();
        previewQueryTimeout(0, deadline);
        var shared = take().unwrap(CalciteConnection.class);
        try (var access = new SchemaAccess();
             Connection query = DriverManager.getConnection("jdbc:calcite:", shared.getProperties())) {
            var guarded = attachQuerySchemas(request, shared.getRootSchema(), query.unwrap(CalciteConnection.class).getRootSchema(), access);
            if (!guarded.isEmpty()) return readOnlyQuery(request, guarded.iterator(), query, reader);
            return readCrossQuery(request, query, reader);
        }
    }

    private <T> T readCrossQuery(DatasourceRequest request, Connection query, ResultReader<T> reader) throws SQLException {
        Long deadline = request.getExecutionDeadline();
        previewQueryTimeout(0, deadline);
        try (var statement = query.prepareStatement(request.getQuery())) {
            bindPreparedStatementValues(statement, request, null, null, null);
            if (deadline != null) {
                previewTimeout(statement, null, deadline);
            }
            try (var rows = statement.executeQuery()) {
                return reader.read(rows);
            }
        }
    }

    private Collection<DatasourceSchemaDTO> attachQuerySchemas(DatasourceRequest request, SchemaPlus registry,
                                                               SchemaPlus root, SchemaAccess access) {
        // The planner populates caches. Give each query its own root and JDBC schema snapshots,
        // sharing only the registered pools. Acquire source locks in a fixed order, outside schemaMonitor.
        Set<String> aliases = new TreeSet<>();
        var guarded = new TreeMap<String, DatasourceSchemaDTO>();
        if (request.getDsList() == null || request.getDsList().isEmpty()) {
            synchronized (schemaMonitor) {
                aliases.addAll(registry.getSubSchemaNames());
            }
            aliases.removeAll(root.getSubSchemaNames());
        } else {
            request.getDsList().forEach((id, ds) -> {
                String alias = StringUtils.defaultIfBlank(ds.getSchemaAlias(), String.format(SQLConstants.SCHEMA, id));
                if (request.getExecutionDeadline() != null && READ_ONLY_TRANSACTION.containsKey(ds.getType()))
                    guarded.put(alias, ds);
                else aliases.add(alias);
            });
        }
        var version = new LongSchemaVersion(System.currentTimeMillis());
        for (String alias : aliases) {
            access.acquire(sourceLock(alias).asReadLock());
            SchemaPlus source = registeredSchema(registry, alias);
            if (source != null) {
                var schema = CalciteSchema.from(source).schema;
                if (request.isRetainSqlFailureCause() && schema instanceof JdbcSchema jdbc
                        && jdbc.getDataSource() instanceof RegisteredPool pool) {
                    // Calcite borrows physical connections itself for metadata and pushdown.
                    var preview = new DelegatingDataSource(pool) {
                        @Override public Connection getConnection() throws SQLException {
                            try {
                                return super.getConnection();
                            } catch (SQLException | RuntimeException failure) {
                                throw new SQLTransientConnectionException(failure.getMessage(), failure);
                            }
                        }
                    };
                    var expression = Schemas.subSchemaExpression(root, alias, JdbcSchema.class);
                    var convention = JdbcConvention.of(jdbc.dialect, expression, alias);
                    root.add(alias, new JdbcSchema(preview, jdbc.dialect, convention, null, pool.databaseSchema));
                } else {
                    root.add(alias, schema.snapshot(version));
                }
            }
        }
        return guarded.values();
    }

    private List<TableField> crossFields(ResultSet rows, DatasourceRequest request) throws SQLException {
        var fields = new ArrayList<TableField>();
        var meta = rows.getMetaData();
        int count = meta.getColumnCount();
        for (int i = 1; i <= count; i++) {
            var field = new TableField();
            field.setOriginName(meta.getColumnLabel(i));
            field.setType(meta.getColumnTypeName(i));
            field.setPrecision(meta.getPrecision(i));
            int deType = transType2DeType(field.getType(), request);
            field.setDeExtractType(deType);
            field.setDeType(deType);
            field.setScale(meta.getScale(i));
            fields.add(field);
        }
        return fields;
    }

    @Override
    public String transSqlDialect(String sql, Map<Long, DatasourceSchemaDTO> dsMap) throws DEException {
        DatasourceSchemaDTO value = dsMap.entrySet().iterator().next().getValue();
        try (Connection connection = getConnectionFromPool(value.getId());) {
            // 获取数据库version
            if (connection != null) {
                value.setDsVersion(connection.getMetaData().getDatabaseMajorVersion());
            }
            SqlParser parser = SqlParser.create(sql, SqlParser.Config.DEFAULT.withLex(Lex.JAVA));
            SqlNode sqlNode = parser.parseStmt();
            return sqlNode.toSqlString(getDialect(value)).toString();
        } catch (Exception e) {
            if (value.isRetainSqlFailureCause()) {
                throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(e);
            }
            LogUtil.error(e);
            DEException.throwException(e.getMessage());
        }
        return null;
    }

    private List<TableField> fetchResultField(ResultSet rs) throws Exception {
        List<TableField> fieldList = new ArrayList<>();
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        for (int j = 0; j < columnCount; j++) {
            String columnName = metaData.getColumnName(j + 1);
            String label = StringUtils.isNotEmpty(metaData.getColumnLabel(j + 1)) ? metaData.getColumnLabel(j + 1) : columnName;
            TableField tableField = new TableField();
            tableField.setOriginName(columnName);
            tableField.setName(label);
            tableField.setType(metaData.getColumnTypeName(j + 1));
            tableField.setFieldType(tableField.getType());
            int deType = FieldUtils.transType2DeType(tableField.getType());
            tableField.setDeExtractType(deType);
            tableField.setDeType(deType);
            fieldList.add(tableField);
        }
        return fieldList;
    }

    private Map<String, Integer> getTableTypeMap(DatasourceRequest datasourceRequest, DatasourceConfiguration datasourceConfiguration,
                                                 String tableName, boolean physicalCatalog) throws DEException {
        Map<String, Integer> map = new HashMap<>();
        String schemaTable = StringUtils.isNotBlank(datasourceConfiguration.getSchema())
                ? quoteName(datasourceConfiguration.getSchema(), '`') + "." + quoteName(tableName, '`')
                : quoteName(tableName, '`');
        String sql = "SELECT * FROM " + schemaTable + " LIMIT 0 OFFSET 0";
        sql = transSqlDialect(sql, datasourceRequest.getDsList());
        ResultSet resultSet = null;
        try (Connection con = getConnectionFromPool(datasourceRequest.getDatasource().getId()); Statement statement = getStatement(con, 30)) {
            resultSet = statement.executeQuery(sql);

            ResultSetMetaData metaData = resultSet.getMetaData();
            int columnCount = metaData.getColumnCount();
            for (int j = 0; j < columnCount; j++) {
                String name = metaData.getColumnName(j + 1);
                Integer type = metaData.getColumnType(j + 1);
                map.put(physicalCatalog ? name : StringUtils.lowerCase(name), type);
            }
        } catch (Exception e) {
            LogUtil.error(e);
        } finally {
            if (resultSet != null) {
                try {
                    resultSet.close();
                } catch (SQLException e) {
                    LogUtil.error(e);
                }
            }
        }
        return map;
    }

    /** The reader captures this source and schema; clients can only select an exact name actually returned here. */
    public PhysicalTableCatalog openCatalog(DatasourceSchemaDTO datasource, java.util.function.BiPredicate<String, String> include) {
        var schema = new DatasourceSchemaDTO();
        BeanUtils.copyBean(schema, datasource);
        var listing = new DatasourceRequest();
        listing.setDatasource(schema);
        var tables = getTables(listing).stream().filter(t -> include.test(t.getTableName(), t.getName())).toList();
        var namespace = PhysicalTableCatalog.configuredNamespace(schema.getType(), schema.getConfiguration());
        return new PhysicalTableCatalog(namespace, tables, name -> {
            var request = new DatasourceRequest();
            request.setDatasource(schema);
            request.setDsList(Map.of(schema.getId(), schema));
            request.setTable(name);
            // PhysicalTableCatalog.fields verified the exact name in this source's enumeration.
            return fetchFields(request, true);
        });
    }

    @Override
    public List<TableField> fetchTableField(DatasourceRequest datasourceRequest) throws DEException {
        if (!Boolean.TRUE.equals(datasourceRequest.getIsCross()) && StringUtils.isNotBlank(datasourceRequest.getTable())) {
            datasourceRequest.setDatasource(datasourceRequest.getDsList().values().iterator().next());
            validateTable(datasourceRequest);
        }
        return fetchFields(datasourceRequest, false);
    }

    private List<TableField> fetchFields(DatasourceRequest datasourceRequest, boolean physicalCatalog) {
        if (datasourceRequest.getIsCross() != null && datasourceRequest.getIsCross()) {
            try {
                return executeCrossQuery(datasourceRequest, rows -> crossFields(rows, datasourceRequest));
            } catch (Exception e) {
                throw queryFailure(datasourceRequest, e.getMessage(), e);
            }
        }
        List<TableField> datasetTableFields = new ArrayList<>();
        DatasourceSchemaDTO datasourceSchemaDTO = datasourceRequest.getDsList().entrySet().iterator().next().getValue();
        datasourceRequest.setDatasource(datasourceSchemaDTO);

        DatasourceConfiguration datasourceConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);

        String table = datasourceRequest.getTable();
        if (StringUtils.isEmpty(table)) {
            ResultSet resultSet = null;
            String oracleCharset = normalizeOracleCharset(datasourceConfiguration.getCharset());
            String oracleTargetCharset = normalizeOracleCharset(datasourceConfiguration.getTargetCharset());
            try (Connection con = queryConnection(datasourceRequest);
                 var readOnly = previewReadOnly(datasourceRequest, con)) {
                Statement statement = getStatement(datasourceSchemaDTO, con, datasourceRequest, datasourceConfiguration, null);
                bindPreparedStatementValues(statement, datasourceRequest, DatasourceConfiguration.DatasourceType.valueOf(datasourceSchemaDTO.getType()), oracleCharset, oracleTargetCharset);
                resultSet = executeQuery(statement, datasourceRequest.getQuery());
                datasetTableFields.addAll(getField(resultSet, datasourceRequest));
            } catch (Exception e) {
                throw queryFailure(datasourceRequest, e.getMessage(), e);
            } finally {
                if (resultSet != null) {
                    try {
                        resultSet.close();
                    } catch (SQLException e) {
                        LogUtil.error(e);
                    }
                }
            }
        } else {
            ResultSet resultSet = null;
            PreparedStatement preparedStatement = null;
            validateSchema(datasourceRequest, datasourceConfiguration);
            try (Connection con = getConnectionFromPool(datasourceRequest.getDatasource().getId())) {
                datasourceRequest.setDsVersion(con.getMetaData().getDatabaseMajorVersion());
                if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("mongo")) {
                    try (Statement statement = getStatement(con, 30)) {
                        resultSet = statement.executeQuery("select * from " + quoteName(table, '`') + " limit 0 offset 0 ");
                        return fetchResultField(resultSet);
                    }
                }
                if (isDorisCatalog(datasourceRequest)) {
                    try (Statement statement = getStatement(con, 30)) {
                        resultSet = statement.executeQuery("desc " + quoteName(table, '`'));
                    }
                } else {
                    QueryAndParams queryAndParams = getTableFiledSql(datasourceRequest);
                    preparedStatement = con.prepareStatement(queryAndParams.sql());
                    for (int i = 0; i < queryAndParams.params().size(); i++) {
                        preparedStatement.setString(i + 1, queryAndParams.params().get(i));
                    }
                    resultSet = preparedStatement.executeQuery();
                }

                while (resultSet.next()) {
                    TableField tableFieldDesc = getTableFieldDesc(datasourceRequest, resultSet, 3);
                    String name = tableFieldDesc.getOriginName();
                    if (physicalCatalog || datasetTableFields.stream().noneMatch(f -> StringUtils.equalsIgnoreCase(f.getOriginName(), name))) {
                        datasetTableFields.add(tableFieldDesc);
                    }
                }
            } catch (Exception e) {
                DEException.throwException(e.getMessage());
            } finally {
                if (resultSet != null) {
                    try {
                        resultSet.close();
                    } catch (SQLException e) {
                        LogUtil.error(e);
                    }
                }
                if (preparedStatement != null) {
                    try {
                        preparedStatement.close();
                    } catch (SQLException e) {
                        LogUtil.error(e);
                    }
                }
            }

            // Both dialect resolution and the JDBC type lookup borrow from this
            // pool. Release the field reader first so concurrent chart loads
            // cannot each hold a connection while waiting for another one.
            var types = getTableTypeMap(datasourceRequest, datasourceConfiguration, table, physicalCatalog);
            for (var field : datasetTableFields) {
                String name = field.getOriginName();
                field.setTypeNumber(types.get(physicalCatalog ? name : StringUtils.lowerCase(name)));
            }
        }

        return datasetTableFields;
    }

    private void bindPreparedStatementValues(Statement statement, DatasourceRequest request,
                                             DatasourceConfiguration.DatasourceType datasourceType,
                                             String oracleCharset, String oracleTargetCharset) throws SQLException {
        var tableFieldWithValues = request.getTableFieldWithValues();
        if (!(statement instanceof PreparedStatement preparedStatement) || CollectionUtils.isEmpty(tableFieldWithValues)) {
            return;
        }
        for (int i = 0; i < tableFieldWithValues.size(); i++) {
            TableFieldWithValue tableFieldWithValue = tableFieldWithValues.get(i);
            try {
                Object valueObject = tableFieldWithValue.getValue();
                if (valueObject instanceof String
                        && datasourceType == DatasourceConfiguration.DatasourceType.oracle
                        && StringUtils.isNotEmpty(oracleCharset)
                        && StringUtils.isNotEmpty(oracleTargetCharset)) {
                    valueObject = convertOracleText((String) valueObject, oracleTargetCharset, oracleCharset);
                }
                if (tableFieldWithValue.getType() != null && tableFieldWithValue.getType().equals(Types.CLOB) && valueObject instanceof String stringValue) {
                    Reader reader = new StringReader(stringValue);
                    preparedStatement.setCharacterStream(i + 1, reader, stringValue.length());
                } else if (tableFieldWithValue.getType() != null) {
                    preparedStatement.setObject(i + 1, valueObject, JdbcParameterUtils.resolveType(
                            datasourceType == null ? null : datasourceType.name(),
                            tableFieldWithValue.getDeExtractType(), tableFieldWithValue.getType()));
                } else {
                    preparedStatement.setObject(i + 1, valueObject);
                }
            } catch (SQLException | UnsupportedEncodingException e) {
                if (request.getExecutionDeadline() != null) throw new StatementSetupFailure(e);
                throw new SQLException(e.getMessage() + ". VALUE: " + String.valueOf(tableFieldWithValue.getValue()) + " , TARGET TYPE: " + tableFieldWithValue.getColumnTypeName(),
                        request.isRetainSqlFailureCause() ? new StatementSetupFailure(e) : e);
            }
        }
    }

    private ResultSet executeQuery(Statement statement, String query) throws SQLException {
        if (statement instanceof PreparedStatement preparedStatement) {
            return preparedStatement.executeQuery();
        }
        return statement.executeQuery(query);
    }

    private boolean isDorisCatalog(DatasourceRequest datasourceRequest) {
        if (!datasourceRequest.getDatasource().getType().equalsIgnoreCase("doris")) {
            return false;
        }
        DatasourceConfiguration configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Mysql.class);
        String database = "";
        if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
            database = configuration.getDataBase();
        } else {
            if (configuration.getJdbcUrl().startsWith("jdbc:mysql")) {
                Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mysql://(.*):(\\d+)/(.*)");
                Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                matcher.find();
                String[] databasePrams = matcher.group(3).split("\\?");
                database = databasePrams[0];
            } else {
                Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mariadb://(.*):(\\d+)/(.*)");
                Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                matcher.find();
                String[] databasePrams = matcher.group(3).split("\\?");
                database = databasePrams[0];
            }

        }
        return database.contains(".");
    }

    @Override
    public ConnectionObj getConnection(DatasourceDTO coreDatasource) throws Exception {
        ConnectionObj connectionObj = new ConnectionObj();
        DatasourceConfiguration configuration = null;
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(coreDatasource.getType());

        switch (datasourceType) {
            case mysql, StarRocks, doris, TiDB, mariadb, mongo: {
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Mysql.class);
                configuration.setDriver("org.mariadb.jdbc.Driver");
            }
            break;
            case impala:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Impala.class);
                break;
            case sqlServer:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Sqlserver.class);
                break;
            case oracle:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Oracle.class);
                break;
            case db2:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Db2.class);
                break;
            case pg:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Pg.class);
                break;
            case kingbase:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Kingbase.class);
                break;
            case gaussdb:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), GaussDB.class);
                break;
            case redshift:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Redshift.class);
                break;
            case h2:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), H2.class);
                break;
            case ck:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), CK.class);
                break;
            default:
                configuration = JsonUtil.parseObject(coreDatasource.getConfiguration(), Mysql.class);
        }
        startSshSession(configuration, connectionObj, null);
        Properties props = new Properties();
        String driverClassName = StringUtils.equalsIgnoreCase(coreDatasource.getType(), "impala")
                ? ((Impala) configuration).resolveDriver()
                : JdbcUrlSecurityPolicy.trustedDriverClass(coreDatasource.getType());
        if (StringUtils.isNotBlank(configuration.getUsername())) {
            if (StringUtils.equalsIgnoreCase(driverClassName, "com.cloudera.impala.jdbc.Driver")) {
                props.setProperty("UID", configuration.getUsername());
            } else {
                props.setProperty("user", configuration.getUsername());
            }
        }
        if (StringUtils.isNotBlank(configuration.getPassword())) {
            if (StringUtils.equalsIgnoreCase(driverClassName, "com.cloudera.impala.jdbc.Driver")) {
                props.setProperty("PWD", configuration.getPassword());
            } else {
                props.setProperty("password", configuration.getPassword());
            }
        }
        ExtendedJdbcClassLoader jdbcClassLoader = extendedJdbcClassLoader;
        Connection conn = null;
        try {
            Driver driverClass = (Driver) jdbcClassLoader.loadClass(driverClassName).newInstance();
            String jdbcUrl = configuration.getJdbc();
            conn = driverClass.connect(jdbcUrl, props);

        } catch (Exception e) {
            LogUtil.error(e);
            DEException.throwException(e);
        }
        connectionObj.setConnection(conn);
        return connectionObj;
    }

    private DatasetTableDTO getTableDesc(DatasourceRequest datasourceRequest, ResultSet resultSet) throws SQLException {
        DatasetTableDTO tableDesc = new DatasetTableDTO();
        tableDesc.setDatasourceId(datasourceRequest.getDatasource().getId());
        tableDesc.setType("db");
        tableDesc.setTableName(resultSet.getString(1));
        if (resultSet.getMetaData().getColumnCount() > 1) {
            tableDesc.setName(resultSet.getString(2));
        } else {
            tableDesc.setName(resultSet.getString(1));
        }
        return tableDesc;
    }

    private List<String> getDriver() {
        List<String> drivers = new ArrayList<>();
        Map<String, DatasourceConfiguration> beansOfType = CommonBeanFactory.getApplicationContext().getBeansOfType((DatasourceConfiguration.class));
        beansOfType.keySet().forEach(key -> drivers.add(beansOfType.get(key).getDriver()));
        return drivers;
    }

    // Both automatic previews skip the JDBC hint on Impala, whose drivers can reject mode changes.
    private AutoCloseable previewReadOnly(DatasourceRequest request, Connection connection) throws SQLException {
        if (request.getExecutionDeadline() == null || "impala".equalsIgnoreCase(request.getDatasource().getType())) return null;
        try {
            if (!connection.getAutoCommit()) return null;
        } catch (SQLException | RuntimeException failure) {
            throw new ReadOnlySetupFailure(request.getDatasource(), false, failure);
        }
        try {
            if (connection.isReadOnly()) return null;
            connection.setReadOnly(true);
        } catch (SQLException | RuntimeException failure) {
            continueWithoutReadOnly(request.getDatasource(), failure, null);
            return null;
        }
        return () -> {
            try {
                connection.setReadOnly(false);
            } catch (SQLException | RuntimeException resetFailure) {
                if (captureEngineDataSource(request.getDatasource()) instanceof BasicDataSource pool)
                    pool.invalidateConnection(connection);
                throw new ReadOnlySetupFailure(request.getDatasource(), false, resetFailure);
            }
        };
    }

    private Connection queryConnection(DatasourceRequest request) throws SQLException {
        try {
            return request instanceof SqlPreviewRequest ? captureEngineDataSource(request.getDatasource()).getConnection()
                    : getConnectionFromPool(request.getDatasource().getId());
        } catch (SQLException | RuntimeException failure) {
            if (request.getExecutionDeadline() == null) {
                if (!request.isRetainSqlFailureCause()) throw failure;
                throw queryFailure(request, failure.getMessage(), new ReadOnlySetupFailure(request.getDatasource(), true, failure));
            }
            throw new ReadOnlySetupFailure(request.getDatasource(), true, failure);
        }
    }

    private ResultSet executeJdbcQuery(Statement statement, DatasourceRequest datasourceRequest,
                                       DatasourceConfiguration datasourceConfiguration) throws SQLException, UnsupportedEncodingException {
        var value = datasourceRequest.getDatasource();
        if (CollectionUtils.isNotEmpty(datasourceRequest.getTableFieldWithValues())) {
            if (datasourceRequest.getExecutionDeadline() == null) LogUtil.info("execWithPreparedStatement sql: " + datasourceRequest.getQuery());
            for (int i = 0; i < datasourceRequest.getTableFieldWithValues().size(); i++) {
                try {
                    TableFieldWithValue parameter = datasourceRequest.getTableFieldWithValues().get(i);
                    Object valueObject = parameter.getValue();
                    Integer jdbcType = JdbcParameterUtils.resolveType(value.getType(),
                            parameter.getDeExtractType(), parameter.getType());

                    if (valueObject instanceof String && DatasourceConfiguration.DatasourceType.valueOf(value.getType()) == DatasourceConfiguration.DatasourceType.oracle) {
                        if (StringUtils.isNotEmpty(datasourceConfiguration.getCharset()) && StringUtils.isNotEmpty(datasourceConfiguration.getTargetCharset())) {
                            //转换为数据库的字符集
                            valueObject = new String(((String) valueObject).getBytes(datasourceConfiguration.getTargetCharset()), datasourceConfiguration.getCharset());
                        }
                        if (datasourceRequest.getTableFieldWithValues().get(i).getType().equals(Types.CLOB)) {
                            Reader reader = new StringReader((String) valueObject);
                            ((PreparedStatement) statement).setCharacterStream(i + 1, reader, ((String) valueObject).length());
                        } else {
                            ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                        }
                    } else {
                        ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                    }
                    if (datasourceRequest.getExecutionDeadline() == null) LogUtil.info("execWithPreparedStatement param[" + (i + 1) + "](" + datasourceRequest.getTableFieldWithValues().get(i).getColumnTypeName() + "): " + datasourceRequest.getTableFieldWithValues().get(i).getValue());
                } catch (SQLException e) {
                    if (datasourceRequest.getExecutionDeadline() != null) throw new StatementSetupFailure(e);
                    var parameter = datasourceRequest.getTableFieldWithValues().get(i);
                    var failure = new SQLException(e.getMessage() + ". VALUE: " + parameter.getValue() + " , TARGET TYPE: " + parameter.getColumnTypeName());
                    if (datasourceRequest.isRetainSqlFailureCause()) failure.initCause(new StatementSetupFailure(e));
                    throw failure;
                }
            }
            return ((PreparedStatement) statement).executeQuery();
        } else {
            return statement.executeQuery(datasourceRequest.getQuery());
        }
    }

    /** Only direct export queries use a cursor. Never replay a partially consumed query. */
    public boolean streamExport(JdbcExport.Plan plan, JdbcExport.Reader reader,
                                BooleanSupplier cancelled) throws Exception {
        DatasourceRequest request = plan.request();
        var mode = JdbcExport.candidate(request.getDsList());
        if (Boolean.TRUE.equals(request.getIsCross()) || mode == null) {
            return false;
        }
        var source = request.getDsList().values().iterator().next();
        request.setDatasource(source);
        var configuration = JsonUtil.parseObject(source.getConfiguration(), DatasourceConfiguration.class);
        if (!mode.supports(configuration) || source.getId() == null) {
            return false;
        }
        // 绑定本次查询的实际连接池。等待期间不持有连接和注册锁，也不切换到后来替换的池。
        BasicDataSource pool = exportPool(source.getId());
        if (pool.getMaxTotal() <= 1) {
            return false;
        }
        Semaphore slots = exportSlots.computeIfAbsent(pool, p -> new Semaphore(p.getMaxTotal() - 1, true));
        do {
            checkExportPool(pool, cancelled);
        } while (!slots.tryAcquire(250, TimeUnit.MILLISECONDS));
        try {
            // 等待期间任务可能已取消或连接池已替换，借连接前再次确认。
            checkExportPool(pool, cancelled);
            try (Connection connection = pool.getConnection()) {
                if (!mode.supportsDriver(connection.getMetaData().getDriverName())) {
                    return false;
                }
                return mode.read(connection, plan,
                        part -> getStatement(source, connection, part, configuration, null),
                        (statement, part) -> executeJdbcQuery(statement, part, configuration),
                        rows -> rowCursor(rows, request), reader, cancelled);
            }
        } finally {
            slots.release();
        }
    }

    private static void checkExportPool(BasicDataSource pool, BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) {
            throw new CancellationException("Export stopped");
        }
        if (pool.isClosed()) {
            throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
    }

    public Map<String, Object> jdbcFetchResultField(DatasourceRequest datasourceRequest) throws DEException {
        DatasourceSchemaDTO value = datasourceRequest.getDsList().entrySet().iterator().next().getValue();
        datasourceRequest.setDatasource(value);

        DatasourceConfiguration datasourceConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);

        Map<String, Object> map = new LinkedHashMap<>();
        List<TableField> fieldList = new ArrayList<>();
        List<String[]> dataList = new LinkedList<>();

        // schema
        ResultSet resultSet = null;

        try (Connection con = queryConnection(datasourceRequest);
             var readOnly = previewReadOnly(datasourceRequest, con)) {

            Statement statement = getStatement(value, con, datasourceRequest, datasourceConfiguration, null);

            resultSet = executeJdbcQuery(statement, datasourceRequest, datasourceConfiguration);
            fieldList = getField(resultSet, datasourceRequest);
            dataList = getData(resultSet, datasourceRequest);
        } catch (SQLException e) {
            if (datasourceRequest.getExecutionDeadline() != null)
                throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(e);
            LogUtil.error(e);
            throw queryFailure(datasourceRequest, "SQL ERROR: " + e.getMessage(), e);
        } catch (Exception e) {
            if (datasourceRequest.getExecutionDeadline() != null)
                throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(e);
            throw queryFailure(datasourceRequest, "Datasource connection exception: " + e.getMessage(), e);
        } finally {
            if (resultSet != null) {
                try {
                    resultSet.close();
                } catch (SQLException e) {
                    LogUtil.error(e);
                }
            }
        }

        map.put("fields", fieldList);
        map.put("data", dataList);
        return map;
    }

    @Override
    public void exec(DatasourceRequest datasourceRequest) throws DEException {
        DatasourceSchemaDTO value = datasourceRequest.getDsList().entrySet().iterator().next().getValue();
        datasourceRequest.setDatasource(value);
        DatasourceConfiguration datasourceConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);
        // schema
        ResultSet resultSet = null;

        try (Connection con = getConnectionFromPool(datasourceRequest.getDatasource().getId())) {

            Statement statement = getStatement(value, con, datasourceRequest, datasourceConfiguration, null);

            if (CollectionUtils.isNotEmpty(datasourceRequest.getTableFieldWithValues())) {
                LogUtil.info("execWithPreparedStatement sql: " + datasourceRequest.getQuery());
                for (int i = 0; i < datasourceRequest.getTableFieldWithValues().size(); i++) {
                    try {
                        TableFieldWithValue parameter = datasourceRequest.getTableFieldWithValues().get(i);
                        Object valueObject = parameter.getValue();
                        Integer jdbcType = JdbcParameterUtils.resolveType(value.getType(),
                                parameter.getDeExtractType(), parameter.getType());
                        if (valueObject instanceof String && DatasourceConfiguration.DatasourceType.valueOf(value.getType()) == DatasourceConfiguration.DatasourceType.oracle) {
                            if (StringUtils.isNotEmpty(datasourceConfiguration.getCharset()) && StringUtils.isNotEmpty(datasourceConfiguration.getTargetCharset())) {
                                //转换为数据库的字符集
                                valueObject = new String(((String) valueObject).getBytes(datasourceConfiguration.getTargetCharset()), datasourceConfiguration.getCharset());
                            }
                            if (datasourceRequest.getTableFieldWithValues().get(i).getType().equals(Types.CLOB)) {
                                Reader reader = new StringReader((String) valueObject);
                                ((PreparedStatement) statement).setCharacterStream(i + 1, reader, ((String) valueObject).length());
                            } else {
                                ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                            }
                        } else {
                            ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                        }
                        LogUtil.info("execWithPreparedStatement param[" + (i + 1) + "](" + datasourceRequest.getTableFieldWithValues().get(i).getColumnTypeName() + "): " + datasourceRequest.getTableFieldWithValues().get(i).getValue());
                    } catch (SQLException e) {
                        throw new SQLException(e.getMessage() + ". VALUE: " + datasourceRequest.getTableFieldWithValues().get(i).getValue().toString() + " , TARGET TYPE: " + datasourceRequest.getTableFieldWithValues().get(i).getColumnTypeName());
                    }
                }
                ((PreparedStatement) statement).execute();
            } else {
                statement.execute(datasourceRequest.getQuery());
            }

        } catch (SQLException e) {
            DEException.throwException("SQL ERROR: " + e.getMessage());
        } catch (Exception e) {
            DEException.throwException("Datasource connection exception: " + e.getMessage());
        } finally {
            if (resultSet != null) {
                try {
                    resultSet.close();
                } catch (SQLException e) {
                    LogUtil.error(e);
                }
            }
        }
    }

    /**
     * 针对Oracle特殊处理
     */
    private Statement getStatement(DatasourceSchemaDTO value, Connection con, DatasourceRequest datasourceRequest, DatasourceConfiguration datasourceConfiguration, String autoIncrementPkName) throws Exception {
        Statement statement;
        if (DatasourceConfiguration.DatasourceType.valueOf(value.getType()) == DatasourceConfiguration.DatasourceType.oracle) {
            try (Statement schema = getStatement(con, datasourceConfiguration.getQueryTimeout())) {
                schema.executeUpdate("ALTER SESSION SET CURRENT_SCHEMA = " + quoteName(datasourceConfiguration.getSchema(), '"'));
            } catch (SQLException | RuntimeException failure) {
                if (!datasourceRequest.isRetainSqlFailureCause()) throw failure;
                var setup = new StatementSetupFailure(failure);
                // The manual editor uses different prefixes for SQL and provider errors.
                if (failure instanceof SQLException) throw new SQLException(failure.getMessage(), setup);
                throw setup;
            }

            //调整字符集
            if (StringUtils.isNotEmpty(datasourceConfiguration.getCharset()) && StringUtils.isNotEmpty(datasourceConfiguration.getTargetCharset())) {
                datasourceRequest.setQuery(new String(datasourceRequest.getQuery().getBytes(datasourceConfiguration.getTargetCharset()), datasourceConfiguration.getCharset()));
            }
        }
        if (datasourceRequest instanceof SqlPreviewRequest preview)
            preview.verify(con, value.getType(), previewQueryTimeout(datasourceConfiguration.getQueryTimeout(), datasourceRequest.getExecutionDeadline()));
        int timeout = previewQueryTimeout(datasourceConfiguration.getQueryTimeout(), datasourceRequest.getExecutionDeadline());
        if (datasourceRequest.isRetainSqlFailureCause()) {
            try {
                statement = getPreparedStatement(con, null, datasourceRequest.getQuery(), datasourceRequest.getTableFieldWithValues(), null);
            } catch (SQLException | RuntimeException failure) {
                throw queryFailure(datasourceRequest, failure.getMessage(), failure);
            }
            previewTimeout(statement, timeout, null);
            return statement;
        }
        statement = getPreparedStatement(con, timeout, datasourceRequest.getQuery(), datasourceRequest.getTableFieldWithValues(), autoIncrementPkName, datasourceConfiguration);
        return statement;
    }

    private static void previewTimeout(Statement statement, Integer configured, Long deadline) {
        try {
            int timeout = configured == null ? statement.getQueryTimeout() : configured;
            statement.setQueryTimeout(previewQueryTimeout(timeout, deadline));
        } catch (SQLException | RuntimeException failure) {
            throw new StatementSetupFailure(failure);
        }
    }

    private static int previewQueryTimeout(int configured, Long deadline) throws SQLTimeoutException {
        if (deadline == null) return configured;
        long remaining = deadline - System.currentTimeMillis();
        if (remaining < 1000) throw new SQLTimeoutException();
        int budget = (int) Math.min(15, remaining / 1000);
        return configured > 0 ? Math.min(configured, budget) : budget;
    }

    @Override
    public ExecuteResult executeUpdate(DatasourceRequest datasourceRequest, String autoIncrementPkName) throws DEException {
        DatasourceSchemaDTO value = datasourceRequest.getDsList().entrySet().iterator().next().getValue();
        datasourceRequest.setDatasource(value);
        DatasourceConfiguration datasourceConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);
        // schema
        ResultSet resultSet = null;
        try (Connection con = getConnectionFromPool(datasourceRequest.getDatasource().getId())) {

            Statement statement = getStatement(value, con, datasourceRequest, datasourceConfiguration, autoIncrementPkName);

            int count = 0;
            if (CollectionUtils.isNotEmpty(datasourceRequest.getTableFieldWithValues())) {
                LogUtil.info("execWithPreparedStatement sql: " + datasourceRequest.getQuery());
                for (int i = 0; i < datasourceRequest.getTableFieldWithValues().size(); i++) {
                    try {
                        TableFieldWithValue parameter = datasourceRequest.getTableFieldWithValues().get(i);
                        Object valueObject = parameter.getValue();
                        Integer jdbcType = JdbcParameterUtils.resolveType(value.getType(),
                                parameter.getDeExtractType(), parameter.getType());

                        if (valueObject instanceof String && DatasourceConfiguration.DatasourceType.valueOf(value.getType()) == DatasourceConfiguration.DatasourceType.oracle) {
                            if (StringUtils.isNotEmpty(datasourceConfiguration.getCharset()) && StringUtils.isNotEmpty(datasourceConfiguration.getTargetCharset())) {
                                //转换为数据库的字符集
                                valueObject = new String(((String) valueObject).getBytes(datasourceConfiguration.getTargetCharset()), datasourceConfiguration.getCharset());
                            }
                            if (datasourceRequest.getTableFieldWithValues().get(i).getType().equals(Types.CLOB)) {
                                Reader reader = new StringReader((String) valueObject);
                                ((PreparedStatement) statement).setCharacterStream(i + 1, reader, ((String) valueObject).length());
                            } else {
                                ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                            }
                        } else {
                            ((PreparedStatement) statement).setObject(i + 1, valueObject, jdbcType);
                        }
                        LogUtil.info("execWithPreparedStatement param[" + (i + 1) + "](" + datasourceRequest.getTableFieldWithValues().get(i).getColumnTypeName() + "): " + datasourceRequest.getTableFieldWithValues().get(i).getValue());
                    } catch (SQLException e) {
                        throw new SQLException(e.getMessage() + ". VALUE: " + datasourceRequest.getTableFieldWithValues().get(i).getValue().toString() + " , TARGET TYPE: " + datasourceRequest.getTableFieldWithValues().get(i).getColumnTypeName());
                    }
                }
                count = ((PreparedStatement) statement).executeUpdate();
            } else {
                count = statement.executeUpdate(datasourceRequest.getQuery());
            }

            ExecuteResult result = new ExecuteResult();
            result.setCount(count);

            if (StringUtils.isNotBlank(autoIncrementPkName)) {
                List<String> generatedKeys = new ArrayList<>();
                ResultSet keys = statement.getGeneratedKeys();
                while (keys.next()) {
                    generatedKeys.add(keys.getObject(1).toString());
                }
                result.setGeneratedKeys(generatedKeys);
            }

            return result;
        } catch (SQLException e) {
            DEException.throwException("SQL ERROR: " + e.getMessage());
        } catch (Exception e) {
            DEException.throwException("Datasource connection exception: " + e.getMessage());
        } finally {
            if (resultSet != null) {
                try {
                    resultSet.close();
                } catch (SQLException e) {
                    LogUtil.error(e);
                }
            }
        }

        return new ExecuteResult();
    }

    private List<TableField> getField(ResultSet rs, DatasourceRequest datasourceRequest) throws Exception {
        List<TableField> fieldList = new ArrayList<>();
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        for (int j = 0; j < columnCount; j++) {
            String f = metaData.getColumnName(j + 1);
            if (StringUtils.containsIgnoreCase(f, "ROWNUM")) {
                continue;
            }
            String l = StringUtils.isNotEmpty(metaData.getColumnLabel(j + 1)) ? metaData.getColumnLabel(j + 1) : f;
            String t = metaData.getColumnTypeName(j + 1).toUpperCase(Locale.ROOT);
            TableField field = new TableField();
            field.setOriginName(l);
            field.setName(l);
            field.setFieldType(t);
            field.setType(t);
            int deType = transType2DeType(t, datasourceRequest);
            field.setDeExtractType(deType);
            field.setDeType(deType);
            fieldList.add(field);
        }
        return fieldList;
    }

    private List<String[]> getData(ResultSet rs, DatasourceRequest datasourceRequest) throws Exception {
        var cursor = rowCursor(rs, datasourceRequest);
        List<String[]> list = new LinkedList<>();
        String[] row;
        while ((row = cursor.next()) != null) {
            list.add(row);
        }
        return list;
    }

    private JdbcExport.Cursor rowCursor(ResultSet rs, DatasourceRequest datasourceRequest) throws Exception {
        String target = null;
        String origin = null;
        if (datasourceRequest != null && datasourceRequest.getDatasource().getType().equalsIgnoreCase("oracle")) {
            DatasourceConfiguration jdbcConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);

            if (StringUtils.isNotEmpty(jdbcConfiguration.getCharset())) {
                origin = jdbcConfiguration.getCharset();
            }
            if (StringUtils.isNotEmpty(jdbcConfiguration.getTargetCharset())) {
                target = jdbcConfiguration.getTargetCharset();
            }
        }
        String targetCharset = target;
        String originCharset = origin;
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();
        int[] types = new int[columnCount];
        String[] names = new String[columnCount];
        for (int j = 0; j < columnCount; j++) {
            types[j] = metaData.getColumnType(j + 1);
            names[j] = metaData.getColumnTypeName(j + 1);
        }
        return () -> {
            if (!rs.next()) {
                return null;
            }
            String[] row = new String[columnCount];
            for (int j = 0; j < columnCount; j++) {
                int columnType = types[j];
                switch (columnType) {
                    case Types.DATE:
                        if (rs.getDate(j + 1) != null) {
                            row[j] = rs.getDate(j + 1).toString();
                        }
                        break;
                    case Types.TIMESTAMP:
                        if (rs.getTimestamp(j + 1) != null) {
                            row[j] = rs.getTimestamp(j + 1).toString();
                        }
                        break;
                    case Types.BOOLEAN:
                        row[j] = rs.getBoolean(j + 1) ? "1" : "0";
                        break;
                    case Types.NUMERIC:
                        BigDecimal bigDecimal = rs.getBigDecimal(j + 1);
                        row[j] = bigDecimal == null ? null : bigDecimal.toString();
                        break;
                    default:
                        String columnTypeName = names[j];
                        if ("blob".equalsIgnoreCase(columnTypeName) || "bytea".equalsIgnoreCase(columnTypeName) || "binary".equalsIgnoreCase(columnTypeName) || "varbinary".equalsIgnoreCase(columnTypeName)) {
                            row[j] = readBinaryValue(rs, j + 1, columnTypeName);
                        } else if ("bfile".equalsIgnoreCase(columnTypeName) || columnTypeName.toUpperCase(Locale.ROOT).endsWith("XMLTYPE")) {
                            row[j] = "";
                        } else if (targetCharset != null && StringUtils.isNotEmpty(rs.getString(j + 1)) && columnType == Types.CLOB) {
                            if (originCharset == null) {
                                row[j] = new String(rs.getString(j + 1).getBytes(), targetCharset);
                            } else {
                                row[j] = new String(rs.getString(j + 1).getBytes(originCharset), targetCharset);
                            }
                        } else if (targetCharset != null && StringUtils.isNotEmpty(rs.getString(j + 1)) && (columnType != Types.NVARCHAR && columnType != Types.NCHAR)) {
                            row[j] = new String(rs.getBytes(j + 1), targetCharset);
                        } else {
                            row[j] = rs.getString(j + 1);
                        }

                        break;
                }
            }
            return row;
        };
    }

    private String normalizeOracleCharset(String charset) {
        if (StringUtils.isBlank(charset) || StringUtils.equalsIgnoreCase(charset, "Default")) {
            return null;
        }
        String normalized = StringUtils.equalsIgnoreCase(charset, "US7ASCII") ? "US-ASCII" : charset;
        try {
            return Charset.forName(normalized).name();
        } catch (UnsupportedCharsetException | IllegalCharsetNameException e) {
            DEException.throwException("Unsupported charset: " + charset);
        }
        return null;
    }

    private String convertOracleText(String value, String fromCharset, String toCharset) throws UnsupportedEncodingException {
        if (StringUtils.isEmpty(value) || StringUtils.isBlank(fromCharset) || StringUtils.isBlank(toCharset)) {
            return value;
        }
        return new String(value.getBytes(fromCharset), toCharset);
    }

    @Override
    public void hidePW(DatasourceDTO datasourceDTO) {
        DatasourceConfiguration configuration = null;
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(datasourceDTO.getType());
        switch (datasourceType) {
            case mysql:
            case mongo:
            case mariadb:
            case TiDB:
            case StarRocks:
            case doris:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Mysql.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case gaussdb:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), GaussDB.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case pg:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Pg.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case kingbase:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Kingbase.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case redshift:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Redshift.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case ck:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), CK.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("\\?")[1].split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case impala:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Impala.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split(";");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case oracle:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Oracle.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split("&");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            case db2:
                configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Db2.class);
                if (StringUtils.isNotEmpty(configuration.getUrlType()) && configuration.getUrlType().equalsIgnoreCase("jdbcUrl")) {
                    if (configuration.getJdbcUrl().contains("password=")) {
                        String[] params = configuration.getJdbcUrl().split(";");
                        String pd = "";
                        for (int i = 0; i < params.length; i++) {
                            if (params[i].contains("password=")) {
                                pd = params[i];
                            }
                        }
                        configuration.setJdbcUrl(configuration.getJdbcUrl().replace(pd, "password=******"));
                        datasourceDTO.setConfiguration(JsonUtil.toJSONString(configuration).toString());
                    }
                }
                break;
            default:
                break;
        }
    }

    private TableField getTableFieldDesc(DatasourceRequest datasourceRequest, ResultSet resultSet, int commentIndex) throws SQLException {
        TableField tableField = new TableField();
        tableField.setOriginName(resultSet.getString(1));
        tableField.setType(resultSet.getString(2).toUpperCase(Locale.ROOT));
        tableField.setFieldType(tableField.getType());
        int deType = transType2DeType(tableField.getType(), datasourceRequest);
        tableField.setDeExtractType(deType);
        tableField.setDeType(deType);
        tableField.setName(resultSet.getString(commentIndex));
        try {
            tableField.setPrimary(resultSet.getInt(4) > 0);
        } catch (Exception e) {
        }
        try {
            if (StringUtils.endsWithIgnoreCase(datasourceRequest.getDatasource().getType(), "oracle")) {
                if (StringUtils.contains(resultSet.getString(5), "nextval") || StringUtils.equalsIgnoreCase(resultSet.getString(5), "GENERATED ALWAYS AS IDENTITY")) {
                    tableField.setAutoIncrement(true);
                }
            } else {
                tableField.setAutoIncrement(resultSet.getInt(5) > 0);
            }
        } catch (Exception e) {
        }
        return tableField;
    }

    public Connection initConnection(Map<Long, DatasourceSchemaDTO> dsMap) throws SQLException {
        Connection connection = take();
        CalciteConnection calciteConnection = null;
        calciteConnection = connection.unwrap(CalciteConnection.class);
        DatasourceRequest datasourceRequest = new DatasourceRequest();
        datasourceRequest.setDsList(dsMap);
        buildRootSchema(datasourceRequest, calciteConnection);
        return connection;
    }

    private void registerDriver() {
        for (String driverClass : getDriver()) {
            try {
                Driver driver = (Driver) extendedJdbcClassLoader.loadClass(driverClass).newInstance();
                DriverManager.registerDriver(new DriverShim(driver));
            } catch (Exception e) {
            }
        }
    }

    private void setDataSourceDriver(BasicDataSource dataSource, String driverClass) {
        if (StringUtils.isBlank(driverClass)) {
            return;
        }
        try {
            Driver driver = (Driver) extendedJdbcClassLoader.loadClass(driverClass).newInstance();
            dataSource.setDriver(driver);
        } catch (Exception e) {
            LogUtil.error("Failed to load JDBC driver: " + driverClass, e);
            DEException.throwException(e.getMessage());
        }
    }

    private Connection getCalciteConnection() {
        registerDriver();
        Properties info = new Properties();
        info.setProperty(CalciteConnectionProperty.LEX.camelName(), "JAVA");
        info.setProperty(CalciteConnectionProperty.FUN.camelName(), "all");
        info.setProperty(CalciteConnectionProperty.CASE_SENSITIVE.camelName(), "false");
        info.setProperty(CalciteConnectionProperty.PARSER_FACTORY.camelName(), "org.apache.calcite.sql.parser.impl.SqlParserImpl#FACTORY");
        info.setProperty(CalciteConnectionProperty.DEFAULT_NULL_COLLATION.camelName(), NullCollation.LAST.name());
        info.setProperty("remarks", "true");
        Connection connection = null;
        try {
            Class.forName("org.apache.calcite.jdbc.Driver");
            connection = DriverManager.getConnection("jdbc:calcite:", info);
        } catch (Exception e) {
            DEException.throwException(e.getMessage());
        }
        return connection;
    }

    // 构建root schema
    private SchemaPlus buildRootSchema(DatasourceRequest datasourceRequest, CalciteConnection calciteConnection) {
        SchemaPlus rootSchema = calciteConnection.getRootSchema();
        Map<Long, DatasourceSchemaDTO> dsList = datasourceRequest.getDsList();
        for (Map.Entry<Long, DatasourceSchemaDTO> next : dsList.entrySet()) {
            DatasourceSchemaDTO ds = next.getValue();
            commonThreadPool.addTask(() -> {
                try {
                    buildSchema(ds, rootSchema);
                } catch (Exception e) {
                    LogUtil.error("Fail to create connection: " + ds.getName(), e);
                }
            });
        }
        return rootSchema;
    }

    private void buildSchema(DatasourceSchemaDTO ds, SchemaPlus rootSchema) throws Exception {
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(ds.getSchemaAlias()).asWriteLock());
            replaceSchema(ds, rootSchema);
        }
    }

    private SchemaPlus registeredSchema(SchemaPlus root, String alias) {
        synchronized (schemaMonitor) {
            return root.getSubSchema(alias);
        }
    }

    // Caller owns this alias's write lock. Keep the name visible to legacy requests that
    // enumerate the registry; they must acquire its read lock before using the replacement.
    private void closeRegisteredPool(SchemaPlus root, String alias) throws SQLException {
        var existing = registeredSchema(root, alias);
        if (existing != null) {
            ((BasicDataSource) existing.unwrap(JdbcSchema.class).getDataSource()).close();
        }
    }

    private void unregisterSchema(SchemaPlus root, String alias) {
        synchronized (schemaMonitor) {
            root.removeSubSchema(alias);
        }
    }

    private JdbcSchema replaceSchema(DatasourceSchemaDTO ds, SchemaPlus rootSchema) throws Exception {
        String alias = ds.getSchemaAlias();
        closeRegisteredPool(rootSchema, alias);
        var pool = new RegisteredPool(ds);
        try {
            var schema = createSchema(ds, rootSchema, pool);
            synchronized (schemaMonitor) {
                rootSchema.add(alias, schema);
            }
            return schema;
        } catch (Exception | Error failure) {
            unregisterSchema(rootSchema, alias);
            try {
                pool.close();
            } catch (SQLException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    private JdbcSchema createSchema(DatasourceSchemaDTO ds, SchemaPlus rootSchema, BasicDataSource dataSource) throws Exception {
        dataSource.setMaxWaitMillis(5 * 1000);
        dataSource.setTestWhileIdle(true);
        dataSource.setTestOnBorrow(true);
        dataSource.setTestOnReturn(true);
        dataSource.setTimeBetweenEvictionRunsMillis(60 * 1000);
        dataSource.setValidationQuery("select 1");
        dataSource.setValidationQueryTimeout(5);
        String databaseSchema;
        DatasourceConfiguration configuration = null;
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(ds.getType());
        switch (datasourceType) {
            case mysql:
            case mongo:
            case mariadb:
            case TiDB:
            case StarRocks:
            case doris:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Mysql.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getDataBase();
                break;
            case impala:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Impala.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                setDataSourceDriver(dataSource, ((Impala) configuration).resolveDriver());
                databaseSchema = configuration.getDataBase();
                break;
            case sqlServer:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Sqlserver.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                dataSource.setDefaultSchema(configuration.getSchema());
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case oracle:
                dataSource.setValidationQuery("SELECT 1 FROM DUAL");
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Oracle.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                dataSource.setConnectionInitSqls(Collections.singletonList(
                        "ALTER SESSION SET CURRENT_SCHEMA = " + quoteName(configuration.getSchema(), '"')
                ));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                setDataSourceDriver(dataSource, configuration.getDriver());
                LogUtil.info(ds.getName() + ": " + dataSource.getUrl());
                databaseSchema = configuration.getSchema();
                break;
            case db2:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Db2.class);
                dataSource.setValidationQuery("select 1 from syscat.tables  WHERE TABSCHEMA ='"
                        + StringUtils.defaultString(configuration.getSchema()).replace("'", "''") + "' AND \"TYPE\" = 'T'");
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case ck:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), CK.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getDataBase();
                break;
            case pg:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Pg.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case kingbase:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Kingbase.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case gaussdb:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), GaussDB.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case redshift:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Redshift.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getSchema();
                break;
            case h2:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), H2.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getDataBase();
                break;
            default:
                configuration = JsonUtil.parseObject(ds.getConfiguration(), Mysql.class);
                if (StringUtils.isNotBlank(configuration.getUsername())) {
                    dataSource.setUsername(configuration.getUsername());
                }
                if (StringUtils.isNotBlank(configuration.getPassword())) {
                    dataSource.setPassword(configuration.getPassword());
                }
                dataSource.setInitialSize(configuration.getInitialPoolSize());
                dataSource.setMaxTotal(configuration.getMaxPoolSize());
                dataSource.setMinIdle(configuration.getMinPoolSize());
                dataSource.setDefaultQueryTimeout(Integer.valueOf(configuration.getQueryTimeout()));
                startSshSession(configuration, null, ds.getId());
                dataSource.setUrl(configuration.getJdbc());
                databaseSchema = configuration.getDataBase();
        }
        if (dataSource instanceof RegisteredPool pool) pool.databaseSchema = databaseSchema;
        if (datasourceType == DatasourceConfiguration.DatasourceType.impala) {
            return createKnownDialectSchema(rootSchema, ds, dataSource, databaseSchema);
        }
        return JdbcSchema.create(rootSchema, ds.getSchemaAlias(), dataSource, null, databaseSchema);
    }

    private JdbcSchema createKnownDialectSchema(SchemaPlus rootSchema, DatasourceSchemaDTO ds, BasicDataSource dataSource, String databaseSchema) {
        var dialect = getDialect(ds);
        var expression = Schemas.subSchemaExpression(rootSchema, ds.getSchemaAlias(), JdbcSchema.class);
        var convention = JdbcConvention.of(dialect, expression, ds.getSchemaAlias());
        return new JdbcSchema(dataSource, dialect, convention, null, databaseSchema);
    }

    private static final class ManualRowFailure extends RuntimeException {
        private ManualRowFailure(Throwable cause) {
            super(cause.getMessage(), cause);
        }
    }

    private List<String[]> getDataResult(ResultSet rs, DatasourceRequest request) throws SQLException {
        List<String[]> list = new LinkedList<>();
        try {
            ResultSetMetaData metaData = rs.getMetaData();
            int columnCount = metaData.getColumnCount();
            while (rs.next()) {
                String[] row = new String[columnCount];
                for (int j = 0; j < columnCount; j++) {
                    int columnType = metaData.getColumnType(j + 1);
                    switch (columnType) {
                        case Types.DATE:
                            if (rs.getDate(j + 1) != null) {
                                row[j] = rs.getDate(j + 1).toString();
                            }
                            break;
                        case Types.BOOLEAN:
                            row[j] = rs.getBoolean(j + 1) ? "true" : "false";
                            break;
                        default:
                            String columnTypeName = metaData.getColumnTypeName(j + 1);
                            if ("blob".equalsIgnoreCase(columnTypeName) || "bytea".equalsIgnoreCase(columnTypeName) || "binary".equalsIgnoreCase(columnTypeName) || "varbinary".equalsIgnoreCase(columnTypeName)) {
                                row[j] = readBinaryValue(rs, j + 1, columnTypeName);
                            } else if ("bfile".equalsIgnoreCase(columnTypeName) || columnTypeName.toUpperCase(Locale.ROOT).endsWith("XMLTYPE")) {
                                row[j] = "";
                            } else {
                                row[j] = rs.getString(j + 1);
                            }
                            break;
                    }
                }
                list.add(row);
            }
        } catch (Exception e) {
            if (request.getExecutionDeadline() != null) throw e;
            if (request.isRetainSqlFailureCause()) throw new ManualRowFailure(e);
            DEException.throwException(e.getMessage());
        }
        return list;
    }

    private String readBinaryValue(ResultSet rs, int columnIndex, String typeName) throws SQLException {
        byte[] bytes;
        long totalLength;
        if ("bytea".equalsIgnoreCase(typeName) || "binary".equalsIgnoreCase(typeName) || "varbinary".equalsIgnoreCase(typeName)) {
            bytes = rs.getBytes(columnIndex);
            if (bytes == null) {
                return "";
            }
            totalLength = bytes.length;
        } else {
            Blob blob = rs.getBlob(columnIndex);
            if (blob == null) {
                return "";
            }
            totalLength = blob.length();
            if (totalLength <= 0) {
                return "";
            }
            int blobReadLen = (int) Math.min(totalLength, 1024L);
            bytes = blob.getBytes(1, blobReadLen);
        }
        int readLen = (int) Math.min(totalLength, 1024L);
        StringBuilder sb = new StringBuilder(readLen * 2);
        for (int i = 0; i < readLen && i < bytes.length; i++) {
            sb.append(String.format("%02X", bytes[i] & 0xFF));
        }
        return totalLength > readLen ? sb.append("...").toString() : sb.toString();
    }

    private int transType2DeType(String type, DatasourceRequest datasourceRequest) {
        DatasourceDTO datasource = datasourceRequest == null ? null : datasourceRequest.getDatasource();
        return FieldUtils.transType2DeType(type, datasource == null ? null : datasource.getType());
    }

    private void validateTable(DatasourceRequest datasourceRequest) {
        String table = datasourceRequest.getTable();
        if (StringUtils.isNotBlank(table)) {
            List<String> realTables = getTables(datasourceRequest).stream()
                .map(DatasetTableDTO::getTableName)
                .toList();
            boolean caseInsensitive = isCaseInsensitiveTableType(datasourceRequest.getDatasource().getType());
            boolean tableExists = realTables.stream().anyMatch(t -> caseInsensitive
                ? StringUtils.equalsIgnoreCase(t, table)
                : StringUtils.equals(t, table));
            if (!tableExists) {
                DEException.throwException(Translator.get("i18n_invalid_table_name"));
            }
        }
    }

    private void validateSchema(DatasourceRequest datasourceRequest, DatasourceConfiguration configuration) {
        String schema = configuration.getSchema();
        if (StringUtils.isNotBlank(schema) && isSchemaValidatedType(datasourceRequest.getDatasource().getType())) {
            List<String> schemas = getSchema(datasourceRequest);
            boolean schemaExists = schemas.stream().anyMatch(s -> StringUtils.equals(s, schema));
            if (!schemaExists) {
                DEException.throwException(Translator.get("i18n_schema_invalid"));
            }
        }
    }

    private boolean isSchemaValidatedType(String type) {
        return Arrays.asList("oracle", "db2", "sqlServer", "pg", "kingbase", "gaussdb", "redshift").contains(type);
    }

    private boolean isCaseInsensitiveTableType(String type) {
        return Arrays.asList("mysql", "mariadb", "TiDB", "StarRocks", "doris", "mongo", "ck").contains(type);
    }

    private QueryAndParams getTableFiledSql(DatasourceRequest datasourceRequest) {
        String sql = "";
        List<String> bindParams = new ArrayList<>();
        DatasourceConfiguration configuration = null;
        String database = "";
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(datasourceRequest.getDatasource().getType());
        switch (datasourceType) {
            case StarRocks:
            case doris:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Mysql.class);
                if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
                    database = configuration.getDataBase();
                } else {
                    Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mysql://(.*):(\\d+)/(.*)");
                    if (configuration.getJdbcUrl().startsWith("jdbc:mariadb")) {
                        WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mariadb://(.*):(\\d+)/(.*)");
                    }
                    Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                    matcher.find();
                    String[] databasePrams = matcher.group(3).split("\\?");
                    database = databasePrams[0];
                }
                if (database.contains(".")) {
                    sql = "select * from " + quoteName(datasourceRequest.getTable(), '`') + " limit 0 offset 0 ";
                } else {
                    sql = bindQuery("SELECT COLUMN_NAME,DATA_TYPE,COLUMN_COMMENT,IF(COLUMN_KEY='PRI',1,0),IF(EXTRA LIKE '%%auto_increment%%',1,0) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = %s AND TABLE_NAME = %s", bindParams, database, datasourceRequest.getTable());
                }
                break;
            case mysql:
            case mongo:
            case mariadb:
            case TiDB:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Mysql.class);
                if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
                    database = configuration.getDataBase();
                } else {
                    Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mysql://(.*):(\\d+)/(.*)");
                    if (configuration.getJdbcUrl().startsWith("jdbc:mariadb")) {
                        WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mariadb://(.*):(\\d+)/(.*)");
                    }
                    Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                    matcher.find();
                    String[] databasePrams = matcher.group(3).split("\\?");
                    database = databasePrams[0];
                }
                sql = bindQuery("SELECT COLUMN_NAME,DATA_TYPE,COLUMN_COMMENT,IF(COLUMN_KEY='PRI',1,0),IF(EXTRA LIKE '%%auto_increment%%',1,0) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = %s AND TABLE_NAME = %s", bindParams, database, datasourceRequest.getTable());
                break;
            case oracle:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Oracle.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                sql = bindQuery("""
                        SELECT tc.COLUMN_NAME AS ColumnName,
                               tc.DATA_TYPE,
                               cc.COMMENTS,
                               CASE
                                   WHEN ac.COLUMN_NAME IS NOT NULL THEN 1
                                   ELSE 0
                                   END,
                               tc.DATA_DEFAULT
                        FROM ALL_TAB_COLUMNS tc
                                 LEFT JOIN (SELECT cols.OWNER,
                                                   cols.TABLE_NAME,
                                                   cols.COLUMN_NAME
                                            FROM ALL_CONSTRAINTS cons
                                                     JOIN
                                                 ALL_CONS_COLUMNS cols
                                                 ON cons.OWNER = cols.OWNER
                                                     AND cons.CONSTRAINT_NAME = cols.CONSTRAINT_NAME
                                            WHERE cons.TABLE_NAME = %s
                                              AND cons.CONSTRAINT_TYPE = 'P') ac
                                           ON tc.OWNER = ac.OWNER
                                               AND tc.TABLE_NAME = ac.TABLE_NAME
                                               AND tc.COLUMN_NAME = ac.COLUMN_NAME
                                 LEFT JOIN ALL_COL_COMMENTS cc
                                           ON tc.owner = cc.owner AND tc.table_name = cc.table_name AND tc.column_name = cc.column_name
                        WHERE tc.TABLE_NAME = %s
                          AND tc.OWNER = %s
                        ORDER BY tc.TABLE_NAME, tc.COLUMN_ID
                        """, bindParams, datasourceRequest.getTable(), datasourceRequest.getTable(), configuration.getSchema());
                break;
            case db2:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Db2.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                sql = bindQuery("SELECT COLNAME, TYPENAME, REMARKS, 0, 0 FROM SYSCAT.COLUMNS WHERE TABSCHEMA = %s AND TABNAME = %s ", bindParams, configuration.getSchema(), datasourceRequest.getTable());
                break;
            case sqlServer:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Sqlserver.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }

                sql = bindQuery("""
                        SELECT
                            c.name,
                            t.name,
                            CAST(ep.value AS NVARCHAR(4000)),
                            CASE
                                WHEN pk.column_id IS NOT NULL THEN 1
                                ELSE 0
                                END,
                            COLUMNPROPERTY(c.object_id, c.name, 'IsIdentity')
                        FROM sys.columns AS c
                                 INNER JOIN sys.objects AS o ON c.object_id = o.object_id
                                 INNER JOIN sys.schemas AS s ON o.schema_id = s.schema_id
                                 LEFT JOIN sys.types AS t ON c.user_type_id = t.user_type_id
                                 LEFT JOIN sys.extended_properties AS ep
                                           ON c.object_id = ep.major_id
                                               AND c.column_id = ep.minor_id
                                               AND ep.name = 'MS_Description'
                                 LEFT JOIN (
                            SELECT ic.object_id, ic.column_id
                            FROM sys.indexes i
                                     INNER JOIN sys.index_columns ic
                                                ON i.object_id = ic.object_id
                                                    AND i.index_id = ic.index_id
                            WHERE i.is_primary_key = 1
                        ) pk ON c.object_id = pk.object_id AND c.column_id = pk.column_id
                        WHERE o.name = %s
                          AND s.name = %s
                        ORDER BY c.column_id
                        """, bindParams, datasourceRequest.getTable(), configuration.getSchema());
                break;
            case pg:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Pg.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                sql = bindQuery("""
                        SELECT a.attname     AS ColumnName,
                               t.typname,
                               b.description AS ColumnDescription,
                               CASE
                                   WHEN d.indisprimary THEN 1
                                   ELSE 0
                                   END,
                               CASE
                                   WHEN pg_get_expr(ad.adbin, ad.adrelid) LIKE 'nextval%%' THEN 1
                        """ + (datasourceRequest.getDsVersion() > 9 ? """
                                   WHEN a.attidentity = 'd' THEN 1
                                   WHEN a.attidentity = 'a' THEN 1
                        """ : "") + """
                                   ELSE 0
                                   END
                        FROM pg_class c
                                 JOIN pg_attribute a ON a.attrelid = c.oid
                                 LEFT JOIN pg_attrdef ad ON a.attrelid = ad.adrelid AND a.attnum = ad.adnum
                                 LEFT JOIN pg_description b ON a.attrelid = b.objoid AND a.attnum = b.objsubid
                                 JOIN pg_type t ON a.atttypid = t.oid
                                 LEFT JOIN pg_index d ON d.indrelid = a.attrelid AND d.indisprimary AND a.attnum = ANY (d.indkey)
                        where c.relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)
                          AND c.relname = %s
                          AND a.attnum > 0
                          AND NOT a.attisdropped
                        ORDER BY a.attnum;
                        """, bindParams, configuration.getSchema(), datasourceRequest.getTable());
                break;
            case gaussdb:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), GaussDB.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                sql = bindQuery("""
                        SELECT a.attname     AS ColumnName,
                               t.typname,
                               b.description AS ColumnDescription,
                               CASE
                                   WHEN d.indisprimary THEN 1
                                   ELSE 0
                                   END,
                               CASE
                                   WHEN pg_get_expr(ad.adbin, ad.adrelid) LIKE 'nextval%%' THEN 1
                        """ + (datasourceRequest.getDsVersion() > 9 ? """
                                   WHEN a.attidentity = 'd' THEN 1
                                   WHEN a.attidentity = 'a' THEN 1
                        """ : "") + """
                                   ELSE 0
                                   END
                        FROM pg_class c
                                 JOIN pg_attribute a ON a.attrelid = c.oid
                                 LEFT JOIN pg_attrdef ad ON a.attrelid = ad.adrelid AND a.attnum = ad.adnum
                                 LEFT JOIN pg_description b ON a.attrelid = b.objoid AND a.attnum = b.objsubid
                                 JOIN pg_type t ON a.atttypid = t.oid
                                 LEFT JOIN pg_index d ON d.indrelid = a.attrelid AND d.indisprimary AND a.attnum = ANY (d.indkey)
                        where c.relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)
                          AND c.relname = %s
                          AND a.attnum > 0
                          AND NOT a.attisdropped
                        ORDER BY a.attnum;
                        """, bindParams, configuration.getSchema(), datasourceRequest.getTable());
                break;
            case kingbase:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Kingbase.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                sql = bindQuery("""
                        SELECT a.attname     AS ColumnName,
                               t.typname,
                               b.description AS ColumnDescription,
                               CASE
                                   WHEN d.indisprimary THEN 1
                                   ELSE 0
                                   END,
                               CASE
                                   WHEN pg_get_expr(ad.adbin, ad.adrelid) LIKE 'nextval%%' THEN 1
                        """ + (datasourceRequest.getDsVersion() > 9 ? """
                                   WHEN a.attidentity = 'd' THEN 1
                                   WHEN a.attidentity = 'a' THEN 1
                        """ : "") + """
                                   ELSE 0
                                   END
                        FROM pg_class c
                                 JOIN pg_attribute a ON a.attrelid = c.oid
                                 LEFT JOIN pg_attrdef ad ON a.attrelid = ad.adrelid AND a.attnum = ad.adnum
                                 LEFT JOIN pg_description b ON a.attrelid = b.objoid AND a.attnum = b.objsubid
                                 JOIN pg_type t ON a.atttypid = t.oid
                                 LEFT JOIN pg_index d ON d.indrelid = a.attrelid AND d.indisprimary AND a.attnum = ANY (d.indkey)
                        where c.relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)
                          AND c.relname = %s
                          AND a.attnum > 0
                          AND NOT a.attisdropped
                        ORDER BY a.attnum;
                        """, bindParams, configuration.getSchema(), datasourceRequest.getTable());
                break;
            case redshift:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Redshift.class);
                sql = bindQuery("""
                        SELECT a.attname AS ColumnName,
                               t.typname,
                               b.description AS ColumnDescription,
                               0, 0
                        FROM pg_class c
                                 JOIN pg_namespace n ON n.oid = c.relnamespace
                                 JOIN pg_attribute a ON a.attrelid = c.oid
                                 LEFT JOIN pg_description b ON a.attrelid = b.objoid AND a.attnum = b.objsubid
                                 JOIN pg_type t ON a.atttypid = t.oid
                        WHERE n.nspname = %s
                          AND c.relname = %s
                          AND a.attnum > 0
                          AND NOT a.attisdropped
                        ORDER BY a.attnum
                        """, bindParams, configuration.getSchema(), datasourceRequest.getTable());
                break;
            case ck:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), CK.class);

                if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
                    database = configuration.getDataBase();
                } else {
                    Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:clickhouse://(.*):(\\d+)/(.*)");
                    Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                    matcher.find();
                    String[] databasePrams = matcher.group(3).split("\\?");
                    database = databasePrams[0];
                }
                sql = bindQuery(" SELECT\n" + "    name,\n" + "    type,\n" + "    comment,\n" + "    0, 0\n" + "FROM\n" + "    system.columns\n" + "WHERE\n" + "    database = %s  \n" + "    AND table = %s ", bindParams, database, datasourceRequest.getTable());
                break;
            case impala:
                sql = "DESCRIBE " + quoteName(datasourceRequest.getTable(), '`');
                break;
            case h2:
                sql = bindQuery("SELECT COLUMN_NAME, DATA_TYPE, REMARKS, 0, 0 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = CURRENT_SCHEMA AND TABLE_NAME = %s ORDER BY ORDINAL_POSITION", bindParams, datasourceRequest.getTable());
                break;
            default:
                break;
        }

        return new QueryAndParams(sql, bindParams);
    }

    private List<QueryAndParams> getTablesSql(DatasourceRequest datasourceRequest) throws DEException {
        List<QueryAndParams> tableSqls = new ArrayList<>();
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(datasourceRequest.getDatasource().getType());
        DatasourceConfiguration configuration = null;
        String database = "";
        switch (datasourceType) {
            case StarRocks:
            case doris:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Mysql.class);
                database = resolveDatabase(configuration);
                if (database.contains(".")) {
                    tableSqls.add(new QueryAndParams("show tables", List.of()));
                } else {
                    List<String> bindParams = new ArrayList<>();
                    String sql = bindQuery("SELECT TABLE_NAME,TABLE_COMMENT FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = %s", bindParams, database);
                    tableSqls.add(new QueryAndParams(sql, bindParams));
                }
                break;
            case mongo:
                tableSqls.add(new QueryAndParams("show tables", List.of()));
                break;
            case mysql:
            case mariadb:
            case TiDB:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Mysql.class);
                database = resolveDatabase(configuration);
                List<String> mysqlParams = new ArrayList<>();
                String mysqlSql = bindQuery("SELECT TABLE_NAME,TABLE_COMMENT FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = %s", mysqlParams, database);
                tableSqls.add(new QueryAndParams(mysqlSql, mysqlParams));
                break;
            case oracle:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Oracle.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> oracleParams1 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("select table_name, comments, owner from all_tab_comments where owner=%s AND table_type = 'TABLE'", oracleParams1, configuration.getSchema()), oracleParams1));
                List<String> oracleParams2 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("select table_name, comments, owner from all_tab_comments where owner=%s AND table_type = 'VIEW'", oracleParams2, configuration.getSchema()), oracleParams2));
                List<String> oracleParams3 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT m.mview_name, c.comments FROM ALL_MVIEWS m LEFT JOIN ALL_TAB_COMMENTS c ON m.owner = c.owner AND m.mview_name = c.table_name AND c.table_type = 'MATERIALIZED VIEW' WHERE m.OWNER = %s", oracleParams3, configuration.getSchema()), oracleParams3));
                break;
            case db2:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Db2.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> db2Params = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("select TABNAME, REMARKS from syscat.tables WHERE TABSCHEMA =%s AND \"TYPE\" = 'T'", db2Params, configuration.getSchema()), db2Params));
                break;
            case sqlServer:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Sqlserver.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> sqlServerParams1 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT t.name AS TableName, ep.value AS TableDescription FROM sys.tables t LEFT OUTER JOIN sys.schemas sc ON sc.schema_id = t.schema_id LEFT OUTER JOIN sys.extended_properties ep ON t.object_id = ep.major_id AND ep.minor_id = 0 AND ep.class = 1 AND ep.name = 'MS_Description' where sc.name = %s", sqlServerParams1, configuration.getSchema()), sqlServerParams1));
                List<String> sqlServerParams2 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT t.name AS TableName, ep.value AS TableDescription FROM sys.views t LEFT OUTER JOIN sys.schemas sc ON sc.schema_id = t.schema_id LEFT OUTER JOIN sys.extended_properties ep ON t.object_id = ep.major_id AND ep.minor_id = 0 AND ep.class = 1 AND ep.name = 'MS_Description' where sc.name = %s", sqlServerParams2, configuration.getSchema()), sqlServerParams2));
                break;
            case pg:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Pg.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> pgParams1 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT relname AS TableName, obj_description(relfilenode::regclass, 'pg_class') AS TableDescription FROM pg_class WHERE relkind in ('r','p', 'f') AND relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)", pgParams1, configuration.getSchema()), pgParams1));
                List<String> pgParams2 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'v' AND n.nspname = %s", pgParams2, configuration.getSchema()), pgParams2));
                List<String> pgParams3 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS materialized_view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'm' and n.nspname = %s", pgParams3, configuration.getSchema()), pgParams3));
                break;
            case gaussdb:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), GaussDB.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> gaussdbParams1 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT relname AS TableName, obj_description(relfilenode::regclass, 'pg_class') AS TableDescription FROM pg_class WHERE relkind in ('r','p', 'f') AND relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)", gaussdbParams1, configuration.getSchema()), gaussdbParams1));
                List<String> gaussdbParams2 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'v' AND n.nspname = %s", gaussdbParams2, configuration.getSchema()), gaussdbParams2));
                List<String> gaussdbParams3 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS materialized_view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'm' and n.nspname = %s", gaussdbParams3, configuration.getSchema()), gaussdbParams3));
                break;
            case kingbase:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Kingbase.class);
                if (StringUtils.isEmpty(configuration.getSchema())) {
                    DEException.throwException(Translator.get("i18n_schema_is_empty"));
                }
                List<String> kingbaseParams1 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT relname AS TableName, obj_description(relfilenode::regclass, 'pg_class') AS TableDescription FROM pg_class WHERE relkind in ('r','p', 'f') AND relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)", kingbaseParams1, configuration.getSchema()), kingbaseParams1));
                List<String> kingbaseParams2 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'v' AND n.nspname = %s", kingbaseParams2, configuration.getSchema()), kingbaseParams2));
                List<String> kingbaseParams3 = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT c.relname AS materialized_view_name, COALESCE(d.description, '') AS view_description FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid LEFT JOIN pg_description d ON c.oid = d.objoid WHERE c.relkind = 'm' and n.nspname = %s", kingbaseParams3, configuration.getSchema()), kingbaseParams3));
                break;
            case redshift:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), CK.class);
                List<String> redshiftParams = new ArrayList<>();
                tableSqls.add(new QueryAndParams(bindQuery("SELECT relname AS TableName, obj_description(relfilenode::regclass, 'pg_class') AS TableDescription FROM pg_class WHERE relkind in ('r','p', 'f') AND relnamespace = (SELECT oid FROM pg_namespace WHERE nspname = %s)", redshiftParams, configuration.getSchema()), redshiftParams));
                break;
            case ck:
                configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), CK.class);
                if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
                    database = configuration.getDataBase();
                } else {
                    Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:clickhouse://(.*):(\\d+)/(.*)");
                    Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
                    matcher.find();
                    String[] databasePrams = matcher.group(3).split("\\?");
                    database = databasePrams[0];
                }
                List<String> ckParams = new ArrayList<>();
                if (datasourceRequest.getDsVersion() < 22) {
                    tableSqls.add(new QueryAndParams(bindQuery("SELECT name, name FROM system.tables where database=%s", ckParams, database), ckParams));
                } else {
                    tableSqls.add(new QueryAndParams(bindQuery("SELECT name, comment FROM system.tables where database=%s", ckParams, database), ckParams));
                }
                break;
            default:
                tableSqls.add(new QueryAndParams("show tables", List.of()));
        }
        return tableSqls;

    }

    private String resolveDatabase(DatasourceConfiguration configuration) {
        if (StringUtils.isEmpty(configuration.getUrlType()) || configuration.getUrlType().equalsIgnoreCase("hostName")) {
            return configuration.getDataBase();
        }
        Pattern WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mysql://(.*):(\\d+)/(.*)");
        if (configuration.getJdbcUrl().startsWith("jdbc:mariadb")) {
            WITH_SQL_FRAGMENT = Pattern.compile("jdbc:mariadb://(.*):(\\d+)/(.*)");
        }
        Matcher matcher = WITH_SQL_FRAGMENT.matcher(configuration.getJdbcUrl());
        matcher.find();
        String[] databasePrams = matcher.group(3).split("\\?");
        return databasePrams[0];
    }

    private String resolveDb2Username(Db2 db2) {
        String username = db2.getUsername();
        if (StringUtils.isEmpty(username)
                && StringUtils.isNotEmpty(db2.getUrlType())
                && db2.getUrlType().equalsIgnoreCase("jdbcUrl")) {
            String[] params = db2.getJdbcUrl().split(";");
            for (String param : params) {
                if (param.toLowerCase(Locale.ROOT).startsWith("user=")) {
                    username = param.substring(param.indexOf("=") + 1);
                    break;
                }
            }
        }
        return StringUtils.upperCase(username);
    }

    private String getSchemaSql(DatasourceDTO datasource) throws DEException {
        DatasourceConfiguration.DatasourceType datasourceType = DatasourceConfiguration.DatasourceType.valueOf(datasource.getType());
        switch (datasourceType) {
            case oracle:
                return "select * from all_users";
            case sqlServer:
                return "select name from sys.schemas;";
            case db2:
                return "select SCHEMANAME from syscat.SCHEMATA WHERE \"DEFINER\" = ?";
            case pg:
                return "SELECT nspname FROM pg_namespace;";
            case kingbase:
                return "SELECT nspname FROM pg_namespace;";
            case gaussdb:
                return "SELECT nspname FROM pg_namespace;";
            case redshift:
                return "SELECT nspname FROM pg_namespace;";
            default:
                return "show tables;";
        }
    }

    public Statement getStatement(Connection connection, int queryTimeout) {
        if (connection == null) {
            DEException.throwException("Failed to get connection!");
        }
        Statement stat = null;
        try {
            stat = connection.createStatement();
            stat.setQueryTimeout(queryTimeout);
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return stat;
    }

    public Statement getPreparedStatement(Connection connection, int queryTimeout, String sql, List<TableFieldWithValue> values) throws Exception {
        return getPreparedStatement(connection, queryTimeout, sql, values, null, null);
    }

    public Statement getPreparedStatement(Connection connection, int queryTimeout, String sql, List<TableFieldWithValue> values, String autoIncrementPkName, DatasourceConfiguration datasourceConfiguration) throws Exception {
        if (connection == null) {
            throw new Exception("Failed to get connection!");
        }
        return getPreparedStatement(connection, queryTimeout, sql, values, autoIncrementPkName);
    }

    // Previews defer the timeout to previewTimeout so a driver setup error stays distinct from a SQL error.
    private Statement getPreparedStatement(Connection connection, Integer queryTimeout, String sql, List<TableFieldWithValue> values, String autoIncrementPkName) throws SQLException {
        if (CollectionUtils.isNotEmpty(values)) {
            PreparedStatement stat = null;
            String pkName = autoIncrementPkName;
            try {
                if (StringUtils.isNotBlank(autoIncrementPkName)) {
                    String[] generatedColumns = {pkName};
                    stat = connection.prepareStatement(sql, generatedColumns);
                } else {
                    stat = connection.prepareStatement(sql);
                }
                if (queryTimeout != null) stat.setQueryTimeout(queryTimeout);
            } catch (Exception e) {
                if (queryTimeout == null) throw e;
                DEException.throwException(e);
            }
            return stat;
        }
        if (queryTimeout != null) return getStatement(connection, queryTimeout);
        try {
            return connection.createStatement();
        } catch (SQLException | RuntimeException failure) {
            throw new StatementSetupFailure(failure);
        }
    }

    private volatile Connection connection = null;

    public void initConnectionPool() {
        LogUtil.info("Begin to init datasource pool...");
        // 即使当前只有插件数据源，也要建立 Calcite 上下文，供后续新增内置数据源使用。
        take();
        List<CoreDatasource> coreDatasources = coreDatasourceRepository.findAll().stream().filter(coreDatasource -> !Arrays.asList("folder", "API", "Excel", "ExcelRemote").contains(coreDatasource.getType())).collect(Collectors.toList());
        CoreDatasource engine = engineConfigManage.deEngine();

        // 第一阶段：先同步初始化引擎连接池，保证其他数据源初始化时引擎已就绪。
        if (engine != null && ProviderFactory.isCalciteDatasource(engine.getType())) {
            DatasourceSchemaDTO engineSchema = toSchema(engine);
            try {
                initEngineSchema(engineSchema);
            } catch (Exception e) {
                LogUtil.error("Fail to init engine connection: " + e.getMessage(), e);
            }
        }

        // 第二阶段：其余内置 Calcite 数据源异步建池，不阻塞启动完成。
        for (CoreDatasource coreDatasource : coreDatasources) {
            // 插件 Provider 依赖请求许可上下文，启动线程只初始化内置 Calcite 数据源。
            if (!ProviderFactory.isCalciteDatasource(coreDatasource.getType())) {
                continue;
            }
            DatasourceSchemaDTO datasourceSchemaDTO = toSchema(coreDatasource);
            Map<Long, DatasourceSchemaDTO> dsMap = new HashMap<>();
            dsMap.put(datasourceSchemaDTO.getId(), datasourceSchemaDTO);
            commonThreadPool.addTask(() -> {
                try {
                    connection = initConnection(dsMap);
                } catch (Exception ignore) {
                }
            });
        }
        LogUtil.info("dsMap size..." + coreDatasources.size());

    }

    private DatasourceSchemaDTO toSchema(CoreDatasource coreDatasource) {
        DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
        BeanUtils.copyBean(datasourceSchemaDTO, coreDatasource);
        datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
        return datasourceSchemaDTO;
    }

    private void initEngineSchema(DatasourceSchemaDTO datasourceSchemaDTO) throws Exception {
        CalciteConnection calciteConnection = take().unwrap(CalciteConnection.class);
        buildSchema(datasourceSchemaDTO, calciteConnection.getRootSchema());
    }

    public void update(DatasourceDTO datasourceDTO) throws Exception {
        DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
        BeanUtils.copyBean(datasourceSchemaDTO, datasourceDTO);
        datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
        CalciteConnection calciteConnection = take().unwrap(CalciteConnection.class);
        buildSchema(datasourceSchemaDTO, calciteConnection.getRootSchema());
    }

    /** Register a new alias and return a cleanup action bound to this exact pool. */
    public Runnable registerForCreate(DatasourceDTO datasource) throws Exception {
        Long id = Objects.requireNonNull(datasource.getId());
        String alias = String.format(SQLConstants.SCHEMA, id);
        var ds = new DatasourceSchemaDTO();
        BeanUtils.copyBean(ds, datasource);
        ds.setSchemaAlias(alias);
        var root = take().unwrap(CalciteConnection.class).getRootSchema();
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asWriteLock());
            if (registeredSchema(root, alias) != null || Provider.getSessions().containsKey(id)
                    || Provider.getLPorts().containsKey(id)) {
                throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
            JdbcSchema created;
            try {
                created = replaceSchema(ds, root);
            } catch (Exception | Error failure) {
                releaseCreatedTunnel(id, Provider.getSessions().get(id), Provider.getLPorts().get(id));
                throw failure;
            }
            var session = Provider.getSessions().get(id);
            var port = Provider.getLPorts().get(id);
            return () -> {
                try (var cleanup = new SchemaAccess()) {
                    cleanup.acquire(sourceLock(alias).asWriteLock());
                    var current = registeredSchema(root, alias);
                    if (current == null || current.unwrap(JdbcSchema.class) != created) return;
                    closeRegisteredPool(root, alias);
                    unregisterSchema(root, alias);
                    releaseCreatedTunnel(id, session, port);
                } catch (SQLException ex) {
                    throw new IllegalStateException("Failed to release the created datasource pool", ex);
                }
            };
        }
    }

    private void releaseCreatedTunnel(Long id, Session session, Integer port) {
        if (Provider.getSessions().get(id) != session) return;
        if (session != null && Provider.getSessions().remove(id, session)) session.disconnect();
        if (port != null) Provider.getLPorts().remove(id, port);
    }

    public void updateDsPoolAfterCheckStatus(DatasourceDTO datasourceDTO) throws DEException {
        DatasourceSchemaDTO datasourceSchemaDTO = new DatasourceSchemaDTO();
        BeanUtils.copyBean(datasourceSchemaDTO, datasourceDTO);
        datasourceSchemaDTO.setSchemaAlias(String.format(SQLConstants.SCHEMA, datasourceSchemaDTO.getId()));
        String alias = datasourceSchemaDTO.getSchemaAlias();
        try (var access = new SchemaAccess()) {
            SchemaPlus root = take().unwrap(CalciteConnection.class).getRootSchema();
            var configuration = JsonUtil.parseObject(datasourceDTO.getConfiguration(), DatasourceConfiguration.class);
            if (!configuration.isUseSSH() && registeredSchema(root, alias) != null) {
                return;
            }
            access.acquire(sourceLock(alias).asWriteLock());
            if (registeredSchema(root, alias) == null) {
                replaceSchema(datasourceSchemaDTO, root);
            }
            if (configuration.isUseSSH()) {
                var session = Provider.getSessions().remove(datasourceDTO.getId());
                if (session != null) session.disconnect();
                startSshSession(configuration, null, datasourceDTO.getId());
            }
        } catch (Exception e) {
            DEException.throwException(e.getMessage());
        }
    }

    public void delete(CoreDatasource datasource) throws DEException {
        String alias = String.format(SQLConstants.SCHEMA, datasource.getId());
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asWriteLock());
            if (connection != null) {
                var root = connection.unwrap(CalciteConnection.class).getRootSchema();
                closeRegisteredPool(root, alias);
                unregisterSchema(root, alias);
            }
            Provider.getLPorts().remove(datasource.getId());
            var session = Provider.getSessions().remove(datasource.getId());
            if (session != null) session.disconnect();
        } catch (Exception e) {
            DEException.throwException(e.getMessage());
        }
    }

    public Connection take() {
        if (connection == null) { // 第一次检查，无需锁
            synchronized (schemaMonitor) { // 与共享 schema 使用同一个稳定锁
                if (connection == null) { // 第二次检查，需要锁
                    connection = getCalciteConnection();
                }
            }
        }
        return connection;
    }

    @Override
    public ConnectionObj getWriteConnection(DatasourceDTO datasource) throws Exception {
        ConnectionObj connection = new ConnectionObj();
        connection.setConnection(getConnectionFromPool(datasource.getId()));
        return connection;
    }

    /** Repair a missing or stale engine pool only from the current persisted creation snapshot. */
    public javax.sql.DataSource captureCreationEngineDataSource(DatasourceDTO expected) throws Exception {
        String alias = String.format(SQLConstants.SCHEMA, expected.getId());
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asWriteLock());
            var configured = engineConfigManage.info();
            if (!Objects.equals(expected.getId(), configured.getId())
                    || !Objects.equals(expected.getType(), configured.getType())
                    || !Objects.equals(expected.getConfiguration(), configured.getConfiguration())) {
                throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
            var root = take().unwrap(CalciteConnection.class).getRootSchema();
            var source = registeredSchema(root, alias);
            if (source != null && source.unwrap(JdbcSchema.class).getDataSource() instanceof RegisteredPool pool
                    && pool.matches(expected)) {
                return pool;
            }
            var ds = new DatasourceSchemaDTO();
            BeanUtils.copyBean(ds, expected);
            ds.setSchemaAlias(alias);
            // A previous tunnel belongs to the old pool configuration as well.
            releaseCreatedTunnel(expected.getId(), Provider.getSessions().get(expected.getId()),
                    Provider.getLPorts().get(expected.getId()));
            try {
                return replaceSchema(ds, root).getDataSource();
            } catch (Exception | Error failure) {
                releaseCreatedTunnel(expected.getId(), Provider.getSessions().get(expected.getId()),
                        Provider.getLPorts().get(expected.getId()));
                throw failure;
            }
        }
    }

    /** Pin the exact registered pool; callers holding an old snapshot must not silently switch engines. */
    public javax.sql.DataSource captureEngineDataSource(DatasourceDTO expected) throws SQLException {
        String alias = String.format(SQLConstants.SCHEMA, expected.getId());
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asReadLock());
            var source = registeredSchema(take().unwrap(CalciteConnection.class).getRootSchema(), alias);
            if (source != null && source.unwrap(JdbcSchema.class).getDataSource() instanceof RegisteredPool pool
                    && pool.matches(expected)) {
                return pool;
            }
            throw DEException.of(io.dataease.exception.ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
    }

    private BasicDataSource registeredPool(String alias) throws SQLException {
        var root = take().unwrap(CalciteConnection.class).getRootSchema();
        var source = registeredSchema(root, alias);
        if (source == null) {
            throw DEException.getException(Translator.get("i18n_check_datasource_connection"));
        }
        return (BasicDataSource) source.unwrap(JdbcSchema.class).getDataSource();
    }

    BasicDataSource exportPool(Long dsId) throws SQLException {
        String alias = String.format(SQLConstants.SCHEMA, dsId);
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asReadLock());
            return registeredPool(alias);
        }
    }

    public Connection getConnectionFromPool(Long dsId) {
        String alias = String.format(SQLConstants.SCHEMA, dsId);
        try (var access = new SchemaAccess()) {
            access.acquire(sourceLock(alias).asReadLock());
            var pool = registeredPool(alias);
            pool.setMaxWaitMillis(5 * 1000);
            return pool.getConnection();
        } catch (Exception e) {
            throw new DEException(io.dataease.result.ResultCode.SYSTEM_INNER_ERROR.code(),
                    Translator.get("i18n_invalid_connection") + e.getMessage()).causedBy(e);
        }
    }

    public void execDDL(DatasourceRequest datasourceRequest) throws Exception {
        DatasourceConfiguration configuration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), DatasourceConfiguration.class);
        int queryTimeout = configuration.getQueryTimeout();
        DatasourceDTO datasource = new DatasourceDTO();
        BeanUtils.copyBean(datasource, datasourceRequest.getDatasource());
        try (Connection connection = getConnectionFromPool(datasource.getId()); Statement stat = getStatement(connection, queryTimeout)) {
            PreparedStatement preparedStatement = connection.prepareStatement(datasourceRequest.getQuery());
            preparedStatement.setQueryTimeout(queryTimeout);
            Boolean result = preparedStatement.execute();
        } catch (Exception e) {
            throw e;
        }
    }
}
