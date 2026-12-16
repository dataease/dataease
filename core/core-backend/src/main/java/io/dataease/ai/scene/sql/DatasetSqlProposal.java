package io.dataease.ai.scene.sql;

import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.datasource.provider.SqlPreviewRequest;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.extensions.datasource.utils.SqlUtil;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.SimpleNode;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.*;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static net.sf.jsqlparser.parser.CCJSqlParserTreeConstants.*;

/** Check only the read boundary and physical table scope. The editor preview validates expressions. */
final class DatasetSqlProposal {
    private static final Pattern VALUE_PARAMETER = Pattern.compile(
            "\\$\\{[^{}\\r\\n]+}|\\$\\[[^\\[\\]\\r\\n]+]|\\$f2cde\\[[^\\[\\]\\r\\n]+]");
    static final Pattern OPTIONAL_PREDICATE = Pattern.compile("\\$DE_PARAM\\{([^{}\\r\\n]+)}");
    private static final Pattern CALCITE_TIME_UNIT = Pattern.compile(
            "(?i)\\s+TO\\s+[A-Z_]+\\s*(?=\\))");

    private final DatasetSqlIdentifiers identifiers;
    private final AiDatasourceTools.Scope scope;
    private final Runnable active;
    private final Map<String, Set<String>> references = new LinkedHashMap<>();
    private final Set<String> unqualified = new LinkedHashSet<>();
    private final List<DatasetSqlEvidence.JoinedKeys> joins = new ArrayList<>();
    private final DatasetSqlTurnTables tables;
    private final long deadline;
    private int visited;

    DatasetSqlProposal(DatasetSqlIdentifiers identifiers, AiDatasourceTools.Scope scope,
                       DatasetSqlTurnTables tables, Runnable active, long deadline) {
        this.identifiers = identifiers;
        this.scope = scope;
        this.active = active;
        this.tables = tables;
        this.deadline = deadline;
    }

    static final class Rejected extends IllegalArgumentException {
        final String code;
        final String table;

        private Rejected(String code, String table) {
            this.code = code;
            this.table = table;
        }
    }

    static Rejected reject(String code) { return new Rejected(code, null); }

    static Map<String, Object> rejected(String code) {
        return Map.of("status", "INVALID", "code", code,
                "message", AiPromptResources.section("tools/dataset-sql.md", "propose_sql." + code));
    }

    Map<String, Object> checkReferences(String sql) {
        try {
            var statement = parse(sql, identifiers, deadline);
            inspect(statement.getASTNode(), Set.of(), Map.of());
            active.run();
            return null;
        } catch (Rejected failure) {
            return failure.table == null ? rejected(failure.code) : wrongNamespace(failure.table);
        }
    }

    Map<String, Object> evidence() { return Map.of("references", references, "joins", joins); }

    SqlPreviewRequest scopedPreview(boolean metadataOnly) {
        return unqualified.isEmpty() ? null : new SqlPreviewRequest(scope.executionNamespace().getFirst(), unqualified, metadataOnly);
    }

    Map<String, Object> wrongNamespace(String table) {
        String reference = Stream.concat(scope.executionNamespace().stream(), Stream.of(table))
                .map(identifiers::quote).collect(Collectors.joining("."));
        var feedback = new LinkedHashMap<>(rejected("namespace"));
        feedback.put("expectedTableReference", reference);
        return feedback;
    }

    static Set<String> draftTables(String basis, DatasetSqlIdentifiers identifiers, long deadline) {
        if (basis.isBlank()) return Set.of();
        var names = new HashMap<String, String>();
        try {
            var physical = new net.sf.jsqlparser.util.TablesNamesFinder() {
                @Override protected String extractTableName(Table table) {
                    String qualified = super.extractTableName(table);
                    var parts = identifiers.draftParts(table);
                    if (!parts.isEmpty()) names.put(qualified, parts.getLast());
                    return qualified;
                }
            }.getTables((net.sf.jsqlparser.statement.Statement) parse(basis, identifiers, deadline));
            return physical.stream().map(names::get).filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        } catch (Rejected unknown) {
            return Set.of();
        }
    }

    private static Select parse(String sql, DatasetSqlIdentifiers names, long deadline) {
        if (sql == null || sql.length() > 16000) throw reject("read_query");
        if (sql.chars().filter(character -> character == '(').count() > 160) throw reject("unsupported_shape");
        String parserInput = parameters(names.parserInput(sql));
        if (!SqlUtil.isSingleReadQuery(parserInput)) throw reject("read_query");
        try {
            // Normalize Calcite FLOOR(... TO unit) for the scope parser only. Preview the original SQL.
            if ("calcite".equals(names.engine())) parserInput = CALCITE_TIME_UNIT.matcher(parserInput).replaceAll("");
            long timeout = Math.max(1, Math.min(500, deadline - System.currentTimeMillis()));
            var statement = CCJSqlParserUtil.parse(parserInput, parser -> parser.withTimeOut(timeout).withAllowComplexParsing(true));
            if (statement instanceof Select select) return select;
        } catch (JSQLParserException unavailable) {
            throw reject("parse");
        }
        throw reject("parse");
    }

    private static String parameters(String sql) {
        return OPTIONAL_PREDICATE.matcher(VALUE_PARAMETER.matcher(sql).replaceAll("?")).replaceAll("($1)");
    }

    // Traverse the parser's children, including nested queries and calls in clauses such as ORDER BY.
    // No list of supported expression types, function signatures or dialect-specific argument positions.
    private void inspect(SimpleNode node, Set<String> ctes, Map<String, String> sources) {
        active.run();
        if (node == null || ++visited > 3000) throw reject("unsupported_shape");
        if (node.jjtGetValue() instanceof NextValExpression) throw reject("read_query");
        switch (node.getId()) {
            case JJTSELECT -> {
                var select = (Select) node.jjtGetValue();
                if (select.getWithItemsList() != null) {
                    ctes = new HashSet<>(ctes);
                    for (var item : select.getWithItemsList()) {
                        inspect(item.getSelect().getASTNode(), ctes, Map.of());
                        ctes.add(identifiers.name(item.getAlias().getName()));
                    }
                }
            }
            case JJTWITHITEM -> { return; } // Checked above in declaration order.
            case JJTPLAINSELECT -> {
                var plain = (PlainSelect) node.jjtGetValue();
                if (plain.getIntoTables() != null || plain.getIntoTempTable() != null || plain.getForMode() != null
                        || plain.isEmitChanges() || plain.getLateralViews() != null) throw reject("read_query");
                sources = new LinkedHashMap<>();
                source(plain.getFromItem(), ctes, sources);
                if (plain.getJoins() != null) {
                    for (var join : plain.getJoins()) source(join.getRightItem(), ctes, sources);
                    joins.addAll(DatasetSqlEvidence.joins(plain, sources, this::evidenceName));
                }
                for (var item : plain.getSelectItems()) {
                    if (item.getExpression() instanceof AllTableColumns all) {
                        var table = sources.get(evidenceName(all.getTable().getName()));
                        if (table != null && !table.isEmpty()) references.get(table).add("*");
                    } else if (item.getExpression() instanceof AllColumns) {
                        for (var table : sources.values()) if (!table.isEmpty()) references.get(table).add("*");
                    }
                }
            }
            case JJTFUNCTION -> {
                var call = (Function) node.jjtGetValue();
                if (call.getMultipartName().size() != 1 || call.getName() == null || call.getName().startsWith("\"")
                        || CalcFieldValidator.isDangerousFunction(call.getName())) throw reject("read_query");
            }
            case JJTCOLUMN -> recordField((Column) node.jjtGetValue(), sources);
        }
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            inspect((SimpleNode) node.jjtGetChild(i), ctes, sources);
        }
    }

    private void source(FromItem item, Set<String> ctes, Map<String, String> sources) {
        if (item == null) return;
        var alias = item.getAlias() == null ? "" : evidenceName(item.getAlias().getName());
        if (item instanceof ParenthesedSelect) {
            sources.put(alias, "");
            return;
        }
        if (item instanceof ParenthesedFromItem group) {
            source(group.getFromItem(), ctes, sources);
            if (group.getJoins() != null) for (var join : group.getJoins()) source(join.getRightItem(), ctes, sources);
            return;
        }
        // Table-valued calls cannot be matched to a physical object in the authorized catalog.
        if (!(item instanceof Table table)) throw reject("unsupported_shape");
        var parts = identifiers.parts(table);
        if (parts.isEmpty()) throw reject("identifier");
        String name = parts.getLast();
        String key = item.getAlias() == null ? name : alias;
        if (parts.size() == 1 && ctes.contains(name)) {
            sources.put(key, "");
            return;
        }
        if (!tables.authorizedTable(name, identifiers, deadline)) throw reject("table_unchecked");
        if (scope.ambiguousTable(name, identifiers.caseAmbiguous())) throw reject("ambiguous");
        if (identifiers.cross() && name.contains(".")) throw reject("identifier");
        var namespace = scope.executionNamespace();
        var qualifier = parts.subList(0, parts.size() - 1);
        if (!namespace.equals(qualifier)) {
            if (!qualifier.isEmpty()) throw new Rejected("namespace", name);
            unqualified.add(name);
        }
        references.computeIfAbsent(name, ignored -> new LinkedHashSet<>());
        sources.put(key, name);
    }

    private String evidenceName(String value) {
        try {
            return identifiers.name(value);
        } catch (Rejected unknown) {
            return "";
        }
    }

    // Publish only metadata actually read for an unambiguous source. Unmatched names go to the engine.
    private void recordField(Column column, Map<String, String> sources) {
        String field = evidenceName(column.getColumnName());
        if (field.isEmpty()) return;
        String table = column.getTable() != null ? sources.get(evidenceName(column.getTable().getName()))
                : sources.size() == 1 ? sources.values().iterator().next() : null;
        if (table == null || table.isEmpty()) return;
        var fields = scope.observedFields(table);
        if (fields != null && fields.contains(field)) references.get(table).add(field);
    }
}
