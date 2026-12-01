package io.dataease.initSql;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Add an index during a migration unless an existing index has the required leading columns. */
public final class SqlIndexSupport {
    private SqlIndexSupport() {
    }

    public static void ensure(JdbcTemplate jdbc, String table, String index, String... columns) {
        if (columns.length == 0) throw new IllegalArgumentException("Missing index columns");
        for (String identifier : List.of(table, index)) validate(identifier);
        for (String column : columns) validate(column);
        boolean covered = Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection -> {
            var meta = connection.getMetaData();
            String actual = null;
            for (String spelling : List.of(table, table.toUpperCase(Locale.ROOT))) {
                try (var tables = meta.getTables(connection.getCatalog(), connection.getSchema(), spelling, null)) {
                    while (tables.next()) {
                        String candidate = tables.getString("TABLE_NAME");
                        if (candidate.equalsIgnoreCase(table)) actual = candidate;
                    }
                }
                if (actual != null) break;
            }
            if (actual == null) throw new IllegalStateException("Missing migration table " + table);
            Map<String, Map<Integer, String>> indexes = new HashMap<>();
            try (var rows = meta.getIndexInfo(connection.getCatalog(), connection.getSchema(), actual, false, true)) {
                while (rows.next()) {
                    String existing = rows.getString("INDEX_NAME");
                    if (existing != null) indexes.computeIfAbsent(existing, ignored -> new HashMap<>())
                            .put(rows.getInt("ORDINAL_POSITION"), rows.getString("COLUMN_NAME"));
                }
            }
            return indexes.values().stream().anyMatch(parts -> {
                for (int i = 0; i < columns.length; i++) {
                    if (!columns[i].equalsIgnoreCase(parts.get(i + 1))) return false;
                }
                return true;
            });
        }));
        if (!covered) jdbc.execute("create index " + index + " on " + table + " (" + String.join(",", columns) + ")");
    }

    private static void validate(String name) {
        if (!name.matches("[a-zA-Z][a-zA-Z0-9_]*")) throw new IllegalArgumentException("Invalid SQL identifier");
    }
}
