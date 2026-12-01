package io.dataease.datasource.provider;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Names and labels from one datasource enumeration, paired with its exact-name field reader. */
public final class PhysicalTableCatalog {
    private final Map<String, String> labels;
    private final Function<String, List<TableField>> reader;
    private final String namespace;
    private static final String PART = "(?:[\\p{L}\\p{N}_$]+|\"(?:[^\"]|\"\")*+\"|`(?:[^`]|``)*+`|\\[(?:[^\\]]|\\]\\])*+\\])";
    private static final Pattern REFERENCE = Pattern.compile("(?:(" + PART + ")\\s*\\.\\s*)?(" + PART + ")");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern MYSQL_DATABASE = Pattern.compile("jdbc:(?:mysql|mariadb)://[^/?]+/([^/?#]+)(?:\\?.*)?");

    public PhysicalTableCatalog(List<DatasetTableDTO> tables, Function<String, List<TableField>> reader) {
        this(null, tables, reader);
    }

    public PhysicalTableCatalog(String namespace, List<DatasetTableDTO> tables, Function<String, List<TableField>> reader) {
        this.namespace = namespace;
        var names = new LinkedHashMap<String, String>();
        for (var table : tables) {
            if (table.getTableName() != null) names.putIfAbsent(table.getTableName(), Objects.toString(table.getName(), ""));
        }
        labels = Collections.unmodifiableMap(names);
        this.reader = reader;
    }

    public Map<String, String> labels() { return labels; }

    public static String configuredNamespace(String type, String configuration) {
        if (configuration == null || DatasourceConfiguration.usesDeEngine(type)) return null;
        try {
            var source = JSON.readTree(configuration);
            if (source == null || !source.isObject()) return null;
            if (Set.of("mysql", "mariadb", "TiDB").contains(type)) {
                if ("jdbcUrl".equalsIgnoreCase(source.path("urlType").asText())) {
                    var jdbc = MYSQL_DATABASE.matcher(source.path("jdbcUrl").asText());
                    return jdbc.matches() ? jdbc.group(1) : null;
                }
                return source.path("dataBase").textValue();
            }
            return source.path("schema").textValue();
        } catch (JsonProcessingException ignored) {
            // External providers may carry opaque configuration. Exact catalog names remain available.
            return null;
        }
    }

    /** A qualified reference must name this catalog's configured namespace, including its case. */
    public String resolveTable(String reference) {
        if (labels.containsKey(reference)) return reference;
        if (reference == null || reference.length() > 1024) return null;
        var match = REFERENCE.matcher(reference.strip());
        if (!match.matches() || match.group(1) != null && !unquote(match.group(1)).equals(namespace)) return null;
        String table = unquote(match.group(2));
        return labels.containsKey(table) ? table : null;
    }

    private static String unquote(String name) {
        char first = name.charAt(0);
        if (first != '"' && first != '`' && first != '[') return name;
        String end = name.substring(name.length() - 1);
        return name.substring(1, name.length() - 1).replace(end + end, end);
    }

    public List<TableField> fields(String name) {
        if (!labels.containsKey(name)) throw new IllegalArgumentException("Table is outside this datasource catalog");
        return reader.apply(name);
    }
}
