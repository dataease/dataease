package io.dataease.datasource.type;

import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Data
@Component("impala")
public class Impala extends DatasourceConfiguration {
    private static final Pattern LEGACY_IMPALA_PARAM = Pattern.compile(
            "(^|[;&])(AuthMech|UID|PWD)=[^;&]*", Pattern.CASE_INSENSITIVE);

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

    private String stripLegacyClouderaParams(String value) {
        if (StringUtils.isBlank(value)) return value;
        return LEGACY_IMPALA_PARAM.matcher(value).replaceAll("");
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
        if (StringUtils.startsWithIgnoreCase(jdbcUrl, "jdbc:impala:") && !useClouderaDriver()) {
            return stripLegacyClouderaParams(jdbcUrl.replaceFirst("(?i)^jdbc:impala:", "jdbc:hive2:"));
        }
        return jdbcUrl;
    }

    private String buildJdbcUrl() {
        String prefix = useClouderaDriver()
                ? "jdbc:impala://HOSTNAME:PORT/DATABASE"
                : "jdbc:hive2://HOSTNAME:PORT/DATABASE";
        String params = useClouderaDriver()
                ? StringUtils.defaultString(getExtraParams())
                : stripLegacyClouderaParams(StringUtils.defaultString(getExtraParams()));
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
