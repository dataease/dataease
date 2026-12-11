package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.List;

/** Historical attempts have no observed promotion time. Leave them unchanged. */
@Component
public record AiAuditQueueTimeInit(JdbcTemplate jdbc, EntityManagerFactory factory) implements CoreSqlBlock {
    @Override public Version getVersion() { return new Version("2.69"); }
    @Override public void execute() {
        boolean present = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String table : List.of("core_ai_audit_execution", "CORE_AI_AUDIT_EXECUTION"))
                try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (columns.next()) {
                        if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && "run_started_at".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            return false;
        }));
        if (!present) {
            var sf = factory.unwrap(SessionFactoryImplementor.class);
            String type = sf.getTypeConfiguration().getDdlTypeRegistry().getTypeName(Types.BIGINT, sf.getJdbcServices().getDialect());
            jdbc.execute("alter table core_ai_audit_execution add run_started_at " + type);
        }
    }
}
