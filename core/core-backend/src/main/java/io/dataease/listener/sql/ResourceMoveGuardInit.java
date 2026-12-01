package io.dataease.listener.sql;

import io.dataease.initSql.Version;
import io.dataease.initSql.SqlIndexSupport;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.Types;

@Component
public class ResourceMoveGuardInit implements CoreSqlBlock {
    private static final String TABLE = "core_resource_move_guard";
    private final JdbcTemplate jdbc;
    private final EntityManagerFactory factory;

    public ResourceMoveGuardInit(JdbcTemplate jdbc, EntityManagerFactory factory) {
        this.jdbc = jdbc;
        this.factory = factory;
    }

    @Override
    public Version getVersion() {
        return new Version("2.63");
    }

    @Override
    public void execute() {
        boolean exists = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            for (String name : java.util.List.of(TABLE, TABLE.toUpperCase(java.util.Locale.ROOT))) {
                try (ResultSet tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(), name, null)) {
                    while (tables.next()) if (TABLE.equalsIgnoreCase(tables.getString("TABLE_NAME"))) return true;
                }
            }
            return false;
        }));
        if (!exists) {
            var session = factory.unwrap(SessionFactoryImplementor.class);
            String number = session.getTypeConfiguration().getDdlTypeRegistry()
                    .getTypeName(Types.BIGINT, session.getJdbcServices().getDialect());
            jdbc.execute("create table " + TABLE + " (id " + number + " primary key, revision " + number + " not null)");
        }
        Long count = jdbc.queryForObject("select count(*) from " + TABLE + " where id = 1", Long.class);
        if (Long.valueOf(0).equals(count)) jdbc.update("insert into " + TABLE + " (id, revision) values (1, 0)");
        SqlIndexSupport.ensure(jdbc, "per_busi_resource", "idx_per_res_pid_id", "pid", "id");
        SqlIndexSupport.ensure(jdbc, "core_dataset_group", "idx_dataset_group_pid_id", "pid", "id");
        SqlIndexSupport.ensure(jdbc, "core_datasource", "idx_datasource_pid_id", "pid", "id");
        SqlIndexSupport.ensure(jdbc, "data_visualization_info", "idx_visualization_pid_id", "pid", "id");
    }
}
