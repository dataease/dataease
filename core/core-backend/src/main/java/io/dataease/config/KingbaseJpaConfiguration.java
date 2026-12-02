package io.dataease.config;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.hibernate.jpa.boot.spi.JpaSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.ClassUtils;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Configuration(proxyBeanMethods = false)
@Profile("kingbase")
public class KingbaseJpaConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(KingbaseJpaConfiguration.class);
    private static final String POSTGRESQL_DIALECT = PostgreSQLDialect.class.getName();

    @Bean
    HibernatePropertiesCustomizer kingbaseMetadataCustomizer(DataSource dataSource, JpaProperties jpaProperties) {
        return settings -> {
            Object configuredDialect = settings.getOrDefault(AvailableSettings.DIALECT, jpaProperties.getDatabasePlatform());
            if (configuredDialect != null && !POSTGRESQL_DIALECT.equals(configuredDialect)
                    && configuredDialect != PostgreSQLDialect.class) {
                LOGGER.info("Kingbase metadata uses configured Hibernate dialect {}", configuredDialect);
                return;
            }

            String databaseMode = readDatabaseMode(dataSource);
            Class<? extends PostgreSQLDialect> dialect = switch (databaseMode) {
                case "pg" -> KingbasePostgreSQLDialect.class;
                case "sqlserver" -> KingbaseSqlServerDialect.class;
                default -> PostgreSQLDialect.class;
            };
            settings.put(AvailableSettings.DIALECT, dialect.getName());
            if (dialect == KingbaseSqlServerDialect.class) {
                settings.putIfAbsent(AvailableSettings.KEYWORD_AUTO_QUOTING_ENABLED, true);
            }
            if (dialect == KingbaseSqlServerDialect.class && "update".equals(settings.get(AvailableSettings.HBM2DDL_AUTO))) {
                var existing = configuredIntegrators(settings.get(JpaSettings.INTEGRATOR_PROVIDER));
                var migration = new KingbaseTimestampMigration(dataSource);
                settings.put(JpaSettings.INTEGRATOR_PROVIDER, (IntegratorProvider) () -> {
                    var integrators = new ArrayList<>(existing.getIntegrators());
                    integrators.add(migration);
                    return integrators;
                });
                settings.putIfAbsent(AvailableSettings.HBM2DDL_HALT_ON_ERROR, true);
            }
            LOGGER.info("Kingbase metadata mode {} uses {}", databaseMode, dialect.getName());
        };
    }

    private static String readDatabaseMode(DataSource dataSource) {
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SHOW database_mode")) {
            if (rows.next()) {
                return rows.getString(1).trim().toLowerCase(Locale.ROOT);
            }
        } catch (SQLException e) {
            if ("42704".equals(e.getSQLState())) {
                // Older Kingbase versions may not expose this setting.
                return "unknown";
            }
            throw new IllegalStateException("Unable to read the Kingbase metadata database mode", e);
        }
        throw new IllegalStateException("Kingbase did not return a metadata database mode");
    }

    private static IntegratorProvider configuredIntegrators(Object configured) {
        if (configured == null) {
            return List::of;
        }
        if (configured instanceof IntegratorProvider provider) {
            return provider;
        }
        Class<?> providerClass = configured instanceof Class<?> type
                ? type : ClassUtils.resolveClassName(configured.toString(), ClassUtils.getDefaultClassLoader());
        return BeanUtils.instantiateClass(providerClass.asSubclass(IntegratorProvider.class));
    }
}
