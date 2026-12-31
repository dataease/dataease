package io.dataease.ai.scene.sql;

import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import org.apache.commons.dbcp2.BasicDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;

/** One optional read. No servlet state, application transactions, provider reconfiguration or model SQL. */
final class DatasetSqlSampleReader {
    record Profile(String json, boolean cached) {}

    private final DatasetSqlSample sample;
    private final long stop;
    private volatile Statement current;
    private volatile boolean cancelled;

    DatasetSqlSampleReader(DatasetSqlSample sample, long stop) {
        this.sample = sample;
        this.stop = stop;
    }

    boolean expired() {
        return cancelled || Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= stop;
    }

    void cancel(Executor executor) {
        cancelled = true;
        if (current == null) return;
        try {
            executor.execute(this::cancelStatement);
        } catch (RejectedExecutionException busy) {
            // Even if all cancellation workers are blocked, no subsequent statement can start.
        }
    }

    private synchronized void cancelStatement() {
        Statement statement = current;
        if (statement != null) {
            try {
                statement.cancel();
            } catch (SQLException | RuntimeException ignored) {
                // May have closed concurrently. All statements also have their own timeout.
            }
        }
    }

    // Some drivers cancel by connection id. Finish that operation before returning the connection to its pool.
    private synchronized void finish() { current = null; }

    Profile read(CalciteProvider provider, DatasourceDTO expected, Supplier<String> cached) throws SQLException {
        if (expired() || !(provider.captureEngineDataSource(expected) instanceof BasicDataSource pool)
                || pool.isClosed() || pool.getNumIdle() < 1 || pool.getMaxTotal() - pool.getNumActive() < 2
                || expired()) return null;
        try (var connection = pool.getConnection()) {
            if (expired() || !connection.getAutoCommit() || !matchesProduct(connection)) return null;
            int networkTimeout = connection.getNetworkTimeout();
            boolean shorten = networkTimeout == 0 || networkTimeout > 1500;
            try {
                if (shorten) connection.setNetworkTimeout(Runnable::run, 1500);
                connection.setAutoCommit(false);
                return query(connection, cached);
            } finally {
                finish();
                try {
                    if (!connection.getAutoCommit()) {
                        connection.rollback();
                        connection.setAutoCommit(true);
                    }
                    if (shorten) connection.setNetworkTimeout(Runnable::run, networkTimeout);
                } catch (SQLException | RuntimeException failure) {
                    pool.invalidateConnection(connection);
                    throw failure;
                }
            }
        }
    }

    private boolean matchesProduct(Connection connection) throws SQLException {
        String product = connection.getMetaData().getDatabaseProductName();
        return switch (sample.engine()) {
            case "pg" -> "PostgreSQL".equalsIgnoreCase(product);
            case "mysql" -> "MySQL".equalsIgnoreCase(product);
            case "mariadb" -> "MariaDB".equalsIgnoreCase(product);
            default -> false;
        };
    }

    private Profile query(Connection connection, Supplier<String> cached) throws SQLException {
        try (var guard = connection.createStatement()) {
            current = guard;
            guard.setQueryTimeout(1);
            if (expired()) return null;
            if (sample.postgres()) {
                guard.execute("SET TRANSACTION READ ONLY");
                if (expired()) return null;
                guard.execute("SET LOCAL statement_timeout = 750");
                if (expired()) return null;
                guard.execute("SET LOCAL search_path = pg_catalog");
            } else {
                guard.execute("START TRANSACTION READ ONLY");
            }
        }
        if (expired()) return null;
        try (var check = connection.prepareStatement(sample.checkSql())) {
            current = check;
            check.setQueryTimeout(1);
            sample.bindCheck(check);
            if (expired()) return null;
            try (var result = check.executeQuery()) {
                if (!result.next() || result.getInt(1) != sample.columns().size()) return null;
            }
        }
        if (expired()) return null;
        // A database grant or row policy can change independently of the DataEase resource revision.
        String previous = cached.get();
        if (previous != null) return new Profile(previous, true);
        try (var aggregate = connection.prepareStatement(sample.aggregateSql())) {
            current = aggregate;
            aggregate.setQueryTimeout(1);
            if (expired()) return null;
            try (var result = aggregate.executeQuery()) {
                String profile = !expired() && result.next() ? sample.summarize(result) : null;
                return profile == null ? null : new Profile(profile, false);
            }
        }
    }
}
