package io.dataease.ai;

import io.dataease.ai.dao.entity.*;
import io.dataease.ai.dao.entity.CoreAiTaskAttempt;
import io.dataease.ai.dao.entity.CoreAiTaskNode;
import io.dataease.dao.auto.entity.DeStandaloneVersion;
import io.dataease.dao.auto.repo.DeStandaloneVersionRepository;
import io.dataease.extensions.datasource.utils.SpringContextUtil;
import io.dataease.listener.InitSqlListener;
import io.dataease.listener.sql.AiAuditEvidenceInit;
import io.dataease.listener.sql.AiAuditExecutionMetadataInit;
import io.dataease.listener.sql.AiTaskDeliveryInit;
import io.dataease.listener.sql.AiTaskInit;
import io.dataease.listener.sql.AiTaskSchedulingInit;
import io.dataease.listener.sql.AiRecoveryInit;
import io.dataease.listener.sql.AiConfigurationInit;
import io.dataease.listener.sql.DatasourceMetadataInit;
import io.dataease.listener.sql.DatasourceValueReferencesInit;
import io.dataease.listener.sql.DatasetSemanticsInit;
import io.dataease.listener.sql.AiConfigurationMenuInit;
import io.dataease.listener.sql.AiKeyringInit;
import io.dataease.listener.sql.AiRecordsMenuInit;
import io.dataease.listener.sql.AiSettingsDefaultsInit;
import io.dataease.listener.sql.AiModelRequestLimitInit;
import io.dataease.menu.dao.auto.entity.CoreMenu;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.cfg.Configuration;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Startup migration boundary: real version repository, SqlBlocks and isolated H2, with ddl-auto disabled. */
public final class TaskMigrationRegression {
    private static final List<String> AUDIT_EVIDENCE_COLUMNS =
            List.of("tool_name", "recovery_reason", "capture_truncated", "validation_failed");
    private static final List<String> AUDIT_EXECUTION_METADATA_COLUMNS =
            List.of("conversation_id", "cancellation_reason", "failure_code");
    public static void main(String[] args) {
        upgrade("2.44");
        upgrade("2.45");
        upgrade("2.46");
        upgrade("2.48");
        upgrade("2.47");
        upgrade("2.49");
        upgrade("2.50");
        upgrade("2.52");
        upgrade("2.54");
        upgrade("2.55");
        upgrade("2.56");
        System.out.println("PASS dev-v3 and legacy AI upgrades through 2.71, task diagnostics, collision protection, retry and repeat startup");
    }

    private static void upgrade(String installedVersion) {
        String url = "jdbc:h2:mem:ai_task_upgrade_" + installedVersion.replace('.', '_') + ";DB_CLOSE_DELAY=-1";
        var configuration = new Configuration()
                .addAnnotatedClass(DeStandaloneVersion.class)
                .addAnnotatedClass(CoreMenu.class)
                .addAnnotatedClass(CoreAiTask.class)
                .addAnnotatedClass(CoreAiTaskAttempt.class)
                .addAnnotatedClass(CoreAiTaskNode.class)
                .addAnnotatedClass(CoreAiAuditRetired.class).addAnnotatedClass(CoreAiAuditDraft.class).addAnnotatedClass(CoreAiAuditExecution.class).addAnnotatedClass(CoreAiAuditEntry.class)
                .addAnnotatedClass(CoreAiAuditRequest.class).addAnnotatedClass(CoreAiTaskSchedule.class).addAnnotatedClass(CoreAiTaskResource.class)
                .addAnnotatedClass(CoreAiSetting.class).addAnnotatedClass(CoreAiModel.class).addAnnotatedClass(CoreAiOrgPolicy.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.username", "sa")
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "none");
        try (var factory = configuration.buildSessionFactory(); var context = new StaticApplicationContext()) {
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory);
            var manager = new JpaTransactionManager(factory);
            var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
            var failAuditUpgrade = new AtomicBoolean("2.56".equals(installedVersion));
            var failLimitsUpgrade = new AtomicBoolean("2.50".equals(installedVersion));
            var auditDdl = new JdbcTemplate(jdbc.getDataSource()) {
                @Override
                public void execute(String sql) {
                    if (sql.startsWith("alter table core_ai_audit_entry add validation_failed") && failAuditUpgrade.getAndSet(false))
                        throw new IllegalStateException("controlled audit evidence DDL failure");
                    if (sql.startsWith("alter table core_ai_setting add max_output_unit") && failLimitsUpgrade.getAndSet(false))
                        throw new IllegalStateException("controlled call limits DDL failure");
                    super.execute(sql);
                }
            };
            var auditEvidence = new AiAuditEvidenceInit(auditDdl, factory);
            var auditExecutionMetadata = new AiAuditExecutionMetadataInit(jdbc, factory);
            jdbc.execute("create table de_standalone_version (installed_rank integer primary key, version varchar(50), description varchar(200) not null, type varchar(20) not null, script varchar(1000) not null, checksum integer, installed_by varchar(100) not null, installed_on timestamp not null, execution_time integer not null, success boolean not null)");
            boolean hasLegacyAi = !List.of("2.44", "2.45", "2.46").contains(installedVersion);
            boolean failedMenu = "2.45".equals(installedVersion);
            if (failedMenu) {
                jdbc.update("insert into de_standalone_version values (1, '2.44', 'ddl', 'SQL', 'V2.44__ddl.sql', 0, 'system', CURRENT_TIMESTAMP, 0, true)");
            }
            jdbc.update("insert into de_standalone_version values (?, ?, 'ddl', 'SQL', ?, 0, 'system', CURRENT_TIMESTAMP, 0, ?)",
                    failedMenu ? 2 : 1, installedVersion, "V" + installedVersion + "__ddl.sql", !failedMenu);
            jdbc.execute("create table core_menu (id bigint primary key, pid bigint, type int, name varchar(45), component varchar(45), path varchar(45), menu_sort int, icon varchar(45), hidden boolean, in_layout boolean, auth boolean)");
            for (String table : List.of("core_dataset_group", "core_dataset_table", "core_dataset_table_field")) {
                jdbc.execute("create table " + table + " (id bigint primary key)");
            }
            var metadata = new DatasourceMetadataInit(factory, jdbc);
            if (hasLegacyAi) {
                seedLegacyAi(installedVersion, jdbc, factory, em, manager, metadata);
                // JDBC table patterns treat each underscore as a wildcard. This column must not suppress 2.69.
                jdbc.execute("create table coreXaiXauditXexecution (run_started_at bigint)");
            }
            // After an upgrade from dev-v3, old menu migrations could succeed even when AI 2.44 was skipped.
            if (hasLegacyAi || "2.46".equals(installedVersion)) {
                new AiRecordsMenuInit(em, manager).execute();
            } else if (failedMenu) {
                jdbc.update("insert into core_menu (id, pid, type, name, component) values (140, 15, 2, 'other', 'system/other')");
            }
            var beans = context.getBeanFactory();
            beans.registerSingleton("transactionManager", manager);
            var repository = new JpaRepositoryFactoryBean<DeStandaloneVersionRepository, DeStandaloneVersion, Long>(DeStandaloneVersionRepository.class);
            repository.setEntityManager(em);
            beans.registerSingleton("entityPathResolver", org.springframework.data.querydsl.SimpleEntityPathResolver.INSTANCE);
            repository.setEntityPathResolver(beans.getBeanProvider(org.springframework.data.querydsl.EntityPathResolver.class));
            repository.setBeanFactory(beans);
            repository.afterPropertiesSet();
            beans.registerSingleton("versions", repository.getObject());
            // Register out of order so production startup must sort by migration version.
            var callLimits = new io.dataease.listener.sql.AiCallLimitsInit(auditDdl, factory);
            beans.registerSingleton("callLimits", callLimits);
            beans.registerSingleton("auditQueueTime", new io.dataease.listener.sql.AiAuditQueueTimeInit(auditDdl, factory));
            beans.registerSingleton("auditDataset", new io.dataease.listener.sql.AiAuditDatasetInit(jdbc, factory, em, manager));
            var taskDiagnostics = new io.dataease.listener.sql.AiTaskAuditDiagnosticsInit(jdbc, factory);
            beans.registerSingleton("taskDiagnostics", taskDiagnostics);
            beans.registerSingleton("auditExecutionMetadata", auditExecutionMetadata);
            beans.registerSingleton("auditEvidence", auditEvidence);
            beans.registerSingleton("auditRequest", new io.dataease.listener.sql.AiAuditRequestInit(jdbc, factory, em, manager));
            beans.registerSingleton("auditRecovery", new io.dataease.listener.sql.AiAuditRecoveryInit(jdbc, factory));
            beans.registerSingleton("usageEpoch", new io.dataease.listener.sql.AiUsageEpochInit(jdbc, factory));
            beans.registerSingleton("retention", new io.dataease.listener.sql.AiRetentionInit(jdbc, factory, em, manager));
            beans.registerSingleton("audit", new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager));
            beans.registerSingleton("recovery", new AiRecoveryInit(jdbc, factory));
            beans.registerSingleton("taskSchedule", new AiTaskSchedulingInit(jdbc, factory, em, manager));
            beans.registerSingleton("taskResource", new io.dataease.listener.sql.AiTaskResourceInit(jdbc, factory, em, manager));
            beans.registerSingleton("taskDelivery", new AiTaskDeliveryInit(jdbc, factory));
            beans.registerSingleton("task", new AiTaskInit(jdbc, factory, em, manager));
            beans.registerSingleton("metadata", metadata);
            beans.registerSingleton("datasetSemantics", new DatasetSemanticsInit(jdbc, factory));
            beans.registerSingleton("valueReferences", new DatasourceValueReferencesInit(jdbc, factory));
            beans.registerSingleton("modelRequestLimit", new AiModelRequestLimitInit(jdbc, factory));
            beans.registerSingleton("defaults", new AiSettingsDefaultsInit(jdbc));
            beans.registerSingleton("keyring", new AiKeyringInit(jdbc, factory));
            beans.registerSingleton("recordsMenu", new AiRecordsMenuInit(em, manager));
            beans.registerSingleton("configMenu", new AiConfigurationMenuInit(em, manager));
            beans.registerSingleton("config", new AiConfigurationInit(jdbc, factory, em, manager));
            new SpringContextUtil().setApplicationContext(context);
            var listener = new InitSqlListener();
            var injection = new org.springframework.beans.factory.annotation.AutowiredAnnotationBeanPostProcessor();
            injection.setBeanFactory(beans);
            injection.processInjection(listener);
            if (failedMenu) {
                try {
                    listener.run(null);
                    throw new AssertionError("foreign menu 140 accepted");
                } catch (RuntimeException failure) {
                    if (!(failure.getCause() instanceof IllegalStateException cause)
                            || !"AI configuration menu ID is already in use".equals(cause.getMessage())) throw failure;
                }
                if (!"system/other".equals(jdbc.queryForObject("select component from core_menu where id=140", String.class))
                        || jdbc.queryForObject("select count(*) from core_ai_setting where id=1", Long.class) != 1L
                        || jdbc.queryForObject("select count(*) from de_standalone_version where version='2.46' and success=false", Long.class) != 1L) {
                    throw new AssertionError("expected configuration before collision, original menu and failed version preserved");
                }
                // Resolve only this synthetic collision and exercise the normal startup retry.
                jdbc.update("delete from core_menu where id=140");
            }
            boolean partialAuditUpgrade = failAuditUpgrade.get();
            if (partialAuditUpgrade) {
                try {
                    listener.run(null);
                    throw new AssertionError("audit fixture must fail while adding the fourth evidence column");
                } catch (RuntimeException failure) {
                    if (!(failure.getCause() instanceof IllegalStateException cause)
                            || !"controlled audit evidence DDL failure".equals(cause.getMessage())) throw failure;
                }
                if (jdbc.queryForObject("select count(*) from de_standalone_version where version='2.66' and success=false", Long.class) != 1L)
                    throw new AssertionError("2.66 partial migration must remain eligible for startup retry");
                jdbc.update("update core_ai_audit_entry set tool_name='validate',recovery_reason='response_invalid',capture_truncated=true where id=902");
            }
            if (failLimitsUpgrade.get()) {
                try {
                    listener.run(null);
                    throw new AssertionError("call limits DDL fault was not exercised");
                } catch (RuntimeException failure) {
                    if (!(failure.getCause() instanceof IllegalStateException cause)
                            || !"controlled call limits DDL failure".equals(cause.getMessage())) throw failure;
                }
                if (jdbc.queryForObject("select max_input_chars from core_ai_setting where id=1", Integer.class) != 12345
                        || jdbc.queryForObject("select count(*) from de_standalone_version where version='2.68' and success=false", Integer.class) != 1)
                    throw new AssertionError("interrupted 2.68 must leave custom settings intact for retry");
            }
            listener.run(null);
            if (jdbc.queryForObject("select count(*) from core_menu where id=140 and pid=141 and name='ai-models'", Long.class) != 1L
                    || jdbc.queryForObject("select count(*) from core_menu where id=142 and pid=141", Long.class) != 1L) {
                throw new AssertionError("AI model/records menu missing after upgrade");
            }
            for (String table : List.of("core_ai_task", "core_ai_task_attempt", "core_ai_task_node", "core_ai_task_schedule", "core_ai_task_resource", "core_datasource_table_semantic", "core_datasource_field_semantic", "core_datasource_relation", "core_datasource_relation_condition")) {
                jdbc.queryForObject("select count(*) from " + table, Long.class);
            }
            jdbc.update("insert into core_ai_task_attempt (id, task_id, attempt_number, retry_hash, status, created_at, finished_at, delivery_expires_at, notice_ack_at, retry_safe) values (1, 1, 1, 'migration-result', 'COMPLETED', 1000, 2000, 3000, 2000, true)");
            if (jdbc.queryForObject("select delivery_expires_at from core_ai_task_attempt where id = 1", Long.class) != 3000L) throw new AssertionError("delivery facts unavailable after startup");
            var versions = jdbc.queryForList("select version from de_standalone_version where success = true order by installed_rank", String.class);
            var expected = new ArrayList<String>();
            expected.add(failedMenu ? "2.44" : installedVersion);
            for (int minor = 45; minor <= 62; minor++) expected.add("2." + minor);
            expected.addAll(List.of("2.65", "2.66", "2.67", "2.68", "2.69", "2.70", "2.71"));
            if (hasLegacyAi && jdbc.queryForObject("select run_started_at from core_ai_audit_execution where id='legacy-audit'", Long.class) != null)
                throw new AssertionError("upgrade fabricated an execution start for a historical attempt");
            if (hasLegacyAi && (jdbc.queryForObject("select deadline from core_ai_audit_execution where id='legacy-audit'", Long.class) != 301000
                    || jdbc.queryForObject("select retention_days from core_ai_audit_execution where id='legacy-audit'", Integer.class) != 30))
                throw new AssertionError("startup must apply 2.58 audit recovery after retention settings exist");
            if (hasLegacyAi && !"2.47".equals(installedVersion) && jdbc.queryForObject("select count(*) from core_datasource_table_semantic where id = 81 and table_name = 'orders'", Integer.class) != 1) throw new AssertionError("semantic content lost during task upgrade");
            if (List.of("2.49", "2.50").contains(installedVersion) && (jdbc.queryForObject("select delivery_expires_at from core_ai_task_attempt where id = 777", Long.class) != 604802000L
                    || jdbc.queryForObject("select notice_ack_at from core_ai_task_attempt where id = 777", Long.class) != 2000L)) throw new AssertionError("startup must preserve original completion expiry and acknowledge legacy result");
            if (jdbc.queryForObject("select task_max_running from core_ai_setting where id=1", Integer.class) != 5
                    || jdbc.queryForObject("select task_max_queued from core_ai_setting where id=1", Integer.class) != 200) throw new AssertionError("scheduler capacity defaults missing after actual startup upgrade");
            if (List.of("2.49", "2.50").contains(installedVersion) && (jdbc.queryForObject("select queue_deadline from core_ai_task_attempt where id=778", Long.class) != 302000L
                    || jdbc.queryForObject("select actor_id from core_ai_task where id=778", Long.class) != 1L
                    || jdbc.queryForObject("select queue_sequence from core_ai_task_attempt where id=778", Long.class) == null
                    || !"unchanged".equals(jdbc.queryForObject("select input_hash from core_ai_task where id=778", String.class)))) throw new AssertionError("scheduler startup must backfill accepted waiting facts without changing input binding");
            if (jdbc.queryForObject("select recovery_step_retries from core_ai_setting where id=1", Integer.class) != 2
                    || jdbc.queryForObject("select recovery_attempt_retries from core_ai_setting where id=1", Integer.class) != 3
                    || jdbc.queryForObject("select recovery_initial_delay_millis from core_ai_setting where id=1", Integer.class) != 1000
                    || jdbc.queryForObject("select revision from core_ai_setting where id=1", Long.class) != (hasLegacyAi ? 43L : 1L)
                    || jdbc.queryForObject("select max_input_chars from core_ai_setting where id=1", Integer.class) != 0
                    || jdbc.queryForObject("select enabled from core_ai_setting where id=1", Boolean.class) != hasLegacyAi) throw new AssertionError("call-limit migration resets custom limits and preserves the service switch");
            if (List.of("2.49", "2.50").contains(installedVersion) && (jdbc.queryForObject("select retry_safe from core_ai_task_attempt where id=777", Boolean.class)
                    || jdbc.queryForObject("select retry_safe from core_ai_task_attempt where id=778", Boolean.class))) throw new AssertionError("unknown legacy replay safety must fail closed for finished and queued attempts");
            if (jdbc.queryForObject("select audit_retention_days from core_ai_setting where id=1", Integer.class) != 30
                    || jdbc.queryForObject("select delivery_retention_days from core_ai_setting where id=1", Integer.class) != 7) throw new AssertionError("retention defaults unavailable after ordered startup");
            jdbc.queryForObject("select count(*) from core_ai_audit_retired", Long.class);
            jdbc.queryForObject("select count(*) from core_ai_audit_request", Long.class);
            if (hasLegacyAi) {
                verifyAuditEvidence(jdbc, partialAuditUpgrade, false);
                var legacy = jdbc.queryForMap("select conversation_id,cancellation_reason,failure_code from core_ai_audit_execution where id='retained-audit'");
                if (legacy.values().stream().anyMatch(java.util.Objects::nonNull))
                    throw new AssertionError("The upgrade must preserve unknown legacy execution metadata");
            }
            jdbc.update("insert into core_ai_audit_execution(id,status,conversation_id,cancellation_reason,failure_code) "
                    + "values('cancelled-audit','CANCELLED','editor-conversation','SESSION_INVALIDATED','forbidden')");
            jdbc.queryForObject("select count(delivery_purged_at) from core_ai_task_attempt", Long.class);
            if (jdbc.queryForObject("select max_model_requests from core_ai_setting where id=1", Integer.class) != 30)
                throw new AssertionError("fresh and upgraded configurations must allow 30 model requests");
            jdbc.update("update core_ai_setting set max_model_requests=25 where id=1");
            if (!versions.equals(expected)) throw new AssertionError("startup skipped or reordered a migration: " + versions);
            if (jdbc.queryForObject("select usage_epoch from core_ai_setting where id=1", Long.class) != 0L) throw new AssertionError("legacy usage epoch default missing");
            jdbc.update("update core_ai_setting set usage_epoch=7 where id=1");
            int installedRecords = jdbc.queryForObject("select count(*) from de_standalone_version", Integer.class);
            if ("2.44".equals(installedVersion)) {
                jdbc.update("delete from de_standalone_version where version in ('2.70','2.71')");
                jdbc.execute("alter table core_ai_audit_execution drop column dataset_ref");
                jdbc.execute("drop table core_ai_audit_draft");
                jdbc.execute("alter table core_ai_task_attempt drop column audit_diagnostics");
                jdbc.execute("alter table core_ai_task_attempt drop column audit_retention_days");
                jdbc.execute("alter table core_ai_audit_execution drop column task_diagnostics");
                listener.run(null);
                if (jdbc.queryForObject("select count(dataset_ref) from core_ai_audit_execution", Long.class) != 0L
                        || jdbc.queryForObject("select count(*) from core_ai_audit_draft", Long.class) != 0L)
                    throw new AssertionError("Dataset migration must not infer historic links");
                if (jdbc.queryForMap("select audit_diagnostics,audit_retention_days from core_ai_task_attempt where id=1")
                        .values().stream().anyMatch(java.util.Objects::nonNull)
                        || jdbc.queryForObject("select task_diagnostics from core_ai_audit_execution where id='cancelled-audit'", String.class) != null)
                    throw new AssertionError("2.69 upgrade must keep existing attempts and audits with unknown diagnostics");
                jdbc.update("update core_ai_task_attempt set audit_diagnostics='{}', audit_retention_days=45 where id=1");
                jdbc.update("update core_ai_audit_execution set task_diagnostics='{}' where id='cancelled-audit'");
                taskDiagnostics.execute();
                if (!"{}".equals(jdbc.queryForObject("select audit_diagnostics from core_ai_task_attempt where id=1 and audit_retention_days=45", String.class))
                        || !"{}".equals(jdbc.queryForObject("select task_diagnostics from core_ai_audit_execution where id='cancelled-audit'", String.class)))
                    throw new AssertionError("repeating 2.70 must preserve frozen retention and captured diagnostics");
            }
            listener.run(null);
            new AiModelRequestLimitInit(jdbc, factory).execute();
            callLimits.execute();
            auditExecutionMetadata.execute();
            var cancelled = jdbc.queryForMap("select conversation_id,cancellation_reason,failure_code from core_ai_audit_execution where id='cancelled-audit'");
            if (!"editor-conversation".equals(cancelled.get("conversation_id"))
                    || !"SESSION_INVALIDATED".equals(cancelled.get("cancellation_reason"))
                    || !"forbidden".equals(cancelled.get("failure_code")))
                throw new AssertionError("Repeat startup must preserve execution metadata");
            if (hasLegacyAi) {
                if (partialAuditUpgrade) jdbc.update("update core_ai_audit_entry set validation_failed=false where id=902");
                auditEvidence.execute();
                verifyAuditEvidence(jdbc, partialAuditUpgrade, partialAuditUpgrade);
            }
            if (jdbc.queryForObject("select usage_epoch from core_ai_setting where id=1", Long.class) != 7L) throw new AssertionError("repeat startup rewrote durable shutdown epoch");
            if (jdbc.queryForObject("select max_model_requests from core_ai_setting where id=1", Integer.class) != 25)
                throw new AssertionError("repeat startup overwrote the administrator's model request limit");
            if (jdbc.queryForObject("select count(*) from de_standalone_version", Integer.class) != installedRecords
                    || jdbc.queryForObject("select count(*) from core_ai_task_attempt where id = 1", Integer.class) != 1) throw new AssertionError("repeat startup must preserve task and migration records");
            if ("2.44".equals(installedVersion)) {
                // Restore the historical version numbers and remove migration records the old branch cannot have.
                jdbc.update("delete from de_standalone_version where version in ('2.62','2.65','2.66','2.67','2.68','2.69','2.70','2.71')");
                for (int minor = 45; minor <= 61; minor++) {
                    String oldVersion = "2." + (minor - 1);
                    jdbc.update("update de_standalone_version set version=?, script=? where version=?",
                            oldVersion, "V" + oldVersion + "__ddl.sql", "2." + minor);
                }
                listener.run(null);
                if (jdbc.queryForObject("select usage_epoch from core_ai_setting where id=1", Long.class) != 7L
                        || jdbc.queryForObject("select notice_ack_at from core_ai_task_attempt where id=1", Long.class) != 2000L
                        || jdbc.queryForObject("select count(*) from core_menu", Long.class) != 3L
                        || jdbc.queryForObject("select count(*) from de_standalone_version", Integer.class) != installedRecords + 17) {
                    throw new AssertionError("upgrade from completed legacy 2.60 changed stored facts or skipped migrations");
                }
            }
        }
    }

    private static void seedLegacyAi(String installedVersion, JdbcTemplate jdbc, EntityManagerFactory factory,
                                     EntityManager em, JpaTransactionManager manager, DatasourceMetadataInit metadata) {
        // Simulate the already-installed AI 2.44 settings for historical AI branch snapshots.
        new AiConfigurationInit(jdbc, factory, em, manager).execute();
        jdbc.update("update core_ai_setting set enabled=true,revision=42,max_input_chars=12345 where id=1");
        for (String column : List.of("call_limits_version", "interactive_timeout_seconds", "background_timeout_seconds",
                "model_idle_timeout_seconds", "interactive_max_wait_seconds", "max_input_unit", "max_output_unit"))
            jdbc.execute("alter table core_ai_setting drop column " + column);
        if (!List.of("2.52", "2.54", "2.55", "2.56").contains(installedVersion)) for (String column : List.of("task_max_running", "task_max_queued", "task_max_queued_per_user", "task_max_wait_seconds",
                "recovery_step_retries", "recovery_attempt_retries", "recovery_initial_delay_millis")) jdbc.execute("alter table core_ai_setting drop column " + column);
        if (!"2.47".equals(installedVersion)) {
            metadata.execute();
            jdbc.update("insert into core_datasource_table_semantic (id, datasource_id, table_name, active, confirmed, available) values (81, 7, 'orders', true, false, true)");
        }
        if (List.of("2.49", "2.50").contains(installedVersion)) {
            new AiTaskInit(jdbc, factory, em, manager).execute();
            for (String column : List.of("retry_safe", "recovery_json", "execution_id", "queue_deadline", "queue_sequence")) jdbc.execute("alter table core_ai_task_attempt drop column " + column);
            jdbc.execute("alter table core_ai_task drop column actor_id");
            if ("2.49".equals(installedVersion)) {
                jdbc.execute("alter table core_ai_task_attempt drop column delivery_expires_at");
                jdbc.execute("alter table core_ai_task_attempt drop column notice_ack_at");
                jdbc.update("insert into core_ai_task_attempt (id,task_id,attempt_number,retry_hash,status,created_at,finished_at) values (777,777,1,'legacy-upgrade','COMPLETED',1000,2000)");
            } else jdbc.update("insert into core_ai_task_attempt (id,task_id,attempt_number,retry_hash,status,created_at,finished_at,delivery_expires_at,notice_ack_at) values (777,777,1,'legacy-upgrade','COMPLETED',1000,2000,604802000,2000)");
            jdbc.update("insert into core_ai_task (id,current_attempt_id,owner_binding,submission_hash,input_hash,owner_json,input_json,context_json,created_at) values (778,778,'legacy-owner','legacy-submission','unchanged','{\"actor\":1}','{}','{}',2000)");
            jdbc.update("insert into core_ai_task_attempt (id,task_id,attempt_number,retry_hash,status,created_at) values (778,778,1,'legacy-queued','QUEUED',2000)");
        }
        if (List.of("2.52", "2.54", "2.55", "2.56").contains(installedVersion)) {
            new AiTaskInit(jdbc, factory, em, manager).execute();
            new AiTaskDeliveryInit(jdbc, factory).execute();
            new AiRecoveryInit(jdbc, factory).execute();
            new AiTaskSchedulingInit(jdbc, factory, em, manager).execute();
        }
        if (List.of("2.54", "2.55", "2.56").contains(installedVersion)) new io.dataease.listener.sql.AiTaskResourceInit(jdbc, factory, em, manager).execute();
        new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager).execute();
        for (String column : List.of("deadline", "retention_days", "recovered_at")) jdbc.execute("alter table core_ai_audit_execution drop column " + column);
        for (String column : AUDIT_EXECUTION_METADATA_COLUMNS) jdbc.execute("alter table core_ai_audit_execution drop column " + column);
        for (String column : AUDIT_EVIDENCE_COLUMNS) jdbc.execute("alter table core_ai_audit_entry drop column " + column);
        jdbc.update("insert into core_ai_audit_execution(id,status,started_at) values('legacy-audit','RUNNING',1000)");
        jdbc.update("insert into core_ai_audit_execution(id,status,started_at,finished_at,retention_expires_at,last_sequence) values('retained-audit','COMPLETED',1000,2000,?,2)",
                System.currentTimeMillis() + 60_000);
        jdbc.update("insert into core_ai_audit_entry(id,execution_id,sequence,kind,status,request_body,response_body) values "
                + "(901,'retained-audit',1,'MODEL','SUCCEEDED','legacy request','legacy response'),"
                + "(902,'retained-audit',2,'TOOL','SUCCEEDED','tool request','tool response')");
        if (List.of("2.55", "2.56").contains(installedVersion)) new io.dataease.listener.sql.AiRetentionInit(jdbc, factory, em, manager).execute();
        jdbc.execute("alter table core_ai_setting drop column max_model_requests");
        if (!"2.56".equals(installedVersion)) for (String table : List.of("core_ai_setting", "core_ai_org_policy")) jdbc.execute("alter table " + table + " drop column usage_epoch");
        if (!List.of("2.55", "2.56").contains(installedVersion)) for (String column : List.of("audit_retention_days", "delivery_retention_days")) jdbc.execute("alter table core_ai_setting drop column " + column);
        if (List.of("2.49", "2.50", "2.52", "2.54").contains(installedVersion)) jdbc.execute("alter table core_ai_task_attempt drop column delivery_purged_at");
    }

    private static void verifyAuditEvidence(JdbcTemplate jdbc, boolean partial, boolean recordedValidation) {
        var old = jdbc.queryForMap("select request_body,response_body,tool_name,recovery_reason,capture_truncated,validation_failed from core_ai_audit_entry where id=901");
        var newer = jdbc.queryForMap("select request_body,response_body,tool_name,recovery_reason,capture_truncated,validation_failed from core_ai_audit_entry where id=902");
        if (!"legacy request".equals(old.get("request_body")) || !"legacy response".equals(old.get("response_body"))
                || AUDIT_EVIDENCE_COLUMNS.stream().anyMatch(column -> old.get(column) != null)
                || !"tool request".equals(newer.get("request_body")) || !"tool response".equals(newer.get("response_body"))
                || !java.util.Objects.equals(partial ? "validate" : null, newer.get("tool_name"))
                || !java.util.Objects.equals(partial ? "response_invalid" : null, newer.get("recovery_reason"))
                || !java.util.Objects.equals(partial ? Boolean.TRUE : null, newer.get("capture_truncated"))
                || !java.util.Objects.equals(recordedValidation ? Boolean.FALSE : null, newer.get("validation_failed")))
            throw new AssertionError("Audit evidence upgrade and retry must preserve prior bodies and all four capture facts");
    }
}
