package io.dataease.ai.scene.sql;

import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import org.apache.commons.dbcp2.BasicDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLInvalidAuthorizationSpecException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;

/** One optional read. No servlet state, application transactions, provider reconfiguration or model SQL. */
final class DatasetSqlSampleReader {
    record Profile(String json, boolean cached) {}
    enum Read {
        COVERAGE(250), PROFILE(900), MATCH(350);

        final int millis;
        Read(int millis) { this.millis = millis; }
    }

    private final DatasetSqlSample sample;
    private final DatasetSqlSample grants;
    private final Read read;
    private final DatasetSqlLiterals literals;
    private final long stop;
    private volatile Statement current;
    private volatile boolean cancelled;
    private volatile boolean denied;

    DatasetSqlSampleReader(DatasetSqlSample grants, long stop, Read read, DatasetSqlLiterals literals, DatasetSqlSample projection) {
        // Matches are delivered with the full profile. Check all its grants, but query only the eligible subset.
        this.grants = grants;
        this.sample = read == Read.MATCH ? Objects.requireNonNull(projection) : grants;
        this.stop = stop;
        this.read = read;
        this.literals = read == Read.MATCH ? Objects.requireNonNull(literals) : null;
    }

    boolean denied() { return denied; }
    boolean matching() { return read == Read.MATCH; }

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
        Connection connection;
        try {
            connection = pool.getConnection();
        } catch (SQLException failure) {
            recordDenial(failure);
            throw failure;
        }
        try (connection) {
            if (expired() || !connection.getAutoCommit() || !matchesProduct(connection)) return null;
            int networkTimeout = connection.getNetworkTimeout();
            boolean shorten = networkTimeout == 0 || networkTimeout > 1500;
            try {
                if (shorten) connection.setNetworkTimeout(Runnable::run, 1500);
                connection.setAutoCommit(false);
                return query(connection, cached);
            } catch (SQLException failure) {
                recordDenial(failure);
                throw failure;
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

    // Detect denial before potentially slow cleanup. Never inspect a message or statement with bound values.
    private void recordDenial(SQLException failure) {
        int inspected = 0;
        for (Throwable cause : failure) {
            if (++inspected > 16) break;
            if (!(cause instanceof SQLException jdbc)) continue;
            String state = jdbc.getSQLState();
            if (jdbc instanceof SQLInvalidAuthorizationSpecException || "42501".equals(state)
                    || state != null && state.startsWith("28")
                    || !sample.postgres() && Set.of(1044, 1045, 1142, 1143, 1370).contains(jdbc.getErrorCode())) {
                denied = true;
                break;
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
                guard.addBatch("SET TRANSACTION READ ONLY");
                guard.addBatch("SET LOCAL statement_timeout = 750");
                guard.addBatch("SET LOCAL search_path = pg_catalog");
                if (expired()) return null;
                int[] results = guard.executeBatch();
                if (results.length != 3) return null;
                for (int result : results) if (result < 0 && result != Statement.SUCCESS_NO_INFO) return null;
            } else {
                guard.execute("START TRANSACTION READ ONLY");
            }
        }
        if (!authorized(connection)) return null;
        // A database grant or row policy can change independently of the DataEase resource revision.
        String previous = literals == null ? cached.get() : null;
        if (previous != null) return new Profile(previous, true);
        if (read == Read.COVERAGE) return null;
        String profile;
        try (var aggregate = connection.prepareStatement(literals == null ? sample.aggregateSql() : literals.sql(sample))) {
            current = aggregate;
            aggregate.setQueryTimeout(1);
            if (literals != null) literals.bind(sample, aggregate);
            if (expired()) return null;
            try (var result = aggregate.executeQuery()) {
                if (expired() || !result.next()) return null;
                profile = literals == null ? sample.summarize(result) : literals.signals(sample, result);
            }
        }
        if (matching() && !authorized(connection)) return null;
        return profile == null ? null : new Profile(profile, false);
    }

    private boolean authorized(Connection connection) throws SQLException {
        if (expired()) return false;
        try (var check = connection.prepareStatement(grants.checkSql())) {
            current = check;
            check.setQueryTimeout(1);
            grants.bindCheck(check);
            if (expired()) return false;
            try (var result = check.executeQuery()) {
                denied = !result.next() || result.getInt(1) != grants.columns().size();
                return !denied && !expired();
            }
        }
    }
}
