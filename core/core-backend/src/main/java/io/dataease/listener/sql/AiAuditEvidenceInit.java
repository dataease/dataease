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

/** Add capture facts for future entries while preserving what is unknown about legacy evidence. */
@Component
public class AiAuditEvidenceInit implements CoreSqlBlock {
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiAuditEvidenceInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override
    public Version getVersion() {
        return new Version("2.66");
    }

    @Override
    public void execute() {
        var session = factory.unwrap(SessionFactoryImplementor.class);
        var types = session.getTypeConfiguration().getDdlTypeRegistry();
        String flagType = types.getTypeName(Types.BOOLEAN, session.getJdbcServices().getDialect());
        Set<String> existing = jdbc.execute((ConnectionCallback<Set<String>>) connection -> {
            var columns = new HashSet<String>();
            for (String table : List.of("core_ai_audit_entry", "CORE_AI_AUDIT_ENTRY")) {
                try (var metadata = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (metadata.next()) columns.add(metadata.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            return columns;
        });
        add(existing, "tool_name", types.getTypeName(Types.VARCHAR, Size.length(128)));
        add(existing, "recovery_reason", types.getTypeName(Types.VARCHAR, Size.length(64)));
        add(existing, "capture_truncated", flagType);
        add(existing, "validation_failed", flagType);
    }

    private void add(Set<String> existing, String column, String type) {
        if (!existing.contains(column)) jdbc.execute("alter table core_ai_audit_entry add " + column + " " + type);
    }
}
