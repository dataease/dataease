package io.dataease.ai.tool.datasource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.api.dataset.dto.SqlOutputFields.Column;
import io.dataease.api.dataset.dto.SqlOutputFields.Evidence;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.utils.SqlUtil;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class SqlOutputFieldProof {
    private static final String PURPOSE = "dataset-sql-output-fields";
    private static final long LIFETIME = Duration.ofMinutes(30).toMillis();
    private final AiAccess access;
    private final AiSecrets secrets;
    private final AiDatasourceTools metadata;
    private final AiQueryDialect dialects;
    private final ObjectMapper json;

    public SqlOutputFieldProof(AiAccess access, AiSecrets secrets, AiDatasourceTools metadata, AiQueryDialect dialects,
                               ObjectMapper json) {
        this.access = access;
        this.secrets = secrets;
        this.metadata = metadata;
        this.dialects = dialects;
        this.json = json;
    }

    public record Scope(String fingerprint) {}

    /** Optional AI proof preparation. A failure here must not block normal field editing. */
    public Scope capture(DatasetTableDTO node) {
        if (node.getId() == null || node.getDatasourceId() == null || node.getIsCross() == null
                || !isReadQuery(node.getInfo())) return null;
        try {
            var source = metadata.resolve(node.getDatasourceId().toString());
            return scope(node, node.getIsCross(), source.type(), source.revision());
        } catch (DEException | DataAccessException unavailable) {
            return null;
        }
    }

    public Evidence issue(DatasetTableDTO node, Scope beforeLookup, List<DatasetTableFieldDTO> fields) {
        if (beforeLookup == null || fields == null || fields.isEmpty() || fields.size() > 256
                || !beforeLookup.equals(capture(node))) return null;
        var columns = fields.stream()
                .map(field -> new Column(field.getOriginName(), field.getType(), field.getDeExtractType()))
                .toList();
        if (!validColumns(columns)) return null;
        try {
            return new Evidence(columns, secrets.sign(PURPOSE,
                    Map.of("scope", beforeLookup.fingerprint(), "columns", fingerprint(columns)), LIFETIME));
        } catch (AiErrors.Failure unavailable) {
            return null;
        }
    }

    public Map<String, Column> verify(DatasetTableDTO node, boolean cross, AiDatasourceTools.Datasource source,
                                      Evidence evidence) {
        if (evidence == null || !validColumns(evidence.columns())) throw AiErrors.error("calc_sql_manual");
        Map<String, Object> signed;
        try {
            signed = secrets.verify(evidence.token(), PURPOSE);
        } catch (AiErrors.Failure invalid) {
            throw AiErrors.error("calc_sql_manual");
        }
        var expected = scope(node, cross, source.type(), source.revision());
        if (!expected.fingerprint().equals(signed.get("scope"))
                || !fingerprint(evidence.columns()).equals(signed.get("columns"))) throw AiErrors.error("calc_sql_manual");
        var columns = new HashMap<String, Column>();
        evidence.columns().forEach(column -> columns.put(column.name(), column));
        return columns;
    }

    private Scope scope(DatasetTableDTO node, boolean cross, String sourceType, String revision) {
        String actor = AiAccess.binding(access.capture());
        var execution = dialects.execution(sourceType, cross);
        return new Scope(fingerprint(Arrays.asList(actor, node.getId(), node.getDatasourceId(), revision, cross,
                execution.engineRevision(), node.getInfo(), node.getSqlVariableDetails())));
    }

    private boolean isReadQuery(String info) {
        if (info == null) return false;
        try {
            var table = json.readTree(info);
            return table != null && table.path("sql").isTextual()
                    && SqlUtil.isSingleReadQuery(new String(Base64.getDecoder().decode(table.path("sql").asText()), StandardCharsets.UTF_8));
        } catch (JsonProcessingException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean validColumns(List<Column> columns) {
        return columns != null && !columns.isEmpty() && columns.size() <= 256
                && columns.stream().allMatch(column -> column != null && column.name() != null
                        && !column.name().isBlank() && column.name().length() <= 128
                        && (column.type() == null || column.type().length() <= 128))
                && columns.stream().map(Column::name).distinct().count() == columns.size();
    }

    private String fingerprint(List<?> values) {
        try {
            return AiPromptFingerprint.of(new Prompt(json.writeValueAsString(values)));
        } catch (JsonProcessingException invalid) {
            throw AiErrors.error("calc_sql_manual");
        }
    }
}
