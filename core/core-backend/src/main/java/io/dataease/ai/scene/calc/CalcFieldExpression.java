package io.dataease.ai.scene.calc;

import io.dataease.engine.calc.CalcFieldValidator;

import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Binds a single scalar expression and tracks which calls may run in an automatic preview. */
public final class CalcFieldExpression {
    private static final Set<String> QUERY_KEYWORDS = Set.of("SELECT", "WITH", "VALUES", "TABLE");
    private static final Set<String> EXTRACT_UNITS = Set.of("YEAR", "QUARTER", "MONTH", "WEEK", "DAY", "HOUR",
            "MINUTE", "SECOND", "EPOCH", "DOW", "DOY", "ISOYEAR", "ISODOW");
    private static final Set<String> DECIMAL_TYPES = Set.of("DECIMAL", "DEC", "NUMERIC", "NUMBER");
    private static final Set<String> SIZED_TYPES = Set.of("CHAR", "VARCHAR", "VARCHAR2", "NCHAR", "NVARCHAR", "TIME", "TIMESTAMP");
    private static final Pattern CAST_SIZE = Pattern.compile("\\(\\s*([0-9]{1,4})\\s*(?:,\\s*([0-9]{1,4})\\s*)?\\)");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    // Field expansion and aggregate detection also scan quoted text; replacement strings interpret $ and \.
    // Double the quote inside a literal, which works in both MySQL and Calcite.
    private static final Pattern TEXT_LITERAL = Pattern.compile("'(?:''|[^'\\[\\]()$\\\\\\p{Cc}])*+'");
    private static final Set<String> AGGREGATES = Set.of("SUM", "AVG", "MIN", "MAX", "COUNT");
    private final String source;
    private final Function<String, String> references;
    private final Set<String> forbiddenFunctions;
    private int position;
    private int tokens;
    private boolean needsManualValidation;

    record Binding(String sql, boolean needsManualValidation) {}

    private CalcFieldExpression(String source, Function<String, String> references,
                                Set<String> forbiddenFunctions) {
        this.source = source;
        this.references = references;
        this.forbiddenFunctions = forbiddenFunctions;
    }

    public static String bind(String source, String adapter, Function<String, String> references) {
        var binding = bindFormula(source, references);
        if (binding.needsManualValidation()) throw new IllegalArgumentException("unsupported_formula_function");
        return binding.sql();
    }

    /**
     * 宽松绑定：保留结构封禁（子查询/关键字/注释/分号等），
     * 允许任意函数名（仅拒绝 forbiddenFunctions 中的函数），
     * 并支持受限的比较表达式：CASE WHEN ... THEN ... END 与 IF(条件, 值1, 值2)。
     */
    public static String bindLenient(String source, String adapter, Function<String, String> references,
                                     Set<String> forbiddenFunctions) {
        return bind(source, references, forbiddenFunctions).sql();
    }

    static Binding bindFormula(String source, Function<String, String> references) {
        return bind(source, references, null);
    }

    private static Binding bind(String source, Function<String, String> references,
                                Set<String> forbiddenFunctions) {
        if (source == null || source.isBlank() || source.length() > 2048) throw invalid();
        var parser = new CalcFieldExpression(source, references, forbiddenFunctions);
        String result = parser.expression(0);
        if (parser.peek() != 0 || parser.position != source.length()) throw invalid();
        return new Binding(result, parser.needsManualValidation);
    }

    private String expression(int depth) {
        String value = product(depth);
        while (peek() == '+' || peek() == '-') {
            char op = source.charAt(position++);
            value += " " + op + " " + product(depth);
        }
        return value;
    }

    private String product(int depth) {
        String value = atom(depth);
        while (peek() == '*' || peek() == '/' || peek() == '%') {
            char op = source.charAt(position++);
            value += " " + op + " " + atom(depth);
        }
        return value;
    }

    private String caseExpression(int depth) {
        StringBuilder result = new StringBuilder("CASE");
        requireWord("WHEN");
        while (true) {
            String condition = condition(depth + 1);
            requireWord("THEN");
            String value = expression(depth + 1);
            result.append(" WHEN ").append(condition).append(" THEN ").append(value);
            if (!tryWord("WHEN")) {
                break;
            }
        }
        if (tryWord("ELSE")) {
            result.append(" ELSE ").append(expression(depth + 1));
        }
        requireWord("END");
        result.append(" END");
        return result.toString();
    }

    private String condition(int depth) {
        String value = conditionAnd(depth);
        while (tryWord("OR")) {
            value += " OR " + conditionAnd(depth);
        }
        return value;
    }

    private String conditionAnd(int depth) {
        String value = comparison(depth);
        while (tryWord("AND")) {
            value += " AND " + comparison(depth);
        }
        return value;
    }

    private String comparison(int depth) {
        String value = expression(depth);
        String op = comparisonOperator();
        if (op == null) {
            return value;
        }
        return value + " " + op + " " + expression(depth);
    }

    private String comparisonOperator() {
        char c = peek();
        if (c == '=') {
            position++;
            return "=";
        }
        if (c == '>') {
            position++;
            if (peek() == '=') {
                position++;
                return ">=";
            }
            return ">";
        }
        if (c == '<') {
            position++;
            if (peek() == '=') {
                position++;
                return "<=";
            }
            if (peek() == '>') {
                position++;
                return "<>";
            }
            return "<";
        }
        if (c == '!') {
            position++;
            if (peek() == '=') {
                position++;
                return "!=";
            }
            throw invalid();
        }
        return null;
    }

    private boolean tryWord(String word) {
        peek();
        if (source.regionMatches(true, position, word, 0, word.length())) {
            int end = position + word.length();
            if (end >= source.length() || !(Character.isLetterOrDigit(source.charAt(end)) || source.charAt(end) == '_')) {
                position = end;
                return true;
            }
        }
        return false;
    }

    private String atom(int depth) {
        if (depth > 16 || ++tokens > 128) throw invalid();
        char next = peek();
        if (next == '+' || next == '-') {
            position++;
            return "(" + next + atom(depth + 1) + ")";
        }
        if (next == '(') {
            position++;
            String nested = expression(depth + 1);
            require(')');
            return "(" + nested + ")";
        }
        if (next == '[') {
            int end = source.indexOf(']', ++position);
            if (end <= position) throw invalid();
            String id = references.apply(source.substring(position, end));
            if (id == null || !id.matches("(?:params_)?-?[0-9]{1,20}")) throw invalid();
            position = end + 1;
            return "[" + id + "]";
        }
        if (next == '\'') {
            var text = TEXT_LITERAL.matcher(source).region(position, source.length());
            if (!text.lookingAt()) throw invalid();
            String literal = text.group();
            // The Provider expands these internal placeholders after generating the query.
            if (literal.contains("DE_CALC_FIELD_PLACEHOLDER_") || literal.contains("-DENS-")) throw invalid();
            position = text.end();
            return literal;
        }
        if (Character.isDigit(next) || next == '.') {
            int start = position;
            while (position < source.length() && "0123456789.".indexOf(source.charAt(position)) >= 0) position++;
            String literal = source.substring(start, position);
            if (!literal.matches("(?:[0-9]{1,32}(?:\\.[0-9]{1,16})?|\\.[0-9]{1,16})")) throw invalid();
            return literal;
        }
        String spelling = identifier();
        String function = spelling.toUpperCase(Locale.ROOT);
        if (forbiddenFunctions != null) {
            if (forbiddenFunctions.contains(function)) throw invalid();
        } else if (QUERY_KEYWORDS.contains(function) || CalcFieldValidator.isDangerousFunction(function)) {
            // An assistant draft must never treat a query or a dangerous call as a manual-only scalar function.
            throw invalid();
        }
        // Bind the supported expression shapes. The Provider checks compatibility with the actual data source.
        if (function.equals("CASE")) {
            return caseExpression(depth);
        }
        if (function.equals("IF")) {
            require('(');
            String condition = condition(depth + 1);
            require(',');
            String whenTrue = expression(depth + 1);
            require(',');
            String whenFalse = expression(depth + 1);
            require(')');
            return function + "(" + condition + ", " + whenTrue + ", " + whenFalse + ")";
        }
        if (function.equals("EXTRACT")) {
            require('(');
            String unit = identifier().toUpperCase(Locale.ROOT);
            if (!EXTRACT_UNITS.contains(unit)) throw invalid();
            requireWord("FROM");
            String date = expression(depth + 1);
            require(')');
            return "EXTRACT(" + unit + " FROM " + date + ")";
        }
        if (function.equals("CAST")) {
            require('(');
            String value = expression(depth + 1);
            requireWord("AS");
            String type = castType();
            require(')');
            return "CAST(" + value + " AS " + type + ")";
        }
        if (function.equals("LEFT") || function.equals("RIGHT")) {
            require('(');
            String text = expression(depth + 1);
            require(',');
            String length = expression(depth + 1);
            require(')');
            return function + "(" + text + ", " + length + ")";
        }
        boolean aggregate = AGGREGATES.contains(function);
        require('(');
        if (!aggregate && peek() == ')') {
            // A standalone zero-argument call has no inputs to bind. Keep it for explicit validation.
            needsManualValidation = true;
            position++;
            return spelling + "()";
        }
        StringBuilder args = new StringBuilder(expression(depth + 1));
        while (!aggregate && peek() == ',') {
            position++;
            args.append(", ").append(expression(depth + 1));
        }
        require(')');
        // Ordinary function names can be case-sensitive, e.g. ClickHouse formatDateTime.
        return (aggregate ? function : spelling) + "(" + args + ")";
    }

    private String castType() {
        String type = identifier();
        String name = type.toUpperCase(Locale.ROOT);
        if (peek() != '(') return type;
        // Only numeric type modifiers are allowed here. They cannot contain calls or field references.
        var size = CAST_SIZE.matcher(source).region(position, source.length());
        if (!size.lookingAt() || !(DECIMAL_TYPES.contains(name) || SIZED_TYPES.contains(name))) throw invalid();
        String precision = size.group(1);
        String scale = size.group(2);
        if (scale != null && !DECIMAL_TYPES.contains(name)) throw invalid();
        position = size.end();
        return type + "(" + precision + (scale == null ? "" : ", " + scale) + ")";
    }

    private String identifier() {
        peek();
        int start = position;
        while (position < source.length() && (Character.isLetterOrDigit(source.charAt(position)) || source.charAt(position) == '_')) position++;
        String name = source.substring(start, position);
        if (!IDENTIFIER.matcher(name).matches()) throw invalid();
        return name;
    }

    private char peek() {
        while (position < source.length() && Character.isWhitespace(source.charAt(position))) position++;
        return position < source.length() ? source.charAt(position) : 0;
    }

    private void requireWord(String word) {
        peek();
        if (!source.regionMatches(true, position, word, 0, word.length())) throw invalid();
        position += word.length();
        if (position < source.length() && (Character.isLetterOrDigit(source.charAt(position)) || source.charAt(position) == '_')) throw invalid();
    }

    private void require(char token) {
        if (peek() != token) throw invalid();
        position++;
    }

    static IllegalArgumentException invalid() { return new IllegalArgumentException("invalid_formula"); }
}
