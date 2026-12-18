package io.dataease.datasource.type;

import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Data
@Component("impala")
public class Impala extends DatasourceConfiguration {
    private static final Pattern LEGACY_IMPALA_PARAM = Pattern.compile(
            "(^|[;&])(AuthMech|UID|PWD)=", Pattern.CASE_INSENSITIVE);

    private String driver = "org.apache.hive.jdbc.HiveDriver";
    private String extraParams = "";
    private List<String> showTableSqls = Arrays.asList("show tables");

    public String resolveDriver() {
        if (StringUtils.equalsIgnoreCase(getDriver(), "com.cloudera.impala.jdbc.Driver")
                && !JdbcUrlSecurityPolicy.isDefaultCustomDriver(getCustomDriver())) {
            return getDriver();
        }
        return "org.apache.hive.jdbc.HiveDriver";
    }

    private boolean useClouderaDriver() {
        return StringUtils.equalsIgnoreCase(resolveDriver(), "com.cloudera.impala.jdbc.Driver");
    }

    private String normalizeHiveParams(String value, boolean jdbcUrl) {
        if (StringUtils.isBlank(value) || useClouderaDriver()
                || !LEGACY_IMPALA_PARAM.matcher(value).find()) {
            return value;
        }

        String base = "";
        String params = value;
        if (jdbcUrl) {
            int paramStart = value.indexOf(';');
            if (paramStart < 0) {
                return value;
            }
            base = value.substring(0, paramStart);
            params = value.substring(paramStart + 1);
        }

        String authMech = null;
        boolean authConfigured = false;
        boolean sslConfigured = false;
        List<String> normalized = new ArrayList<>();
        for (String raw : params.split("[;&]")) {
            String token = raw.trim();
            if (StringUtils.isBlank(token)) {
                continue;
            }
            int eq = token.indexOf('=');
            String key = (eq >= 0 ? token.substring(0, eq) : token).trim();
            if (StringUtils.equalsIgnoreCase(key, "AuthMech")) {
                if (authMech == null && eq >= 0) {
                    authMech = token.substring(eq + 1).trim();
                }
                continue;
            }
            if (StringUtils.equalsIgnoreCase(key, "UID") || StringUtils.equalsIgnoreCase(key, "PWD")) {
                continue;
            }
            // Hive JDBC 的 URL 参数名区分大小写，只有小写 auth/ssl 才是已生效参数。
            if (StringUtils.equals(key, "auth")) {
                authConfigured = true;
            } else if (StringUtils.equals(key, "ssl")) {
                sslConfigured = true;
            }
            normalized.add(token);
        }

        Integer authMechValue = parseAuthMech(authMech);
        if (authMechValue != null) {
            // Cloudera AuthMech 0-5 对应 Hive auth；其余值保持历史行为，直接删除旧参数。
            String hiveAuth = switch (authMechValue) {
                case 0, 5 -> "noSasl";
                case 1 -> "kerberos";
                case 2 -> "none";
                case 3, 4 -> "ldap";
                default -> null;
            };
            if (hiveAuth != null && !authConfigured) {
                normalized.add("auth=" + hiveAuth);
            }
            if ((authMechValue == 4 || authMechValue == 5) && !sslConfigured) {
                normalized.add("ssl=true");
            }
        }

        String normalizedParams = String.join(";", normalized);
        if (jdbcUrl) {
            return normalizedParams.isEmpty() ? base : base + ";" + normalizedParams;
        }
        return normalizedParams;
    }

    private Integer parseAuthMech(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String legacyParam(String key) {
        String[] sources = {
                StringUtils.defaultString(getExtraParams()),
                StringUtils.defaultString(getJdbcUrl())
        };
        Pattern pattern = Pattern.compile("(^|[;&])" + Pattern.quote(key) + "=([^;&]*)", Pattern.CASE_INSENSITIVE);
        for (String source : sources) {
            Matcher matcher = pattern.matcher(source);
            if (matcher.find()) {
                return matcher.group(2);
            }
        }
        return null;
    }

    @Override
    public String getUsername() {
        String username = super.getUsername();
        if (StringUtils.isNotBlank(username)) return username;
        return legacyParam("UID");
    }

    @Override
    public String getPassword() {
        String password = super.getPassword();
        if (StringUtils.isNotBlank(password)) return password;
        return legacyParam("PWD");
    }

    private String migrateLegacyUrl(String jdbcUrl) {
        if (useClouderaDriver()) {
            return jdbcUrl;
        }
        String migrated = jdbcUrl;
        if (StringUtils.startsWithIgnoreCase(jdbcUrl, "jdbc:impala:")) {
            migrated = jdbcUrl.replaceFirst("(?i)^jdbc:impala:", "jdbc:hive2:");
        }
        return normalizeHiveParams(migrated, true);
    }

    private String buildJdbcUrl() {
        String prefix = useClouderaDriver()
                ? "jdbc:impala://HOSTNAME:PORT/DATABASE"
                : "jdbc:hive2://HOSTNAME:PORT/DATABASE";
        String params = useClouderaDriver()
                ? StringUtils.defaultString(getExtraParams())
                : normalizeHiveParams(StringUtils.defaultString(getExtraParams()), false);
        if (StringUtils.isBlank(params)) {
            return prefix
                    .replace("HOSTNAME", getLHost().trim())
                    .replace("PORT", getLPort().toString().trim())
                    .replace("DATABASE", getDataBase().trim());
        }
        return (prefix + ";EXTRA_PARAMS")
                .replace("HOSTNAME", getLHost().trim())
                .replace("PORT", getLPort().toString().trim())
                .replace("DATABASE", getDataBase().trim())
                .replace("EXTRA_PARAMS", params.trim());
    }

    public String getJdbc() {
        String driverClass = resolveDriver();
        if (StringUtils.isNoneEmpty(getUrlType()) && !getUrlType().equalsIgnoreCase("hostName")) {
            String jdbcUrl = migrateLegacyUrl(getJdbcUrl());
            return JdbcUrlSecurityPolicy.validate("impala", driverClass, jdbcUrl, getExtraParams());
        }
        String jdbcUrl = buildJdbcUrl();
        return JdbcUrlSecurityPolicy.validate("impala", driverClass, jdbcUrl, getExtraParams());
    }
}
