package io.dataease.datasource.provider;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Server metadata for the current connection. Either attribute can be unknown. */
public record DatasourceExecutionVersion(String version, Integer compatibilityLevel) {
    private static final DatasourceExecutionVersion UNKNOWN = new DatasourceExecutionVersion(null, null);
    private static final String NUMBER = "([0-9]{1,6}(?:\\.[0-9]{1,6}){1,4})(?![.0-9])";
    private static final Pattern MODEL_VERSION = Pattern.compile(NUMBER);
    private static final Pattern LEADING_VERSION = Pattern.compile("^" + NUMBER);
    private static final Pattern MARIADB_VERSION = Pattern.compile("^(?:5\\.5\\.5-)?" + NUMBER + "-MariaDB\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ORACLE_VERSION = Pattern.compile("(?im)^Version\\s+" + NUMBER);
    private static final Pattern ORACLE_RELEASE = Pattern.compile("(?i)\\bRelease\\s+" + NUMBER);
    private static final Pattern TIDB_VERSION = Pattern.compile("(?im)^Release Version:\\s*v?" + NUMBER);
    private static final Pattern DORIS_VERSION = Pattern.compile("(?i)^Doris version (?:doris-)?" + NUMBER);
    private static final Pattern IMPALA_VERSION = Pattern.compile("(?i)\\bimpalad version\\s+" + NUMBER);
    private static final Pattern REDSHIFT_VERSION = Pattern.compile("(?i)\\bRedshift\\s+" + NUMBER);
    private static final Pattern MYSQL_COMPATIBLE_PRODUCT = Pattern.compile("(?i)mariadb|tidb|starrocks|doris|mongosqld");
    private static final Pattern POSTGRES_COMPATIBLE_PRODUCT = Pattern.compile("(?i)redshift|gaussdb|opengauss|kingbase");

    public DatasourceExecutionVersion {
        // Do not forward vendor banners, host names or build descriptions to the model.
        if (version != null && !MODEL_VERSION.matcher(version).matches()) {
            version = null;
        }
        if (compatibilityLevel != null && (compatibilityLevel < 10 || compatibilityLevel > 999)) {
            compatibilityLevel = null;
        }
    }

    public static DatasourceExecutionVersion unknown() {
        return UNKNOWN;
    }

    static String leadingVersion(String value) {
        return extract(value, LEADING_VERSION);
    }

    private static String extract(String text, Pattern pattern) {
        if (text == null || text.length() > 4096) {
            return null;
        }
        Matcher match = pattern.matcher(text.strip());
        return match.find() ? match.group(1) : null;
    }

    static DatasourceExecutionVersion readJdbc(Connection connection, String type, Consumer<DatasourceExecutionVersion> onProgress) {
        return switch (type) {
            case "ck" -> queryVersion(connection, "SELECT version()", LEADING_VERSION, onProgress);
            case "StarRocks" -> queryVersion(connection, "SELECT current_version()", LEADING_VERSION, onProgress);
            case "TiDB" -> queryVersion(connection, "SELECT tidb_version()", TIDB_VERSION, onProgress);
            case "doris" -> queryVersion(connection, "SELECT @@version_comment", DORIS_VERSION, onProgress);
            case "redshift" -> queryVersion(connection, "SELECT version()", REDSHIFT_VERSION, onProgress);
            case "impala" -> queryVersion(connection, "SELECT version()", IMPALA_VERSION, onProgress);
            case "mariadb" -> queryVersion(connection, "SELECT version()", MARIADB_VERSION, onProgress);
            case "mysql", "pg", "h2", "db2", "oracle", "sqlServer" -> {
                var product = new DatasourceExecutionVersion(jdbcProductVersion(connection, type), null);
                if (product.version() != null) {
                    onProgress.accept(product);
                }
                if ("sqlServer".equals(type)) {
                    yield query(connection, "SELECT compatibility_level FROM sys.databases WHERE database_id = DB_ID()",
                            product, product::withCompatibilityLevel, onProgress);
                }
                yield product;
            }
            // The MySQL / PostgreSQL protocol version can refer to a different product.
            default -> UNKNOWN;
        };
    }

    private DatasourceExecutionVersion withCompatibilityLevel(String raw) {
        return raw != null && raw.matches("[1-9][0-9]{1,2}")
                ? new DatasourceExecutionVersion(version, Integer.valueOf(raw)) : this;
    }

    private static String jdbcProductVersion(Connection connection, String type) {
        try {
            var metadata = connection.getMetaData();
            String raw = productVersion(metadata);
            if (raw.length() > 4096 || ("mysql".equals(type) && MYSQL_COMPATIBLE_PRODUCT.matcher(raw).find())
                    || ("pg".equals(type) && POSTGRES_COMPATIBLE_PRODUCT.matcher(raw).find())) {
                return null;
            }
            String version = null;
            if ("oracle".equals(type)) {
                version = extract(raw, ORACLE_VERSION);
                if (version == null) {
                    version = extract(raw, ORACLE_RELEASE);
                }
            }
            if (version == null) {
                version = leadingVersion(raw);
            }
            if (version != null) {
                return version;
            }
            int major = metadata.getDatabaseMajorVersion();
            int minor = metadata.getDatabaseMinorVersion();
            return major > 0 && minor >= 0 ? major + "." + minor : null;
        } catch (SQLException unavailable) {
            return null;
        }
    }

    private static String productVersion(DatabaseMetaData metadata) {
        try {
            String raw = metadata.getDatabaseProductVersion();
            return raw != null ? raw : "";
        } catch (SQLException unavailable) {
            // Some drivers still implement the major/minor JDBC metadata accessors.
            return "";
        }
    }

    private static DatasourceExecutionVersion queryVersion(Connection connection, String sql, Pattern pattern,
                                                           Consumer<DatasourceExecutionVersion> onProgress) {
        return query(connection, sql, UNKNOWN, raw -> new DatasourceExecutionVersion(extract(raw, pattern), null), onProgress);
    }

    private static DatasourceExecutionVersion query(Connection connection, String sql, DatasourceExecutionVersion known,
                                                    Function<String, DatasourceExecutionVersion> decode,
                                                    Consumer<DatasourceExecutionVersion> onProgress) {
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(2);
            try (var row = statement.executeQuery(sql)) {
                if (row.next()) {
                    var observed = decode.apply(row.getString(1));
                    if (!observed.equals(known)) {
                        known = observed;
                        onProgress.accept(known);
                    }
                }
            }
        } catch (SQLException unavailable) {
            // Closing the cursor or statement can fail after a value has already been read.
        }
        return known;
    }
}
