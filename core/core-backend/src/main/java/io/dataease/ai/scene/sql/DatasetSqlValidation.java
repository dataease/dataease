package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.dataset.dto.PreviewSqlDTO;
import io.dataease.commons.utils.DeSqlparserUtils;
import io.dataease.commons.utils.SqlparserUtils;
import io.dataease.dataset.manage.DatasetDataManage;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import org.apache.calcite.sql.validate.SqlValidatorException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLDataException;
import java.sql.SQLException;
import java.sql.SQLInvalidAuthorizationSpecException;
import java.sql.SQLTimeoutException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Only the verdict leaves the preview boundary. Never pass rows, parameter values or driver messages to the model. */
final class DatasetSqlValidation {
    static final Set<String> OUTCOMES = Set.of("PREVIEW_PASS", "NO_PREVIEW_ROWS", "MANUAL_VALIDATION_REQUIRED");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern PARAMETER = Pattern.compile(SqlparserUtils.regex);
    private static final Pattern OPTIONAL_PARAMETER = Pattern.compile(DeSqlparserUtils.sqlParamsRegex);

    private DatasetSqlValidation() {}

    static Map<String, Object> preview(DatasetDataManage datasets, Context context, String sql, String variables,
                                       String engine, Map<String, Object> verified, long deadline) {
        var result = new LinkedHashMap<>(verified);
        result.put("status", "MANUAL_VALIDATION_REQUIRED");
        if (!hasBindings(sql, variables)) {
            result.put("reason", "parameters_required");
            return result;
        }
        var request = new PreviewSqlDTO();
        request.setDatasourceId(Long.valueOf(context.resourceId()));
        request.setIsCross(context.isCross());
        request.setSql(Base64.getEncoder().encodeToString(sql.getBytes(StandardCharsets.UTF_8)));
        request.setSqlVariableDetails(variables == null ? "[]" : variables);
        try {
            String status = datasets.previewAssistantSql(request, deadline);
            if (!OUTCOMES.contains(status)) throw AiErrors.error("tool_result_invalid");
            result.put("status", status);
        } catch (DatasetDataManage.UnsafePreviewQuery unsafe) {
            return DatasetSqlProposal.rejected("read_query");
        } catch (Exception failure) {
            String reason = reason(failure, engine);
            String code = switch (reason) {
                case "UNKNOWN_TABLE" -> "table_unchecked";
                case "UNKNOWN_COLUMN" -> "column_unchecked";
                case "AMBIGUOUS_COLUMN" -> "ambiguous";
                case "SYNTAX", "FUNCTION", "TYPE", "DATA", "GROUPING", "VALIDATION" -> "native_syntax";
                default -> null;
            };
            if (code != null) result = new LinkedHashMap<>(DatasetSqlProposal.rejected(code));
            result.put("reason", reason);
        }
        return result;
    }

    // The editor can omit an optional predicate with no default. That would not validate the proposed expression.
    private static boolean hasBindings(String sql, String variables) {
        if (sql.contains("$f2cde[")) return false;
        // Match $[name] only inside optional predicates, just like the editor. '$[0]' can be a JSON path.
        var required = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        var predicates = DatasetSqlProposal.OPTIONAL_PREDICATE.matcher(sql);
        if (predicates.find()) {
            do {
                var parameters = OPTIONAL_PARAMETER.matcher(predicates.group(1));
                if (!parameters.find()) return false;
                do {
                    required.add(parameters.group(1));
                } while (parameters.find());
            } while (predicates.find());
        } else {
            var parameters = PARAMETER.matcher(sql);
            while (parameters.find()) required.add(parameters.group(1));
        }
        if (required.isEmpty()) return true;
        if (variables == null) return false;
        var defaults = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try {
            var details = JSON.readTree(variables);
            if (!details.isArray()) return false;
            for (var detail : details) {
                if (!detail.path("defaultValue").asText("").isEmpty())
                    defaults.add(detail.path("variableName").asText());
            }
        } catch (IOException invalid) {
            return false;
        }
        return defaults.containsAll(required);
    }

    private static String reason(Exception failure, String engine) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof AiErrors.Failure known) throw known;
            if (cause instanceof DEException de) {
                if (de.getCategory() == ErrorCategory.FORBIDDEN || de.getCategory() == ErrorCategory.UNAUTHENTICATED)
                    throw AiErrors.error("forbidden");
                if (de.getCategory() == ErrorCategory.CONFLICT || de.getCategory() == ErrorCategory.NOT_FOUND)
                    throw AiErrors.error("scope_changed");
            }
            if ("calcite".equals(engine) && cause instanceof SqlValidatorException) return "SYNTAX";
            if (!(cause instanceof SQLException jdbc)) continue;
            String state = jdbc.getSQLState() == null ? "" : jdbc.getSQLState();
            boolean mysql = "mysql".equals(engine) || "mariadb".equals(engine);
            if (jdbc instanceof SQLInvalidAuthorizationSpecException || state.startsWith("28") || "42501".equals(state)
                    || mysql && Set.of(1044, 1045, 1142, 1143, 1370).contains(jdbc.getErrorCode()))
                throw AiErrors.error("forbidden");
            if (jdbc instanceof SQLTimeoutException || "HYT00".equals(state) || "HYT01".equals(state)) return "TIMEOUT";
            if (state.startsWith("08")) return "CONNECTION";
            if ("es".equals(engine) && "42000".equals(state)) return "VALIDATION";
            if (mysql && jdbc.getErrorCode() == 1064) return "SYNTAX";
            if ("42803".equals(state) || mysql && Set.of(1055, 1111, 1140).contains(jdbc.getErrorCode())) return "GROUPING";
            if (jdbc instanceof SQLDataException || state.startsWith("22")) return "DATA";
            if ("42883".equals(state) || mysql && Set.of(1305, 1582).contains(jdbc.getErrorCode())) return "FUNCTION";
            if ("42804".equals(state) || "42846".equals(state)) return "TYPE";
        }
        return DatasetSqlPreviewEvidence.classify(failure, engine).name();
    }
}
