package io.dataease.datasource.provider;

import io.dataease.extensions.datasource.dto.DatasourceRequest;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Only for assistant SQL that omits an authorized table's configured qualifier. */
public final class SqlPreviewRequest extends DatasourceRequest {
    private final String namespace;
    private final Set<String> tables;
    private final boolean metadataOnly;
    private String unconfirmedTable;

    public SqlPreviewRequest(String namespace, Set<String> tables, boolean metadataOnly) {
        this.namespace = namespace;
        this.tables = new LinkedHashSet<>(tables);
        this.metadataOnly = metadataOnly;
        this.unconfirmedTable = this.tables.iterator().next();
    }

    public boolean metadataOnly() { return metadataOnly; }
    public String unconfirmedTable() { return unconfirmedTable; }

    // A field probe and the final SELECT can borrow different sessions.
    void verify(Connection connection, String type, int timeout) throws SQLException {
        unconfirmedTable = tables.iterator().next();
        if (PhysicalTableCatalog.usesDatabaseAsNamespace(type)) {
            // MariaDB Connector/J can expose the database as either catalog or schema.
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(timeout);
                try (var rows = statement.executeQuery("SELECT DATABASE()")) {
                    if (rows.next() && namespace.equals(rows.getString(1))) unconfirmedTable = null;
                }
            }
        } else if ("pg".equals(type)) {
            verifyPostgres(connection, timeout);
        } else {
            try {
                if (namespace.equals(connection.getSchema())) unconfirmedTable = null;
            } catch (AbstractMethodError unsupported) {
                // A JDBC driver predating getSchema cannot confirm the binding.
            }
        }
        if (unconfirmedTable != null) throw new IllegalArgumentException("Unconfirmed table namespace");
    }

    private void verifyPostgres(Connection connection, int timeout) throws SQLException {
        // current_schema() alone does not account for shadowing by pg_temp or pg_catalog.
        var sql = """
                SELECT c.relname FROM pg_catalog.pg_class c
                JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = ? AND n.nspname = pg_catalog.current_schema()
                  AND pg_catalog.pg_table_is_visible(c.oid) AND c.relname IN (%s)
                """.formatted(String.join(",", Collections.nCopies(tables.size(), "?")));
        var pending = new LinkedHashSet<>(tables);
        try (var statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(timeout);
            statement.setString(1, namespace);
            int index = 2;
            for (String table : tables) statement.setString(index++, table);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) pending.remove(rows.getString(1));
            }
        }
        unconfirmedTable = pending.isEmpty() ? null : pending.getFirst();
    }
}
