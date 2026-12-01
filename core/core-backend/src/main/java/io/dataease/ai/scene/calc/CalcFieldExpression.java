package io.dataease.ai.scene.calc;

import io.dataease.ai.dialect.AiQueryDialect;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Single scalar expression. Every reference and function is resolved before it reaches a Provider. */
public final class CalcFieldExpression {
    private static final Set<String> FUNCTIONS = Set.of("ABS", "ROUND", "FLOOR", "CEIL", "NULLIF", "COALESCE",
            "CONCAT", "SUBSTRING", "CHAR_LENGTH", "UPPER", "LOWER", "TRIM");
    // Field expansion and aggregate detection also scan quoted text; replacement strings interpret $ and \.
    // Double the quote inside a literal, which works in both MySQL and Calcite.
    private static final Pattern TEXT_LITERAL = Pattern.compile("'(?:''|[^'\\[\\]()$\\\\\\p{Cc}])*+'");
    private static final Set<String> AGGREGATES = Set.of("SUM", "AVG", "MIN", "MAX", "COUNT");
    private static final Set<String> SIBLING_FUNCTIONS = Set.of("SUBSTR", "LENGTH",
            "LTRIM", "RTRIM", "YEAR", "DAY", "DAYOFMONTH",
            "HOUR", "MINUTE", "SECOND", "MOD", "POWER", "SQRT", "SIGN");
    private final boolean sibling;
    private final AiQueryDialect.Dialect dialect;
    private final String source;
    private final Function<String, String> references;
    private int position;
    private int tokens;

    private CalcFieldExpression(String source, AiQueryDialect.Dialect dialect, Function<String, String> references, boolean sibling) {
        this.sibling = sibling;
        this.source = source;
        this.dialect = dialect;
        this.references = references;
    }

    public static String bind(String source, String dialect, Function<String, String> references) {
        return bind(source, new AiQueryDialect.Dialect(dialect, dialect, null, null), references, false);
    }

    static String bind(String source, AiQueryDialect.Dialect dialect, Function<String, String> references) {
        return bind(source, dialect, references, false);
    }

    static String bindSibling(String source, AiQueryDialect.Dialect dialect, Function<String, String> references) {
        return bind(source, dialect, references, true);
    }

    private static String bind(String source, AiQueryDialect.Dialect dialect, Function<String, String> references, boolean sibling) {
        if (source == null || source.isBlank() || source.length() > 2048) throw invalid();
        var parser = new CalcFieldExpression(source, dialect, references, sibling);
        String result = parser.expression(0);
        if (parser.peek() != 0 || parser.position != source.length()) throw invalid();
        return result;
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
        int start = position;
        if (Character.isDigit(next) || next == '.') {
            while (position < source.length() && "0123456789.".indexOf(source.charAt(position)) >= 0) position++;
            String literal = source.substring(start, position);
            if (!literal.matches("(?:[0-9]{1,32}(?:\\.[0-9]{1,16})?|\\.[0-9]{1,16})")) throw invalid();
            return literal;
        }
        while (position < source.length() && (Character.isLetterOrDigit(source.charAt(position)) || source.charAt(position) == '_')) position++;
        String function = source.substring(start, position).toUpperCase(Locale.ROOT);
        String adapter = dialect.adapter();
        boolean pluginMonth = dialect.modelOnly() || dialect.pluginDate() != null || AiQueryDialect.INDEPENDENT_PLUGIN.equals(adapter);
        if (function.equals("EXTRACT") && ("calcite".equals(adapter) || "pg".equals(adapter) || pluginMonth)) {
            require('(');
            requireWord("MONTH");
            requireWord("FROM");
            String date = expression(depth + 1);
            require(')');
            return "EXTRACT(MONTH FROM " + date + ")";
        }
        if ((function.equals("MONTH") && ("mysql".equals(adapter) || pluginMonth))
                || (function.equals("FROM_UNIXTIME") && ("mysql".equals(adapter) || dialect.modelOnly()))) {
            require('(');
            String argument = expression(depth + 1);
            require(')');
            return function + "(" + argument + ")";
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
        if (!FUNCTIONS.contains(function) && !aggregate && !(sibling && SIBLING_FUNCTIONS.contains(function))) {
            if (!sibling && peek() == '(' && function.matches("[A-Z_][A-Z0-9_]{0,63}"))
                throw new UnsupportedFunction(function);
            throw invalid();
        }
        require('(');
        StringBuilder args = new StringBuilder(expression(depth + 1));
        while (!aggregate && peek() == ',') {
            position++;
            args.append(", ").append(expression(depth + 1));
        }
        require(')');
        return function + "(" + args + ")";
    }

    private char peek() {
        while (position < source.length() && Character.isWhitespace(source.charAt(position))) position++;
        return position < source.length() ? source.charAt(position) : 0;
    }

    private void requireWord(String word) {
        peek();
        if (!source.regionMatches(true, position, word, 0, word.length())) throw invalid();
        position += word.length();
        if (position < source.length() && Character.isLetterOrDigit(source.charAt(position))) throw invalid();
    }

    private void require(char token) {
        if (peek() != token) throw invalid();
        position++;
    }

    static IllegalArgumentException invalid() { return new IllegalArgumentException("invalid_formula"); }

    static final class UnsupportedFunction extends IllegalArgumentException {
        final String function;
        UnsupportedFunction(String function) {
            super("unsupported_formula_function");
            this.function = function;
        }
    }
}
