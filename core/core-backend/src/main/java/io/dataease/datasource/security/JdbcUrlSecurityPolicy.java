package io.dataease.datasource.security;

import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.provider.JdbcDriverPolicy;
import org.apache.commons.lang3.StringUtils;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

public final class JdbcUrlSecurityPolicy {

    private static final String DEFAULT_CUSTOM_DRIVER = "default";

    private static final Map<String, String> JDBC_PREFIXES = Map.ofEntries(
            Map.entry("impala", "jdbc:hive2"),
            Map.entry("sqlserver", "jdbc:sqlserver"),
            Map.entry("oracle", "jdbc:oracle"),
            Map.entry("db2", "jdbc:db2"),
            Map.entry("gaussdb", "jdbc:gaussdb"),
            Map.entry("pg", "jdbc:postgresql"),
            Map.entry("kingbase", "jdbc:kingbase"),
            Map.entry("redshift", "jdbc:redshift"),
            Map.entry("h2", "jdbc:h2"),
            Map.entry("ck", "jdbc:clickhouse"),
            Map.entry("sqlite", "jdbc:sqlite:")
    );
    private static final List<String> mysqlType = Arrays.asList("mysql", "mongo", "mariadb", "starrocks", "doris", "tidb");

    private static final Set<String> COMMON_DANGEROUS_FRAGMENTS = Set.of(
            "jndi:",
            "rmi:",
            "ldap:",
            "ldaps:",
            "dns:",
            "file:",
            "ftp:",
            "nis:",
            "corba:",
            "corbaloc",
            "corbaname",
            "iiop",
            "iiopname",
            "java.naming.factory.initial",
            "java.naming.provider.url",
            "java.naming.factory.object",
            "java.naming.factory.state",
            "queryinterceptors",
            "socketfactoryclass",
            "socketfactoryconstructorarg",
            "accesstokencallbackclass",
            "statementinterceptors",
            "detectcustomcollations",
            "connectionproperties",
            "initsql",
            "allowurlinlocalinfile",
            "allowloadlocalinfileinpath",
            "allowmultiqueries"
    );

    private static final Map<String, Set<String>> TYPE_DANGEROUS_FRAGMENTS = Map.ofEntries(
            Map.entry("mysql", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("mongo", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("mariadb", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("starrocks", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("doris", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("tidb", Set.of("maxallowedpacket", "allowurlinlocalinfile", "allowloadlocalinfileinpath", "allowmultiqueries")),
            Map.entry("impala", Set.of("krbjaasfile", "krb5.conf", "socketfactory", "socketfactoryarg", "dnsresolver", "sslfactory", "sslhostnameverifier", "sslpasswordcallback")),
            Map.entry("sqlserver", Set.of("socketfactoryclass", "socketfactoryconstructorarg", "accesstokencallbackclass")),
            Map.entry("oracle", Set.of()),
            Map.entry("db2", Set.of("tracefile", "tracedirectory", "tracelevel", "tracefileappend")),
            Map.entry("gaussdb", Set.of("socketfactory", "socketfactoryarg", "sslfactory", "sslhostnameverifier", "sslpasswordcallback", "authenticationpluginclassname", "logger")),
            Map.entry("pg", Set.of("socketfactory", "socketfactoryarg", "sslfactory", "sslhostnameverifier", "sslpasswordcallback", "authenticationpluginclassname", "logger", "loggerfile", "loggerlevel")),
            Map.entry("kingbase", Set.of("socketfactory", "socketfactoryarg", "sslfactory", "sslhostnameverifier", "sslpasswordcallback", "authenticationpluginclassname", "logger", "loggerfile", "loggerlevel", "configurepath")),
            Map.entry("redshift", Set.of("socketfactory", "socketfactoryarg", "sslfactory", "sslhostnameverifier", "sslpasswordcallback", "authenticationpluginclassname", "inifile", "logger", "loggerfile", "loggerlevel")),
            Map.entry("h2", Set.of("init=", "runscript")),
            Map.entry("ck", Set.of())
    );

    private static final Set<String> H2_ALLOWED_SETTINGS = Set.of(
            "AUTO_SERVER",
            "AUTO_RECONNECT",
            "MODE",
            "CASE_INSENSITIVE_IDENTIFIERS",
            "DATABASE_TO_UPPER"
    );

    /**
     * 只按完整参数名匹配的片段：驱动通过 URL 查询参数或 extraParams 读取，
     * 不能因为库名、Schema 名或参数值恰好包含该词就拦截。
     */
    private static final Set<String> PARAMETER_NAME_ONLY_FRAGMENTS = Set.of(
            "configurepath"
    );

    private static final Set<String> H2_ALLOWED_MODES = Set.of(
            "MySQL",
            "REGULAR",
            "PostgreSQL",
            "MSSQLServer",
            "MariaDB",
            "Oracle",
            "DB2",
            "Derby",
            "HSQLDB",
            "Ignite"
    );

    private JdbcUrlSecurityPolicy() {
    }

    public static String validate(String type, String driver, String jdbcUrl, String extraParams) {
        if (StringUtils.isBlank(jdbcUrl)) {
            DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
        }
        String trustedDriver = resolveDriverClass(type, driver);
        if (!isDefaultCustomDriver(driver) && !StringUtils.equalsIgnoreCase(trustedDriver, driver)) {
            DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
        }
        String normalizedType = normalizeType(type);
        String normalizedUrl = canonicalize(jdbcUrl);
        String normalizedExtraParams = canonicalize(extraParams);
        String expectedPrefix = JDBC_PREFIXES.get(normalizedType);
        if (!mysqlType.contains(normalizedType) && (StringUtils.isBlank(expectedPrefix) || !startsWithIgnoreCase(normalizedUrl, expectedPrefix))) {
            // 存量 Impala 自定义驱动仍使用 jdbc:impala URL。
            boolean legacyImpalaUrl = StringUtils.equals(normalizedType, "impala")
                    && startsWithIgnoreCase(normalizedUrl, "jdbc:impala");
            if (!legacyImpalaUrl) {
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }
        }
        if (mysqlType.contains(normalizedType)) {
            if (!startsWithIgnoreCase(normalizedUrl, "jdbc:mysql") && !startsWithIgnoreCase(normalizedUrl, "jdbc:mariadb")) {
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }

        }
        if (StringUtils.equals(normalizedType, "h2")) {
            if (hasH2BackslashEscape(jdbcUrl) || StringUtils.contains(extraParams, '\\')
                    || containsIgnoreCase(jdbcUrl, "%5c") || containsIgnoreCase(extraParams, "%5c")) {
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }
            validateH2Settings(jdbcUrl, extraParams);
        }
        Set<String> dangerousFragments = new LinkedHashSet<>(COMMON_DANGEROUS_FRAGMENTS);
        dangerousFragments.addAll(TYPE_DANGEROUS_FRAGMENTS.getOrDefault(normalizedType, Set.of()));
        for (String fragment : dangerousFragments) {
            boolean found;
            if (PARAMETER_NAME_ONLY_FRAGMENTS.contains(fragment)) {
                found = containsJdbcParameterName(normalizedUrl, fragment)
                        || containsJdbcParameterName(normalizedExtraParams, fragment);
            } else {
                found = containsIgnoreCase(normalizedUrl, fragment) || containsIgnoreCase(normalizedExtraParams, fragment);
            }
            if (found) {
                DEException.throwException("Illegal parameter: " + fragment);
            }
        }
        // allowLoadLocalInfile / autoDeserialize 允许显式关闭，但禁止开启或赋其他值
        validateAllowLoadLocalInfile(normalizedUrl);
        validateAllowLoadLocalInfile(normalizedExtraParams);
        validateAutoDeserialize(normalizedUrl);
        validateAutoDeserialize(normalizedExtraParams);
        return jdbcUrl;
    }

    /**
     * 校验配置中的 dataBase / schema 标识符：只允许普通标识符字符，拒绝引号、
     * 空白、注释、分号等 SQL 元字符。与 {@link #validate} 互补，
     * 因为 dataBase / schema 不经过 jdbcUrl 校验但会进入元数据查询。
     */
    public static void validateIdentifiers(String dataBase, String schema) {
        validateIdentifier("dataBase", dataBase);
        validateIdentifier("schema", schema);
    }

    private static void validateIdentifier(String name, String value) {
        if (StringUtils.isBlank(value)) {
            return;
        }
        String normalized = canonicalize(value);
        if (normalized.length() > 64 || !normalized.matches("[\\p{L}0-9_$#@.-]+")
                || StringUtils.contains(normalized, "--") || StringUtils.contains(normalized, "/*")) {
            DEException.throwException("Illegal identifier: " + name);
        }
    }

    public static String trustedDriverClass(String type) {
        return JdbcDriverPolicy.trustedDriverClass(type);
    }

    public static String resolveDriverClass(String type, String requestedDriver) {
        return JdbcDriverPolicy.resolveDriverClass(type, requestedDriver);
    }

    public static boolean isDefaultCustomDriver(String customDriver) {
        return StringUtils.isBlank(customDriver) || StringUtils.equalsIgnoreCase(customDriver, DEFAULT_CUSTOM_DRIVER);
    }

    private static String canonicalize(String value) {
        if (StringUtils.isBlank(value)) {
            return "";
        }
        String normalized = value;
        for (int i = 0; i < 3; i++) {
            try {
                String decoded = URLDecoder.decode(normalized, StandardCharsets.UTF_8);
                if (StringUtils.equals(decoded, normalized)) {
                    normalized = decoded;
                    break;
                }
                normalized = decoded;
            } catch (IllegalArgumentException e) {
                break;
            }
        }
        normalized = Normalizer.normalize(normalized, Normalizer.Form.NFKC);
        normalized = normalized.replace("\\", "");
        return normalized;
    }

    private static String normalizeType(String type) {
        return StringUtils.defaultString(type).toLowerCase(Locale.ROOT);
    }

    private static boolean startsWithIgnoreCase(String value, String prefix) {
        return StringUtils.length(value) >= StringUtils.length(prefix)
                && value.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static boolean containsIgnoreCase(String value, String fragment) {
        if (StringUtils.isEmpty(value) || StringUtils.isEmpty(fragment) || fragment.length() > value.length()) {
            return false;
        }
        for (int i = 0; i <= value.length() - fragment.length(); i++) {
            if (value.regionMatches(true, i, fragment, 0, fragment.length())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 匹配 JDBC URL / extraParams 中的完整参数名（大小写不敏感）。
     * 参数名必须紧跟参数分隔符（或位于字符串开头），并且后接 '='。
     * 避免库名、Schema 名或参数值中包含同名片段时被误拦截。
     */
    public static boolean containsJdbcParameterName(String value, String parameterName) {
        if (StringUtils.isEmpty(value) || StringUtils.isEmpty(parameterName) || parameterName.length() > value.length()) {
            return false;
        }
        int idx = 0;
        while (true) {
            int start = indexOfIgnoreCase(value, parameterName, idx);
            if (start < 0) {
                return false;
            }
            boolean boundaryBefore = start == 0 || isJdbcParameterDelimiter(value.charAt(start - 1));
            int end = start + parameterName.length();
            boolean boundaryAfter = end < value.length() && value.charAt(end) == '=';
            if (boundaryBefore && boundaryAfter) {
                return true;
            }
            idx = Math.max(end, start + 1);
        }
    }

    private static boolean isJdbcParameterDelimiter(char c) {
        return c == '?' || c == '&' || c == ';' || c == ',' || Character.isWhitespace(c);
    }

    /**
     * H2 反斜杠转义检查。Windows 桌面版的 H2 文件路径允许包含盘符反斜杠，
     * 但设置区（首个 ; 之后）不允许出现反斜杠，且任何位置的 \; 序列都拒绝，
     * 避免反斜杠逃逸设置分隔符注入参数。
     */
    private static boolean hasH2BackslashEscape(String jdbcUrl) {
        int settingsStart = jdbcUrl.indexOf(';');
        String settings = settingsStart >= 0 ? jdbcUrl.substring(settingsStart + 1) : "";
        if (StringUtils.contains(settings, '\\')) {
            return true;
        }
        return StringUtils.contains(jdbcUrl, "\\;");
    }

    private static void validateAllowLoadLocalInfile(String value) {
        // MariaDB Connector/J 只识别 allowLocalInfile；旧拼写 allowLoadLocalInfile 保留校验作为纵深防御。
        validateDisabledOnly(value, List.of("allowlocalinfile", "allowloadlocalinfile"));
    }

    /**
     * MySQL Connector/J 的 autoDeserialize 只影响结果集对象的反序列化，开启后会带来反序列化风险。
     * 与 allowLoadLocalInfile 一致：只允许显式关闭，拒绝开启、缺省或未取值的写法。
     */
    private static void validateAutoDeserialize(String value) {
        validateDisabledOnly(value, List.of("autodeserialize"));
    }

    private static void validateDisabledOnly(String value, List<String> keys) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        for (String key : keys) {
            int idx = 0;
            while (true) {
                int start = indexOfIgnoreCase(value, key, idx);
                if (start < 0) {
                    break;
                }
                if (start > 0) {
                    char prev = value.charAt(start - 1);
                    if (prev != '?' && prev != '&' && prev != ';') {
                        idx = start + key.length();
                        continue;
                    }
                }
                int pos = start + key.length();
                while (pos < value.length() && Character.isWhitespace(value.charAt(pos))) {
                    pos++;
                }
                if (pos >= value.length() || value.charAt(pos) != '=') {
                    DEException.throwException("Illegal parameter: " + key);
                }
                pos++;
                while (pos < value.length() && Character.isWhitespace(value.charAt(pos))) {
                    pos++;
                }
                int end = pos;
                while (end < value.length() && value.charAt(end) != '&' && value.charAt(end) != ';') {
                    end++;
                }
                String paramValue = value.substring(pos, end).trim();
                if (!"false".equalsIgnoreCase(paramValue)) {
                    DEException.throwException("Illegal parameter: " + key);
                }
                idx = Math.max(end, start + key.length());
            }
        }
    }

    private static int indexOfIgnoreCase(String value, String fragment, int fromIndex) {
        if (StringUtils.isEmpty(value) || StringUtils.isEmpty(fragment) || fromIndex < 0) {
            return -1;
        }
        for (int i = fromIndex; i <= value.length() - fragment.length(); i++) {
            if (value.regionMatches(true, i, fragment, 0, fragment.length())) {
                return i;
            }
        }
        return -1;
    }

    private static void validateH2Settings(String jdbcUrl, String extraParams) {
        String urlSettings = StringUtils.substringAfter(jdbcUrl, "jdbc:h2:");
        List<String> parts = new ArrayList<>();
        if (StringUtils.isNotBlank(urlSettings)) {
            parts.addAll(Arrays.asList(urlSettings.split(";", -1)));
        }
        if (StringUtils.isNotBlank(extraParams)) {
            parts.addAll(Arrays.asList(extraParams.split(";", -1)));
        }
        boolean firstPart = true;
        for (String part : parts) {
            String setting = part.trim();
            if (StringUtils.isBlank(setting)) {
                continue;
            }
            int equalIndex = setting.indexOf('=');
            if (equalIndex < 0) {
                if (firstPart) {
                    firstPart = false;
                    continue;
                }
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }
            firstPart = false;
            String key = setting.substring(0, equalIndex).trim().toUpperCase(Locale.ROOT);
            String value = setting.substring(equalIndex + 1).trim();
            if (!H2_ALLOWED_SETTINGS.contains(key)) {
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }
            if (StringUtils.equals(key, "MODE")) {
                if (!H2_ALLOWED_MODES.contains(value)) {
                    DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
                }
            } else if (!StringUtils.equalsIgnoreCase(value, "TRUE") && !StringUtils.equalsIgnoreCase(value, "FALSE")) {
                DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
            }
        }
    }
}
