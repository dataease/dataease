package io.dataease.datasource.security;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.datasource.type.*;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.ConfigurationCredentials;
import io.dataease.utils.JsonUtil;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Typed-configuration lookup, serialization guard, credential masking, and JDBC validation decoupled from JSON serialization. */
public final class JdbcConfigurationSupport {
    private static final List<String> JDBC_INPUT_FIELDS = List.of("host", "port", "dataBase", "schema", "jdbcUrl", "jdbc", "extraParams", "urlType", "driver");
    private static final Pattern JDBC_PASSWORD_PARAM_PATTERN = Pattern.compile("(?i)(^|[?&;])([a-z0-9_.-]*password|passwd|pwd)=([^&;]*)");
    private static final Pattern JDBC_AUTHORITY_CREDENTIAL_PATTERN = Pattern.compile("(://[^/@\\s:]+:)([^/@\\s]+)(@)");

    private JdbcConfigurationSupport() {}

    public static Class<? extends DatasourceConfiguration> beanClass(String type) {
        if (StringUtils.isBlank(type)) return null;
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "mysql", "mariadb", "tidb", "doris" -> Mysql.class;
            case "starrocks" -> StarRocks.class; case "mongo" -> Mongo.class; case "h2" -> H2.class;
            case "oracle" -> Oracle.class; case "sqlserver" -> Sqlserver.class; case "pg" -> Pg.class;
            case "kingbase" -> Kingbase.class; case "gaussdb" -> GaussDB.class; case "redshift" -> Redshift.class;
            case "ck" -> CK.class; case "db2" -> Db2.class; case "impala" -> Impala.class; default -> null;
        };
    }

    public static DatasourceConfiguration parseTypedConfiguration(String type, String configurationJson) {
        Class<? extends DatasourceConfiguration> target = beanClass(type);
        return (target == null || StringUtils.isBlank(configurationJson)) ? null : JsonUtil.parseObject(configurationJson, target);
    }

    public static String serializeOrThrow(Object configuration) {
        Object serialized = configuration == null ? null : JsonUtil.toJSONString(configuration);
        if (serialized == null) DEException.throwException("Failed to serialize datasource configuration");
        return serialized.toString();
    }

    /** Strictly validate identifier and JDBC URL security rules for built-in JDBC configs while allowing empty `{}` or non-JDBC fixtures. */
    public static void validateJdbcConfiguration(String type, String configurationJson) {
        Class<? extends DatasourceConfiguration> target = StringUtils.isBlank(type) || StringUtils.isBlank(configurationJson) ? null : beanClass(type);
        if (target == null) return;
        JsonNode node = JsonUtil.parseObject(configurationJson, JsonNode.class);
        if (node == null || !node.isObject()) DEException.throwException("Illegal datasource configuration");
        if (node.isEmpty() || JDBC_INPUT_FIELDS.stream().noneMatch(node::hasNonNull)) return;
        DatasourceConfiguration config = JsonUtil.parseObject(configurationJson, target);
        if (config == null) DEException.throwException("Illegal datasource configuration");
        JdbcUrlSecurityPolicy.validateIdentifiers(config.getDataBase(), config.getSchema());
        validateBeanJdbc(type, config);
    }

    public static void validateBeanJdbc(String type, DatasourceConfiguration config) {
        if (config == null) return;
        if ("h2".equalsIgnoreCase(type)) {
            String effective = StringUtils.defaultIfBlank(StringUtils.trimToNull(config.rawJdbc()), StringUtils.trimToNull(config.getJdbcUrl()));
            if (StringUtils.isNotBlank(effective)) JdbcUrlSecurityPolicy.validate("h2", config.getDriver(), effective, config.getExtraParams());
            else if (StringUtils.isNotBlank(config.getExtraParams())) JdbcUrlSecurityPolicy.validate("h2", config.getDriver(), "jdbc:h2:mem:validation", config.getExtraParams());
            return;
        }
        if (StringUtils.isNotBlank(config.getUrlType()) && !"hostName".equalsIgnoreCase(config.getUrlType())) {
            if (StringUtils.isBlank(config.getJdbcUrl())) {
                if (StringUtils.isNotBlank(config.getExtraParams())) JdbcUrlSecurityPolicy.validate(type, config.getDriver(), placeholderUrlForType(type), config.getExtraParams());
                DEException.throwException("Illegal jdbcUrl: " + config.getJdbcUrl());
            }
            invokeValidateJdbc(config);
            return;
        }
        if (StringUtils.isNotBlank(config.getLHost()) && config.getLPort() != null && StringUtils.isNotBlank(config.getDataBase())) {
            invokeValidateJdbc(config);
        } else if (StringUtils.isNotBlank(config.getJdbcUrl())) {
            JdbcUrlSecurityPolicy.validate(type, config.getDriver(), config.getJdbcUrl(), config.getExtraParams());
        } else if (StringUtils.isNotBlank(config.getExtraParams())) {
            JdbcUrlSecurityPolicy.validate(type, config.getDriver(), placeholderUrlForType(type), config.getExtraParams());
        }
    }

    public static String maskJdbcCredentials(String value) {
        if (StringUtils.isBlank(value)) return value;
        Matcher m = JDBC_PASSWORD_PARAM_PATTERN.matcher(value);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String rep = StringUtils.isEmpty(m.group(3)) ? m.group(0) : m.group(1) + m.group(2) + "=" + ConfigurationCredentials.MASK;
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return JDBC_AUTHORITY_CREDENTIAL_PATTERN.matcher(sb.toString()).replaceAll("$1" + ConfigurationCredentials.MASK + "$3");
    }

    private static void invokeValidateJdbc(DatasourceConfiguration config) {
        if (config.getExtraParams() == null) config.setExtraParams("");
        try {
            if (config instanceof CK ck) ck.validateJdbc();
            else config.getJdbc();
        } catch (DEException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            DEException.throwException("Illegal jdbcUrl: " + e.getMessage());
        }
    }

    private static String placeholderUrlForType(String type) {
        return switch (StringUtils.defaultString(type).toLowerCase(Locale.ROOT)) {
            case "mysql", "mariadb", "tidb", "doris", "starrocks", "mongo" -> "jdbc:mariadb://127.0.0.1:3306/db";
            case "pg" -> "jdbc:postgresql://127.0.0.1:5432/db"; case "kingbase" -> "jdbc:kingbase8://127.0.0.1:54321/db";
            case "gaussdb" -> "jdbc:gaussdb://127.0.0.1:8000/db"; case "redshift" -> "jdbc:redshift://127.0.0.1:5439/db";
            case "oracle" -> "jdbc:oracle:thin:@127.0.0.1:1521:orcl"; case "sqlserver" -> "jdbc:sqlserver://127.0.0.1:1433;DatabaseName=db";
            case "db2" -> "jdbc:db2://127.0.0.1:50000/db"; case "ck" -> "jdbc:clickhouse://127.0.0.1:8123/default";
            case "impala" -> "jdbc:impala://127.0.0.1:21050/default"; case "h2" -> "jdbc:h2:mem:validation"; default -> "";
        };
    }
}
