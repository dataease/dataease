package io.dataease.datasource.type;

import io.dataease.datasource.security.JdbcUrlSecurityPolicy;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.StringJoiner;
import java.util.regex.Pattern;

@Component("gbase8c")
public class GBase8c extends DatasourceConfiguration {
    // Connection properties exposed to the form must not name a class, SQL command or local file.
    private static final Pattern CONNECTION_OPTION = Pattern.compile(
            "(?i)(sslmode|ssl|connectTimeout|socketTimeout|loginTimeout|tcpKeepAlive|batchMode|"
                    + "ApplicationName|prepareThreshold|defaultRowFetchSize|reWriteBatchedInserts|"
                    + "targetServerType|loadBalanceHosts)=[a-z0-9_.-]+");

    public GBase8c() {
        setDriver(JdbcUrlSecurityPolicy.trustedDriverClass("gbase8c"));
    }

    @Override
    public String getJdbc() {
        JdbcUrlSecurityPolicy.resolveDriverClass("gbase8c", getDriver());
        if (StringUtils.isNotBlank(getUrlType()) && !"hostName".equalsIgnoreCase(getUrlType())) {
            DEException.throwException("GBase 8c requires a host, port and database");
        }
        if (StringUtils.isAnyBlank(getLHost(), getDataBase()) || getLPort() == null || getLPort() < 1
                || getLPort() > 65535 || getDataBase().contains("/")) {
            DEException.throwException("Invalid GBase 8c connection");
        }
        StringJoiner query = new StringJoiner("&");
        if (StringUtils.isNotBlank(getSchema())) {
            String schema = "\"" + getSchema().replace("\"", "\"\"") + "\"";
            query.add("currentSchema=" + URLEncoder.encode(schema, StandardCharsets.UTF_8));
        }
        for (String option : StringUtils.defaultString(getExtraParams()).split("&")) {
            if (option.isEmpty()) continue;
            if (!CONNECTION_OPTION.matcher(option).matches()) {
                DEException.throwException("Unsupported GBase 8c connection parameter: " + StringUtils.substringBefore(option, "="));
            }
            query.add(option);
        }
        try {
            URI uri = new URI("gbase8c", null, getLHost().trim(), getLPort(), "/" + getDataBase().trim(), null, null);
            String url = "jdbc:" + uri.toASCIIString() + (query.length() == 0 ? "" : "?" + query);
            return JdbcUrlSecurityPolicy.validate("gbase8c", getDriver(), url, getExtraParams());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid GBase 8c connection", e);
        }
    }
}
