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

/** Existing consent for masked thumbnails never grants access to unmasked previews. */
@Component
public record AiOriginalReviewImagePolicyInit(JdbcTemplate jdbc, EntityManagerFactory factory) implements CoreSqlBlock {
    private static final String COLUMN = "allow_original_review_images";

    @Override public Version getVersion() { return new Version("2.76"); }

    @Override public void execute() {
        var session = factory.unwrap(SessionFactoryImplementor.class);
        String type = session.getTypeConfiguration().getDdlTypeRegistry()
                .getTypeName(Types.BOOLEAN, session.getJdbcServices().getDialect());
        for (String table : List.of("core_ai_setting", "core_ai_org_policy")) {
            if (!hasColumn(table)) jdbc.execute("alter table " + table + " add " + COLUMN + " " + type);
        }
    }

    private boolean hasColumn(String table) {
        return Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            var metadata = connection.getMetaData();
            for (String name : List.of(table, table.toUpperCase(Locale.ROOT))) {
                try (var columns = metadata.getColumns(connection.getCatalog(), connection.getSchema(), name, null)) {
                    while (columns.next()) {
                        if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                                && COLUMN.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
            return false;
        }));
    }
}
