package io.dataease.ai.support;

import io.dataease.dataset.manage.DatasetDataManage.PreviewQueryFailure;
import io.dataease.datasource.provider.CalciteProvider.ReadOnlySetupFailure;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.apache.calcite.sql.parser.SqlParseException;
import org.apache.calcite.sql.validate.SqlValidatorException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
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
        boolean queryFailure = false;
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
                // A plugin may expose only the provider's message, without a JDBC cause or SQLState.
                if (failure instanceof PreviewQueryFailure && de.getCause() == null && de.getMessageKey() == null) {
                    queryFailure = true;
                    message = de.getMessage();
                }
            }
            if (cause instanceof ReadOnlySetupFailure source) {
                dialect = source.executionType();
                setup = true;
                if (source.acquiringConnection() && transport != TIMEOUT) transport = CONNECTION;
            }
            if (cause instanceof SocketTimeoutException) transport = TIMEOUT;
            if (transport != TIMEOUT && (cause instanceof ConnectException || cause instanceof SQLTransientConnectionException
                    || cause instanceof SQLNonTransientConnectionException || cause instanceof SQLRecoverableException))
                transport = CONNECTION;
            if (cause instanceof SqlValidatorException || cause instanceof SqlParseException) {
                query = SYNTAX;
                message = cause.getMessage();
            }
            if (!(cause instanceof SQLException jdbc)) continue;
            queryFailure = true;
            if (query == FAILED && jdbc.getMessage() != null) message = jdbc.getMessage();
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
        // A message-only denial cannot establish a platform permission or a defect in the SQL.
        if (query == FAILED && message != null && DENIAL.matcher(message).find()) return new Diagnosis(FAILED);
        // The engine can reject a query with a vendor-specific code we have never seen.
        if (query == FAILED && queryFailure) query = VALIDATION;
        // Conversion errors can contain the original value without any delimiters.
        return new Diagnosis(query, query == DATA ? null : description(message, candidate));
    }

    private static final Pattern DENIAL = Pattern.compile("(?i)permission denied|access denied|lacks privileges");
    private static final Pattern PRIVATE = Pattern.compile(
            "(?i)jdbc:|://|password|passwd|token\\s*[:=]|secret|authorization|bearer|credential|[{}@]|\\b(?:select|where)\\s+"
                    + "|\\b(?:input|value|argument)\\s*[:=]");
    private static final Pattern REFERENCE = Pattern.compile(
            "('[^']*'|\"[^\"]*\"|`[^`]*`|\\[[^\\]]*])"
                    + "|(?i:\\b(?:column|field|table|relation|identifier|(?:invalid|unknown|unresolved) function)\\s+)([\\p{L}_][\\p{L}\\d_.]*)");

    private static String description(String message, String candidate) {
        if (message == null || candidate == null || candidate.isBlank()) return null;
        // Keep the primary diagnostic. Drivers often append the executed SQL, values or a stack trace.
        String line = message.lines().map(String::strip).filter(s -> !s.isEmpty() && !s.matches("Found \\d+ problems?"))
                .findFirst().orElse("").split("(?i);\\s*SQL statement:|\\. VALUE:|, did you mean ", 2)[0].strip();
        if (line.isBlank() || line.matches("[\\w.-]+") || PRIVATE.matcher(line).find() || DENIAL.matcher(line).find()) return null;
        String draft = candidate.replaceAll("'[^']*'\\s*", "");
        // Mask values and unverified names without discarding the surrounding explanation.
        String safe = REFERENCE.matcher(line).replaceAll(match -> {
            String name = match.group(1) == null ? match.group(2) : match.group(1).substring(1, match.group(1).length() - 1);
            if (name.length() == 1 && !Character.isLetterOrDigit(name.charAt(0))) return Matcher.quoteReplacement(match.group());
            boolean known = Pattern.compile("(?iU)(?<!\\w)" + Pattern.quote(name) + "(?!\\w)").matcher(draft).find();
            return known ? Matcher.quoteReplacement(match.group()) : "[…]";
        });
        safe = safe.replaceAll("(?i)\\b(invalid (?:input|argument|value))\\s+[\\w.-]+", "$1 […]");
        return safe.length() > 512 ? safe.substring(0, 512) + "…" : safe;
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
