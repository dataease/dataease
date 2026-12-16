package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration.DatasourceType;
import net.sf.jsqlparser.schema.Table;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Identifier rules of the SQL that the selected node actually sends to its execution engine. */
record DatasetSqlIdentifiers(String engine, char open, char close, CaseFold fold, boolean caseAmbiguous, boolean cross) {
    private static final Pattern SQL_LITERAL = Pattern.compile(
            "\\$(?:f2cde)?\\[[^\\[\\]\\r\\n]+]|'(?:[^']|'')*+'|\"(?:[^\"]|\"\")*+\"|"
                    + "`(?:[^`]|``)*+`|--[^\\r\\n]*|/\\*");
    private static final Pattern BRACKET_SQL_LITERAL = Pattern.compile(SQL_LITERAL.pattern() + "|\\[(?:[^\\]]|\\]\\])*+\\]");
    private enum CaseFold { UPPER, LOWER, NONE, UNKNOWN }

    static DatasetSqlIdentifiers forDialect(AiQueryDialect.Dialect dialect, boolean cross) {
        var adapter = dialect.adapter();
        var base = forAdapter(adapter, cross);
        if (cross || !dialect.canGenerateDraft()) return base;
        var delimiters = dialect.pluginIdentifierDelimiters();
        if (delimiters == null) return dialect.overridesIdentifiers() ? null : base;
        char open = delimiters.prefix().charAt(0);
        char close = delimiters.suffix().charAt(0);
        if (base != null && base.open() == open && base.close() == close && !dialect.overridesIdentifiers()) return base;
        // Calcite uses the editor's fixed quoting convention.
        if ("calcite".equals(adapter) && (open != '`' || close != '`')) return null;
        return new DatasetSqlIdentifiers(adapter == null ? AiQueryDialect.INDEPENDENT_PLUGIN : adapter,
                open, close, CaseFold.UNKNOWN, true, false);
    }

    private static DatasetSqlIdentifiers forAdapter(String adapter, boolean cross) {
        if (adapter == null) return null;
        if ("calcite".equals(adapter)) return new DatasetSqlIdentifiers(adapter, '`', '`', CaseFold.NONE, true, cross);
        if ("dm".equals(adapter)) return new DatasetSqlIdentifiers(adapter, '"', '"', CaseFold.UPPER, false, cross);
        var config = Arrays.stream(DatasourceType.values()).filter(type -> adapter.equalsIgnoreCase(type.getType()))
                .findFirst().orElse(null);
        if (config == null || config.getPrefix() == null) return null;
        var fold = switch (adapter) {
            case "oracle", "db2", "h2" -> CaseFold.UPPER;
            case "pg", "kingbase", "gaussdb", "redshift" -> CaseFold.LOWER;
            default -> CaseFold.NONE;
        };
        boolean caseAmbiguous = switch (adapter) {
            case "mysql", "mariadb", "tidb", "sqlserver", "doris", "starrocks" -> true;
            default -> false;
        };
        return new DatasetSqlIdentifiers(adapter, config.getPrefix().charAt(0), config.getSuffix().charAt(0), fold, caseAmbiguous, cross);
    }

    boolean requiresQuoting() {
        return fold == CaseFold.UNKNOWN;
    }

    String name(String raw) {
        return name(raw, fold);
    }

    private String name(String raw, CaseFold caseFold) {
        if (raw == null || raw.isBlank()) throw DatasetSqlProposal.reject("identifier");
        char first = raw.charAt(0);
        String name;
        if (first == '"' && raw.length() > 2 && raw.charAt(raw.length() - 1) == '"') {
            name = raw.substring(1, raw.length() - 1).replace("\"\"", "\"");
        } else if (raw.matches("[\\p{L}_][\\p{L}\\p{N}_$#]*")) {
            name = switch (caseFold) {
                case UPPER -> raw.toUpperCase(Locale.ROOT);
                case LOWER -> raw.toLowerCase(Locale.ROOT);
                case NONE -> raw;
                case UNKNOWN -> throw DatasetSqlProposal.reject("identifier");
            };
        } else {
            throw DatasetSqlProposal.reject("identifier");
        }
        if (name.isBlank() || name.length() > 256 || name.chars().anyMatch(Character::isISOControl)
                || name.contains("${") || name.contains("$[") || name.contains("$f2cde[")
                || cross() && name.indexOf(close) >= 0)
            throw DatasetSqlProposal.reject("identifier");
        return name;
    }

    List<String> parts(Table table) {
        return parts(table, fold);
    }

    /** A prior draft's bare spelling may nominate a catalog lookup without proving its SQL binding. */
    List<String> draftParts(Table table) {
        return parts(table, requiresQuoting() ? CaseFold.NONE : fold);
    }

    private List<String> parts(Table table, CaseFold caseFold) {
        if (table == null || table.getNameParts().isEmpty()) return List.of();
        // JSqlParser stores the physical name first, then the qualifiers in reverse order.
        var parts = new ArrayList<String>();
        for (var raw : table.getNameParts().reversed()) parts.add(name(raw, caseFold));
        return parts;
    }

    /** JSqlParser can split an escaped backtick or reject an escaped bracket. Give it ANSI-delimited names. */
    String parserInput(String sql) {
        // Leave array expressions and their contents visible to the scope parser.
        var literals = open == '[' ? BRACKET_SQL_LITERAL : SQL_LITERAL;
        return literals.matcher(sql).replaceAll(match -> {
            String literal = match.group();
            char start = literal.charAt(0);
            if (start == '\'' || start == '$') return Matcher.quoteReplacement(literal);
            if (start != open) throw DatasetSqlProposal.reject("identifier");
            String name = literal.substring(1, literal.length() - 1).replace("" + close + close, "" + close);
            if (name.contains("${") || name.contains("$[") || name.contains("$f2cde[")) throw DatasetSqlProposal.reject("identifier");
            return Matcher.quoteReplacement('"' + name.replace("\"", "\"\"") + '"');
        });
    }

    String quote(String name) {
        return open + name.replace("" + close, "" + close + close) + close;
    }
}
