package io.dataease.datasource.provider;

import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import lombok.extern.slf4j.Slf4j;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** Driver-specific cursor settings for a single, dedicated export connection. */
@Slf4j
public enum JdbcExport {
    BATCH(2048, false),
    POSTGRES(8192, true),
    PG_COMPATIBLE(2048, true),
    ORACLE(32768, false);

    private final int fetchSize;
    private final boolean transaction;

    JdbcExport(int fetchSize, boolean transaction) {
        this.fetchSize = fetchSize;
        this.transaction = transaction;
    }

    static JdbcExport mode(String type, String driver) {
        String name = driver == null ? "" : driver.toLowerCase(Locale.ROOT);
        return switch (type) {
            case "mysql", "mariadb", "TiDB", "doris", "StarRocks" -> name.contains("mariadb") ? BATCH : null;
            case "pg" -> name.contains("postgresql") ? POSTGRES : null;
            case "kingbase" -> name.contains("kingbase") ? PG_COMPATIBLE : null;
            case "gaussdb" -> name.contains("gaussdb") ? PG_COMPATIBLE : null;
            case "oracle" -> name.contains("oracle") ? ORACLE : null;
            case "sqlServer" -> name.contains("microsoft") && name.contains("sql server") ? BATCH : null;
            case "ck" -> name.contains("clickhouse") ? BATCH : null;
            default -> null;
        };
    }

    private static final Pattern BUFFERED = Pattern.compile(
            "(?i)(?:^|[?;&])\\s*(?:preferQueryMode\\s*=\\s*(?:simple|extendedForPrepared)|responseBuffering\\s*=\\s*\\{?full)\\b");

    boolean supports(DatasourceConfiguration configuration) {
        return !BUFFERED.matcher(String.valueOf(configuration.getJdbcUrl())).find()
                && !BUFFERED.matcher(String.valueOf(configuration.getExtraParams())).find();
    }

    public record Plan(DatasourceRequest request, String countSql, long limit) {
    }

    public interface Cursor {
        String[] next() throws Exception;
    }

    public interface Reader {
        void read(Cursor cursor, long total) throws Exception;
    }

    interface StatementFactory {
        Statement open(DatasourceRequest request) throws Exception;
    }

    interface Query {
        ResultSet execute(Statement statement, DatasourceRequest request) throws Exception;
    }

    interface ResultReader {
        Cursor cursor(ResultSet rows) throws Exception;
    }

    boolean read(Connection connection, Plan plan, DatasourceRequest count, StatementFactory factory, Query query,
                 ResultReader result, Reader reader, BooleanSupplier cancelled) throws Exception {
        boolean changeAutoCommit = transaction && connection.getAutoCommit();
        if (changeAutoCommit) {
            try {
                connection.setAutoCommit(false);
            } catch (SQLException | RuntimeException failure) {
                // The driver may have changed the connection state before reporting the failure.
                abort(connection);
                throw failure;
            }
        }
        try (Statement statement = factory.open(plan.request())) {
            int timeout;
            try {
                if (statement.getResultSetType() != ResultSet.TYPE_FORWARD_ONLY
                        || statement.getResultSetConcurrency() != ResultSet.CONCUR_READ_ONLY
                        || transaction && connection.getHoldability() == ResultSet.HOLD_CURSORS_OVER_COMMIT) {
                    return false;
                }
                statement.setFetchSize(fetchSize);
                timeout = statement.getQueryTimeout();
                if (this == POSTGRES && !preparePostgresSnapshot(connection, changeAutoCommit, timeout)) {
                    return false;
                }
            } catch (SQLFeatureNotSupportedException unsupported) {
                return false;
            }
            // Check cursor support before COUNT. The fallback must not repeat either query.
            long total;
            long start = System.nanoTime();
            try (Statement counter = factory.open(count);
                 var watch = new Watch(connection, counter, cancelled, timeout);
                 ResultSet rows = query.execute(counter, count)) {
                watch.check();
                if (!rows.next()) {
                    throw new SQLException("Missing export row count");
                }
                total = Math.min(rows.getLong(1), plan.limit());
            }
            log.info("Excel export driver={} fetchSize={} countMs={} rows={}", this, fetchSize,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), total);
            try (var watch = new Watch(connection, statement, cancelled, timeout);
                 ResultSet rows = query.execute(statement, plan.request())) {
                watch.fetched();
                Cursor cursor = result.cursor(rows);
                reader.read(() -> {
                    watch.fetching();
                    String[] row = cursor.next();
                    watch.fetched();
                    return row;
                }, total);
            }
            return true;
        } finally {
            if (changeAutoCommit && !connection.isClosed()) {
                try {
                    connection.rollback();
                    connection.setAutoCommit(true);
                } catch (SQLException | RuntimeException restore) {
                    abort(connection);
                    throw restore;
                }
            }
        }
    }

    private static boolean preparePostgresSnapshot(Connection connection, boolean ownsTransaction, int timeout)
            throws SQLException {
        int isolation = connection.getTransactionIsolation();
        if (isolation == Connection.TRANSACTION_REPEATABLE_READ || isolation == Connection.TRANSACTION_SERIALIZABLE) {
            return true;
        }
        boolean perStatement = isolation == Connection.TRANSACTION_READ_COMMITTED
                || isolation == Connection.TRANSACTION_READ_UNCOMMITTED;
        if (!ownsTransaction || !perStatement) {
            return false;
        }
        // COUNT and the cursor need the same snapshot. SET TRANSACTION expires on rollback,
        // so the pooled session keeps its original isolation level.
        try (Statement setup = connection.createStatement()) {
            setup.setQueryTimeout(timeout);
            setup.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");
        }
        return true;
    }

    private static void abort(Connection connection) {
        try {
            connection.abort(Runnable::run);
        } catch (SQLException | RuntimeException e) {
            log.warn("Could not abort export connection", e);
        }
    }

    // Some drivers do not apply queryTimeout or Statement.cancel to later cursor fetches.
    // Only time JDBC waits, never time spent writing or compressing the workbook.
    private static final class Watch implements AutoCloseable {
        private final Thread watcher;
        private volatile boolean timedOut;
        private volatile boolean stopped;
        private volatile long fetchingSince = System.nanoTime();

        Watch(Connection connection, Statement statement, BooleanSupplier cancelled, int seconds) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            long timeout = TimeUnit.SECONDS.toNanos(seconds);
            watcher = Thread.startVirtualThread(() -> {
                try {
                    while (!cancelled.getAsBoolean()) {
                        long start = fetchingSince;
                        if (timeout > 0 && start != 0 && System.nanoTime() - start >= timeout) {
                            timedOut = true;
                            break;
                        }
                        Thread.sleep(100);
                    }
                    stopped = true;
                    try {
                        statement.cancel();
                    } catch (SQLException e) {
                        log.warn("Could not cancel export statement", e);
                    }
                    Thread.sleep(1000);
                    abort(connection);
                } catch (InterruptedException finished) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        void fetching() {
            fetchingSince = System.nanoTime();
        }

        void fetched() throws SQLTimeoutException {
            fetchingSince = 0;
            check();
        }

        void check() throws SQLTimeoutException {
            if (timedOut) {
                throw new SQLTimeoutException("Excel export query timed out");
            }
            if (stopped || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("Excel export stopped");
            }
        }

        @Override
        public void close() throws SQLTimeoutException {
            watcher.interrupt();
            // A late cancellation must never reach the next user of the pooled connection.
            boolean interrupted = false;
            while (watcher.isAlive()) {
                try {
                    watcher.join();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            check();
        }
    }
}
