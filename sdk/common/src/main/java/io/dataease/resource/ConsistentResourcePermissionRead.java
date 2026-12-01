package io.dataease.resource;

import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.resource.move.ResourcePermissionRead;
import io.dataease.resource.move.ResourcePermissionScope;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.util.function.Supplier;

@Service
public class ConsistentResourcePermissionRead implements ResourcePermissionRead {
    private final TransactionTemplate reads;
    private final ResourceMoveGuard guard;
    private final JdbcTemplate jdbc;

    public ConsistentResourcePermissionRead(PlatformTransactionManager transactions, ResourceMoveGuard guard, JdbcTemplate jdbc) {
        this.guard = guard;
        this.jdbc = jdbc;
        reads = new TransactionTemplate(transactions);
        reads.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        reads.setReadOnly(true);
    }

    @Override
    public <T> T consistent(Supplier<T> decision) {
        return evaluate(decision, false);
    }

    @Override
    public <T> T replayable(Supplier<T> decision) {
        return evaluate(decision, true);
    }

    private <T> T evaluate(Supplier<T> decision, boolean replayable) {
        if (ResourcePermissionScope.active()) return decision.get();
        if (guard.held()) return ResourcePermissionScope.fresh(decision);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            Integer isolation = jdbc.execute((ConnectionCallback<Integer>) Connection::getTransactionIsolation);
            if (isolation == null || isolation != Connection.TRANSACTION_READ_COMMITTED) throw conflict();
            return checked(decision).valueIfStable();
        }
        var attempt = readTransaction(decision);
        if (replayable && !attempt.stable()) {
            attempt = readTransaction(decision);
        }
        return attempt.valueIfStable();
    }

    private <T> Attempt<T> readTransaction(Supplier<T> decision) {
        return reads.execute(status -> {
            var attempt = checked(decision);
            if (!attempt.stable()) status.setRollbackOnly();
            return attempt;
        });
    }

    private <T> Attempt<T> checked(Supplier<T> decision) {
        long before = guard.version();
        T result = ResourcePermissionScope.fresh(decision);
        return guard.version() == before ? new Attempt<>(true, result) : new Attempt<>(false, null);
    }

    private record Attempt<T>(boolean stable, T value) {
        T valueIfStable() {
            if (!stable) throw conflict();
            return value;
        }
    }

    private static DEException conflict() {
        return DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
    }
}
