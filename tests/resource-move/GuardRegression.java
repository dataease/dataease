package io.dataease.resource;

import io.dataease.exception.DEException;
import io.dataease.resource.move.ResourcePermissionScope;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import io.dataease.exception.ErrorCategory;

/** Two independent connections to an isolated in-memory metadata database. */
public class GuardRegression {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    private static void await(CountDownLatch latch) {
        try {
            check(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    public static void main(String[] args) throws Exception {
        new io.dataease.i18n.Translator().setMessageSource(new org.springframework.context.support.StaticMessageSource());
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:move_guard;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        var jdbc = new JdbcTemplate(ds);
        for (String name : java.util.List.of("per_busi_resource", "core_dataset_group", "core_datasource", "data_visualization_info")) {
            jdbc.execute("create table " + name + "(id bigint primary key, pid bigint)");
        }
        jdbc.execute("create index preexisting_tree on core_dataset_group(pid, id)");
        var configuration = new org.hibernate.cfg.Configuration()
                .setProperty("hibernate.connection.url", ds.getURL());
        try (var factory = configuration.buildSessionFactory()) {
            var migration = new io.dataease.listener.sql.ResourceMoveGuardInit(jdbc, factory);
            migration.execute();
            jdbc.update("update core_resource_move_guard set revision = 12 where id=1");
            migration.execute();
            check(jdbc.queryForObject("select revision from core_resource_move_guard where id=1", Long.class) == 12);
        }
        var tm = new DataSourceTransactionManager(ds);
        var tx = new TransactionTemplate(tm);
        var proxy = new org.springframework.aop.framework.ProxyFactory(new DatabaseResourceMoveGuard(jdbc));
        proxy.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(tm,
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        var guard = (io.dataease.resource.move.ResourceMoveGuard) proxy.getProxy();
        var reads = new ConsistentResourcePermissionRead(tm, guard, jdbc);
        // Legacy extension calls are inert and do not require or advance a revision.
        guard.markChanged();
        check(guard.version() == 0);
        tx.executeWithoutResult(s -> {
            guard.lock();
            guard.lock();
            check(guard.held() && guard.version() == 0);
            guard.markChanged();
            tx.executeWithoutResult(nested -> guard.lockForChange());
            check(guard.version() == 0);
            check(reads.consistent(ResourcePermissionScope::active));
            s.setRollbackOnly();
        });
        check(guard.version() == 0);
        check(jdbc.queryForObject("select revision from core_resource_move_guard where id=1", Long.class) == 12);
        var otherNode = new JdbcDataSource();
        otherNode.setURL(ds.getURL());
        var otherJdbc = new JdbcTemplate(otherNode);
        var otherGuard = new DatabaseResourceMoveGuard(otherJdbc);
        var otherWrites = new TransactionTemplate(new DataSourceTransactionManager(otherNode));
        jdbc.execute("create table move_test_access(id int primary key)");
        jdbc.update("insert into move_test_access values (1)");
        var snapshotStarted = new CountDownLatch(1);
        var committed = new CountDownLatch(1);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var read = pool.submit(() -> {
                check(reads.consistent(() -> {
                    check(ResourcePermissionScope.active());
                    boolean allowed = jdbc.queryForObject("select count(*) from move_test_access", Integer.class) == 1;
                    snapshotStarted.countDown();
                    await(committed);
                    return allowed;
                }));
                check(!ResourcePermissionScope.active());
            });
            await(snapshotStarted);
            otherWrites.executeWithoutResult(s -> {
                otherGuard.lock();
                otherGuard.markChanged();
                otherJdbc.update("update core_resource_move_guard set revision=revision+1 where id=1");
            });
            committed.countDown();
            read.get(5, TimeUnit.SECONDS);
        }
        check(reads.consistent(guard::version) == 0);
        check(reads.consistent(() -> jdbc.queryForObject("select count(*) from move_test_access", Integer.class)) == 1);
        otherJdbc.update("delete from move_test_access where id=1");
        check(reads.consistent(() -> jdbc.queryForObject("select count(*) from move_test_access", Integer.class)) == 0);
        check(!ResourcePermissionScope.active());
        var checks = new AtomicInteger();
        long stableVersion = reads.replayable(() -> {
            checks.incrementAndGet();
            otherWrites.executeWithoutResult(s -> otherGuard.lock());
            return guard.version();
        });
        check(checks.get() == 1 && stableVersion == 0);
        testSuspensionAndPureLock(tx, guard, reads, otherWrites, otherGuard);
        testReplay(reads, tx, jdbc, guard, () -> otherWrites.executeWithoutResult(s -> otherGuard.lockForChange()));
        System.out.println("PASS database coordination: legacy revision calls inert, REQUIRED reentry, suspension, pure lock and concurrent commit");
    }

    private static void testSuspensionAndPureLock(TransactionTemplate tx,
            io.dataease.resource.move.ResourceMoveGuard guard, ConsistentResourcePermissionRead reads,
            TransactionTemplate otherWrites, DatabaseResourceMoveGuard otherGuard) throws Exception {
        long before = guard.version();
        var independent = new TransactionTemplate(tx.getTransactionManager());
        independent.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(outer -> {
            check(!guard.held());
            independent.executeWithoutResult(inner -> {
                guard.lockForChange();
                check(guard.held());
            });
            check(!guard.held());
            guard.lockForChange();
            guard.markChanged();
        });
        check(guard.version() == before && !guard.held());

        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var holder = pool.submit(() -> otherWrites.executeWithoutResult(status -> {
                otherGuard.lock();
                locked.countDown();
                await(release);
            }));
            await(locked);
            try {
                var reading = pool.submit(() -> reads.consistent(guard::version));
                check(reading.get(2, TimeUnit.SECONDS) == before);
            } finally {
                release.countDown();
            }
            holder.get(5, TimeUnit.SECONDS);
        }
        check(guard.version() == before);
    }

    private static void testReplay(ConsistentResourcePermissionRead reads, TransactionTemplate tx, JdbcTemplate jdbc,
                                   io.dataease.resource.move.ResourceMoveGuard guard, Runnable advance) {
        var calls = new AtomicInteger();
        long start = guard.version();
        long current = reads.replayable(() -> {
            calls.incrementAndGet();
            check(ResourcePermissionScope.active());
            check(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            check(jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<Integer>)
                    java.sql.Connection::getTransactionIsolation) == java.sql.Connection.TRANSACTION_READ_COMMITTED);
            advance.run();
            return guard.version();
        });
        check(current == start && calls.get() == 1);

        calls.set(0);
        check(reads.replayable(() -> {
            calls.incrementAndGet();
            advance.run();
            advance.run();
            return true;
        }));
        check(calls.get() == 1);

        for (ErrorCategory category : java.util.List.of(ErrorCategory.CONFLICT, ErrorCategory.FORBIDDEN)) {
            calls.set(0);
            var failure = DEException.of(category, "i18n_error_conflict");
            try {
                reads.replayable(() -> { calls.incrementAndGet(); advance.run(); throw failure; });
                throw new AssertionError("expected business failure");
            } catch (DEException actual) {
                check(actual == failure && calls.get() == 1);
            }
        }
        var joined = new TransactionTemplate(tx.getTransactionManager());
        joined.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        calls.set(0);
        joined.executeWithoutResult(s -> reads.replayable(() -> {
            calls.incrementAndGet(); advance.run(); return null;
        }));
        check(calls.get() == 1);
        calls.set(0);
        tx.executeWithoutResult(s -> {
            guard.lock();
            reads.replayable(() -> { calls.incrementAndGet(); return null; });
        });
        check(calls.get() == 1 && !ResourcePermissionScope.active());
        for (int isolation : java.util.List.of(
                org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ,
                org.springframework.transaction.TransactionDefinition.ISOLATION_SERIALIZABLE)) {
            var existing = new TransactionTemplate(tx.getTransactionManager());
            existing.setIsolationLevel(isolation);
            existing.executeWithoutResult(status -> {
                check(reads.consistent(ResourcePermissionScope::active));
                check(jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<Integer>)
                        java.sql.Connection::getTransactionIsolation) == isolation);
                check(!status.isRollbackOnly());
            });
        }
        // No permission read should depend on the global coordination row anymore.
        jdbc.execute("delete from core_resource_move_guard");
        check(reads.consistent(() -> true));
        check(!ResourcePermissionScope.active());
        System.out.println("PASS ordinary authorization: no global conflicts/replay, existing RC/RR/serializable transactions and original business failures");
    }
}
