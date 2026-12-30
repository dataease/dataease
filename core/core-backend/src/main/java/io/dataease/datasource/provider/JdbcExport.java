package io.dataease.datasource.provider;

import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import lombok.extern.slf4j.Slf4j;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/** Driver-specific cursor settings for a single, dedicated export connection. */
@Slf4j
public enum JdbcExport {
    MARIADB(2048, false, "mariadb"),
    POSTGRES(8192, true, "postgresql"),
    KINGBASE(2048, true, "kingbase"),
    GAUSSDB(2048, true, "gaussdb"),
    ORACLE(32768, false, "oracle"),
    SQL_SERVER(2048, false, "sql server"),
    CLICKHOUSE(2048, false, "clickhouse");

    private final int fetchSize;
    private final boolean transaction;
    private final String driverName;

    JdbcExport(int fetchSize, boolean transaction, String driverName) {
        this.fetchSize = fetchSize;
        this.transaction = transaction;
        this.driverName = driverName;
    }

    public static JdbcExport candidate(Map<Long, DatasourceSchemaDTO> sources) {
        if (sources == null || sources.size() != 1) {
            return null;
        }
        String type = sources.values().iterator().next().getType();
        return switch (type) {
            case "mysql", "mariadb", "TiDB", "doris", "StarRocks" -> MARIADB;
            case "pg" -> POSTGRES;
            case "kingbase" -> KINGBASE;
            case "gaussdb" -> GAUSSDB;
            case "oracle" -> ORACLE;
            case "sqlServer" -> SQL_SERVER;
            case "ck" -> CLICKHOUSE;
            case null, default -> null;
        };
    }

    boolean supportsDriver(String driver) {
        String name = driver == null ? "" : driver.toLowerCase(Locale.ROOT);
        return name.contains(driverName) && (this != SQL_SERVER || name.contains("microsoft"));
    }

    private static final Pattern BUFFERED = Pattern.compile(
            "(?i)(?:^|[?;&])\\s*(?:preferQueryMode\\s*=\\s*(?:simple|extendedForPrepared)|responseBuffering\\s*=\\s*\\{?full)\\b");

    boolean supports(DatasourceConfiguration configuration) {
        return !BUFFERED.matcher(String.valueOf(configuration.getJdbcUrl())).find()
                && !BUFFERED.matcher(String.valueOf(configuration.getExtraParams())).find();
    }

    public record Plan(DatasourceRequest request, long limit) {
    }

    public interface Cursor {
        String[] next() throws Exception;
    }

    public interface Reader {
        void read(Cursor cursor, long limit) throws Exception;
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

    boolean read(Connection connection, Plan plan, StatementFactory factory, Query query,
                 ResultReader result, Reader reader, BooleanSupplier cancelled) throws Exception {
        if (plan.limit() < 0) {
            throw new SQLException("Negative export row limit");
        }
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
            } catch (SQLFeatureNotSupportedException unsupported) {
                return false;
            }
            // From here on the cursor is the only source of rows. Never replay a failed query.
            log.info("Excel export driver={} fetchSize={} limit={}", this, fetchSize, plan.limit());
            try (var watch = new Watch(connection, statement, cancelled, timeout);
                 ResultSet rows = query.execute(statement, plan.request())) {
                try {
                    watch.fetched();
                    Cursor cursor = result.cursor(rows);
                    reader.read(() -> {
                        watch.fetching();
                        String[] row = cursor.next();
                        watch.fetched();
                        return row;
                    }, plan.limit());
                } catch (Exception | Error failure) {
                    // MariaDB drains unread packets in ResultSet.close(), even after cancel().
                    // Discard this dedicated connection before the result set starts closing.
                    if (this == MARIADB) {
                        watch.discard();
                    } else {
                        watch.cancel();
                    }
                    throw failure;
                }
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

    private static boolean abort(Connection connection) {
        try {
            connection.abort(Runnable::run);
            return true;
        } catch (SQLException | RuntimeException e) {
            log.warn("Could not abort export connection", e);
            return false;
        }
    }

    // Some drivers do not apply queryTimeout or Statement.cancel to later cursor fetches.
    // Only time JDBC waits, never time spent writing or compressing the workbook.
    private static final class Watch implements AutoCloseable {
        private final Thread watcher;
        private final Connection connection;
        private final Statement statement;
        private boolean discarded;
        private volatile Thread canceller;
        private volatile boolean timedOut;
        private volatile boolean stopped;
        private volatile long fetchingSince = System.nanoTime();

        Watch(Connection connection, Statement statement, BooleanSupplier cancelled, int seconds) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            this.connection = connection;
            this.statement = statement;
            long timeout = TimeUnit.SECONDS.toNanos(seconds);
            watcher = Thread.startVirtualThread(() -> {
                try {
                    while (canceller == null && !cancelled.getAsBoolean()) {
                        long start = fetchingSince;
                        if (timeout > 0 && start != 0 && System.nanoTime() - start >= timeout) {
                            timedOut = true;
                            break;
                        }
                        Thread.sleep(100);
                    }
                    stopped = true;
                    cancel();
                    Thread.sleep(1000);
                    discard();
                } catch (InterruptedException finished) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        synchronized boolean discard() {
            if (!discarded) {
                discarded = abort(connection);
            }
            return discarded;
        }

        // cancel() can itself block. Keep the watchdog free to abort a stuck driver.
        synchronized void cancel() {
            if (canceller == null && !discarded) {
                canceller = Thread.startVirtualThread(() -> {
                    try {
                        statement.cancel();
                    } catch (SQLException | RuntimeException e) {
                        log.warn("Could not cancel export statement", e);
                    }
                });
            }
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
            if (canceller != null) {
                try {
                    canceller.join(1000);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
                if (canceller.isAlive() && !discard()) {
                    // Drivers without abort support must finish cancel before the pool can reuse the connection.
                    while (canceller.isAlive()) {
                        try {
                            canceller.join();
                        } catch (InterruptedException e) {
                            interrupted = true;
                        }
                    }
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
            check();
        }
    }
}
