package io.dataease.config;

import lombok.RequiredArgsConstructor;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "spring.datasource.driver-class-name", havingValue = "com.gbase8c.Driver")
public class GBase8cHibernateCustomizer implements HibernatePropertiesCustomizer {

    private final DataSource dataSource;

    @Override
    public void customize(Map<String, Object> properties) {
        // 兼容模式是库级属性，必须在 Hibernate 更新表结构之前确定。
        String sql = "SELECT current_setting('sql_compatibility'), current_setting('server_encoding')";
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            if (!result.next()) {
                throw new IllegalStateException("Cannot determine GBase 8c compatibility mode and encoding");
            }
            String mode = result.getString(1);
            String encoding = result.getString(2);
            if (!"UTF8".equalsIgnoreCase(encoding)) {
                throw new IllegalStateException("GBase 8c requires UTF8 encoding, found " + encoding);
            }
            switch (mode) {
                case "PG" -> properties.put(AvailableSettings.DIALECT, GBase8cDialect.class.getName());
                case "A" -> {
                    properties.put(AvailableSettings.DIALECT, GBase8cDialect.OracleMode.class.getName());
                    properties.putIfAbsent(AvailableSettings.HBM2DDL_HALT_ON_ERROR, true);
                }
                default -> throw new IllegalStateException("GBase 8c requires A or PG compatibility mode, found " + mode);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot read GBase 8c compatibility mode and encoding", e);
        }
    }
}
