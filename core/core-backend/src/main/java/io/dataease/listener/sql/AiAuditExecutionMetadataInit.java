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

/** Add optional execution diagnostics and trusted conversation association. */
@Component
public class AiAuditExecutionMetadataInit implements CoreSqlBlock {
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiAuditExecutionMetadataInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override
    public Version getVersion() {
        return new Version("2.67");
    }

    @Override
    public void execute() {
        Set<String> existing = jdbc.execute((ConnectionCallback<Set<String>>) connection -> {
            var columns = new HashSet<String>();
            for (String table : List.of("core_ai_audit_execution", "CORE_AI_AUDIT_EXECUTION")) {
                try (var metadata = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (metadata.next()) columns.add(metadata.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                }
            }
            return columns;
        });
        var types = factory.unwrap(SessionFactoryImplementor.class).getTypeConfiguration().getDdlTypeRegistry();
        add(existing, "conversation_id", types.getTypeName(Types.VARCHAR, Size.length(100)));
        add(existing, "cancellation_reason", types.getTypeName(Types.VARCHAR, Size.length(32)));
        add(existing, "failure_code", types.getTypeName(Types.VARCHAR, Size.length(64)));
    }

    private void add(Set<String> existing, String column, String type) {
        if (!existing.contains(column)) jdbc.execute("alter table core_ai_audit_execution add " + column + " " + type);
    }
}
