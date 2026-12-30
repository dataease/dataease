package io.dataease.listener.sql;

import io.dataease.ai.dao.entity.CoreAiIllustration;
import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.List;
import java.util.Locale;

/** Existing installations remain offline. Both DDL operations may be retried. */
@Component
public class AiArtLibraryInit implements CoreSqlBlock {
    private final AiConfigurationInit schema;
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiArtLibraryInit(AiConfigurationInit schema, JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.schema = schema;
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override public Version getVersion() { return new Version("2.74"); }

    @Override public void execute() {
        schema.create(CoreAiIllustration.class);
        var session = factory.unwrap(SessionFactoryImplementor.class);
        String type = session.getTypeConfiguration().getDdlTypeRegistry()
                .getTypeName(Types.BOOLEAN, session.getJdbcServices().getDialect());
        String table = "core_ai_setting";
        var present = jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String name : List.of(table, table.toUpperCase(Locale.ROOT))) {
                try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), name, null)) {
                    while (columns.next()) {
                        if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && "allow_online_materials".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
            return false;
        });
        if (!Boolean.TRUE.equals(present)) jdbc.execute("alter table " + table + " add allow_online_materials " + type);
    }
}
