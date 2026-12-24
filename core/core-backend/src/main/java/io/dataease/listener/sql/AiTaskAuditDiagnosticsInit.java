package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.jdbc.Size;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.List;
import java.util.Locale;

@Component
public record AiTaskAuditDiagnosticsInit(JdbcTemplate jdbc, EntityManagerFactory factory) implements CoreSqlBlock {
    @Override public Version getVersion() { return new Version("2.70"); }

    @Override public void execute() {
        var session = factory.unwrap(SessionFactoryImplementor.class);
        var types = session.getTypeConfiguration().getDdlTypeRegistry();
        String diagnostics = types.getTypeName(Types.LONGVARCHAR, Size.length(131072));
        add("core_ai_task_attempt", "audit_diagnostics", diagnostics);
        add("core_ai_task_attempt", "audit_retention_days", types.getTypeName(Types.INTEGER, session.getJdbcServices().getDialect()));
        add("core_ai_audit_execution", "task_diagnostics", diagnostics);
    }

    private void add(String table, String column, String type) {
        boolean present = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String name : List.of(table, table.toUpperCase(Locale.ROOT))) {
                try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), name, null)) {
                    while (columns.next()) {
                        if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && column.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
            return false;
        }));
        if (!present) jdbc.execute("alter table " + table + " add " + column + " " + type);
    }
}
