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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Only the verdict and a checked query diagnostic may leave the preview boundary. */
final class DatasetSqlValidation {
    static final Set<String> OUTCOMES = Set.of("PREVIEW_PASS", "NO_PREVIEW_ROWS", "MANUAL_VALIDATION_REQUIRED");
    static final Set<String> NAMESPACE_FAILURES = Set.of("CONNECTION", "TIMEOUT");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern PARAMETER = Pattern.compile(SqlparserUtils.regex);
    private static final Pattern OPTIONAL_PARAMETER = Pattern.compile(DeSqlparserUtils.sqlParamsRegex);

    private DatasetSqlValidation() {}

    static String manualReason(JsonNode result) {
        if (!"MANUAL_VALIDATION_REQUIRED".equals(result.path("status").asText())) return null;
        return switch (result.path("reason").asText()) {
            case "parameters_required", "TIMEOUT", "CONNECTION" -> result.path("reason").asText();
            default -> null;
        };
    }

    static Map<String, Object> preview(DatasetDataManage datasets, Context context, String sql, String variables,
                                       String engine, String sourceType, DatasetSqlProposal candidate, long deadline) {
        var result = new LinkedHashMap<>(candidate.evidence());
        result.put("status", "MANUAL_VALIDATION_REQUIRED");
        boolean missing = !hasBindings(sql, variables);
        if (missing) result.put("reason", "parameters_required");
        var scoped = candidate.scopedPreview(missing);
        if (missing && scoped == null) {
            result.put("referencesVerified", true);
            return result;
        }
        var request = new PreviewSqlDTO();
        request.setDatasourceId(Long.valueOf(context.resourceId()));
        request.setIsCross(context.isCross());
        request.setSql(Base64.getEncoder().encodeToString(sql.getBytes(StandardCharsets.UTF_8)));
        request.setSqlVariableDetails(variables == null ? "[]" : variables);
        try {
            String status = scoped == null ? datasets.previewAssistantSql(request, deadline)
                    : datasets.previewAssistantSql(request, deadline, scoped);
            if (status == null || !OUTCOMES.contains(status)) throw AiErrors.error("tool_result_invalid");
            // A provider can decline Calcite preview. Keep successful plugin previews and runtime parameters.
            if (context.isCross() && "MANUAL_VALIDATION_REQUIRED".equals(status) && !missing)
                return Map.of("status", "INVALID", "code", "preview_failed",
                        "message", AiPromptResources.section("tools/dataset-sql.md", "cross.unavailable"));
            result.put("status", status);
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
                case FAILED -> "preview_failed";
                case CONNECTION, TIMEOUT, READ_ONLY_SETUP -> null;
            };
            if (code != null) {
                result = new LinkedHashMap<>(DatasetSqlProposal.rejected(code));
                if (diagnosis.databaseError() != null) result.put("databaseError", diagnosis.databaseError());
            }
            if (context.isCross() && code != null && failure instanceof DatasetDataManage.PreviewQueryFailure)
                result.put("message", result.get("message") + "\n" + AiPromptResources.section("tools/dataset-sql.md", "cross.execution"));
            if (invalidOrder) result.put("message", AiPromptResources.section("tools/dataset-sql.md", "propose_sql.sqlserver_order_by"));
            if (reason != AiPreviewFailure.READ_ONLY_SETUP) result.put("reason", reason.name());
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

    // The editor can omit an optional predicate with no default. That would not validate the proposed expression.
    private static boolean hasBindings(String sql, String variables) {
        if (sql.contains("$f2cde[")) return false;
        // Match $[name] only inside optional predicates, just like the editor. '$[0]' can be a JSON path.
        var required = new TreeSet<String>();
        var predicates = DatasetSqlProposal.OPTIONAL_PREDICATE.matcher(sql);
        var parameters = PARAMETER.matcher(sql);
        if (predicates.find()) {
            if (parameters.find()) return false; // The editor binds only the optional syntax in this mode.
            do {
                var optional = OPTIONAL_PARAMETER.matcher(predicates.group(1));
                if (!optional.find()) return false;
                do {
                    required.add(optional.group(1));
                } while (optional.find());
            } while (predicates.find());
        } else {
            while (parameters.find()) required.add(parameters.group(1));
        }
        if (required.isEmpty()) return true;
        if (variables == null) return false;
        try {
            var details = JSON.readTree(variables);
            if (!details.isArray()) return false;
            // AddSql keeps exact names on apply. The SQL binder takes the first case-insensitive match.
            // Only an unambiguous default with the original spelling survives both steps.
            var bindings = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
            for (var detail : details) {
                String name = detail.path("variableName").asText("");
                boolean usable = !bindings.containsKey(name) && !detail.path("defaultValue").asText("").isEmpty();
                bindings.put(name, usable ? name : null);
            }
            return required.stream().allMatch(name -> name.equals(bindings.get(name)));
        } catch (IOException invalid) {
            return false;
        }
    }
}
