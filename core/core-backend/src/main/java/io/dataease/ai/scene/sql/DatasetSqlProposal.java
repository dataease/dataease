package io.dataease.ai.scene.sql;

import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.datasource.provider.SqlPreviewRequest;
import io.dataease.engine.utils.SqlExpressionGuard;
import io.dataease.extensions.datasource.utils.SqlUtil;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.parser.SimpleNode;
import net.sf.jsqlparser.parser.TokenMgrException;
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
            if ("table_function".equals(failure.code)) {
                String hint = AiPromptResources.section("tools/dataset-sql.md", "propose_sql.table_function");
                if ("pg".equals(identifiers.engine()))
                    hint += "\n" + AiPromptResources.section("tools/dataset-sql.md", "propose_sql.pg_split");
                return Map.of("status", "INVALID", "code", "unsupported_shape", "message", hint);
            }
            return failure.table == null ? rejected(failure.code) : wrongNamespace(failure.table);
        }
    }

    Map<String, Object> evidence() { return Map.of("references", references, "joins", joins); }

    SqlPreviewRequest scopedPreview() {
        return unqualified.isEmpty() ? null : new SqlPreviewRequest(scope.executionNamespace().getFirst(), unqualified);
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
            if ("calcite".equals(names.engine())) parserInput = SqlExpressionGuard.forScopeParser(parserInput);
            long timeout = Math.max(1, Math.min(500, deadline - System.currentTimeMillis()));
            if (SqlExpressionGuard.hasDangerousCall(parserInput)) throw reject("read_query");
            var statement = CCJSqlParserUtil.parse(parserInput, parser -> parser.withTimeOut(timeout).withAllowComplexParsing(true));
            if (statement instanceof Select select) return select;
        } catch (JSQLParserException | TokenMgrException unavailable) {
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
        if (SqlExpressionGuard.unsafeNode(node)) throw reject("read_query");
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
        if (item instanceof TableFunction) throw reject("table_function");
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
