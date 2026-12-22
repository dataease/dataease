package io.dataease.engine.calc;

import io.dataease.engine.utils.SqlExpressionGuard;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import net.sf.jsqlparser.expression.Parenthesis;
import net.sf.jsqlparser.expression.TimeKeyExpression;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.ComparisonOperator;
import net.sf.jsqlparser.parser.CCJSqlParserConstants;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.ParseException;
import net.sf.jsqlparser.parser.SimpleNode;
import net.sf.jsqlparser.parser.TokenMgrException;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.Select;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bind DE references before embedding one expression. The query engine resolves functions and types. */
public final class CalcFieldValidator {
    // WITH also occurs in type names. Nested queries are rejected by the expression tree check.
    private static final Set<String> QUERY_KEYWORDS = Set.of("SELECT", "VALUES", "TABLE");
    private static final Pattern DORIS_TIME_UNIT = Pattern.compile(
            "(?i)(\\s*\\(\\s*)('?)(YEAR|MONTH|WEEK|DAY|HOUR|MINUTE|SECOND)\\2(?=\\s*,)");
    private static final Pattern REFERENCE_ID = Pattern.compile("(?:params_)?-?[0-9]{1,20}");
    // Quoted text must remain opaque to the later DE field and placeholder expansion.
    private static final Pattern TOKEN = Pattern.compile(
            "\\[([^\\[\\]]+)]|'(?:''|[^'\\[\\]()$\\\\\\p{Cc}])*+'|[A-Za-z_][A-Za-z_0-9]*"
            + "|(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][+-]?[0-9]+)?"
            + "|\\s+|::|[(),+*/%<>=!|&^~-]");
    private static final Pattern TRAILING_COMMA = Pattern.compile(",\\s*\\)");

    private CalcFieldValidator() {}

    private enum Mode { STANDARD, DIRECT_DORIS, AGGREGATION }

    public static void validate(String expression, String adapter, Set<String> fieldIds, Set<String> paramIds) {
        prepare(expression, fieldIds, paramIds, "doris".equalsIgnoreCase(adapter));
    }

    public static void validate(String expression, Set<String> fieldIds, Set<String> paramIds) {
        prepare(expression, fieldIds, paramIds, false);
    }

    public static String prepare(String expression, Set<String> fieldIds, Set<String> paramIds, boolean directDoris) {
        try {
            Mode mode = directDoris ? Mode.DIRECT_DORIS : Mode.STANDARD;
            return bind(expression, ref -> (fieldIds != null && fieldIds.contains(ref))
                    || (paramIds != null && paramIds.contains(ref)) ? ref : null, mode);
        } catch (IllegalArgumentException e) {
            throw DEException.getException(Translator.get(directDoris ? "i18n_ai_invalid_formula" : "i18n_sql_invalid"));
        }
    }

    public static String bind(String source, Function<String, String> references) {
        return bind(source, references, Mode.STANDARD);
    }

    // 字段列表尚无执行方言。只返回引用，不向 SQL 构建入口提供此处的解析结果。
    public static Set<String> referencesForAggregation(String expression, Set<String> fieldIds, Set<String> paramIds) {
        Set<String> fields = new HashSet<>();
        try {
            bind(expression, ref -> {
                if (fieldIds.contains(ref)) fields.add(ref);
                else if (!paramIds.contains(ref)) return null;
                return ref;
            }, Mode.AGGREGATION);
        } catch (IllegalArgumentException e) {
            throw DEException.getException(Translator.get("i18n_sql_invalid"));
        }
        return fields;
    }

    private static Matcher timeUnit(String source, int offset, String token, Mode mode) {
        if (mode == Mode.STANDARD
                || !("TIMESTAMPDIFF".equalsIgnoreCase(token) || "TIMESTAMPDIFF_DORIS".equalsIgnoreCase(token))) {
            return null;
        }
        var unit = DORIS_TIME_UNIT.matcher(source).region(offset, source.length());
        if (unit.lookingAt()) {
            // 聚合识别只需区分裸时间单位与列名，带引号和其他方言的参数仍按原语法解析。
            return mode == Mode.DIRECT_DORIS || unit.group(2).isEmpty() ? unit : null;
        }
        if (mode == Mode.DIRECT_DORIS) throw invalid();
        return null;
    }

    private static String bind(String source, Function<String, String> references, Mode mode) {
        if (source == null || source.isBlank() || source.length() > 2048) throw invalid();
        var bound = new StringBuilder(source.length());
        var shape = new StringBuilder(source.length());
        var matcher = TOKEN.matcher(source);
        boolean checkTimestampDiff = false;
        int depth = 0;
        int tokens = 0;
        for (int offset = 0; offset < source.length();) {
            if (!matcher.region(offset, source.length()).lookingAt()) throw invalid();
            String token = matcher.group();
            int end = matcher.end();
            Matcher unit = timeUnit(source, end, token, mode);
            if (matcher.group(1) != null) {
                // A numbered JDBC placeholder would merge a reference with a following number.
                if (matcher.end() < source.length() && Character.isDigit(source.charAt(matcher.end()))) throw invalid();
                String id = references.apply(matcher.group(1));
                if (id == null || !REFERENCE_ID.matcher(id).matches()) throw invalid();
                bound.append('[').append(id).append(']');
                shape.append('?');
            } else if (unit != null) {
                checkTimestampDiff = true;
                // Consume only the fixed first argument at a function token, never quoted text or expanded SQL.
                if (mode == Mode.DIRECT_DORIS) {
                    bound.append(token, 0, "TIMESTAMPDIFF".length()).append(unit.group(1)).append(unit.group(3));
                } else {
                    bound.append(source, offset, unit.end());
                }
                // The unit is a keyword, not a column. Keep the normal no-raw-column rule for the whole AST.
                shape.append("TIMESTAMPDIFF(?");
                end = unit.end();
                if (++depth > 16) throw invalid();
                tokens += 2;
            } else {
                if (source.startsWith("--", offset) || source.startsWith("/*", offset)
                        || source.startsWith("//", offset) || source.startsWith("*/", offset)) throw invalid();
                if ("(".equals(token) || "CASE".equalsIgnoreCase(token)) depth++;
                if (")".equals(token) || "END".equalsIgnoreCase(token)) depth--;
                if (depth < 0 || depth > 16) throw invalid();
                if (token.contains("DE_CALC_FIELD_PLACEHOLDER_") || token.contains("-DENS-")) throw invalid();
                if (QUERY_KEYWORDS.contains(token.toUpperCase(Locale.ROOT))) throw invalid();
                bound.append(token);
                shape.append(token);
            }
            if (!token.isBlank() && ++tokens > 512) throw invalid();
            offset = end;
        }
        if (depth != 0 || bound.length() > 2048) throw invalid();
        checkStructure(shape.toString(), bound.indexOf("[") >= 0, checkTimestampDiff);
        return bound.toString();
    }

    // Parse a copy only. Re-serializing the AST can change vendor spelling, literal text and casts.
    private static void checkStructure(String shape, boolean hasReference, boolean checkTimestampDiff) {
        if (TRAILING_COMMA.matcher(shape).find()) throw invalid();
        try {
            if (SqlExpressionGuard.hasDangerousCall(shape)) throw invalid();
            var parser = CCJSqlParserUtil.newParser(SqlExpressionGuard.forScopeParser(shape)).withAllowComplexParsing(true);
            var expression = parser.Expression();
            if (parser.getNextToken().kind != CCJSqlParserConstants.EOF) throw invalid();
            boolean hasCall = checkNode((SimpleNode) parser.getASTRoot(), checkTimestampDiff);
            while (expression instanceof Parenthesis group) expression = group.getExpression();
            // A runtime call such as RAND() can supply a value without a DE field reference.
            if (!hasReference && !hasCall && (expression instanceof AndExpression || expression instanceof OrExpression
                    || expression instanceof ComparisonOperator)) throw invalid();
        } catch (ParseException | TokenMgrException | NumberFormatException e) {
            throw invalid();
        }
    }

    private static boolean checkNode(SimpleNode node, boolean checkTimestampDiff) {
        // Only bound references may read values. No raw column, nested query or other data source.
        Object value = node.jjtGetValue();
        if (value instanceof Column || value instanceof Table || value instanceof Select
                || SqlExpressionGuard.unsafeNode(node)) throw invalid();
        boolean hasCall = value instanceof TimeKeyExpression;
        if (value instanceof net.sf.jsqlparser.expression.Function call) {
            if (checkTimestampDiff && "TIMESTAMPDIFF".equalsIgnoreCase(call.getName())
                    && (call.getParameters() == null || call.getParameters().size() != 3
                    || call.getOrderByElements() != null)) throw invalid();
            hasCall = true;
        }
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            // Visit every sibling even after finding a call.
            hasCall |= checkNode((SimpleNode) node.jjtGetChild(i), checkTimestampDiff);
        }
        return hasCall;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("invalid_formula");
    }
}
