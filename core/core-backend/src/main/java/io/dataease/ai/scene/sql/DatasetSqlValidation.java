package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPreviewFailure;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.commons.utils.DeSqlparserUtils;
import io.dataease.commons.utils.SqlparserUtils;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.extensions.datasource.utils.SqlUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the verdict and a checked query diagnostic may leave the preview boundary. */
final class DatasetSqlValidation {
    static final Set<String> OUTCOMES = Set.of("PREVIEW_PASS", "NO_PREVIEW_ROWS");
    static final Set<String> NAMESPACE_FAILURES = Set.of("CONNECTION", "TIMEOUT");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern SYSTEM_VARIABLE = Pattern.compile(DeSqlparserUtils.sysVariableRegex);
    private static final Pattern PARAMETER = Pattern.compile(SqlparserUtils.regex);
    private static final Pattern OPTIONAL_PARAMETER = Pattern.compile(DeSqlparserUtils.sqlParamsRegex);

    private DatasetSqlValidation() {}

    static String previewReason(JsonNode result) {
        return OUTCOMES.contains(result.path("status").asText()) && "parameters_skipped".equals(result.path("reason").asText())
                ? "parameters_skipped" : null;
    }

    static Map<String, Object> preview(DatasetDataManage datasets, Context context, String sql, String variables,
                                       Map<String, String> systemVariableIds, String engine, String sourceType,
                                       DatasetSqlProposal candidate, long deadline) {
        var previewSql = bindVariableNames(SqlUtil.removeSqlComments(sql), systemVariableIds);
        if (previewSql == null) return DatasetSqlProposal.rejected("parameters_invalid");
        var details = previewVariables(previewSql, variables);
        if (details == null) return DatasetSqlProposal.rejected("parameters_invalid");
        var result = new LinkedHashMap<>(candidate.evidence());
        var scoped = candidate.scopedPreview();
        var request = new PreviewSqlDTO();
        request.setDatasourceId(Long.valueOf(context.resourceId()));
        request.setIsCross(context.isCross());
        request.setSql(Base64.getEncoder().encodeToString(previewSql.getBytes(StandardCharsets.UTF_8)));
        request.setSqlVariableDetails(details);
        try {
            var preview = scoped == null ? datasets.previewAssistantSql(request, deadline)
                    : datasets.previewAssistantSql(request, deadline, scoped);
            if ("PREVIEW_UNAVAILABLE".equals(preview.status()))
                return Map.of("status", "INVALID", "code", "preview_failed", "reason", "PREVIEW_UNAVAILABLE",
                        "message", AiPromptResources.section("tools/dataset-sql.md", "preview.unavailable"));
            if (!OUTCOMES.contains(preview.status())) throw AiErrors.error("tool_result_invalid");
            result.put("status", preview.status());
            if (preview.parametersSkipped()) result.put("reason", "parameters_skipped");
        } catch (AiErrors.Failure failure) {
            throw failure;
        } catch (DatasetDataManage.UnsafePreviewQuery unsafe) {
            return DatasetSqlProposal.rejected("read_query");
        } catch (Exception failure) {
            var diagnosis = AiPreviewFailure.diagnose(failure, engine, context.isCross());
            var reason = diagnosis.reason();
            // A plugin can reuse SQL Server syntax without sharing its driver's error codes.
            String executionType = failure instanceof DatasetDataManage.PreviewQueryFailure preview && preview.executionType() != null
                    ? preview.executionType() : sourceType;
            boolean invalidOrder = reason == AiPreviewFailure.VALIDATION && !context.isCross()
                    && "sqlServer".equals(executionType) && sqlServerOrderError(failure, new HashSet<>());
            if (invalidOrder) reason = AiPreviewFailure.SYNTAX;
            String code = switch (reason) {
                case ACCESS_DENIED, AUTHENTICATION, PERMISSION -> throw AiErrors.error("forbidden");
                case SCOPE_CHANGED -> throw AiErrors.error("scope_changed");
                case UNKNOWN_TABLE -> "table_unchecked";
                case UNKNOWN_COLUMN -> "column_unchecked";
                case AMBIGUOUS_COLUMN -> "ambiguous";
                case SYNTAX, FUNCTION, TYPE, DATA, GROUPING, VALIDATION -> "native_syntax";
                case FAILED, CONNECTION, TIMEOUT, READ_ONLY_SETUP -> "preview_failed";
            };
            result = new LinkedHashMap<>(DatasetSqlProposal.rejected(code));
            if (diagnosis.databaseError() != null) result.put("databaseError", diagnosis.databaseError());
            if (context.isCross() && failure instanceof DatasetDataManage.PreviewQueryFailure
                    && (!"preview_failed".equals(code) || reason == AiPreviewFailure.FAILED))
                result.put("message", result.get("message") + "\n" + AiPromptResources.section("tools/dataset-sql.md", "cross.execution"));
            if (invalidOrder) result.put("message", AiPromptResources.section("tools/dataset-sql.md", "propose_sql.sqlserver_order_by"));
            result.put("reason", reason.name());
            if (reason == AiPreviewFailure.READ_ONLY_SETUP) return result;
        }
        if (scoped != null && scoped.unconfirmedTable() != null) {
            var rejection = candidate.wrongNamespace(scoped.unconfirmedTable());
            if (result.get("reason") instanceof String reason && NAMESPACE_FAILURES.contains(reason))
                rejection.put("reason", reason);
            return rejection;
        }
        if (OUTCOMES.contains(result.get("status"))) result.put("referencesVerified", true);
        return result;
    }

    // Only inspect unclassified proposal errors after the shared classifier has bounded the exception chain.
    private static boolean sqlServerOrderError(Throwable failure, Set<Throwable> seen) {
        if (failure == null || !seen.add(failure)) return false;
        if (failure instanceof DatasetDataManage.PreviewQueryFailure preview && preview.templateFailure()) return false;
        if (failure instanceof SQLException jdbc
                && (jdbc.getErrorCode() == 1033 || sqlServerOrderError(jdbc.getNextException(), seen))) return true;
        return sqlServerOrderError(failure.getCause(), seen);
    }

    // Match AddSql.parseVariable before the binder looks up defaults case-insensitively.
    private static String previewVariables(String sql, String variables) {
        var names = new LinkedHashSet<String>();
        var predicates = DatasetSqlProposal.OPTIONAL_PREDICATE.matcher(sql);
        var legacy = PARAMETER.matcher(sql);
        if (predicates.find()) {
            if (legacy.find()) return null;
            do {
                var predicate = predicates.group(1);
                var optional = OPTIONAL_PARAMETER.matcher(predicate);
                boolean hasParameter = SYSTEM_VARIABLE.matcher(predicate).find();
                while (optional.find()) {
                    names.add(optional.group(1));
                    hasParameter = true;
                }
                if (!hasParameter) return null;
            } while (predicates.find());
            // In optional mode the editor only binds system variables inside a block.
            if (SYSTEM_VARIABLE.matcher(predicates.replaceAll("")).find()) return null;
        } else {
            while (legacy.find()) names.add(legacy.group(1));
        }
        if (names.stream().anyMatch(String::isBlank)) return null;
        if (names.isEmpty() || variables == null) return "[]";
        try {
            var configured = JSON.readTree(variables);
            if (!configured.isArray()) return null;
            var byName = new LinkedHashMap<String, JsonNode>();
            for (var item : configured) byName.put(item.path("variableName").asText(), item);
            var details = JSON.createArrayNode();
            for (var name : names) {
                if (byName.containsKey(name)) details.add(byName.get(name));
                else details.addObject().put("variableName", name);
            }
            return details.toString();
        } catch (IOException invalid) {
            return null;
        }
    }

    // Only the preview uses system IDs. Keep the editor's names and placeholders in the suggestion.
    private static String bindVariableNames(String sql, Map<String, String> ids) {
        if (!sql.contains("$f2cde[")) return sql;
        var system = SYSTEM_VARIABLE.matcher(sql);
        var preview = new StringBuilder();
        while (system.find()) {
            String name = system.group(1);
            String id = ids.getOrDefault(name, name);
            if (!SqlparserUtils.isSystemVariableId(id)) return null;
            system.appendReplacement(preview, Matcher.quoteReplacement("$f2cde[" + id + "]"));
        }
        return system.appendTail(preview).toString();
    }
}
