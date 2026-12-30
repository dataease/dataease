package io.dataease.datasource.provider;
import io.dataease.utils.LogUtil;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.dataease.dataset.utils.FieldUtils;
import io.dataease.datasource.dto.es.EsResponse;
import io.dataease.datasource.dto.es.Request;
import io.dataease.datasource.security.JdbcConfigurationSupport;
import io.dataease.datasource.type.Es;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.i18n.Translator;
import io.dataease.utils.ConfigurationCredentials;
import io.dataease.utils.HttpClientConfig;
import io.dataease.utils.HttpClientUtil;
import io.dataease.utils.JsonUtil;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpHeaders;
import org.apache.http.client.HttpResponseException;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLInvalidAuthorizationSpecException;
import java.sql.SQLSyntaxErrorException;
import java.sql.SQLTimeoutException;
import java.util.*;
import java.util.stream.Collectors;

@Service("esProvider")
public class EsProvider extends Provider {

    @Override
    public List<String> getSchema(DatasourceRequest datasourceRequest) {
        return new ArrayList<>();
    }

    @Override
    public List<DatasetTableDTO> getTables(DatasourceRequest datasourceRequest) {
        List<DatasetTableDTO> tables = new ArrayList<>();
        try {
            String response = execQuery(datasourceRequest, "show tables", "?format=json");
            tables = fetchTables(response);
            tables = tables.stream().filter(table -> StringUtils.isNotEmpty(table.getTableName()) && !table.getTableName().startsWith(".")).collect(Collectors.toList());
            tables.forEach(table -> {
                table.setDatasourceId(datasourceRequest.getDatasource().getId());
            });
        } catch (Exception e) {
            e.getMessage();
            DEException.throwException(e);
        }
        return tables;
    }

    @Override
    public ConnectionObj getConnection(DatasourceDTO coreDatasource) throws Exception {
        return null;
    }

    public DatasourceExecutionVersion executionVersion(DatasourceDTO datasource) {
        var config = new HttpClientConfig();
        config.setResponseTimeout(2_000);
        config.setSocketTimeout(2_000);
        config.setConnectTimeout(2_000);
        config.setConnectionRequestTimeout(2_000);
        config.setMaxResponseSizeMb(1);
        try {
            Es es = JsonUtil.parseObject(datasource.getConfiguration(), Es.class);
            var info = JsonParser.parseString(execGetQuery(es, config)).getAsJsonObject();
            var version = info.getAsJsonObject("version");
            if (version != null && version.has("number")) {
                return new DatasourceExecutionVersion(DatasourceExecutionVersion.leadingVersion(version.get("number").getAsString()), null);
            }
        } catch (RuntimeException unavailable) {
            return DatasourceExecutionVersion.unknown();
        }
        return DatasourceExecutionVersion.unknown();
    }

    @Override
    public String checkStatus(DatasourceRequest datasourceRequest) throws Exception {
        Es es = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Es.class);
        String response = execGetQuery(es, new HttpClientConfig());
        if (JsonParser.parseString(response).getAsJsonObject().getAsJsonObject("error") != null) {
            throw new Exception(JsonParser.parseString(response).getAsJsonObject().getAsJsonObject("error").get("reason").getAsString());
        }
        String version = JsonParser.parseString(response).getAsJsonObject().getAsJsonObject("version").get("number").getAsString();
        String[] versionList = version.split("\\.");
        if (Integer.valueOf(versionList[0]) < 7 && Integer.valueOf(versionList[1]) < 3) {
            throw new Exception(Translator.get("i18n_es_limit"));
        }
        if (Integer.valueOf(versionList[0]) == 6) {
            es.setUri("_xpack/sql");
        }
        if (Integer.valueOf(versionList[0]) > 6) {
            es.setUri("_sql");
        }
        datasourceRequest.getDatasource().setConfiguration(JsonUtil.toJSONString(es).toString());
        getTables(datasourceRequest);
        return "Success";
    }

    @Override
    public Map<String, Object> fetchResultField(DatasourceRequest datasourceRequest) {
        Map<String, Object> result = new HashMap<>();
        try {
            String response = execQuery(datasourceRequest, datasourceRequest.getQuery(), "?format=json");
            result.put("data", fetchResultData(response));
            result.put("fields", fetchResultField4Sql(response));
        } catch (Exception e) {
            if (datasourceRequest.isRetainSqlFailureCause() && e.getCause() instanceof HttpResponseException response)
                retainQueryError(response);
            LogUtil.error(e);
            DEException.throwException(e);
        }
        return result;
    }

    private static SQLException statusError(int status) {
        return switch (status) {
            case 401 -> new SQLInvalidAuthorizationSpecException(null, "28000");
            case 403 -> new SQLException(null, "42501");
            case 408, 504 -> new SQLTimeoutException();
            default -> null;
        };
    }

    private static void retainQueryError(HttpResponseException failure) {
        try {
            int status = failure.getStatusCode();
            var cause = status == 400
                    ? queryError(JsonParser.parseString(failure.getReasonPhrase()).getAsJsonObject().getAsJsonObject("error"))
                    : statusError(status);
            if (cause != null) failure.initCause(cause);
        } catch (RuntimeException ignored) {
            // Leave non-query responses unchanged.
        }
    }

    private static SQLException queryError(JsonObject error) {
        String reason = error.has("reason") && error.get("reason").isJsonPrimitive() ? error.get("reason").getAsString() : null;
        return switch (error.get("type").getAsString()) {
            case "parsing_exception" -> new SQLSyntaxErrorException(reason, "42601");
            case "verification_exception" -> new SQLSyntaxErrorException(reason, "42000");
            case "timeout_exception" -> new SQLTimeoutException();
            default -> new SQLException(reason);
        };
    }

    /** ES SQL accepts read queries only. The editor's HTTP request has no JDBC parameter bindings. */
    @Override
    public Optional<Boolean> previewSingleRow(DatasourceRequest request) {
        if (request.getExecutionDeadline() == null || !Boolean.FALSE.equals(request.getIsCross())
                || request.getDsList().size() != 1 || !CollectionUtils.isEmpty(request.getTableFieldWithValues())) {
            return Optional.empty();
        }
        var source = request.getDsList().values().iterator().next();
        var es = JsonUtil.parseObject(source.getConfiguration(), Es.class);
        if (!StringUtils.equalsAny(es.getUri(), "_sql", "_xpack/sql")) return Optional.empty();
        long deadline = Math.min(request.getExecutionDeadline(), System.currentTimeMillis() + 15_000);
        try {
            var url = URI.create(es.getUrl());
            if (!StringUtils.equalsAny(url.getScheme(), "http", "https") || url.getHost() == null || url.getUserInfo() != null
                    || url.getQuery() != null || url.getFragment() != null || !StringUtils.equalsAny(url.getPath(), "", "/")) {
                return Optional.empty();
            }
            long now = System.currentTimeMillis();
            if (deadline <= now) throw new SQLTimeoutException();
            int timeout = (int) (deadline - now);
            var config = new HttpClientConfig() {
                @Override public RequestConfig buildRequestConfig() {
                    return RequestConfig.copy(super.buildRequestConfig()).setRedirectsEnabled(false).build();
                }
            };
            config.setResponseTimeout(timeout);
            config.setConnectTimeout(timeout);
            config.setConnectionRequestTimeout(timeout);
            config.setSocketTimeout(timeout);
            config.setMaxResponseSizeMb(1);
            String endpoint = url.resolve("/" + es.getUri() + "?format=json").toString();
            String body = queryBody(es, request.getQuery(), 1, config);
            try (var response = (CloseableHttpResponse) HttpClientUtil.postWithHeaders(endpoint, body, config)) {
                int status = response.getStatusLine().getStatusCode();
                var statusFailure = statusError(status);
                if (statusFailure != null) throw statusFailure;
                String json = response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
                var result = JsonParser.parseString(json).getAsJsonObject();
                if (result.has("error")) {
                    var error = result.getAsJsonObject("error");
                    var cause = status == 400 ? queryError(error) : null;
                    if (cause != null) throw cause;
                    if ("timeout_exception".equals(error.get("type").getAsString())) throw new SQLTimeoutException();
                    throw new IllegalStateException();
                }
                var rows = result.getAsJsonArray("rows");
                var columns = result.getAsJsonArray("columns");
                if (status != 200 || columns == null || !matchesPreviewProjection(request, columns.size()) || rows == null || rows.size() > 1
                        || rows.size() == 1 && rows.get(0).getAsJsonArray().size() != columns.size()) {
                    throw new IllegalStateException();
                }
                return Optional.of(rows.size() == 1);
            }
        } catch (Exception failure) {
            if (failure instanceof SocketTimeoutException || failure instanceof DEException && System.currentTimeMillis() >= deadline) {
                failure = new SQLTimeoutException(failure);
            }
            throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_error_internal").causedBy(failure);
        }
    }

    @Override
    public List<TableField> fetchTableField(DatasourceRequest datasourceRequest) {
        List<TableField> tableFields = new ArrayList<>();
        try {
            String sql;
            if (datasourceRequest.getTable() != null) {
                sql = "select * from \"" + datasourceRequest.getTable() + "\" limit 0";
            } else {
                sql = datasourceRequest.getQuery();
            }
            String response = execQuery(datasourceRequest, sql, "?format=json");
            tableFields = fetchResultField4Sql(response);
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return tableFields;
    }


    @Override
    public void hidePW(DatasourceDTO datasourceDTO) {
        if (datasourceDTO == null || StringUtils.isBlank(datasourceDTO.getConfiguration())) {
            return;
        }
        Es es = JsonUtil.parseObject(datasourceDTO.getConfiguration(), Es.class);
        if (es == null) {
            DEException.throwException("Failed to parse datasource configuration");
        }
        if (StringUtils.isNotEmpty(es.getPassword())) {
            es.setPassword(ConfigurationCredentials.MASK);
        }
        if (StringUtils.isNotEmpty(es.getUrl())) {
            es.setUrl(JdbcConfigurationSupport.maskJdbcCredentials(es.getUrl()));
        }
        datasourceDTO.setConfiguration(JdbcConfigurationSupport.serializeOrThrow(es));
    }


    private List<String[]> fetchResultData(String response) throws Exception {
        EsResponse esResponse = new Gson().fromJson(response, EsResponse.class);
        return fetchResultData(esResponse);
    }

    private List<String[]> fetchResultData(EsResponse esResponse) throws Exception {
        List<String[]> list = new LinkedList<>();
        if (esResponse.getError() != null) {
            throw new Exception(esResponse.getError().getReason());
        }
        list.addAll(esResponse.getRows());
        return list;
    }

    private List<TableField> fetchResultField4Sql(String response) throws Exception {
        List<TableField> fieldList = new ArrayList<>();
        EsResponse esResponse = new Gson().fromJson(response, EsResponse.class);
        if (esResponse.getError() != null) {
            throw new Exception(esResponse.getError().getReason());
        }

        for (EsResponse.Column column : esResponse.getColumns()) {
            TableField field = new TableField();
            field.setOriginName(column.getName());
            field.setOriginName(column.getName());
            field.setFieldType(column.getType());
            field.setType(column.getType().toUpperCase());
            field.setFieldType(field.getType());
            int deType = FieldUtils.transType2DeType(field.getType());
            field.setDeExtractType(deType);
            field.setDeType(deType);
            fieldList.add(field);
        }
        return fieldList;
    }

    private List<DatasetTableDTO> fetchTables(String response) throws Exception {
        List<DatasetTableDTO> tables = new ArrayList<>();
        EsResponse esResponse = new Gson().fromJson(response, EsResponse.class);
        if (esResponse.getError() != null) {
            throw new Exception(esResponse.getError().getReason());
        }

        for (String[] row : esResponse.getRows()) {

            DatasetTableDTO tableDesc = new DatasetTableDTO();
            if (row.length == 3 && row[1].contains("TABLE") && row[2].equalsIgnoreCase("INDEX")) {
                tableDesc.setTableName(row[0]);
            }
            if (row.length == 2 && row[1].contains("TABLE")) {
                tableDesc.setTableName(row[0]);
            }
            if (row.length == 4 && row[2].contains("TABLE") && row[3].equalsIgnoreCase("INDEX")) {
                tableDesc.setTableName(row[1]);
            }
            tableDesc.setType("es");
            tables.add(tableDesc);
        }
        return tables;
    }


    private String execQuery(DatasourceRequest datasourceRequest, String sql, String uri) {
        Es es = null;
        if (datasourceRequest.getDatasource() == null) {
            Collection<DatasourceSchemaDTO> datasourceSchemaDTOS = datasourceRequest.getDsList().values();
            es = JsonUtil.parseObject(datasourceSchemaDTOS.stream().findFirst().get().getConfiguration(), Es.class);
        } else {
            es = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), Es.class);
        }

        var config = new HttpClientConfig();
        uri = es.getUri() + uri;
        String url = es.getUrl().endsWith("/") ? es.getUrl() + uri : es.getUrl() + "/" + uri;
        return HttpClientUtil.post(url, queryBody(es, sql, datasourceRequest.getFetchSize(), config), config);
    }

    private String queryBody(Es es, String sql, Integer fetchSize, HttpClientConfig httpClientConfig) {
        if (StringUtils.isNotEmpty(es.getUsername()) && StringUtils.isNotEmpty(es.getPassword())) {
            String auth = es.getUsername() + ":" + es.getPassword();
            byte[] encodedAuth = Base64.encodeBase64(auth.getBytes(StandardCharsets.UTF_8));
            httpClientConfig.addHeader(HttpHeaders.AUTHORIZATION, "Basic " + new String(encodedAuth));
        }
        Request request = new Request();
        request.setQuery(sql);
        request.setFetch_size(fetchSize);
        return new Gson().toJson(request);
    }

    private String execGetQuery(Es es, HttpClientConfig httpClientConfig) {
        if (StringUtils.isNotEmpty(es.getUsername()) && StringUtils.isNotEmpty(es.getPassword())) {
            String auth = es.getUsername() + ":" + es.getPassword();
            byte[] encodedAuth = Base64.encodeBase64(auth.getBytes(StandardCharsets.UTF_8));
            httpClientConfig.addHeader(HttpHeaders.AUTHORIZATION, "Basic " + new String(encodedAuth));
        }
        return HttpClientUtil.get(es.getUrl(), httpClientConfig);
    }


}
