package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.jdbc.Size;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static io.dataease.api.ai.config.AiConfigDtos.*;

/** V3 pre-release reset. The marker commits with the defaults, including on databases with auto-committing DDL. */
@Component
public class AiCallLimitsInit implements CoreSqlBlock {
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiCallLimitsInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    public Version getVersion() { return new Version("2.68"); }

    public void execute() {
        Set<String> existing = jdbc.execute((ConnectionCallback<Set<String>>) connection -> {
            var columns = new HashSet<String>();
            for (String table : List.of("core_ai_setting", "CORE_AI_SETTING")) {
                try (var metadata = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (metadata.next()) {
                        if (table.equalsIgnoreCase(metadata.getString("TABLE_NAME")))
                            columns.add(metadata.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                    }
                }
            }
            return columns;
        });
        var session = factory.unwrap(SessionFactoryImplementor.class);
        var types = session.getTypeConfiguration().getDdlTypeRegistry();
        String integer = types.getTypeName(Types.INTEGER, session.getJdbcServices().getDialect());
        String unit = types.getTypeName(Types.VARCHAR, Size.length(1));
        for (String column : List.of("model_idle_timeout_seconds", "interactive_timeout_seconds", "background_timeout_seconds",
                "interactive_max_wait_seconds", "max_input_unit", "max_output_unit", "call_limits_version")) {
            if (!existing.contains(column))
                jdbc.execute("alter table core_ai_setting add " + column + " " + (column.endsWith("_unit") ? unit : integer));
        }

        var d = CALL_LIMIT_DEFAULTS;
        jdbc.update("""
                update core_ai_setting set call_limits_version = 1, revision = revision + 1, row_version = row_version + 1,
                    model_idle_timeout_seconds = ?, interactive_timeout_seconds = ?, background_timeout_seconds = ?,
                    max_model_requests = ?, max_input_chars = ?, max_output_tokens = ?, max_input_unit = null, max_output_unit = null,
                    interactive_concurrency = ?, interactive_max_wait_seconds = ?, task_max_running = ?, task_max_wait_seconds = ?,
                    task_max_queued = ?, task_max_queued_per_user = ?, recovery_step_retries = ?, recovery_attempt_retries = ?,
                    recovery_initial_delay_millis = ?, audit_retention_days = ?, delivery_retention_days = ?,
                    request_timeout_seconds = ?, background_concurrency = ?
                where id = 1 and (call_limits_version is null or call_limits_version < 1)
                """, d.modelIdleTimeoutSeconds(), d.interactiveTimeoutSeconds(), d.backgroundTimeoutSeconds(), d.maxModelRequests(),
                d.maxInputChars(), d.maxOutputTokens(), d.interactiveMaxRunning(), d.interactiveMaxWaitSeconds(),
                d.taskScheduling().maxRunning(), d.taskScheduling().maxWaitSeconds(), d.taskScheduling().maxQueued(),
                d.taskScheduling().maxQueuedPerUser(), d.recovery().stepRetries(), d.recovery().attemptRetries(), d.recovery().initialDelayMillis(),
                d.retention().auditDays(), d.retention().deliveryDays(), LEGACY_TIMEOUT, LEGACY_BACKGROUND);
    }
}
