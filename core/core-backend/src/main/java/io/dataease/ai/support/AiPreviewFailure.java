package io.dataease.ai.support;

import io.dataease.dataset.manage.DatasetDataManage.PreviewQueryFailure;
import io.dataease.datasource.provider.CalciteProvider.ReadOnlySetupFailure;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.apache.calcite.sql.parser.SqlParseException;
import org.apache.calcite.sql.validate.SqlValidatorException;

import java.sql.*;
import java.util.*;
import java.util.regex.Pattern;

/** Classify the complete driver failure before either editor decides whether a draft can be offered. */
public enum AiPreviewFailure {
    ACCESS_DENIED, SCOPE_CHANGED, AUTHENTICATION, PERMISSION, CONNECTION, TIMEOUT, READ_ONLY_SETUP,
    UNKNOWN_TABLE, UNKNOWN_COLUMN, AMBIGUOUS_COLUMN, SYNTAX, FUNCTION, TYPE, DATA, GROUPING, VALIDATION, FAILED;

    public record Diagnosis(AiPreviewFailure reason, String databaseError) {
        private Diagnosis(AiPreviewFailure reason) { this(reason, null); }
    }

    public static AiPreviewFailure classify(Throwable failure, String dialect) {
        return diagnose(failure, dialect, null).reason();
    }

    public static Diagnosis diagnose(Throwable failure, String dialect, String candidate) {
        // Drivers can attach the actionable exception to either edge, including the cause of a next exception.
        var pending = new ArrayDeque<Throwable>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        pending.add(failure);
        var query = FAILED;
        String message = null;
        String compilerMessage = null;
        var transport = FAILED;
        boolean setup = false;
        while (!pending.isEmpty()) {
            Throwable cause = pending.removeFirst();
            if (!seen.add(cause)) continue;
            if (seen.size() > 64) throw AiErrors.error("tool_result_invalid");
            if (cause.getCause() != null) pending.add(cause.getCause());
            if (cause instanceof PreviewQueryFailure wrapped && wrapped.executionType() != null
                    && (dialect == null || "calcite".equals(dialect) || DatasourceConfiguration.usesDeEngine(dialect)))
                dialect = wrapped.executionType();
            if (cause instanceof DEException de) {
                var category = ErrorResponses.category(de);
                if (category == ErrorCategory.FORBIDDEN || category == ErrorCategory.UNAUTHENTICATED) return new Diagnosis(ACCESS_DENIED);
                if (category == ErrorCategory.CONFLICT || category == ErrorCategory.NOT_FOUND) return new Diagnosis(SCOPE_CHANGED);
                if (category == ErrorCategory.UPSTREAM_TIMEOUT) transport = TIMEOUT;
                // Some plugins retain only the compiler text, without a JDBC cause or SQLState.
                if (query == FAILED && failure instanceof PreviewQueryFailure && de.getCause() == null) {
                    var compiler = COMPILER_ERROR.matcher(Objects.toString(de.getMessage(), ""));
                    if (compiler.matches()) compilerMessage = compiler.group(1);
                }
            }
            if (cause instanceof ReadOnlySetupFailure source) {
                dialect = source.executionType();
                setup = true;
                if (source.acquiringConnection() && transport != TIMEOUT) transport = CONNECTION;
            }
            if (cause instanceof SqlValidatorException || cause instanceof SqlParseException) {
                query = SYNTAX;
                message = cause.getMessage();
            }
            if (!(cause instanceof SQLException jdbc)) continue;
            if (jdbc.getNextException() != null) pending.add(jdbc.getNextException());
            String state = Objects.toString(jdbc.getSQLState(), "");
            int code = jdbc.getErrorCode();
            boolean mysql = "mysql".equalsIgnoreCase(dialect) || "mariadb".equalsIgnoreCase(dialect);
            if (jdbc instanceof SQLInvalidAuthorizationSpecException || state.startsWith("28") || mysql && code == 1045)
                return new Diagnosis(AUTHENTICATION);
            if ("42501".equals(state) || mysql && Set.of(1044, 1142, 1143, 1370).contains(code)) return new Diagnosis(PERMISSION);
            if ("h2".equalsIgnoreCase(dialect) && (code == 90040 || code == 90096)) return new Diagnosis(PERMISSION);
            if (jdbc instanceof SQLTimeoutException || "HYT00".equals(state) || "HYT01".equals(state)) transport = TIMEOUT;
            else if (state.startsWith("08") && transport != TIMEOUT) transport = CONNECTION;
            if (query == FAILED || query == SYNTAX) {
                var specific = queryError(jdbc, state, dialect, mysql);
                if (specific != FAILED) {
                    query = specific;
                    message = jdbc.getMessage();
                }
            }
        }
        if (transport != FAILED) return new Diagnosis(transport);
        if (failure instanceof PreviewQueryFailure wrapped && wrapped.templateFailure()) return new Diagnosis(FAILED);
        if (setup) return new Diagnosis(READ_ONLY_SETUP);
        if (query == FAILED && compilerMessage != null) {
            String detail = description(compilerMessage, candidate);
            return detail == null ? new Diagnosis(FAILED) : new Diagnosis(VALIDATION, detail);
        }
        return new Diagnosis(query, query == DATA ? null : description(message, candidate));
    }

    private static final Pattern COMPILER_ERROR = Pattern.compile(
            "SQL ERROR: .*?\\b(?:Semantic|Parse|Validation)Exception(?: \\[Error \\d+])?:\\s*"
                    + "((?i:invalid|unknown|ambiguous|unresolved) (?:function|column|field|identifier) [\\p{L}_][\\p{L}\\d_]*)");
    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)\\b(select|where|jdbc|password|passwd|token|secret|authorization|bearer|credentials?|values?|input)\\b|[=/@;{}\\\\]");
    private static final Pattern REFERENCE = Pattern.compile(
            "['`\"\\[]([^'`\"\\]]*)['`\"\\]]"
                    + "|(?i:\\b(?:function(?: signature)?|column|field|table|relation|identifier)\\s+)([\\p{L}_][\\p{L}\\d_.]*)");

    private static String description(String message, String candidate) {
        if (message == null || candidate == null || candidate.isBlank()) return null;
        // Driver hints can suggest names outside the draft. Keep only the principal diagnostic.
        String line = message.lines().filter(s -> !s.isBlank() && !s.matches("Found \\d+ problems?")).findFirst().orElse("").strip();
        if (line.length() > 384) return null;
        line = line.split("(?i), did you mean ", 2)[0];
        if (UNSAFE.matcher(line).find()) return null;
        // Only keep numbers in locations, argument counts or identifiers verified against the original draft.
        String text = line.replaceFirst("(?i)^line \\d+:\\d+:?\\s*", "")
                .replaceAll("(?i)\\b\\d{1,2}(?= (?:arguments?|parameters?)\\b)", "");
        var references = REFERENCE.matcher(text);
        String draft = candidate.replaceAll("'[^']*'", " ");
        boolean matched = false;
        while (references.find()) {
            String name = references.group(1) != null ? references.group(1) : references.group(2);
            if (!name.matches("[\\p{L}_][\\p{L}\\d_.]*")
                    || !Pattern.compile("(?iU)\\b" + Pattern.quote(name) + "\\b").matcher(draft).find()) return null;
            matched = true;
        }
        return matched && references.replaceAll("").matches("[\\p{L} .,:()<>]*") ? line : null;
    }

    private static AiPreviewFailure queryError(SQLException jdbc, String state, String dialect, boolean mysql) {
        int code = jdbc.getErrorCode();
        if ("oracle".equals(dialect)) {
            var oracle = switch (code) {
                case 942 -> UNKNOWN_TABLE;
                case 904 -> UNKNOWN_COLUMN;
                case 918 -> AMBIGUOUS_COLUMN;
                case 900, 933, 936 -> SYNTAX;
                default -> FAILED;
            };
            if (oracle != FAILED) return oracle;
        }
        if ("es".equals(dialect) && "42000".equals(state)) return VALIDATION;
        if (mysql && code == 1064) return SYNTAX;
        if (mysql && code == 1054) return UNKNOWN_COLUMN;
        if (mysql && Set.of(1055, 1111, 1140).contains(code)) return GROUPING;
        if (mysql && Set.of(1305, 1582).contains(code)) return FUNCTION;
        if (jdbc instanceof SQLDataException || state.startsWith("22")) return DATA;
        return switch (state) {
            case "42P01", "42S02" -> UNKNOWN_TABLE;
            case "42703", "42S22" -> UNKNOWN_COLUMN;
            case "42702" -> AMBIGUOUS_COLUMN;
            case "42601" -> SYNTAX;
            case "42803" -> GROUPING;
            case "42883" -> FUNCTION;
            case "42804", "42846" -> TYPE;
            default -> jdbc instanceof SQLSyntaxErrorException ? SYNTAX : FAILED;
        };
    }
}
