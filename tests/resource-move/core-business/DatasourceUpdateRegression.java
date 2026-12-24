import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.ds.vo.BusiCreateFolderRequest;
import io.dataease.api.ds.vo.BusiDsRequest;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.dao.auto.entity.PerBusiResource;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceSaveExecution;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceSaveExecutionRepository;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceTaskRepository;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.exception.DEException;
import io.dataease.exportCenter.manage.ExportNodeIdentity;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.i18n.Translator;
import io.dataease.job.schedule.ExtractDataJob;
import io.dataease.job.schedule.ScheduleManager;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.DatabaseResourceMoveGuard;
import io.dataease.system.manage.CorePermissionManage;
import io.dataease.utils.EncryptUtils;
import io.dataease.utils.IDUtils;
import org.h2.jdbcx.JdbcDataSource;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.TriggerKey;
import org.quartz.impl.StdSchedulerFactory;
import org.quartz.listeners.JobListenerSupport;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

import static org.mockito.Mockito.*;

public class DatasourceUpdateRegression {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) throws Exception {
        JdbcDataSource db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:datasource_update_move;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=8000");
        var config = new LocalContainerEntityManagerFactoryBean();
        config.setJpaVendorAdapter(new HibernateJpaVendorAdapter()); config.setDataSource(db);
        config.setManagedTypes(PersistenceManagedTypes.of(CoreDatasource.class.getName(),
                PerBusiResource.class.getName(), CoreDatasourceSaveExecution.class.getName(),
                CoreDatasourceTask.class.getName()));
        var sourceLocks = new AtomicInteger();
        org.hibernate.resource.jdbc.spi.StatementInspector inspect = sql -> {
            if (sql.contains("core_datasource ") && sql.toLowerCase(Locale.ROOT).contains("for update")) sourceLocks.incrementAndGet();
            return sql;
        };
        config.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.session_factory.statement_inspector", inspect)); config.afterPropertiesSet();
        var messages = new StaticMessageSource();
        messages.addMessage("i18n_ds_name_exists", Locale.getDefault(), "duplicate datasource");
        new Translator().setMessageSource(messages);
        new io.dataease.license.utils.CommonBeanFactory().setApplicationContext(mock(org.springframework.context.ApplicationContext.class));
        try (var factory = config.getObject(); var pool = Executors.newSingleThreadExecutor();
             var encryption = mockStatic(EncryptUtils.class);
             var license = mockStatic(LicenseUtil.class);
             var provider = mockStatic(io.dataease.extensions.datasource.factory.ProviderFactory.class);
             var ids = mockStatic(IDUtils.class)) {
            encryption.when(() -> EncryptUtils.aesDecrypt(any())).thenAnswer(c -> c.getArgument(0));
            encryption.when(() -> EncryptUtils.aesEncrypt(any())).thenAnswer(c -> c.getArgument(0));
            license.when(LicenseUtil::licenseValid).thenReturn(false);
            provider.when(() -> io.dataease.extensions.datasource.factory.ProviderFactory.isCalciteDatasource("pg")).thenReturn(true);
            AtomicLong next = new AtomicLong(100);
            ids.when(IDUtils::snowID).thenAnswer(c -> next.incrementAndGet());
            V3UserUtil.setUid(7L);
            JdbcTemplate jdbc = new JdbcTemplate(db);
            jdbc.execute("create table core_resource_move_guard(id int primary key, revision bigint not null)");
            jdbc.update("insert into core_resource_move_guard values(1,0)");
            jdbc.update("insert into core_datasource(id,pid,type,name,configuration,create_time,update_time) values"
                    + "(1,0,'folder','folder','{}',1,1),(2,0,'pg','taken','{}',1,1),(3,1,'pg','old','{}',1,1)");
            var tm = new JpaTransactionManager(factory); tm.setDataSource(db);
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory);
            var guard = new DatabaseResourceMoveGuard(jdbc);
            var repositories = new JpaRepositoryFactory(em);
            var recent = mock(CoreOptRecentManage.class);
            var manage = new DataSourceManage(new JPAQueryFactory(em));
            CanvasFilingRegression.field(manage, "resourceMoveGuard", guard);
            CanvasFilingRegression.field(manage, "coreOptRecentManage", recent);
            CanvasFilingRegression.field(manage, "coreDatasourceRepository", repositories.getRepository(CoreDatasourceRepository.class));
            var writer = new DatasourceSaveOrchestrator();
            CanvasFilingRegression.field(writer, "dataSourceManage", manage);
            CanvasFilingRegression.field(writer, "executionRepository", repositories.getRepository(CoreDatasourceSaveExecutionRepository.class));
            var node = mock(ExportNodeIdentity.class); when(node.currentInstanceId()).thenReturn("synthetic-node");
            CanvasFilingRegression.field(writer, "exportNodeIdentity", node);
            ProxyFactory metadataTx = new ProxyFactory(writer); metadataTx.setProxyTargetClass(true);
            var beforeAdmission = new AtomicReference<java.util.function.Consumer<Long>>();
            var admissionFailure = new AtomicReference<Throwable>();
            var scheduledRead = new AtomicReference<CountDownLatch>();
            metadataTx.addAdvice((org.aopalliance.intercept.MethodInterceptor) call -> {
                if ("executePlannedEdit".equals(call.getMethod().getName())) {
                    var callback = beforeAdmission.getAndSet(null);
                    if (callback != null) callback.accept(((DatasourceSaveOrchestrator.EditExecution) call.getArguments()[2]).id());
                }
                if ("awaitCommittedEdit".equals(call.getMethod().getName())) {
                    var entered = scheduledRead.get();
                    if (entered != null) entered.countDown();
                }
                try { return call.proceed(); }
                catch (Throwable failure) {
                    if ("executePlannedEdit".equals(call.getMethod().getName())) admissionFailure.set(failure);
                    throw failure;
                }
            });
            metadataTx.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
            var server = new DatasourceServer();
            CanvasFilingRegression.field(server, "dataSourceManage", manage);
            var orchestrator = (DatasourceSaveOrchestrator) metadataTx.getProxy();
            CanvasFilingRegression.field(server, "datasourceSaveOrchestrator", orchestrator);
            var permit = mock(CorePermissionManage.class); when(permit.checkAuth(any())).thenReturn(true);
            CanvasFilingRegression.field(server, "corePermissionManage", permit);
            var strategy = new io.dataease.datasource.strategy.NormalDbWriteStrategy();
            var calcite = mock(io.dataease.datasource.provider.CalciteProvider.class);
            CanvasFilingRegression.field(strategy, "calciteProvider", calcite);
            CanvasFilingRegression.field(strategy, "orchestrator", orchestrator);
            CanvasFilingRegression.field(server, "datasourceWriteStrategies", List.of(strategy));
            var store = new CoreResourceMoveStore(new JPAQueryFactory(em), (cmd, apply) ->
                    new TransactionTemplate(tm).executeWithoutResult(status -> {
                        guard.lock(); apply.accept(null);
                    }), mock(CoreOptRecentManage.class), guard);
            CanvasFilingRegression.field(store, "createPermission", mock(io.dataease.resource.RootFolderCreatePermissionManage.class));
            CanvasFilingRegression.field(store, "permissionRead", new io.dataease.resource.ConsistentResourcePermissionRead(tm, guard, jdbc));
            CanvasFilingRegression.field(writer, "resourceMoveStore", store);
            CanvasFilingRegression.field(writer, "resourceMoveGuard", guard);
            var writeCheck = mock(io.dataease.resource.move.LockedResourceManageCheck.class);
            var revoked = new AtomicBoolean();
            doAnswer(call -> {
                check(guard.held());
                if (revoked.get()) throw DEException.of(io.dataease.exception.ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
                return null;
            }).when(writeCheck).check(3L, BusiResourceEnum.DATASOURCE, false);
            CanvasFilingRegression.field(writer, "lockedResourceManageCheck", writeCheck);
            check(!TransactionSynchronizationManager.isActualTransactionActive());
            CanvasFilingRegression.field(server, "resourceMoveStore", store);
            CanvasFilingRegression.field(server, "pluginManage", mock(io.dataease.extensions.datasource.api.PluginManageApi.class));
            var endpoint = spy(server);
            doReturn(List.of(DatasourceConfiguration.DatasourceType.pg)).when(endpoint).datasourceTypes();
            doNothing().when(endpoint).checkDatasourceStatus(any());
            Callable<Boolean> move = () -> {
                V3UserUtil.setUid(7L);
                try {
                    store.move(BusiResourceEnum.DATASOURCE, 2L, 1L, new BusiCreateFolderRequest());
                    return true;
                } catch (DEException conflict) {
                    if (conflict.getCategory() != io.dataease.exception.ErrorCategory.CONFLICT) throw conflict;
                    return false;
                }
            };
            var request = new BusiDsRequest(); request.setId(3L); request.setName("taken");
            request.setType("pg"); request.setNodeType("leaf"); request.setCreateTime(1L);
            request.setConfiguration(Base64.getEncoder().encodeToString("{}".getBytes(StandardCharsets.UTF_8)));
            beforeAdmission.set(id -> {
                check(!TransactionSynchronizationManager.isActualTransactionActive());
                try { check(pool.submit(move).get(10, TimeUnit.SECONDS)); }
                catch (Exception failure) { throw new AssertionError(failure); }
            });
            try {
                endpoint.update(request); throw new AssertionError("expected locked duplicate rejection");
            } catch (DEException duplicate) {
                check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where status='FAILED' and step='EXECUTE'", Integer.class) == 1);
            }
            check(jdbc.queryForObject("select name from core_datasource where id=3", String.class).equals("old"));
            check(jdbc.queryForObject("select pid from core_datasource where id=2", Long.class) == 1L);
            verify(calcite, never()).update(any());
            verifyNoInteractions(recent);

            // Opposite lock order: another move starts while the update holds its final write lock.
            jdbc.update("update core_datasource set pid=0 where id=2");
            var attempt = new AtomicReference<Future<Boolean>>();
            var moveStarted = new CountDownLatch(1);
            var competingStore = new CoreResourceMoveStore(new JPAQueryFactory(em), (cmd, apply) ->
                    new TransactionTemplate(tm).executeWithoutResult(status -> {
                        moveStarted.countDown(); guard.lock(); apply.accept(null);
                    }), mock(CoreOptRecentManage.class), guard);
            doAnswer(c -> {
                check(guard.held() && TransactionSynchronizationManager.isActualTransactionActive());
                check(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()
                        == java.sql.Connection.TRANSACTION_READ_COMMITTED);
                attempt.set(pool.submit(() -> {
                    V3UserUtil.setUid(7L);
                    try {
                        competingStore.move(BusiResourceEnum.DATASOURCE, 2L, 1L, new BusiCreateFolderRequest());
                        return true;
                    } catch (DEException conflict) {
                        if (conflict.getCategory() != io.dataease.exception.ErrorCategory.CONFLICT) throw conflict;
                        return false;
                    }
                }));
                check(moveStarted.await(10, TimeUnit.SECONDS));
                try {
                    attempt.get().get(150, TimeUnit.MILLISECONDS);
                    throw new AssertionError("move passed before the datasource update committed");
                } catch (TimeoutException expected) {
                    return null;
                }
            }).when(calcite).update(any());
            endpoint.save(request); // Existing-ID self-call must still reach the Orchestrator's proxy.
            check(!attempt.get().get(10, TimeUnit.SECONDS));
            verify(calcite, times(1)).update(any());
            check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where status='SUCCESS' and step='CONFIRM'", Integer.class) == 1);
            check(jdbc.queryForObject("select count(*) from core_datasource where pid=1 and name='taken'", Integer.class) == 1);
            check(jdbc.queryForObject("select pid from core_datasource where id=2", Long.class) == 0L);
            // A recovery that wins before guarded admission must prevent the external work.
            doNothing().when(calcite).update(any());
            beforeAdmission.set(id -> {
                jdbc.update("update core_datasource_save_execution set lease_time=0 where id=?", id);
                check(orchestrator.markExpiredPendingFailed(id, "expired", System.currentTimeMillis()) == 1);
            });
            request.setName("later");
            try {
                endpoint.update(request);
                throw new AssertionError("lost execution ownership must roll back the edit");
            } catch (DEException expected) {
                check(expected.getCategory() == io.dataease.exception.ErrorCategory.CONFLICT);
            }
            verify(calcite,times(1)).update(any());
            check(sourceLocks.get() >= 3);
            check(jdbc.queryForObject("select name from core_datasource where id=3", String.class).equals("taken"));
            check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where status='FAILED' and step='RECOVERY' and result='expired'", Integer.class) == 1);
            request.setName("taken");
            beforeAdmission.set(id -> jdbc.update("update core_datasource set pid=2 where id=3"));
            endpoint.update(request);
            verify(calcite, times(2)).update(any());
            check(jdbc.queryForObject("select pid from core_datasource where id=3", Long.class) == 2L);
            jdbc.update("update core_datasource set pid=1 where id=3");
            for (String change : List.of(
                    "update core_datasource set update_time=update_time+1 where id=3",
                    "update core_datasource set name='ordinary rename' where id=3",
                    "update core_datasource set configuration='{\"fixture\":true}' where id=3")) {
                beforeAdmission.set(id -> jdbc.update(change));
                endpoint.update(request);
                check("taken".equals(jdbc.queryForObject("select name from core_datasource where id=3", String.class)));
                check(jdbc.queryForObject("select pid from core_datasource where id=3", Long.class) == 1L);
            }
            verify(calcite, times(5)).update(any());
            clearInvocations(calcite);
            System.out.println("PASS ordinary datasource edits accept timestamp, name and configuration changes; moved source keeps the current directory with current access");
            beforeAdmission.set(id -> revoked.set(true));
            try {
                endpoint.update(request);
                throw new AssertionError("revoked access must stop external work");
            } catch (DEException expected) {
                check(expected.getCategory() == io.dataease.exception.ErrorCategory.FORBIDDEN);
            }
            CanvasFilingRegression.field(endpoint, "lockedResourceManageCheck", writeCheck);
            CanvasFilingRegression.field(endpoint, "resourceMoveGuard", guard);
            var rename = new io.dataease.api.ds.vo.BusiRenameRequest();
            rename.setId(3L); rename.setName("taken");
            try {
                new TransactionTemplate(tm).executeWithoutResult(status -> endpoint.reName(rename));
                throw new AssertionError("rename must check current access before writing");
            } catch (DEException expected) {
                check(expected.getCategory() == io.dataease.exception.ErrorCategory.FORBIDDEN);
            }
            revoked.set(false);
            var renamed = new TransactionTemplate(tm).execute(status -> endpoint.reName(rename));
            check(renamed.getPid() == 1L);
            check(jdbc.queryForObject("select pid from core_datasource where id=3", Long.class) == 1L);
            System.out.println("PASS datasource rename ignores old directory and rejects revoked current access");
            verify(calcite,never()).update(any());
            doThrow(new IllegalStateException("fixture pool failure")).when(calcite).update(any());
            try {
                endpoint.update(request);
                throw new AssertionError("expected pool failure");
            } catch (DEException expected) {
                check("fixture pool failure".equals(expected.getMessage()));
            }
            var failureRecords = jdbc.queryForList("select status,step,result from core_datasource_save_execution "
                    + "where result='fixture pool failure'");
            if (failureRecords.size() != 1 || !"FAILED".equals(failureRecords.getFirst().get("status"))
                    || !"CALCITE_UPDATE".equals(failureRecords.getFirst().get("step"))) {
                throw new AssertionError(failureRecords.toString(), admissionFailure.get());
            }
            check("Error".equals(jdbc.queryForObject("select status from core_datasource where id=3", String.class)));
            check("taken".equals(jdbc.queryForObject("select name from core_datasource where id=3", String.class)));
            System.out.println("PASS guarded datasource update: both move orders, revoked access, recovery before effects and durable Calcite error");

            checkScheduledEdit(orchestrator, manage, jdbc, guard, scheduledRead, true);
            checkScheduledEdit(orchestrator, manage, jdbc, guard, scheduledRead, false);
            System.out.println("PASS live Quartz worker waits for the edit, reads committed configuration once and skips rolled-back edits");
            var tasks = new DatasourceTaskServer();
            CanvasFilingRegression.field(tasks, "coreDatasourceTaskRepository",
                    repositories.getRepository(CoreDatasourceTaskRepository.class));
            checkRecurringRollback(orchestrator, manage, jdbc, tasks, store, tm);
            System.out.println("PASS Quartz preserves old cron across rollback; committed replacement survives a move and supersedes stale publication");

            CanvasFilingRegression.field(writer, "datasourceRepository", repositories.getRepository(CoreDatasourceRepository.class));
            license.when(LicenseUtil::licenseValid).thenReturn(true);
            jdbc.update("insert into per_busi_resource(id,pid,org_id,name,rt_id,creator) values(1,0,10,'folder',?,7)",
                    BusiResourceEnum.DATASOURCE.getFlag());
            var create = new BusiDsRequest();
            create.setName("new datasource");
            create.setPid(1L);
            create.setType("pg");
            create.setNodeType("leaf");
            create.setConfiguration(request.getConfiguration());
            var attemptedId = new AtomicReference<Long>();
            clearInvocations(calcite);
            Runnable release = mock(Runnable.class);
            doAnswer(call -> {
                check(!TransactionSynchronizationManager.isActualTransactionActive());
                var dto = call.getArgument(0, io.dataease.extensions.datasource.dto.DatasourceDTO.class);
                attemptedId.set(dto.getId());
                // Commit the destination's changed ownership between preflight and metadata commit.
                new TransactionTemplate(tm).executeWithoutResult(status -> {
                    guard.lockForChange();
                    check(jdbc.update("update per_busi_resource set org_id=20 where id=1 and org_id=10") == 1);
                });
                return release;
            }).when(calcite).registerForCreate(any());
            CanvasFilingRegression.expectConflict(() -> endpoint.save(create));
            verify(calcite, times(1)).registerForCreate(any());
            verify(release, times(1)).run();
            check(jdbc.queryForObject("select count(*) from core_datasource where id=?", Integer.class, attemptedId.get()) == 0);
            String executionStatus = jdbc.queryForObject(
                    "select status from core_datasource_save_execution where ds_id=?", String.class, attemptedId.get());
            List<String> failures = new ArrayList<>();
            if (!"FAILED".equals(executionStatus)) {
                failures.add("destination changed: expected execution FAILED, got " + executionStatus);
            }

            doReturn(release).when(calcite).registerForCreate(any());
            create.setName("stable destination");
            long createdId = endpoint.update(create).getId(); // Legacy null-ID forwarding still creates outside the update boundary.
            check(jdbc.queryForObject("select count(*) from core_datasource where id=? and pid=1", Integer.class, createdId) == 1);
            check(jdbc.queryForObject("select count(*) from core_datasource_save_execution where ds_id=? and step='CONFIRM' and status='SUCCESS'",
                    Integer.class, createdId) == 1);
            verify(calcite, times(2)).registerForCreate(any());
            verify(release, times(1)).run();
            System.out.println("PASS stable datasource creation persists configuration and confirms success");

            doAnswer(call -> {
                var dto = call.getArgument(0, io.dataease.extensions.datasource.dto.DatasourceDTO.class);
                attemptedId.set(dto.getId());
                long executionId = jdbc.queryForObject("select id from core_datasource_save_execution where ds_id=?",
                        Long.class, dto.getId());
                jdbc.update("update core_datasource_save_execution set lease_time=0 where id=?", executionId);
                check(orchestrator.markExpiredPendingFailed(executionId, "expired", System.currentTimeMillis()) == 1);
                return release;
            }).when(calcite).registerForCreate(any());
            create.setName("recovered create");
            try {
                endpoint.save(create);
                failures.add("expired create: expected commit conflict, got successful response");
            } catch (DEException expected) {
                if (expected.getCategory() != io.dataease.exception.ErrorCategory.CONFLICT) throw expected;
            }
            verify(calcite, times(3)).registerForCreate(any());
            if (jdbc.queryForObject("select count(*) from core_datasource where id=?", Integer.class, attemptedId.get()) != 0) {
                failures.add("expired create: configuration was committed");
            }
            if (jdbc.queryForObject("select count(*) from core_datasource_save_execution where ds_id=? and step='RECOVERY' and status='FAILED' and result='expired'",
                    Integer.class, attemptedId.get()) != 1) {
                failures.add("expired create: original recovery status or reason was overwritten");
            }
            verify(release, times(2)).run();
            if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
            System.out.println("PASS destination change and expired execution both reject creation without replaying external work");
            license.when(LicenseUtil::licenseValid).thenReturn(false);
            DatasourceCreationRegression.run(endpoint, writer, orchestrator,
                    repositories.getRepository(CoreDatasourceRepository.class), guard, jdbc, recent, pool);
            new TransactionTemplate(tm).executeWithoutResult(tx -> {
                var created = orchestrator.beginCreate(9998L, "v");
                var execution = em.find(CoreDatasourceSaveExecution.class, created.id());
                var repo = repositories.getRepository(CoreDatasourceSaveExecutionRepository.class);
                check(repo.confirmPendingSave(created.id(), 9998L, created.nodeId(), "v", 1L) == 1);
                check(execution.getStatus().equals("PENDING")); // stale managed row before refresh
                var state = repo.lockOwnedCreate(created.id(), 9998L, created.nodeId()).orElseThrow();
                check(state.getStatus().equals("SUCCESS") && state.getStep().equals("CONFIRM"));
                tx.setRollbackOnly();
            });
            System.out.println("PASS datasource create confirmation reads current scalar state despite stale managed PENDING execution");
            if (Arrays.asList(args).contains("--resource-operations-only")) return;
            var bundles = new org.springframework.context.support.ResourceBundleMessageSource();
            bundles.setBasename("i18n/core");
            messages.setParentMessageSource(bundles);
            org.springframework.context.i18n.LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
            try {
                ExcelDuplicateKeyRegression.run(endpoint, orchestrator, jdbc, provider);
            } finally {
                org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
            }
        }
    }

    private static void checkScheduledEdit(DatasourceSaveOrchestrator orchestrator, DataSourceManage manage,
            JdbcTemplate jdbc, DatabaseResourceMoveGuard guard, AtomicReference<CountDownLatch> scheduledRead,
            boolean commit) throws Exception {
        var settings = new Properties();
        settings.setProperty("org.quartz.scheduler.instanceName", "guarded-edit-" + commit);
        settings.setProperty("org.quartz.threadPool.threadCount", "1");
        settings.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");
        var scheduler = new StdSchedulerFactory(settings).getScheduler();
        var workerEntered = new CountDownLatch(1);
        scheduledRead.set(workerEntered);
        var completion = new CompletableFuture<JobExecutionException>();
        scheduler.getListenerManager().addJobListener(new JobListenerSupport() {
            public String getName() { return "extract-completed"; }
            @Override
            public void jobWasExecuted(JobExecutionContext context, JobExecutionException exception) {
                completion.complete(exception);
            }
        });
        var extracts = new CopyOnWriteArrayList<String>();
        var worker = mock(DatasourceSyncManage.class);
        doAnswer(call -> {
            check(!TransactionSynchronizationManager.isActualTransactionActive() && !guard.held());
            extracts.add(jdbc.queryForObject("select name from core_datasource where id=3", String.class));
            return null;
        }).when(worker).extractData(eq(3L), eq(876L), any());
        var context = mock(org.springframework.context.ApplicationContext.class);
        when(context.getBean(DatasourceSyncManage.class)).thenReturn(worker);
        when(context.getBean(DatasourceSaveOrchestrator.class)).thenReturn(orchestrator);
        new io.dataease.utils.CommonBeanFactory().setApplicationContext(context);
        try {
            var manager = new ScheduleManager();
            CanvasFilingRegression.field(manager, "scheduler", scheduler);
            var sync = new DatasourceSyncManage();
            CanvasFilingRegression.field(sync, "scheduleManager", manager);
            CanvasFilingRegression.field(sync, "datasourceTaskServer", mock(DatasourceTaskServer.class));
            var task = new CoreDatasourceTask();
            task.setId(876L);
            task.setDsId(3L);
            task.setSyncRate("RIGHTNOW");
            task.setStartTime(System.currentTimeMillis());
            task.setUpdateType("all_scope");
            var source = manage.getDs(3L);
            var edit = new CoreDatasource();
            io.dataease.utils.BeanUtils.copyBean(edit, source);
            edit.setName(commit ? "quartz committed" : "quartz rolled back");
            edit.setUpdateTime(source.getUpdateTime() + 1L);
            long executionId = orchestrator.begin(3L, String.valueOf(edit.getUpdateTime()));
            var execution = new DatasourceSaveOrchestrator.EditExecution(executionId);
            try {
                orchestrator.executePlannedEdit(DatasourceSaveOrchestrator.EditSource.of(source), edit, execution,
                        "leaf", () -> {
                            sync.addSchedule(task, execution);
                            var trigger = scheduler.getTrigger(new TriggerKey("876", "3"));
                            check(String.valueOf(executionId).equals(trigger.getJobDataMap().getString(
                                    ExtractDataJob.UPDATE_EXECUTION_ID)));
                            scheduler.start();
                            check(workerEntered.await(5, TimeUnit.SECONDS));
                            try {
                                completion.get(150, TimeUnit.MILLISECONDS);
                                throw new AssertionError("Quartz completed before the edit transaction ended");
                            } catch (TimeoutException expected) {
                                check(extracts.isEmpty());
                            }
                            if (!commit) throw new IllegalStateException("rollback scheduled edit");
                        });
                check(commit);
            } catch (DatasourceSaveOrchestrator.EditFailure failure) {
                if (commit) throw failure;
                check("rollback scheduled edit".equals(failure.getMessage()));
                orchestrator.markFailure(executionId, failure.step(), failure.getMessage());
            } finally {
                if (execution.hasScheduleChanges()) orchestrator.finishEditSchedule(3L, execution);
            }
            check(completion.get(10, TimeUnit.SECONDS) == null);
            check(extracts.equals(commit ? List.of("quartz committed") : List.of()));
            check("quartz committed".equals(jdbc.queryForObject("select name from core_datasource where id=3", String.class)));
            check((commit ? "SUCCESS" : "FAILED").equals(jdbc.queryForObject(
                    "select status from core_datasource_save_execution where id=?", String.class, executionId)));
        } finally {
            scheduler.shutdown(true);
            scheduledRead.set(null);
            new io.dataease.utils.CommonBeanFactory().setApplicationContext(null);
        }
    }

    private static void checkRecurringRollback(DatasourceSaveOrchestrator orchestrator, DataSourceManage manage,
            JdbcTemplate jdbc, DatasourceTaskServer tasks, CoreResourceMoveStore store, JpaTransactionManager tm) throws Exception {
        var settings = new Properties();
        settings.setProperty("org.quartz.scheduler.instanceName", "guarded-cron-rollback");
        settings.setProperty("org.quartz.threadPool.threadCount", "1");
        settings.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");
        var scheduler = new StdSchedulerFactory(settings).getScheduler();
        var extraction = new CompletableFuture<String>();
        var replacementExtraction = new CompletableFuture<String>();
        var worker = mock(DatasourceSyncManage.class);
        doAnswer(call -> {
            extraction.complete(jdbc.queryForObject("select name from core_datasource where id=3", String.class));
            return null;
        }).when(worker).extractData(eq(3L), eq(877L), any());
        doAnswer(call -> {
            replacementExtraction.complete(jdbc.queryForObject("select name from core_datasource where id=3", String.class));
            return null;
        }).when(worker).extractData(eq(3L), eq(878L), any());
        var context = mock(org.springframework.context.ApplicationContext.class);
        when(context.getBean(DatasourceSyncManage.class)).thenReturn(worker);
        when(context.getBean(DatasourceSaveOrchestrator.class)).thenReturn(orchestrator);
        new io.dataease.utils.CommonBeanFactory().setApplicationContext(context);
        try {
            var manager = new ScheduleManager();
            CanvasFilingRegression.field(manager, "scheduler", scheduler);
            var sync = new DatasourceSyncManage();
            CanvasFilingRegression.field(sync, "scheduleManager", manager);
            CanvasFilingRegression.field(sync, "datasourceTaskServer", tasks);
            var task = new CoreDatasourceTask();
            task.setId(877L);
            task.setDsId(3L);
            task.setName("existing");
            task.setSyncRate("CRON");
            task.setStartTime(System.currentTimeMillis());
            task.setUpdateType("all_scope");
            String previousCron = "0/1 * * * * ?";
            task.setCron(previousCron);
            new TransactionTemplate(tm).executeWithoutResult(status -> {
                tasks.update(task);
                sync.addSchedule(task);
            });
            var key = new TriggerKey("877", "3");
            var previous = (org.quartz.CronTrigger) scheduler.getTrigger(key);
            check(previousCron.equals(previous.getCronExpression()));
            var source = manage.getDs(3L);
            var edit = new CoreDatasource();
            io.dataease.utils.BeanUtils.copyBean(edit, source);
            edit.setName("uncommitted cron edit");
            edit.setUpdateTime(source.getUpdateTime() + 1L);
            task.setCron("0 0 12 * * ?");
            task.setEndTime(System.currentTimeMillis() + 60_000);
            for (String rate : List.of("CRON", "RIGHTNOW")) {
                task.setSyncRate(rate);
                long executionId = orchestrator.begin(3L, String.valueOf(edit.getUpdateTime()));
                var execution = new DatasourceSaveOrchestrator.EditExecution(executionId);
                try {
                    orchestrator.executePlannedEdit(DatasourceSaveOrchestrator.EditSource.of(source), edit, execution, "leaf", () -> {
                        tasks.update(task);
                        sync.addSchedule(task, execution);
                        var current = (org.quartz.CronTrigger) scheduler.getTrigger(key);
                        check(previousCron.equals(current.getCronExpression()));
                        check(current.getJobDataMap().getString(ExtractDataJob.UPDATE_EXECUTION_ID) == null);
                        // Fail the final CAS after the strategy has prepared the scheduler change.
                        orchestrator.mark(executionId, "SCHEDULE", DatasourceSaveOrchestrator.STATUS_FAILED, "forced commit failure");
                    });
                    throw new AssertionError("expected the final confirmation CAS to fail");
                } catch (DatasourceSaveOrchestrator.EditFailure failure) {
                    check("COMMIT".equals(failure.step()));
                    orchestrator.markFailure(executionId, failure.step(), failure.getMessage());
                } finally {
                    if (execution.hasScheduleChanges()) orchestrator.finishEditSchedule(3L, execution);
                }
                var restored = (org.quartz.CronTrigger) scheduler.getTrigger(key);
                check(previousCron.equals(restored.getCronExpression()));
                check(restored.getStartTime().equals(previous.getStartTime()));
                check(restored.getJobDataMap().getString(ExtractDataJob.UPDATE_EXECUTION_ID) == null);
            }
            scheduler.start();
            check("quartz committed".equals(extraction.get(10, TimeUnit.SECONDS)));
            scheduler.standby();

            var replacement = new CoreDatasourceTask();
            replacement.setId(878L);
            replacement.setDsId(3L);
            replacement.setName("replacement");
            replacement.setSyncRate("CRON");
            replacement.setStartTime(System.currentTimeMillis());
            replacement.setUpdateType("all_scope");
            replacement.setCron("0 0 12 * * ?");
            var next = new DatasourceSaveOrchestrator.EditExecution(orchestrator.begin(3L, "replacement"));
            edit.setName("replacement schedule");
            orchestrator.executePlannedEdit(DatasourceSaveOrchestrator.EditSource.of(source), edit, next, "leaf", () -> {
                tasks.update(replacement);
                sync.addSchedule(replacement, next);
                sync.retireScheduleAfterEdit(task, next);
                check(scheduler.checkExists(key));
            });
            check(!TransactionSynchronizationManager.isActualTransactionActive() && next.hasScheduleChanges());
            orchestrator.finishEditSchedule(3L, next);
            var replacementKey = new TriggerKey("878", "3");
            check(!scheduler.checkExists(key) && scheduler.checkExists(replacementKey));
            var stale = new DatasourceSaveOrchestrator.EditExecution(orchestrator.begin(3L, "to be superseded"));
            var beforeStale = manage.getDs(3L);
            edit.setName("superseded cron");
            replacement.setCron("0 30 12 * * ?");
            orchestrator.executePlannedEdit(DatasourceSaveOrchestrator.EditSource.of(beforeStale), edit, stale, "leaf", () -> {
                tasks.update(replacement);
                sync.addSchedule(replacement, stale);
            });
            var newSource = manage.getDs(3L);
            var now = new DatasourceSaveOrchestrator.EditExecution(orchestrator.begin(3L, "run now"));
            edit.setName("run now committed");
            replacement.setSyncRate("RIGHTNOW");
            replacement.setCron(null);
            orchestrator.executePlannedEdit(DatasourceSaveOrchestrator.EditSource.of(newSource), edit, now, "leaf", () -> {
                tasks.update(replacement);
                sync.addSchedule(replacement, now);
                check(scheduler.getTrigger(replacementKey) instanceof org.quartz.CronTrigger);
            });
            store.move(BusiResourceEnum.DATASOURCE, 3L, 0L, new BusiCreateFolderRequest());
            check(jdbc.queryForObject("select pid from core_datasource where id=3", Long.class) == 0L);
            orchestrator.finishEditSchedule(3L, now);
            orchestrator.finishEditSchedule(3L, stale);
            var immediate = scheduler.getTrigger(replacementKey);
            check(immediate instanceof org.quartz.SimpleTrigger);
            check(String.valueOf(now.id()).equals(immediate.getJobDataMap().getString(ExtractDataJob.UPDATE_EXECUTION_ID)));
            scheduler.start();
            check("run now committed".equals(replacementExtraction.get(10, TimeUnit.SECONDS)));
        } finally {
            scheduler.shutdown(true);
            new io.dataease.utils.CommonBeanFactory().setApplicationContext(null);
        }
    }
}
