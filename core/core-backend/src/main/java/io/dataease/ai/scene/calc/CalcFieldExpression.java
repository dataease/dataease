package io.dataease.ai.scene.calc;

import io.dataease.ai.dialect.AiQueryDialect;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Binds a single scalar expression and tracks which calls may run in an automatic preview. */
public final class CalcFieldExpression {
    private static final Set<String> PREVIEW_FUNCTIONS = Set.of("ABS", "ROUND", "FLOOR", "CEIL", "NULLIF", "COALESCE",
            "CONCAT", "SUBSTRING", "CHAR_LENGTH", "UPPER", "LOWER", "TRIM");
    private static final Set<String> TEMPORAL_CAST_TYPES = Set.of("DATE", "TIME", "TIMESTAMP");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    // Field expansion and aggregate detection also scan quoted text; replacement strings interpret $ and \.
    // Double the quote inside a literal, which works in both MySQL and Calcite.
    private static final Pattern TEXT_LITERAL = Pattern.compile("'(?:''|[^'\\[\\]()$\\\\\\p{Cc}])*+'");
    private static final Set<String> AGGREGATES = Set.of("SUM", "AVG", "MIN", "MAX", "COUNT");
    private static final Set<String> SIBLING_FUNCTIONS = Set.of("SUBSTR", "LENGTH",
            "LTRIM", "RTRIM", "YEAR", "DAY", "DAYOFMONTH",
            "HOUR", "MINUTE", "SECOND", "MOD", "POWER", "SQRT", "SIGN");
    private final boolean sibling;
    private final boolean pivot;
    private final AiQueryDialect.Dialect dialect;
    private final String source;
    private final Function<String, String> references;
    private int position;
    private int tokens;
    private boolean needsManualValidation;

    record Binding(String sql, boolean needsManualValidation) {}

    private CalcFieldExpression(String source, AiQueryDialect.Dialect dialect, Function<String, String> references, boolean sibling, boolean pivot) {
        this.pivot = pivot;
        this.sibling = sibling;
        this.source = source;
        this.dialect = dialect;
        this.references = references;
    }

    public static String bind(String source, String dialect, Function<String, String> references) {
        var binding = bindCandidate(source, new AiQueryDialect.Dialect(dialect, dialect, null, null), references);
        if (binding.needsManualValidation()) throw new IllegalArgumentException("unsupported_formula_function");
        return binding.sql();
    }

    static Binding bindCandidate(String source, AiQueryDialect.Dialect dialect, Function<String, String> references) {
        return bind(source, dialect, references, false, false);
    }

    static String bindSibling(String source, AiQueryDialect.Dialect dialect, Function<String, String> references) {
        return bind(source, dialect, references, true, false).sql();
    }

    public static String bindPivot(String source, Function<String, String> references) {
        return bind(source, new AiQueryDialect.Dialect("pivot", "", null, null), references, true, true).sql();
    }

    private static Binding bind(String source, AiQueryDialect.Dialect dialect, Function<String, String> references,
                                boolean sibling, boolean pivot) {
        if (source == null || source.isBlank() || source.length() > 2048) throw invalid();
        var parser = new CalcFieldExpression(source, dialect, references, sibling, pivot);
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
        String adapter = dialect.adapter();
        boolean temporalFormatting = "calcite".equals(adapter) || "pg".equals(adapter);
        boolean pluginMonth = dialect.modelOnly() || dialect.pluginDate() != null || AiQueryDialect.INDEPENDENT_PLUGIN.equals(adapter);
        if (function.equals("EXTRACT") && (temporalFormatting || pluginMonth)) {
            require('(');
            requireWord("MONTH");
            requireWord("FROM");
            String date = expression(depth + 1);
            require(')');
            return "EXTRACT(MONTH FROM " + date + ")";
        }
        if ((function.equals("MONTH") && ("mysql".equals(adapter) || pluginMonth))
                || (function.equals("FROM_UNIXTIME") && "mysql".equals(adapter))) {
            require('(');
            String argument = expression(depth + 1);
            require(')');
            return function + "(" + argument + ")";
        }
        if (function.equals("CAST")) {
            require('(');
            String value = expression(depth + 1);
            requireWord("AS");
            String type = identifier();
            require(')');
            if (!temporalFormatting || !TEMPORAL_CAST_TYPES.contains(type.toUpperCase(Locale.ROOT))) requireManualValidation();
            return "CAST(" + value + " AS " + type + ")";
        }
        if (function.equals("LEFT") || function.equals("RIGHT") || function.equals("TO_CHAR") && temporalFormatting) {
            require('(');
            String text = expression(depth + 1);
            require(',');
            String length = expression(depth + 1);
            require(')');
            return function + "(" + text + ", " + length + ")";
        }
        boolean aggregate = AGGREGATES.contains(function);
        boolean canPreview = PREVIEW_FUNCTIONS.contains(function) || aggregate || sibling && SIBLING_FUNCTIONS.contains(function);
        require('(');
        if (pivot && "COUNT".equals(function)) {
            if (peek() == '*') {
                require('*');
                require(')');
                return "COUNT(1)";
            }
            if (source.regionMatches(true, position, "DISTINCT", 0, 8)) {
                requireWord("DISTINCT");
                String arg = expression(depth + 1);
                require(')');
                return "COUNT(DISTINCT " + arg + ")";
            }
        }
        if (!canPreview) {
            requireManualValidation();
            if (peek() == ')') {
                position++;
                return spelling + "()";
            }
        }
        StringBuilder args = new StringBuilder(expression(depth + 1));
        while (!aggregate && peek() == ',') {
            position++;
            args.append(", ").append(expression(depth + 1));
        }
        require(')');
        return (canPreview ? function : spelling) + "(" + args + ")";
    }

    private String identifier() {
        peek();
        int start = position;
        while (position < source.length() && (Character.isLetterOrDigit(source.charAt(position)) || source.charAt(position) == '_')) position++;
        String name = source.substring(start, position);
        if (!IDENTIFIER.matcher(name).matches()) throw invalid();
        return name;
    }

    private void requireManualValidation() {
        if (sibling) throw invalid();
        needsManualValidation = true;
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
