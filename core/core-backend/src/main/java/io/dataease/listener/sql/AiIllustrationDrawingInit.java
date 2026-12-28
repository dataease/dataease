package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.engine.jdbc.Size;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Types;

/** Early MySQL schemas inferred TINYTEXT for an unbounded LOB. Preserve all existing rows. */
@Component
public record AiIllustrationDrawingInit(JdbcTemplate jdbc, EntityManagerFactory factory) implements CoreSqlBlock {
    @Override public Version getVersion() { return new Version("2.75"); }

    @Override public void execute() {
        var session = factory.unwrap(SessionFactoryImplementor.class);
        if (!(session.getJdbcServices().getDialect() instanceof MySQLDialect)) return;
        var narrow = jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            String table = "core_ai_illustration";
            try (var columns = connection.getMetaData().getColumns(connection.getCatalog(), connection.getSchema(), table, "drawing")) {
                while (columns.next()) {
                    if (table.equalsIgnoreCase(columns.getString("TABLE_NAME"))
                            && "drawing".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) {
                        return "tinytext".equalsIgnoreCase(columns.getString("TYPE_NAME"));
                    }
                }
            }
            return false;
        });
        if (Boolean.TRUE.equals(narrow)) {
            String type = session.getTypeConfiguration().getDdlTypeRegistry()
                    .getTypeName(Types.LONGVARCHAR, Size.length(131072));
            jdbc.execute("alter table core_ai_illustration modify column drawing " + type);
        }
    }
}
