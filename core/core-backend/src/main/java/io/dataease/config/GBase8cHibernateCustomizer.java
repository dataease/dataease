package io.dataease.config;

import lombok.RequiredArgsConstructor;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
@ConditionalOnExpression("'${spring.datasource.driver-class-name:}' == 'com.gbase8c.Driver' || '${spring.datasource.driver-class-name:}' == 'com.huawei.gaussdb.jdbc.Driver'")
public class GBase8cHibernateCustomizer implements HibernatePropertiesCustomizer {

    private final DataSource dataSource;

    @Override
    public void customize(Map<String, Object> properties) {
        // 先按 version() 区分产品，再按兼容模式选择方言；必须在 Hibernate 更新表结构之前确定。
        String sql = "SELECT version(), current_setting('sql_compatibility'), current_setting('server_encoding')";
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            if (!result.next()) {
                throw new IllegalStateException("Cannot determine database product, compatibility mode and encoding");
            }
            String version = result.getString(1);
            String mode = result.getString(2);
            String encoding = result.getString(3);
            if (!"UTF8".equalsIgnoreCase(encoding)) {
                throw new IllegalStateException("Database requires UTF8 encoding, found " + encoding);
            }
            if (isGBase8c(version)) {
                System.out.println(version);
                System.out.println(mode);
                applyGBase8cDialect(properties, mode);
            } else if (isGaussDB(version)) {

                applyGaussDBDialect(properties, mode);
            } else {
                throw new IllegalStateException("Unsupported database product: " + version);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot read database product, compatibility mode and encoding", e);
        }
    }

    private void applyGBase8cDialect(Map<String, Object> properties, String mode) {
        switch (mode) {
            case "PG" -> properties.put(AvailableSettings.DIALECT, GBase8cDialect.class.getName());
            case "A" -> {
                properties.put(AvailableSettings.DIALECT, GBase8cDialect.OracleMode.class.getName());
                properties.putIfAbsent(AvailableSettings.HBM2DDL_HALT_ON_ERROR, true);
            }
            default -> throw new IllegalStateException("GBase 8c requires A or PG compatibility mode, found " + mode);
        }
    }

    private void applyGaussDBDialect(Map<String, Object> properties, String mode) {
        switch (mode) {
            case "PG" -> properties.put(AvailableSettings.DIALECT, GaussDBDialect.class.getName());
            case "A" -> properties.put(AvailableSettings.DIALECT, GaussDBDialect.class.getName());
            default -> throw new IllegalStateException("GaussDB requires A or PG compatibility mode, found " + mode);
        }
    }

    private boolean isGBase8c(String version) {
        return version != null && version.toLowerCase(Locale.ROOT).contains("gbase");
    }

    private boolean isGaussDB(String version) {
        if (version == null) {
            return false;
        }
        String lower = version.toLowerCase(Locale.ROOT);
        return lower.contains("gaussdb") || lower.contains("opengauss");
    }
}
