import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTask;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.manage.DatasourceInvokeManage;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.datasource.manage.EngineConfigManage;
import io.dataease.datasource.provider.H2EngineProvider;
import io.dataease.datasource.provider.ProviderUtil;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.datasource.strategy.ApiWriteStrategy;
import io.dataease.datasource.strategy.DatasourceCreateReceipt;
import io.dataease.extensions.datasource.dto.ConnectionObj;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.dto.TaskDTO;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.job.schedule.ScheduleManager;
import org.quartz.JobKey;
import org.quartz.impl.StdSchedulerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import static org.mockito.Mockito.*;

/** Real H2 table collisions and Quartz RAM store collisions. No external services. */
class DatasourceOwnedEffectsTest {
    public static void main(String[] args) throws Exception {
        new io.dataease.utils.LocalModelUtils().setModelValue("standalone");
        tables();
        capturedPool();
        schedules();
        tasks();
        var receipt = new DatasourceCreateReceipt();
        var cleaned = new ArrayList<Integer>();
        receipt.record(() -> cleaned.add(1));
        receipt.record(() -> { cleaned.add(2); throw new Exception("failed cleanup"); });
        receipt.record(() -> cleaned.add(3));
        try { receipt.rollback(); throw new AssertionError(); }
        catch (Exception expected) { check(expected.getSuppressed().length == 1); }
        receipt.rollback();
        check(cleaned.equals(List.of(3, 2, 1)));
        System.out.println("PASS strict table and schedule ownership, reverse single-use receipt compensation");
    }

    static void tables() throws Exception {
        var sync = new DatasourceSyncManage();
        var engines = mock(EngineConfigManage.class);
        ReflectionTestUtils.setField(sync, "engineConfigManage", engines);
        var engine = new CoreDeEngine();
        engine.setType("h2"); engine.setId(1L); engine.setConfiguration("{\"queryTimeout\":5}");
        when(engines.info()).thenReturn(engine);
        var provider = mock(Provider.class);
        when(provider.getConnection(any())).thenAnswer(call -> {
            DatasourceDTO dto = call.getArgument(0);
            var conn = new ConnectionObj(); conn.setConnection(DriverManager.getConnection(url(dto.getId()))); return conn;
        });
        try (var factory = mockStatic(ProviderFactory.class); var dialect = mockStatic(ProviderUtil.class);
             var first = DriverManager.getConnection(url(1L)); var second = DriverManager.getConnection(url(2L));
             var one = first.createStatement(); var two = second.createStatement()) {
            factory.when(() -> ProviderFactory.getProvider("h2")).thenReturn(provider);
            dialect.when(() -> ProviderUtil.getEngineProvider("h2")).thenReturn(new H2EngineProvider());
            var field = new TableField(); field.setName("v"); field.setChecked(true); field.setDeExtractType(1);
            var receipt = new DatasourceCreateReceipt();
            one.execute("create table \"collision\"(v int)");
            one.execute("insert into \"collision\" values (1)");
            two.execute("create table \"fresh\"(v int)");
            var captured = sync.captureCreationEngine();
            captured.create("fresh", List.of(field), receipt);
            try { captured.create("collision", List.of(field), receipt); throw new AssertionError(); }
            catch (java.sql.SQLException expected) { check("42S01".equals(expected.getSQLState())); }
            engine.setId(2L);
            receipt.rollback(); receipt.rollback();
            check(one.executeQuery("select * from \"collision\"").next());
            check(!first.getMetaData().getTables(null, "PUBLIC", "fresh", null).next());
            check(second.getMetaData().getTables(null, "PUBLIC", "fresh", null).next());
        }
    }

    static void capturedPool() throws Exception {
        var sync = new DatasourceSyncManage();
        var engines = mock(EngineConfigManage.class);
        ReflectionTestUtils.setField(sync, "engineConfigManage", engines);
        var engine = new CoreDeEngine();
        engine.setType("h2"); engine.setId(3L); engine.setConfiguration("{\"queryTimeout\":7}");
        when(engines.info()).thenReturn(engine);
        var provider = mock(io.dataease.datasource.provider.CalciteProvider.class);
        var pool = mock(javax.sql.DataSource.class);
        when(provider.captureCreationEngineDataSource(any())).thenReturn(pool);
        var statements = new ArrayList<java.sql.Statement>();
        when(pool.getConnection()).thenAnswer(call -> {
            var conn = spy(DriverManager.getConnection(url(3L)));
            conn.setSchema("SELECTED");
            var ddl = spy(conn.createStatement());
            doReturn(ddl).when(conn).createStatement();
            statements.add(ddl);
            return conn;
        });
        try (var factory = mockStatic(ProviderFactory.class); var dialect = mockStatic(ProviderUtil.class);
             var db = DriverManager.getConnection(url(3L)); var admin = db.createStatement()) {
            factory.when(() -> ProviderFactory.getProvider("h2")).thenReturn(provider);
            dialect.when(() -> ProviderUtil.getEngineProvider("h2")).thenReturn(new H2EngineProvider());
            var field = new TableField(); field.setName("v"); field.setChecked(true); field.setDeExtractType(1);
            admin.execute("create schema SELECTED");
            admin.execute("create table PUBLIC.\"book\"(v int)");
            var receipt = new DatasourceCreateReceipt();
            var captured = sync.captureCreationEngine();
            captured.create("book", List.of(field), receipt);
            check(db.getMetaData().getTables(null, "SELECTED", "book", null).next());
            var tasks = mock(io.dataease.datasource.server.DatasourceTaskServer.class);
            when(tasks.initTaskLog(anyLong(), isNull(), eq("book"), anyString()))
                    .thenReturn(new io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog());
            ReflectionTestUtils.setField(sync, "datasourceTaskServer", tasks);
            admin.execute("create table SELECTED.\"tmp_book\"(v int)");
            admin.execute("insert into SELECTED.\"tmp_book\" values (99)");
            engine.setId(42L);
            try (var excel = mockConstruction(io.dataease.datasource.provider.ExcelUtils.class, (mock, context) ->
                    doAnswer(call -> {
                        io.dataease.datasource.provider.ExcelUtils.ExcelBatchConsumer sink = call.getArgument(4);
                        sink.accept(List.<String[]>of(new String[]{"new row"}));
                        return null;
                    }).when(mock).consumeDataByBatch(any(), anyInt(), anyInt(), isNull(), any()))) {
                var req = new io.dataease.extensions.datasource.dto.DatasourceRequest();
                var datasource = new DatasourceDTO(); datasource.setId(77L);
                req.setDatasource(datasource); req.setTable("book");
                sync.importCreatedExcelTable(req, List.of(field), captured);
                try (var values = admin.executeQuery("select * from SELECTED.\"book\"")) {
                    check(values.next() && values.getString(1).equals("new row"));
                }
                try (var values = admin.executeQuery("select * from SELECTED.\"tmp_book\"")) {
                    check(values.next() && values.getInt(1) == 99);
                }
            }
            receipt.rollback();
            check(db.getMetaData().getTables(null, "PUBLIC", "book", null).next());
            check(!db.getMetaData().getTables(null, "SELECTED", "book", null).next());
            check(statements.size() == 3);
            for (var statement : statements) verify(statement).setQueryTimeout(7);
            verify(provider).captureCreationEngineDataSource(any()); verify(provider, never()).getConnection(any());
            var tooWide = mock(java.sql.Statement.class);
            var connection = mock(java.sql.Connection.class);
            doReturn(connection).when(pool).getConnection();
            when(connection.createStatement()).thenReturn(tooWide);
            when(tooWide.execute(anyString())).thenThrow(new java.sql.SQLException("Row size too large"));
            try {
                captured.create("wide", List.of(field), receipt);
                throw new AssertionError("expected a table width error");
            } catch (io.dataease.exception.DEException expected) {
                check(expected.getMessage().contains("文本内容超出最大支持范围") && expected.getMessage().contains("wide"));
            }
            receipt.rollback();
            verify(tooWide, times(1)).execute(anyString());
        }
    }

    static void tasks() {
        var config = new org.hibernate.cfg.Configuration().addAnnotatedClass(CoreDatasourceTask.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:owned_task")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        try (var db = config.buildSessionFactory(); var ids = mockStatic(io.dataease.utils.IDUtils.class)) {
            var shared = org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(db);
            var tasks = new io.dataease.datasource.server.DatasourceTaskServer();
            ReflectionTestUtils.setField(tasks, "entityManager", shared);
            var tx = new org.springframework.transaction.support.TransactionTemplate(new org.springframework.orm.jpa.JpaTransactionManager(db));
            ids.when(io.dataease.utils.IDUtils::snowID).thenReturn(8L);
            var old = new CoreDatasourceTask(); old.setDsId(11L); old.setName("existing");
            var attempt = new CoreDatasourceTask(); attempt.setDsId(12L); attempt.setName("new");
            for (var task : List.of(old, attempt)) { task.setSyncRate("RIGHTNOW"); task.setUpdateType("all_scope"); }
            tx.executeWithoutResult(s -> tasks.insertForCreate(old));
            try { tx.executeWithoutResult(s -> tasks.insertForCreate(attempt)); throw new AssertionError(); }
            catch (jakarta.persistence.PersistenceException expected) { }
            tx.executeWithoutResult(s -> tasks.deleteCreatedTask(8L, 12L));
            check("existing".equals(shared.find(CoreDatasourceTask.class, 8L).getName()));
            tx.executeWithoutResult(s -> tasks.deleteCreatedTask(8L, 11L));
            check(shared.find(CoreDatasourceTask.class, 8L) == null);
        }
    }

    static String url(Long engine) { return "jdbc:h2:mem:engine" + engine + ";MODE=MySQL;DB_CLOSE_DELAY=-1"; }

    static void schedules() throws Exception {
        var settings = new Properties();
        settings.setProperty("org.quartz.scheduler.instanceName", "owned-effects");
        settings.setProperty("org.quartz.threadPool.threadCount", "1");
        settings.setProperty("org.quartz.jobStore.class", "org.quartz.simpl.RAMJobStore");
        var scheduler = new StdSchedulerFactory(settings).getScheduler();
        try {
            var manager = new ScheduleManager(); ReflectionTestUtils.setField(manager, "scheduler", scheduler);
            var sync = new DatasourceSyncManage(); ReflectionTestUtils.setField(sync, "scheduleManager", manager);
            var tasks = mock(DatasourceTaskServer.class);
            ReflectionTestUtils.setField(sync, "datasourceTaskServer", tasks);
            // Reuse a task ID to exercise collisions in the real Quartz store.
            doAnswer(call -> {
                call.getArgument(0, CoreDatasourceTask.class).setId(18L);
                return null;
            }).when(tasks).insertForCreate(any());
            var api = mock(DatasourceInvokeManage.class);
            when(api.invokeMethod(eq("API"), eq("getApiTables"), eq(DatasourceRequest.class), any()))
                    .thenReturn(List.of());
            var strategy = new ApiWriteStrategy();
            ReflectionTestUtils.setField(strategy, "datasourceInvokeManage", api);
            ReflectionTestUtils.setField(strategy, "datasourceSyncManage", sync);
            ReflectionTestUtils.setField(strategy, "datasourceTaskServer", tasks);
            ReflectionTestUtils.setField(strategy, "orchestrator", mock(DatasourceSaveOrchestrator.class));
            var source = new CoreDatasource();
            source.setId(7L); source.setType("API"); source.setName("schedule-test");
            var dto = new DatasourceDTO();
            dto.setId(source.getId()); dto.setType(source.getType());
            var schedule = new TaskDTO();
            schedule.setSyncRate("RIGHTNOW");
            dto.setSyncSetting(schedule);
            var job = new JobKey("18", "7");
            var trigger = new org.quartz.TriggerKey("18", "7");

            // Creation registers the Quartz job only after the metadata commit.
            var abandoned = new DatasourceCreateReceipt();
            strategy.executeCreate(dto, source, 1L, abandoned);
            check(!scheduler.checkExists(job) && !scheduler.checkExists(trigger));
            abandoned.rollback();
            check(!scheduler.checkExists(job) && !scheduler.checkExists(trigger));

            var owner = new DatasourceCreateReceipt();
            strategy.executeCreate(dto, source, 2L, owner);
            check(!scheduler.checkExists(job) && !scheduler.checkExists(trigger));
            owner.commit();
            var original = scheduler.getTrigger(trigger);
            check(original != null && original.getJobKey().equals(job));
            verify(tasks).markScheduleRegistered(18L);

            var collision = new DatasourceCreateReceipt();
            strategy.executeCreate(dto, source, 3L, collision);
            collision.commit();
            verify(tasks).markScheduleFailed(eq(18L), anyString());
            collision.rollback();
            check(scheduler.checkExists(job));
            check(original.getStartTime().equals(scheduler.getTrigger(trigger).getStartTime()));

            // A valid but expired window creates no cron trigger and owns no cleanup.
            schedule.setSyncRate("CRON"); schedule.setStartTime(1L); schedule.setEndTime(2L);
            var expired = new DatasourceCreateReceipt();
            strategy.executeCreate(dto, source, 4L, expired);
            expired.commit();
            verify(tasks, times(2)).markScheduleRegistered(18L);
            expired.rollback();
            check(scheduler.getTrigger(trigger) instanceof org.quartz.SimpleTrigger);
            check(original.getStartTime().equals(scheduler.getTrigger(trigger).getStartTime()));

            var task = new CoreDatasourceTask(); task.setId(18L); task.setDsId(source.getId());
            sync.deleteSchedule(task);
            check(!scheduler.checkExists(job) && !scheduler.checkExists(trigger));
        } finally {
            scheduler.shutdown();
        }
    }

    static void check(boolean valid) { if (!valid) throw new AssertionError(); }
}
