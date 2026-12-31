package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.tool.datasource.AiDatasourceTools;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.regex.Pattern;

/** A single physical table and a bounded projection of this field result, never SQL or arguments from the model. */
record DatasetSqlSample(String engine, String namespace, String table, List<Column> columns) {
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_][\\p{L}\\p{N}_$]{0,63}");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int LIMIT = 5000;
    enum Kind { DATE, NUMBER, TEXT }
    record Column(String name, String type, Kind kind) {}

    static boolean supports(String engine) {
        return engine != null && Set.of("pg", "mysql", "mariadb").contains(engine);
    }

    static DatasetSqlSample from(String engine, AiDatasourceTools.Scope scope, JsonNode result) {
        if (!supports(engine)) return null;
        String namespace = scope.executionNamespace().getFirst();
        String table = result.path("table").asText("");
        if (!safe(namespace, engine) || !safe(table, engine) || namespace.toLowerCase(Locale.ROOT).startsWith("pg_")
                || scope.ambiguousTable(table, !"pg".equals(engine))) return null;
        var observed = scope.observedFields(table);
        if (observed == null) return null;
        var columns = new ArrayList<Column>();
        var seen = new HashSet<String>();
        for (var field : result.path("fields")) {
            String name = field.path("name").asText("");
            if (!safe(name, engine) || !observed.contains(name) || !seen.add(name)) return null;
            String type = field.path("type").asText("").toLowerCase(Locale.ROOT);
            Kind kind = switch (type) {
                case "date", "timestamp", "timestamptz", "datetime" -> Kind.DATE;
                case "int2", "int4", "int8", "smallint", "int", "tinyint", "mediumint", "bigint",
                     "float4", "float8", "float", "double", "numeric", "decimal" -> Kind.NUMBER;
                case "char", "bpchar", "varchar", "text", "tinytext", "mediumtext", "longtext" -> Kind.TEXT;
                default -> null;
            };
            if (kind != null) columns.add(new Column(name, type, kind));
        }
        if (columns.isEmpty()) return null;
        // Preserve physical order within each group. Wide tables still have room for time coverage.
        columns.sort(Comparator.comparing(c -> c.kind() != Kind.DATE));
        return new DatasetSqlSample(engine, namespace, table, columns.stream().limit(16).toList());
    }

    private static boolean safe(String name, String engine) {
        return NAME.matcher(name).matches() && (!"pg".equals(engine) || name.getBytes(StandardCharsets.UTF_8).length <= 63);
    }

    boolean postgres() { return "pg".equals(engine); }
    int dateColumns() { return (int) columns.stream().filter(c -> c.kind() == Kind.DATE).count(); }

    String quote(String name) {
        if (!safe(name, engine)) throw new IllegalArgumentException("Invalid physical name");
        char mark = postgres() ? '"' : '`';
        return mark + name + mark;
    }

    // Catalogs used by the editor can include views, foreign tables and user-defined types.
    String checkSql() {
        String check = postgres() ? """
                COUNT(*) FROM pg_catalog.pg_class c
                JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
                JOIN pg_catalog.pg_attribute a ON a.attrelid=c.oid
                JOIN pg_catalog.pg_type t ON t.oid=a.atttypid
                WHERE n.nspname=? AND c.relname=? AND c.relkind='r' AND c.relpersistence<>'t'
                  AND NOT c.relhassubclass AND NOT c.relrowsecurity AND a.attnum>0 AND NOT a.attisdropped
                  AND has_schema_privilege(n.oid,'USAGE') AND has_column_privilege(c.oid,a.attnum,'SELECT')
                  AND t.typnamespace='pg_catalog'::regnamespace AND ("""
                : """
                COUNT(*) FROM information_schema.tables t
                JOIN information_schema.columns c ON t.table_schema=c.table_schema AND t.table_name=c.table_name
                WHERE t.table_schema=? AND t.table_name=? AND t.table_type='BASE TABLE' AND t.engine='InnoDB'
                  AND BINARY t.table_schema=? AND BINARY t.table_name=?
                  AND BINARY t.table_schema=BINARY c.table_schema AND BINARY t.table_name=BINARY c.table_name
                  AND FIND_IN_SET('select',LOWER(c.privileges))>0
                  AND c.extra NOT LIKE '%VIRTUAL%' AND c.extra NOT LIKE '%STORED%' AND (""";
        String pair = postgres() ? "(a.attname=? AND t.typname=?)" : "(BINARY c.column_name=? AND c.data_type=?)";
        return select() + check + String.join(" OR ", Collections.nCopies(columns.size(), pair)) + ")";
    }

    void bindCheck(PreparedStatement check) throws SQLException {
        check.setString(1, namespace);
        check.setString(2, table);
        int index = 3;
        if (!postgres()) {
            check.setString(index++, namespace);
            check.setString(index++, table);
        }
        for (var column : columns) {
            check.setString(index++, column.name());
            check.setString(index++, column.type());
        }
    }

    String select() {
        return "mysql".equals(engine) ? "SELECT /*+ MAX_EXECUTION_TIME(750) */ " : "SELECT ";
    }

    String aggregateSql() {
        var projection = new StringJoiner(", ");
        var aggregates = new StringJoiner(", ");
        aggregates.add("COUNT(*)");
        for (int i = 0; i < columns.size(); i++) {
            var column = columns.get(i);
            String name = quote(column.name());
            String value = "v" + i;
            if (column.kind() == Kind.TEXT) {
                // Keep large values out of the derived table, DISTINCT and all format checks.
                projection.add(name + " IS NULL AS missing" + i);
                projection.add("CASE WHEN OCTET_LENGTH(" + name + ")<=128 THEN " + name + " END AS " + value);
            } else {
                projection.add(name + " AS " + value);
            }
            aggregates.add("COUNT(" + value + ")").add("COUNT(DISTINCT " + value + ")");
            switch (column.kind()) {
                case DATE -> {
                    String month = "EXTRACT(YEAR FROM " + value + ")*100+EXTRACT(MONTH FROM " + value + ")";
                    aggregates.add("MIN(" + month + ")").add("MAX(" + month + ")");
                }
                case NUMBER -> aggregates.add(count(value + "=0"));
                case TEXT -> {
                    String matches = value + (postgres() ? " ~ " : " REGEXP ");
                    aggregates.add(count("missing" + i)).add(count("OCTET_LENGTH(" + value + ")=0"))
                            .add(count(matches + "'^[0-9]{4}-[0-9]{2}-[0-9]{2}([ T].*)?$'"))
                            .add(count(matches + "'^[0-9]{4}(0[1-9]|1[0-2])$'"))
                            .add(count(matches + "'^[+-]?[0-9]+([.][0-9]+)?$'"))
                            .add(count(matches + "'^0[0-9]+$'"))
                            .add(count(matches + "'^[A-Za-z0-9_-]+$' AND " + matches + "'[A-Za-z]' AND " + matches + "'[0-9]'"))
                            .add(count(matches + "'^[0-9]{4}(0[1-9]|1[0-2])(0[1-9]|[12][0-9]|3[01])$'"));
                    for (String delimiter : List.of("','", "';'", "'|'", postgres() ? "CHR(10)" : "CHAR(10)"))
                        aggregates.add(count("POSITION(" + delimiter + " IN " + value + ")>0"));
                }
            }
        }
        return select() + aggregates + sampled(projection.toString());
    }

    String sampled(String projection) {
        return " FROM (SELECT " + projection + " FROM " + (postgres() ? "ONLY " : "")
                + quote(namespace) + "." + quote(table) + " LIMIT " + LIMIT + ") sampled";
    }

    private static String count(String condition) { return "COUNT(CASE WHEN " + condition + " THEN 1 END)"; }

    /** Consume only numeric aggregates. Keep counts, raw values and individual dates out of the tool payload. */
    String summarize(ResultSet row) throws SQLException {
        int rows = row.getInt(1);
        if (row.wasNull() || rows < 0 || rows > LIMIT) return null;
        var profile = JSON.createObjectNode();
        profile.put("sampleRows", rows < 10 ? "<10" : rows < 100 ? "10-99" : rows < 1000 ? "100-999"
                : rows < LIMIT ? "1000-4999" : "5000 (上限)");
        if (rows < 5) return profile.toString();
        var months = profile.putObject("months");
        var hints = profile.putObject("columns");
        int index = 2;
        for (var column : columns) {
            int present = row.getInt(index++);
            int distinct = row.getInt(index++);
            var signals = new StringJoiner("，");
            int missing = rows - present;
            switch (column.kind()) {
                case DATE -> {
                    int first = row.getInt(index++), last = row.getInt(index++);
                    if (present >= 5 && validMonth(first) && validMonth(last) && first <= last)
                        months.put(column.name(), month(first) + (last == first ? "" : "至" + month(last)));
                }
                case NUMBER -> {
                    int zeros = row.getInt(index++);
                    if (present >= 5 && zeros >= 3 && zeros * 10 >= present) signals.add("零值较多");
                }
                case TEXT -> {
                    missing = row.getInt(index++);
                    int empty = row.getInt(index++);
                    int dates = row.getInt(index++), yearMonths = row.getInt(index++), numbers = row.getInt(index++);
                    int padded = row.getInt(index++), codes = row.getInt(index++), compactDates = row.getInt(index++);
                    int[] delimiters = {row.getInt(index++), row.getInt(index++), row.getInt(index++), row.getInt(index++)};
                    if (empty > 0) signals.add("空串" + percent(empty, rows));
                    int nonempty = rows - missing - empty;
                    if (nonempty >= 5) {
                        if (dates * 10 >= nonempty * 9) signals.add("多为YYYY-MM-DD开头");
                        else if (compactDates * 10 >= nonempty * 9) signals.add("多为YYYYMMDD外形");
                        else if (yearMonths * 10 >= nonempty * 9) signals.add("多为六位年月外形");
                        else if (codes * 10 >= nonempty * 9) signals.add("多为字母数字编码");
                        else if (numbers * 10 >= nonempty * 9) signals.add("多为数字文本");
                        if (padded >= 2 && padded * 20 >= nonempty) signals.add("含前导零");
                        separators(signals, delimiters, present - empty);
                    }
                }
            }
            if (missing > 0) signals.add("空值" + percent(missing, rows));
            if (present >= 5 && present + missing == rows) {
                if (distinct == present) signals.add("非空值未见重复");
                else signals.add(distinct <= 10 && distinct * 2 <= present ? "低基数" : "有重复");
            }
            if (signals.length() > 0) hints.put(column.name(), signals.toString());
            if (profile.toString().getBytes(StandardCharsets.UTF_8).length > 2000) {
                hints.remove(column.name());
                months.remove(column.name());
                break;
            }
        }
        if (months.isEmpty()) profile.remove("months");
        if (hints.isEmpty()) profile.remove("columns");
        return profile.toString();
    }

    private static String percent(int hits, int total) {
        int rounded = (100 * hits + total / 2) / total;
        if (rounded == 0) return "<1%";
        return rounded == 100 && hits != total ? ">99%" : rounded + "%";
    }

    private static void separators(StringJoiner signals, int[] counts, int shortTexts) {
        if (shortTexts < 5) return;
        var names = List.of("逗号", "分号", "竖线", "换行");
        for (int i = 0; i < 2; i++) {
            int top = 0;
            for (int j = 1; j < counts.length; j++) if (counts[j] > counts[top]) top = j;
            if (counts[top] < 2 || counts[top] * 20 < shortTexts) break;
            signals.add("含" + names.get(top) + percent(counts[top], shortTexts));
            counts[top] = 0;
        }
    }

    private static boolean validMonth(int value) {
        return value >= 100001 && value <= 999912 && value % 100 >= 1 && value % 100 <= 12;
    }

    private static String month(int value) { return (value / 100) + "-" + (value % 100 < 10 ? "0" : "") + value % 100; }
}
