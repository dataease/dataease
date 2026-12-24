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

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Bind DE references before embedding one expression. The query engine resolves functions and types. */
public final class CalcFieldValidator {
    // WITH also occurs in type names. Nested queries are rejected by the expression tree check.
    private static final Set<String> QUERY_KEYWORDS = Set.of("SELECT", "VALUES", "TABLE");
    private static final Pattern REFERENCE_ID = Pattern.compile("(?:params_)?-?[0-9]{1,20}");
    // After binding, references contain only IDs. Keep the scan bounded even on expanded formulas.
    public static final Pattern BOUND_REFERENCE = Pattern.compile("\\[(" + REFERENCE_ID.pattern() + ")]");
    // Quoted text must remain opaque to the later DE field and placeholder expansion.
    private static final Pattern TOKEN = Pattern.compile(
            "\\[([^\\[\\]]+)]|'(?:''|[^'\\[\\]()$\\\\\\p{Cc}])*+'|[A-Za-z_][A-Za-z_0-9]*"
            + "|(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[Ee][+-]?[0-9]+)?"
            + "|\\s+|::|[(),+*/%<>=!|&^~-]");
    private static final Pattern TRAILING_COMMA = Pattern.compile(",\\s*\\)");
    // Reserved schema, table, projection, group and sort aliases from SQLConstants and TableUtils.
    private static final Pattern ARGUMENT = Pattern.compile(
            "(?!(?:S_A_[0-9]+$|F_|T_A_|G_A_|O_AX_|O_AY_|W_A_|DE_CALC_FIELD_PLACEHOLDER_))[A-Z_][A-Z_0-9]*");

    private CalcFieldValidator() {}

    public static void validate(String expression, String adapter, Set<String> fieldIds, Set<String> paramIds) {
        validate(expression, fieldIds, paramIds);
    }

    public static void validate(String expression, Set<String> fieldIds, Set<String> paramIds) {
        validateAndCollectArguments(expression, fieldIds, paramIds);
    }

    /** Unquoted argument names still need to be checked against the compiled dataset projection. */
    public static Set<String> validateAndCollectArguments(String expression, Set<String> fieldIds, Set<String> paramIds) {
        Set<String> names = new HashSet<>();
        try {
            bindAndCollectArguments(expression, ref -> (fieldIds != null && fieldIds.contains(ref))
                    || (paramIds != null && paramIds.contains(ref)) ? ref : null, names);
        } catch (IllegalArgumentException e) {
            DEException.throwException(Translator.get("i18n_sql_invalid"));
        }
        return names;
    }

    public static String bind(String source, Function<String, String> references) {
        // Drafts do not yet have a SQL projection. Recheck every formula when expanding it for a query.
        return bindAndCollectArguments(source, references, new HashSet<>());
    }

    public static String bindAndCollectArguments(String source, Function<String, String> references, Set<String> names) {
        if (source == null || source.isBlank() || source.length() > 2048) throw invalid();
        var bound = new StringBuilder(source.length());
        var shape = new StringBuilder(source.length());
        var matcher = TOKEN.matcher(source);
        int depth = 0;
        int tokens = 0;
        for (int offset = 0; offset < source.length(); offset = matcher.end()) {
            if (!matcher.region(offset, source.length()).lookingAt()) throw invalid();
            String token = matcher.group();
            if (matcher.group(1) != null) {
                // A numbered JDBC placeholder would merge a reference with a following number.
                if (matcher.end() < source.length() && Character.isDigit(source.charAt(matcher.end()))) throw invalid();
                String id = references.apply(matcher.group(1));
                if (id == null || !REFERENCE_ID.matcher(id).matches()) throw invalid();
                bound.append('[').append(id).append(']');
                shape.append('?');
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
        }
        if (depth != 0 || bound.length() > 2048) throw invalid();
        checkStructure(shape.toString(), bound.indexOf("[") >= 0, names);
        return bound.toString();
    }

    // Parse a copy only. Re-serializing the AST can change vendor spelling, literal text and casts.
    private static void checkStructure(String shape, boolean hasReference, Set<String> names) {
        if (TRAILING_COMMA.matcher(shape).find()) throw invalid();
        try {
            if (SqlExpressionGuard.hasDangerousCall(shape)) throw invalid();
            var parser = CCJSqlParserUtil.newParser(SqlExpressionGuard.forScopeParser(shape)).withAllowComplexParsing(true);
            var expression = parser.Expression();
            if (parser.getNextToken().kind != CCJSqlParserConstants.EOF) throw invalid();
            boolean hasCall = checkNode((SimpleNode) parser.getASTRoot(),
                    Collections.newSetFromMap(new IdentityHashMap<>()), names);
            while (expression instanceof Parenthesis group) expression = group.getExpression();
            // A runtime call such as RAND() can supply a value without a DE field reference.
            if (!hasReference && !hasCall && (expression instanceof AndExpression || expression instanceof OrExpression
                    || expression instanceof ComparisonOperator)) throw invalid();
        } catch (ParseException | TokenMgrException | NumberFormatException e) {
            throw invalid();
        }
    }

    // Some dialects use a bare word as a whole argument alongside a value. JSqlParser calls
    // that word a Column. Match the exact argument object, never other uses of its spelling.
    private static void collectArguments(net.sf.jsqlparser.expression.Function call, Set<Column> arguments) {
        var params = call.getParameters();
        if (params == null) return;
        // The node tree can omit the inner call in a single-argument wrapper such as SUM(...).
        for (var param : params) {
            if (param instanceof net.sf.jsqlparser.expression.Function nested) collectArguments(nested, arguments);
        }
        if (call.isDistinct() || call.isAllColumns() || call.isUnique() || call.getOrderByElements() != null
                || params.stream().allMatch(Column.class::isInstance)) return;
        for (var param : params) {
            if (param instanceof Column column && column.getTable() == null) arguments.add(column);
        }
    }

    private static boolean checkNode(SimpleNode node, Set<Column> arguments, Set<String> names) {
        Object value = node.jjtGetValue();
        if (value instanceof Table || value instanceof Select || SqlExpressionGuard.unsafeNode(node)) throw invalid();
        if (value instanceof net.sf.jsqlparser.expression.Function call) collectArguments(call, arguments);
        if (value instanceof Column column) {
            String name = column.getColumnName().toUpperCase(Locale.ROOT);
            if (!arguments.contains(column) || !ARGUMENT.matcher(name).matches()) throw invalid();
            names.add(name);
        }
        boolean hasCall = value instanceof net.sf.jsqlparser.expression.Function || value instanceof TimeKeyExpression;
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            // Visit every sibling even after finding a call.
            hasCall |= checkNode((SimpleNode) node.jjtGetChild(i), arguments, names);
        }
        return hasCall;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("invalid_formula");
    }
}
