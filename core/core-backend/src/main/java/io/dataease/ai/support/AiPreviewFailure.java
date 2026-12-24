package io.dataease.ai.support;

import io.dataease.constant.SQLConstants;
import io.dataease.dataset.manage.DatasetDataManage.PreviewQueryFailure;
import io.dataease.datasource.provider.CalciteProvider.ReadOnlySetupFailure;
import io.dataease.datasource.provider.CalciteProvider.StatementSetupFailure;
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
import java.util.regex.Pattern;

/** Classify the complete driver failure before either editor decides whether a draft can be offered. */
public enum AiPreviewFailure {
    ACCESS_DENIED, SCOPE_CHANGED, AUTHENTICATION, PERMISSION, CONNECTION, TIMEOUT, READ_ONLY_SETUP,
    UNKNOWN_TABLE, UNKNOWN_COLUMN, AMBIGUOUS_COLUMN, SYNTAX, FUNCTION, TYPE, DATA, GROUPING, VALIDATION, FAILED;

    public record Diagnosis(AiPreviewFailure reason, String databaseError) {
        private Diagnosis(AiPreviewFailure reason) { this(reason, null); }
    }

    public static AiPreviewFailure classify(Throwable failure, String dialect) {
        return diagnose(failure, dialect).reason();
    }

    public static Diagnosis diagnose(Throwable failure, String dialect) {
        return diagnose(failure, dialect, "calcite".equalsIgnoreCase(dialect));
    }

    public static Diagnosis diagnose(Throwable failure, String dialect, boolean cross) {
        // Drivers can attach the actionable exception to either edge, including the cause of a next exception.
        var pending = new ArrayDeque<Throwable>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        pending.add(failure);
        var query = FAILED;
        var messages = new LinkedHashSet<String>();
        boolean queryFailure = false;
        var transport = FAILED;
        boolean readOnlySetup = false;
        boolean statementSetup = false;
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
                if (failure instanceof PreviewQueryFailure && de.getCause() == null
                        && de.getCategory() == null && de.getMessageKey() == null) {
                    queryFailure = true;
                    messages.add(de.getMessage());
                }
            }
            if (cause instanceof ReadOnlySetupFailure source) {
                dialect = source.executionType();
                readOnlySetup = true;
                if (source.acquiringConnection() && transport != TIMEOUT) transport = CONNECTION;
            }
            if (cause instanceof StatementSetupFailure) statementSetup = true;
            if (cause instanceof SocketTimeoutException || cause instanceof org.apache.http.conn.ConnectTimeoutException) transport = TIMEOUT;
            if (transport != TIMEOUT && (cause instanceof ConnectException || cause instanceof SQLTransientConnectionException
                    || cause instanceof SQLNonTransientConnectionException || cause instanceof SQLRecoverableException))
                transport = CONNECTION;
            if (cause instanceof SqlValidatorException || cause instanceof SqlParseException) {
                query = SYNTAX;
                messages.add(cause.getMessage());
            }
            if (!(cause instanceof SQLException jdbc)) continue;
            queryFailure = true;
            if (jdbc.getNextException() != null) pending.add(jdbc.getNextException());
            String state = Objects.toString(jdbc.getSQLState(), "");
            int code = jdbc.getErrorCode();
            if (!wrapsDiagnostic(jdbc)) messages.add(jdbc.getMessage());
            boolean mysql = "mysql".equalsIgnoreCase(dialect) || "mariadb".equalsIgnoreCase(dialect);
            if (jdbc instanceof SQLInvalidAuthorizationSpecException || state.startsWith("28") || mysql && code == 1045)
                return new Diagnosis(AUTHENTICATION);
            if ("42501".equals(state) || mysql && Set.of(1044, 1142, 1143, 1370).contains(code)) return new Diagnosis(PERMISSION);
            if ("h2".equalsIgnoreCase(dialect) && (code == 90040 || code == 90096)) return new Diagnosis(PERMISSION);
            if (jdbc instanceof SQLTimeoutException || "HYT00".equals(state) || "HYT01".equals(state)) transport = TIMEOUT;
            else if (state.startsWith("08") && transport != TIMEOUT) transport = CONNECTION;
            if (query == FAILED || query == SYNTAX) {
                var specific = queryError(jdbc, state, dialect, mysql);
                if (specific != FAILED) query = specific;
            }
        }
        if (transport != FAILED) return new Diagnosis(transport);
        if (statementSetup || failure instanceof PreviewQueryFailure wrapped && wrapped.templateFailure()) return new Diagnosis(FAILED);
        if (readOnlySetup) {
            if (messages.stream().filter(Objects::nonNull).anyMatch(DENIAL.asPredicate())) return new Diagnosis(PERMISSION);
            return new Diagnosis(READ_ONLY_SETUP);
        }
        // A message-only denial cannot establish a platform permission or a defect in the SQL.
        messages.remove(null);
        if (query == FAILED && messages.stream().anyMatch(DENIAL.asPredicate())) return new Diagnosis(FAILED);
        // The engine can reject a query with a vendor-specific code we have never seen.
        if (query == FAILED && queryFailure) query = VALIDATION;
        return new Diagnosis(query, description(messages, cross));
    }

    private static final Pattern SCHEMA_ALIAS = Pattern.compile("(?i)\\b" + SQLConstants.SCHEMA.formatted("\\d+") + "\\b");
    private static final Pattern DENIAL = Pattern.compile("(?i)permission denied|access denied|lacks privileges");
    private static final Pattern INTERNAL = Pattern.compile(
            "(?i)jdbc:|://|password|passwd|secret|authorization|bearer|credential|private[ _-]?key"
                    + "|(?:token|api[ _-]?key|host|port|username|\\b(?:user|uid|pwd))[\"']?\\s*[:=]"
                    + "|\\bselect(?:\\s+|$)|\\b(?:sql|query)\\s*[:=]\\s*(?:with\\s+|$)|^SQL statement:"
                    + "|\\bat\\s+[\\w.$/]+\\(|^(?:caused by|suppressed):|^stack\\s*trace\\b");

    // A JDBC wrapper can echo generated SQL. Its cause, unlike its next exception, supersedes that text.
    private static boolean wrapsDiagnostic(SQLException jdbc) {
        Throwable cause = jdbc.getCause();
        for (int depth = 0; cause != null && depth < 64; depth++, cause = cause.getCause()) {
            if ((cause instanceof SQLException || cause instanceof SqlValidatorException || cause instanceof SqlParseException)
                    && cause.getMessage() != null && !cause.getMessage().isBlank()) return true;
        }
        return false;
    }

    private static String description(Set<String> messages, boolean cross) {
        // Keep related diagnostics in driver order. Once driver context starts, discard the rest of that message.
        var result = new StringBuilder();
        for (String message : messages) {
            var lines = message.split("(?i);\\s*SQL statement:|\\. VALUE:", 2)[0].lines().iterator();
            while (lines.hasNext()) {
                String line = lines.next().strip();
                if (line.isEmpty() || line.matches("Found \\d+ problems?")) continue;
                if (INTERNAL.matcher(line).find() || DENIAL.matcher(line).find()) break;
                if (!result.isEmpty()) result.append('\n');
                result.append(cross ? SCHEMA_ALIAS.matcher(line).replaceAll("<schema>") : line);
                if (result.length() > 512) return result.substring(0, 512) + "…";
            }
        }
        return result.isEmpty() ? null : result.toString();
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
