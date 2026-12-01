package io.dataease.resource;

import io.dataease.resource.move.ResourceMoveGuard;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

@Service
public class DatabaseResourceMoveGuard implements ResourceMoveGuard {
    private final JdbcTemplate jdbc;

    private final class LockState implements TransactionSynchronization {
        private boolean changed;

        private DatabaseResourceMoveGuard owner() {
            return DatabaseResourceMoveGuard.this;
        }
    }

    public DatabaseResourceMoveGuard(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Resource coordination requires an active transaction");
        }
    }

    private LockState state() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return null;
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            if (synchronization instanceof DatabaseResourceMoveGuard.LockState locked && locked.owner() == this) {
                return locked;
            }
        }
        return null;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock() {
        requireTransaction();
        if (state() != null) return;
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            boolean sqlServer = connection.getMetaData().getDatabaseProductName().contains("Microsoft SQL Server");
            String sql = sqlServer
                    ? "select revision from core_resource_move_guard with (updlock, holdlock) where id = 1"
                    : "select revision from core_resource_move_guard where id = 1 for update";
            try (var statement = connection.prepareStatement(sql); var row = statement.executeQuery()) {
                if (!row.next()) throw new IllegalStateException("Resource move guard is not initialized");
            }
            return null;
        });
        TransactionSynchronizationManager.registerSynchronization(new LockState());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markChanged() {
        requireTransaction();
        LockState locked = state();
        if (locked == null) throw new IllegalStateException("Resource changes require the coordination lock");
        if (locked.changed) return;
        if (jdbc.update("update core_resource_move_guard set revision = revision + 1 where id = 1") != 1) {
            throw new IllegalStateException("Resource move guard is not initialized");
        }
        locked.changed = true;
    }

    @Override
    public boolean held() {
        return TransactionSynchronizationManager.isActualTransactionActive() && state() != null;
    }

    @Override
    public long version() {
        return Objects.requireNonNull(jdbc.queryForObject("select revision from core_resource_move_guard where id = 1", Long.class));
    }
}
