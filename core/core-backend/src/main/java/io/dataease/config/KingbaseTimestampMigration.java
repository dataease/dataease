package io.dataease.config;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.mapping.Table;
import org.hibernate.service.spi.SessionFactoryServiceRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.regex.Pattern;

/**
 * Converts legacy timestamps after Hibernate resolves the table mappings and before it updates the schema.
 */
final class KingbaseTimestampMigration implements Integrator {

    private static final Logger LOGGER = LoggerFactory.getLogger(KingbaseTimestampMigration.class);
    private static final Pattern DATETIME2 = Pattern.compile("(?:sys\\.)?datetime2(?:\\(([0-7])\\))?", Pattern.CASE_INSENSITIVE);
    private static final String LEGACY_TYPE = """
            SELECT EXISTS (
                SELECT 1
                FROM pg_catalog.pg_attribute a
                JOIN pg_catalog.pg_class c ON c.oid = a.attrelid
                JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                JOIN pg_catalog.pg_type t ON t.oid = a.atttypid
                JOIN pg_catalog.pg_namespace tn ON tn.oid = t.typnamespace
                WHERE n.nspname = ? AND c.relname = ? AND a.attname = ?
                  AND c.relkind IN ('r', 'p') AND a.attnum > 0 AND NOT a.attisdropped
                  AND tn.nspname = 'pg_catalog' AND t.typname = 'timestamp'
            )
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    KingbaseTimestampMigration(DataSource dataSource) {
        jdbc = new JdbcTemplate(dataSource);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Override
    public void integrate(Metadata metadata, BootstrapContext bootstrapContext, SessionFactoryImplementor sessionFactory) {
        transaction.executeWithoutResult(status -> {
            var implicitSchema = metadata.getDatabase().getPhysicalImplicitNamespaceName().getSchema();
            String schema = implicitSchema == null
                    ? jdbc.queryForObject("SELECT pg_catalog.current_schema()", String.class) : implicitSchema.getText();
            // Serialize the catalog check and conversion across nodes using the same metadata database.
            jdbc.query("SELECT pg_catalog.pg_advisory_xact_lock(1427293817, 774706911)",
                    (ResultSetExtractor<Void>) rows -> null);
            for (Table table : metadata.collectTableMappings()) {
                if (table.isPhysicalTable()) {
                    migrateTable(metadata, table, table.getSchema() == null ? schema : table.getSchema());
                }
            }
        });
    }

    @Override
    public void disintegrate(SessionFactoryImplementor sessionFactory, SessionFactoryServiceRegistry serviceRegistry) {
    }

    private void migrateTable(Metadata metadata, Table table, String schema) {
        for (var column : table.getColumns()) {
            var type = DATETIME2.matcher(column.getSqlType(metadata));
            if (type.matches() && Boolean.TRUE.equals(jdbc.queryForObject(
                    LEGACY_TYPE, Boolean.class, schema, table.getName(), column.getName()))) {
                int precision = type.group(1) == null ? 7 : Integer.parseInt(type.group(1));
                migrateColumn(quote(schema) + "." + quote(table.getName()), quote(column.getName()), precision);
            }
        }
    }

    private void migrateColumn(String table, String column, int precision) {
        String targetType = "sys.datetime2(" + precision + ")";
        String converted = "CAST(pg_catalog.to_char(" + column + ", 'YYYY-MM-DD\"T\"HH24:MI:SS.US') AS " + targetType + ")";
        String invalid = column + " < CAST('0001-01-01T00:00:00' AS pg_catalog.timestamp) OR "
                + column + " >= CAST('10000-01-01T00:00:00' AS pg_catalog.timestamp)";
        if (precision < 6) {
            invalid += " OR " + column + " IS DISTINCT FROM CAST(CAST(" + converted + " AS text) AS pg_catalog.timestamp)";
        }
        try {
            jdbc.execute("LOCK TABLE " + table + " IN ACCESS EXCLUSIVE MODE");
            if (Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE " + invalid + ")", Boolean.class))) {
                throw new IllegalStateException("Kingbase cannot convert " + table + "." + column
                        + " to " + targetType + " without changing an existing value");
            }
            jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN " + column + " TYPE " + targetType + " USING " + converted);
            LOGGER.info("Converted Kingbase metadata column {}.{} to {}", table, column, targetType);
        } catch (DataAccessException e) {
            throw new IllegalStateException("Unable to convert Kingbase metadata column " + table + "." + column, e);
        }
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }
}
