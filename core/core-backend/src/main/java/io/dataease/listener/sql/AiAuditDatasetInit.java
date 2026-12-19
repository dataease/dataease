package io.dataease.listener.sql;

import io.dataease.ai.dao.entity.CoreAiAuditDraft;
import io.dataease.initSql.Version;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.jdbc.Size;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

import java.sql.Types;
import java.util.List;

/** Old executions retain their datasource only. There is no reliable dataset to backfill. */
@Component
public record AiAuditDatasetInit(JdbcTemplate jdbc, EntityManagerFactory factory, EntityManager em,
                                 PlatformTransactionManager manager) implements CoreSqlBlock {
    @Override public Version getVersion() { return new Version("2.71"); }

    @Override public void execute() {
        var schema = new AiConfigurationInit(jdbc, factory, em, manager);
        schema.create(CoreAiAuditDraft.class);
        schema.index("core_ai_audit_draft", "idx_ai_draft_dataset", "dataset_id", false);
        boolean present = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String table : List.of("core_ai_audit_execution", "CORE_AI_AUDIT_EXECUTION")) {
                try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (columns.next()) {
                        if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && "dataset_ref".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
            return false;
        }));
        if (!present) {
            var types = factory.unwrap(SessionFactoryImplementor.class).getTypeConfiguration().getDdlTypeRegistry();
            jdbc.execute("alter table core_ai_audit_execution add dataset_ref " + types.getTypeName(Types.VARCHAR, Size.length(64)));
        }
        schema.index("core_ai_audit_execution", "idx_ai_audit_dataset", "dataset_ref", false);
    }
}
