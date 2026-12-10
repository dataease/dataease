package io.dataease.resource;

import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.resource.move.ResourcePermissionRead;
import io.dataease.resource.move.ResourcePermissionScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

@Service
public class ConsistentResourcePermissionRead implements ResourcePermissionRead {
    private final TransactionTemplate reads;

    // Keep the constructor contract for callers compiled against the resource-move SDK.
    public ConsistentResourcePermissionRead(PlatformTransactionManager transactions, ResourceMoveGuard guard, JdbcTemplate jdbc) {
        reads = new TransactionTemplate(transactions);
        reads.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        reads.setReadOnly(true);
    }

    @Override
    public <T> T consistent(Supplier<T> decision) {
        if (ResourcePermissionScope.active()) return decision.get();
        // Ordinary authorization joins its caller's transaction. Isolation differences and
        // unrelated resource changes must not turn a normal operation into a save conflict.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return ResourcePermissionScope.fresh(decision);
        }
        return reads.execute(status -> ResourcePermissionScope.fresh(decision));
    }

    @Override
    public <T> T replayable(Supplier<T> decision) {
        // Retained for SDK compatibility; ordinary authorization is evaluated only once.
        return consistent(decision);
    }
}
