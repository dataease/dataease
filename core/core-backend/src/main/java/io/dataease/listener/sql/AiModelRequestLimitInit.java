package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.List;

@Component
public class AiModelRequestLimitInit implements CoreSqlBlock {
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiModelRequestLimitInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    public Version getVersion() { return new Version("2.62"); }

    public void execute() {
        boolean present = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String table : List.of("core_ai_setting", "CORE_AI_SETTING")) {
                try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, null)) {
                    while (columns.next()) {
                        if ("max_model_requests".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
            return false;
        }));
        if (!present) {
            var session = factory.unwrap(SessionFactoryImplementor.class);
            var type = session.getTypeConfiguration().getDdlTypeRegistry().getTypeName(Types.INTEGER, session.getJdbcServices().getDialect());
            jdbc.execute("alter table core_ai_setting add max_model_requests " + type + " default 12 not null");
        }
        // Some ddl-auto upgrades have already created an empty or zero-valued column.
        jdbc.update("update core_ai_setting set max_model_requests=12 where max_model_requests is null or max_model_requests < 1");
    }
}
