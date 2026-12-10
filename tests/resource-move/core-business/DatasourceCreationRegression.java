import io.dataease.api.ds.vo.BusiDsRequest;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.strategy.DatasourceCreateReceipt;
import io.dataease.datasource.strategy.DatasourceWriteStrategy;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.ResourceMoveGuard;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

import static org.mockito.Mockito.*;

/** Exercise the public create endpoint with a real transaction boundary and deterministic external receipts. */
public class DatasourceCreationRegression {
    enum Fault { NONE, LOST_ACK, LATE_CONFLICT, PARTIAL_EXTERNAL, METADATA_FAILURE, RECOVERY, CONFIRM_BEFORE_RECOVERY, WRONG_OWNER, UNKNOWN }
    static void check(boolean actual) { if (!actual) throw new AssertionError(); }

    static void run(DatasourceServer endpoint, DatasourceSaveOrchestrator writer, DatasourceSaveOrchestrator transactions,
                    CoreDatasourceRepository repository, ResourceMoveGuard guard, JdbcTemplate jdbc,
                    io.dataease.operation.manage.CoreOptRecentManage recent, ExecutorService pool) throws Exception {
        var fault = new AtomicReference<>(Fault.NONE);
        var dest = mock(CoreResourceMoveStore.class);
        var competingRecovery = new AtomicReference<Future<Integer>>();
        doAnswer(call -> {
            if (fault.get() == Fault.CONFIRM_BEFORE_RECOVERY) {
                var started = new CountDownLatch(1);
                long execution = jdbc.queryForObject("select id from core_datasource_save_execution where ds_id=?",
                        Long.class, (Long) call.getArgument(0));
                competingRecovery.set(pool.submit(() -> {
                    started.countDown();
                    return transactions.markExpiredPendingFailed(execution, "late recovery", Long.MAX_VALUE);
                }));
                check(started.await(10, TimeUnit.SECONDS));
            }
            if (fault.get() == Fault.METADATA_FAILURE) {
                check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where ds_id=? and status='SUCCESS' and step='CONFIRM'",
                        Integer.class, (Long) call.getArgument(0)) == 1);
                check(jdbc.queryForObject("select count(*) from core_datasource where id=?", Integer.class, (Long) call.getArgument(0)) == 1);
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
            return null;
        }).when(recent).saveOpt(anyLong(), anyInt(), eq(io.dataease.commons.constants.OptConstants.OPT_TYPE.NEW));
        var checks = new AtomicInteger();
        when(dest.checkCreationDestination(eq(BusiResourceEnum.DATASOURCE), anyLong())).thenAnswer(c ->
                fault.get() == Fault.LATE_CONFLICT && checks.incrementAndGet() > 1 ? 2L : 1L);
        CanvasFilingRegression.field(writer, "resourceMoveStore", dest);
        CanvasFilingRegression.field(writer, "resourceMoveGuard", guard);
        CanvasFilingRegression.field(writer, "datasourceRepository", repository);
        CanvasFilingRegression.field(endpoint, "resourceMoveStore", dest);
        // Advice runs outside the transaction proxy, so the injected acknowledgement loss follows a real commit.
        ProxyFactory response = new ProxyFactory(transactions); response.setProxyTargetClass(true);
        response.addAdvice((MethodInterceptor) call -> {
            String name = call.getMethod().getName();
            if (name.equals("resolveCreateFailure") && fault.get() == Fault.UNKNOWN)
                throw new IllegalStateException("synthetic status read outage");
            Object result = call.proceed();
            if (name.equals("commitPlannedCreate") && (fault.get() == Fault.LOST_ACK || fault.get() == Fault.UNKNOWN))
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
            return result;
        });
        CanvasFilingRegression.field(endpoint, "datasourceSaveOrchestrator", response.getProxy());

        var strategy = mock(DatasourceWriteStrategy.class); when(strategy.supports("pg")).thenReturn(true);
        CanvasFilingRegression.field(endpoint, "datasourceWriteStrategies", List.of(strategy));
        var externalCreates = new AtomicInteger(); var cleanups = new AtomicInteger();
        var lastId = new AtomicLong(); var lastDatasource = new AtomicLong();
        doAnswer(call -> {
            var dto = (DatasourceDTO) call.getArgument(0);
            long executionId = call.getArgument(2);
            DatasourceCreateReceipt receipt = call.getArgument(3);
            lastId.set(executionId); lastDatasource.set(dto.getId());
            externalCreates.incrementAndGet(); receipt.record(cleanups::incrementAndGet);
            transactions.mark(executionId, "EXTERNAL", DatasourceSaveOrchestrator.STATUS_PENDING, null);
            switch (fault.get()) {
                case PARTIAL_EXTERNAL -> throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
                case RECOVERY -> {
                    jdbc.update("update core_datasource_save_execution set lease_time=0 where id=?", executionId);
                    check(transactions.markExpiredPendingFailed(executionId, "lease expired", System.currentTimeMillis()) == 1);
                }
                case WRONG_OWNER -> jdbc.update("update core_datasource_save_execution set node_id='other' where id=?", executionId);
                default -> { }
            }
            return null;
        }).when(strategy).executeCreate(any(), any(), anyLong(), any());
        for (Fault scenario : Fault.values()) {
            fault.set(scenario); checks.set(0);
            int before = cleanups.get(); int attempts = externalCreates.get();
            long previousVersion = guard.version();
            var request = new BusiDsRequest(); request.setPid(1L); request.setName("create-" + scenario);
            request.setType("pg"); request.setNodeType("leaf"); request.setConfiguration("e30=");
            boolean success = false;
            try { success = endpoint.save(request).getId().equals(lastDatasource.get()); }
            catch (DEException expected) { /* outcome verified against the committed database below */ }
            check(success == (scenario == Fault.NONE || scenario == Fault.LOST_ACK || scenario == Fault.CONFIRM_BEFORE_RECOVERY));
            if (scenario == Fault.CONFIRM_BEFORE_RECOVERY) check(competingRecovery.get().get(10, TimeUnit.SECONDS) == 0);
            check(externalCreates.get() == attempts + 1);
            boolean rollback = scenario == Fault.PARTIAL_EXTERNAL || scenario == Fault.RECOVERY || scenario == Fault.LATE_CONFLICT || scenario == Fault.METADATA_FAILURE;
            check(cleanups.get() == before + (rollback ? 1 : 0));
            boolean exists = jdbc.queryForObject("select count(*) from core_datasource where id=?", Integer.class, lastDatasource.get()) == 1;
            check(exists == (success || scenario == Fault.UNKNOWN));
            check(guard.version() == previousVersion);
            check(jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) == 0L);
            String state = jdbc.queryForObject("select concat(concat(status, '/'), step) from core_datasource_save_execution where id=?",
                    String.class, lastId.get());
            check(state.equals(switch (scenario) {
                case NONE, LOST_ACK, UNKNOWN, CONFIRM_BEFORE_RECOVERY -> "SUCCESS/CONFIRM";
                case LATE_CONFLICT, METADATA_FAILURE -> "FAILED/COMMIT";
                case PARTIAL_EXTERNAL -> "FAILED/EXECUTE";
                case RECOVERY -> "FAILED/RECOVERY";
                case WRONG_OWNER -> "PENDING/EXTERNAL";
            }));
        }
        fault.set(Fault.NONE);
        DatasourceDTO legacy = new DatasourceDTO();
        legacy.setId(9999L); legacy.setPid(1L); legacy.setName("legacy-create"); legacy.setType("pg");
        legacy.setConfiguration("{}"); legacy.setCreateTime(1L); legacy.setUpdateTime(1L);
        long generated = transactions.commitCreate(legacy);
        check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where id=? and status='PENDING' and step='COMMIT'",
                Integer.class, generated) == 1);
        System.out.println("PASS datasource create: atomic confirmation, confirmed rollback, partial execution, recovery, wrong owner, lost acknowledgement, unreadable outcome, legacy commit");
    }
}
