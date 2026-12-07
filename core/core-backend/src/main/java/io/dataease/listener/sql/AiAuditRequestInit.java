package io.dataease.listener.sql;

import io.dataease.ai.dao.entity.CoreAiAuditRequest;
import io.dataease.initSql.Version;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

@Component
public class AiAuditRequestInit implements CoreSqlBlock {
    private final AiConfigurationInit schema;

    public AiAuditRequestInit(JdbcTemplate jdbc, EntityManagerFactory factory, EntityManager em,
                              PlatformTransactionManager manager) {
        schema = new AiConfigurationInit(jdbc, factory, em, manager);
    }

    @Override
    public Version getVersion() {
        return new Version("2.65");
    }

    @Override
    public void execute() {
        schema.create(CoreAiAuditRequest.class);
        schema.index("core_ai_audit_request", "idx_ai_audit_request_execution", "execution_id", false);
        schema.index("core_ai_audit_request", "idx_ai_audit_request_created", "created_at", false);
    }
}
