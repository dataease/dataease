package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;
import java.util.List;
import java.util.Locale;

/** No existing installation or organization opts into image processing during an upgrade. */
@Component
public class AiReviewImagePolicyInit implements CoreSqlBlock {
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public AiReviewImagePolicyInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override public Version getVersion() { return new Version("2.73"); }

    @Override public void execute() {
        var session = factory.unwrap(SessionFactoryImplementor.class);
        String type = session.getTypeConfiguration().getDdlTypeRegistry()
                .getTypeName(Types.BOOLEAN, session.getJdbcServices().getDialect());
        for (String table : List.of("core_ai_setting", "core_ai_org_policy")) {
            var present = jdbc.execute((ConnectionCallback<Boolean>) connection -> {
                for (String name : List.of(table, table.toUpperCase(Locale.ROOT))) {
                    try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), name, null)) {
                        while (columns.next()) {
                            if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                    && "allow_review_images".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                        }
                    }
                }
                return false;
            });
            if (!Boolean.TRUE.equals(present)) jdbc.execute("alter table " + table + " add allow_review_images " + type);
        }
    }
}
