package io.dataease.datasource.type;

import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Data
@Component("oracle")
public class Oracle extends DatasourceConfiguration {
    private String driver = "oracle.jdbc.driver.OracleDriver";
    private String extraParams = "";

    /**
     * 仅允许 Oracle thin 的 host:port 形式（SID 或 service name）。
     * RAC/TNS 描述符由 {@link #isSafeOracleTnsUrl(String)} 单独校验。
     */
    private static final Pattern ORACLE_THIN_URL_PATTERN = Pattern.compile(
            "(?i)^jdbc:oracle:thin:@(?://)?(?:\\[[0-9A-Fa-f:]+\\]|[A-Za-z0-9._~-]+):\\d+(?:[/:][A-Za-z0-9._$#-]+)(?:[?;].*)?$");

    /**
     * Oracle thin 也支持 RAC/TNS 描述符；仅接受 DESCRIPTION 形式，且所有 ADDRESS 必须使用 TCP 或 TCPS，
     * 继续拒绝 ldap 等目录服务描述符及非 TCP 协议。
     */
    private static final Pattern ORACLE_TNS_DESCRIPTION_PATTERN = Pattern.compile(
            "(?is)^jdbc:oracle:thin:@\\s*\\(\\s*DESCRIPTION\\s*=.*\\)\\s*$");
    private static final Pattern ORACLE_TNS_PROTOCOL_PATTERN = Pattern.compile(
            "(?is)\\(\\s*PROTOCOL\\s*=\\s*([A-Za-z0-9_]+)\\s*\\)");

    public String getJdbc() {
        if (StringUtils.isNoneEmpty(getUrlType()) && !getUrlType().equalsIgnoreCase("hostName")) {
            return validateOracleJdbcUrl(getJdbcUrl());
        }
        if (StringUtils.isNotEmpty(getConnectionType()) && getConnectionType().equalsIgnoreCase("serviceName")) {
            if (StringUtils.isEmpty(extraParams.trim())) {
                return validateOracleJdbcUrl("jdbc:oracle:thin:@HOSTNAME:PORT/DATABASE"
                        .replace("HOSTNAME", getLHost().trim())
                        .replace("PORT", getLPort().toString().trim())
                        .replace("DATABASE", getDataBase().trim()));
            } else {
                return validateOracleJdbcUrl("jdbc:oracle:thin:@HOSTNAME:PORT/DATABASE?EXTRA_PARAMS"
                        .replace("HOSTNAME", getLHost().trim())
                        .replace("PORT", getLPort().toString().trim())
                        .replace("DATABASE", getDataBase().trim())
                        .replace("EXTRA_PARAMS", getExtraParams().trim()));
            }
        } else {
            if (StringUtils.isEmpty(extraParams.trim())) {
                return validateOracleJdbcUrl("jdbc:oracle:thin:@HOSTNAME:PORT:DATABASE"
                        .replace("HOSTNAME", getLHost().trim())
                        .replace("PORT", getLPort().toString().trim())
                        .replace("DATABASE", getDataBase().trim()));
            } else {
                return validateOracleJdbcUrl("jdbc:oracle:thin:@HOSTNAME:PORT:DATABASE?EXTRA_PARAMS"
                        .replace("HOSTNAME", getLHost().trim())
                        .replace("PORT", getLPort().toString().trim())
                        .replace("DATABASE", getDataBase().trim())
                        .replace("EXTRA_PARAMS", getExtraParams().trim()));
            }
        }
    }

    private String validateOracleJdbcUrl(String jdbcUrl) {
        JdbcUrlSecurityPolicy.validate("oracle", getDriver(), jdbcUrl, getExtraParams());
        if (!ORACLE_THIN_URL_PATTERN.matcher(jdbcUrl).matches() && !isSafeOracleTnsUrl(jdbcUrl)) {
            DEException.throwException("Illegal jdbcUrl: " + jdbcUrl);
        }
        return jdbcUrl;
    }

    private boolean isSafeOracleTnsUrl(String jdbcUrl) {
        if (!ORACLE_TNS_DESCRIPTION_PATTERN.matcher(jdbcUrl).matches()) {
            return false;
        }
        Matcher protocolMatcher = ORACLE_TNS_PROTOCOL_PATTERN.matcher(jdbcUrl);
        boolean foundTcpProtocol = false;
        while (protocolMatcher.find()) {
            String protocol = protocolMatcher.group(1).toUpperCase(Locale.ROOT);
            if (!"TCP".equals(protocol) && !"TCPS".equals(protocol)) {
                return false;
            }
            foundTcpProtocol = true;
        }
        return foundTcpProtocol;
    }
}
