package io.dataease.ai.scene.sql;

import io.dataease.ai.dialect.AiQueryDialect;
import io.dataease.ai.dialect.NativeSqlDialect;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.extensions.datasource.utils.SqlUtil;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.*;
import net.sf.jsqlparser.expression.operators.relational.*;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.*;
import org.apache.calcite.config.Lex;
import org.apache.calcite.sql.parser.SqlParser;
import org.apache.calcite.sql.parser.SqlParseException;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Fail closed for an editor draft whose physical lineage cannot be established from this turn's reads. */
final class DatasetSqlProposal {
    private static final Set<String> H2_TRUNC_UNITS = Set.of("YEAR", "QUARTER", "MONTH", "WEEK", "DAY", "HOUR", "MINUTE", "SECOND");
    private static final Pattern VALUE_PARAMETER = Pattern.compile(
            "\\$\\{[^{}\\r\\n]+}|\\$\\[[^\\[\\]\\r\\n]+]|\\$f2cde\\[[^\\[\\]\\r\\n]+]");
    private static final Pattern OPTIONAL_PREDICATE = Pattern.compile("\\$DE_PARAM\\{([^{}\\r\\n]+)}");
    private static final Pattern CALCITE_TIME_UNIT = Pattern.compile(
            "(?i)\\s+TO\\s+(?:YEAR|QUARTER|MONTH|WEEK|DAY|HOUR|MINUTE|SECOND)\\s*(?=\\))");
    private static final Set<String> BUILT_IN_FUNCTIONS = Set.of(
            "ABS", "ADD_MONTHS", "AVG", "CEIL", "CEILING", "CHAR_LENGTH", "COALESCE", "CONCAT", "CONCAT_WS", "COUNT",
            "CURRENT_DATE", "CURRENT_TIMESTAMP", "DATE", "DATEADD", "DATEDIFF", "DATENAME", "DATEPART", "DATE_FORMAT",
            "DATE_TRUNC", "DAY", "DAYOFMONTH", "DENSE_RANK", "EXTRACT", "FIRST_VALUE", "FLOOR", "GREATEST", "IF", "IFNULL",
            "ISNULL", "LAG", "LAST_DAY", "LAST_VALUE", "LEAD", "LEAST", "LEFT", "LENGTH", "LOWER", "LPAD", "LTRIM",
            "MAX", "MIN", "MOD", "MONTH", "NOW", "NTILE", "NULLIF", "NVL", "NVL2", "POWER", "RANK", "REPLACE", "RIGHT",
            "ROUND", "ROW_NUMBER", "RPAD", "RTRIM", "SIGN", "SQRT", "STDDEV", "SUBSTR", "SUBSTRING", "SUM", "TIMESTAMPADD",
            "TIMESTAMPDIFF", "TO_CHAR", "TO_DATE", "TO_TIMESTAMP", "TRIM", "TRUNC", "UPPER", "VARIANCE", "WEEK", "YEAR");
    private static final Set<String> BUILT_IN_TYPES = Set.of(
            "BIGINT", "BOOLEAN", "CHAR", "DATE", "DECIMAL", "DOUBLE", "DOUBLE PRECISION", "FLOAT", "INT", "INTEGER", "NCHAR",
            "NUMBER", "NUMERIC", "NVARCHAR", "REAL", "SIGNED", "SMALLINT", "TEXT", "TIME", "TIMESTAMP", "UNSIGNED", "VARCHAR", "VARCHAR2");

    private final DatasetSqlIdentifiers identifiers;
    private final AiQueryDialect.Dialect dialect;
    private final AiDatasourceTools.Scope scope;
    private final Runnable active;
    private final Map<String, Set<String>> references = new LinkedHashMap<>();
    private int visited;

    private DatasetSqlProposal(DatasetSqlIdentifiers identifiers, AiQueryDialect.Dialect dialect,
                               AiDatasourceTools.Scope scope, Runnable active) {
        this.identifiers = identifiers;
        this.dialect = dialect;
        this.scope = scope;
        this.active = active;
    }

    static final class Rejected extends IllegalArgumentException {
        final String code;
        final String expectedTableReference;

        private Rejected(String code, String expectedTableReference) {
            this.code = code;
            this.expectedTableReference = expectedTableReference;
        }
    }

    static Rejected reject(String code) { return new Rejected(code, null); }

    static Map<String, Object> rejected(String code) {
        return Map.of("status", "INVALID", "code", code,
                "message", AiPromptResources.section("tools/dataset-sql.md", "propose_sql." + code));
    }

    static Map<String, Object> verify(String sql, DatasetSqlIdentifiers identifiers, AiQueryDialect.Dialect dialect,
                                      AiDatasourceTools.Scope scope, Runnable active, long deadline) {
        var verifier = new DatasetSqlProposal(identifiers, dialect, scope, active);
        try {
            var statement = parse(sql, identifiers, deadline);
            verifier.select(statement, Map.of(), null);
            active.run();
            return Map.of("status", "NOT_RUN", "referencesVerified", true, "references", verifier.references,
                    "joins", DatasetSqlEvidence.joins(statement, scope::knownTable));
        } catch (Rejected failure) {
            var feedback = new LinkedHashMap<>(rejected(failure.code));
            if (failure.expectedTableReference != null)
                feedback.put("expectedTableReference", failure.expectedTableReference);
            return feedback;
        }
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

    static PlainSelect firstOutputSelect(Select select) {
        return switch (select) {
            case PlainSelect plain -> plain;
            case ParenthesedSelect nested -> firstOutputSelect(nested.getSelect());
            case SetOperationList set -> firstOutputSelect(set.getSelect(0));
            default -> null;
        };
    }

    private static Select parse(String sql, DatasetSqlIdentifiers names, long deadline) {
        if (sql == null || sql.length() > 16000) throw reject("read_query");
        if (sql.chars().filter(character -> character == '(').count() > 160) throw reject("unsupported_shape");
        String prepared = parameters(sql);
        String parserInput = parameters(names.parserInput(sql));
        if (!SqlUtil.isSingleReadQuery(parserInput)) throw reject("read_query");
        try {
            if ("calcite".equals(names.engine())) {
                String statement = prepared.strip();
                if (statement.endsWith(";")) statement = statement.substring(0, statement.length() - 1);
                SqlParser.create(statement, SqlParser.config().withLex(Lex.JAVA).withIdentifierMaxLength(256)).parseQuery();
                parserInput = CALCITE_TIME_UNIT.matcher(parserInput).replaceAll("");
            }
            long timeout = Math.max(1, Math.min(500, deadline - System.currentTimeMillis()));
            var statement = CCJSqlParserUtil.parse(parserInput, parser -> parser.withTimeOut(timeout).withAllowComplexParsing(true));
            if (statement instanceof Select select) return select;
        } catch (JSQLParserException | SqlParseException unavailable) {
            throw reject("parse");
        }
        throw reject("parse");
    }

    static String parameters(String sql) {
        return OPTIONAL_PREDICATE.matcher(VALUE_PARAMETER.matcher(sql).replaceAll("?")).replaceAll("($1)");
    }

    private void check() {
        active.run();
        if (++visited > 3000) throw reject("unsupported_shape");
    }

    private List<String> select(Select select, Map<String, List<String>> inherited, Query outer) {
        check();
        if (NativeSqlDialect.rejectsSelect(identifiers.engine(), select)) throw reject("native_syntax");
        if (select.getForClause() != null || select.getIsolation() != null || select.getLimitBy() != null || select.isOracleSiblings())
            throw reject("unsupported_shape");
        var ctes = new LinkedHashMap<>(inherited);
        if (select.getWithItemsList() != null) {
            // DataEase's outer Calcite schema insertion currently cannot rebind the tables in a WITH body.
            if (identifiers.cross()) throw reject("unsupported_shape");
            var local = new HashSet<String>();
            for (var item : select.getWithItemsList()) {
                String alias = identifiers.name(item.getAlias().getName());
                if (item.isRecursive() || !local.add(alias)) throw reject("unsupported_shape");
                var columns = select(item.getSelect(), ctes, null);
                if (item.getWithItemList() != null) {
                    if (columns.size() != item.getWithItemList().size()) throw reject("unsupported_shape");
                    var aliases = new ArrayList<String>();
                    for (var column : item.getWithItemList()) {
                        if (!(column.getExpression() instanceof Column field)) throw reject("unsupported_shape");
                        aliases.add(identifiers.name(field.getColumnName()));
                    }
                    columns = aliases;
                }
                ctes.put(alias, columns);
            }
        }
        var query = new Query(ctes, outer);
        List<String> outputs = switch (select) {
            case PlainSelect plain -> plain(plain, query);
            case ParenthesedSelect nested -> select(nested.getSelect(), ctes, outer);
            case SetOperationList set -> set(set, ctes, outer);
            default -> throw reject("unsupported_shape");
        };
        if (!(select instanceof PlainSelect)) {
            query.outputs.addAll(outputs);
            order(select.getOrderByElements(), query, true);
        }
        if (select.getLimit() != null) {
            if (select.getLimit().getByExpressions() != null) throw reject("unsupported_shape");
            expression(select.getLimit().getRowCount(), query);
            expression(select.getLimit().getOffset(), query);
        }
        if (select.getOffset() != null) expression(select.getOffset().getOffset(), query);
        if (select.getFetch() != null) expression(select.getFetch().getExpression(), query);
        return outputs;
    }

    private List<String> set(SetOperationList set, Map<String, List<String>> ctes, Query outer) {
        List<String> outputs = null;
        for (var branch : set.getSelects()) {
            var branchOutputs = select(branch, ctes, outer);
            if (outputs == null) {
                outputs = branchOutputs;
            } else if (outputs.size() != branchOutputs.size()) {
                throw reject("unsupported_shape");
            }
        }
        return outputs == null ? List.of() : outputs;
    }

    private List<String> plain(PlainSelect select, Query query) {
        if (select.getIntoTables() != null || select.getIntoTempTable() != null || select.isUseWithNoLog()
                || select.getForMode() != null || select.getForUpdateTable() != null || select.isSkipLocked()
                || select.getWait() != null || select.isNoWait() || select.getLateralViews() != null
                || select.getWindowDefinitions() != null || select.getKsqlWindow() != null || select.getOracleHierarchical() != null
                || select.getOracleHint() != null || select.getForXmlPath() != null || select.isEmitChanges()
                || select.getMySqlSqlCalcFoundRows() || select.getMySqlSqlCacheFlag() != null || select.getQualify() != null)
            throw reject("unsupported_shape");
        if (select.getFromItem() != null) source(select.getFromItem(), query);
        if (select.getJoins() != null) for (var join : select.getJoins()) {
            if (join.isNatural() || join.isApply() || join.isSemi() || join.isWindowJoin()
                    || join.getUsingColumns() != null && !join.getUsingColumns().isEmpty())
                throw reject("unsupported_shape");
            source(join.getRightItem(), query);
            for (var condition : join.getOnExpressions()) expression(condition, query);
        }
        if (select.getDistinct() != null && select.getDistinct().getOnSelectItems() != null)
            for (var distinct : select.getDistinct().getOnSelectItems()) expression(distinct.getExpression(), query);
        var outputs = new ArrayList<String>();
        for (var item : select.getSelectItems()) {
            var value = item.getExpression();
            if (value instanceof AllColumns wildcard) {
                if (item.getAlias() != null) throw reject("unsupported_shape");
                outputs.addAll(expand(wildcard, query));
            } else {
                String name = item.getAlias() != null ? identifiers.name(item.getAlias().getName())
                        : value instanceof Column column ? identifiers.name(column.getColumnName()) : "";
                expression(value, query);
                outputs.add(name);
            }
        }
        expression(select.getWhere(), query);
        if (select.getGroupBy() != null) {
            var group = select.getGroupBy();
            if (group.getGroupingSets() != null && !group.getGroupingSets().isEmpty()) throw reject("unsupported_shape");
            expression(group.getGroupByExpressionList(), query);
        }
        expression(select.getHaving(), query);
        if (select.getTop() != null) expression(select.getTop().getExpression(), query);
        query.outputs.addAll(outputs);
        order(select.getOrderByElements(), query, true);
        return outputs;
    }

    private void source(FromItem item, Query query) {
        check();
        if (item.getPivot() != null || item.getUnPivot() != null) throw reject("unsupported_shape");
        var alias = item.getAlias();
        if (alias != null && alias.getAliasColumns() != null) throw reject("unsupported_shape");
        var qualifier = alias == null ? List.<String>of() : List.of(identifiers.name(alias.getName()));
        Binding binding;
        if (item instanceof Table table) {
            if (table.getIndexHint() != null || table.getSqlServerHints() != null || table.getSampleClause() != null)
                throw reject("unsupported_shape");
            var parts = identifiers.parts(table);
            if (parts.isEmpty()) throw reject("identifier");
            String name = parts.getLast();
            if (parts.size() == 1 && query.ctes.containsKey(name)) {
                binding = new Binding(alias == null ? List.of(name) : qualifier, null, query.ctes.get(name), true);
            } else {
                var checked = scope.checkedTable(name);
                if (checked == null) throw reject("table_unchecked");
                if (checked.ambiguous() || identifiers.caseAmbiguous() && checked.foldedAmbiguous()) throw reject("ambiguous");
                if (identifiers.cross() && name.contains(".")) throw reject("identifier");
                var namespace = scope.executionNamespace(name);
                if (!namespace.equals(parts.subList(0, parts.size() - 1))) {
                    String reference = Stream.concat(namespace.stream(), Stream.of(name))
                            .map(identifiers::quote).collect(Collectors.joining("."));
                    throw new Rejected("namespace", reference);
                }
                var fields = checked.fields().stream().map(AiDatasourceTools.Field::name).toList();
                references.computeIfAbsent(name, ignored -> new LinkedHashSet<>());
                binding = new Binding(alias == null ? parts : qualifier, name, fields, checked.complete());
            }
        } else if (item instanceof ParenthesedSelect nested && alias != null) {
            binding = new Binding(qualifier, null, select(nested.getSelect(), query.ctes, null), true);
        } else {
            throw reject("unsupported_shape");
        }
        if (query.sources.stream().anyMatch(existing -> existing.qualifier().getLast().equalsIgnoreCase(binding.qualifier().getLast())))
            throw reject("ambiguous");
        query.sources.add(binding);
    }

    private record Binding(List<String> qualifier, String table, List<String> fields, boolean complete) {
        boolean qualifiedBy(List<String> parts) {
            return qualifier.equals(parts) || parts.size() == 1 && qualifier.getLast().equals(parts.getFirst());
        }
    }

    private static final class Query {
        private final Map<String, List<String>> ctes;
        private final Query outer;
        private final List<Binding> sources = new ArrayList<>();
        private final List<String> outputs = new ArrayList<>();

        private Query(Map<String, List<String>> ctes, Query outer) {
            this.ctes = ctes;
            this.outer = outer;
        }
    }

    private void field(Column column, Query query) {
        if (column.getArrayConstructor() != null || column.getCommentText() != null)
            throw reject("unsupported_shape");
        String name = identifiers.name(column.getColumnName());
        var qualifier = identifiers.parts(column.getTable());
        bindField(name, qualifier, query);
    }

    private void bindField(String name, List<String> qualifier, Query query) {
        var candidates = qualifier.isEmpty() ? query.sources : query.sources.stream().filter(s -> s.qualifiedBy(qualifier)).toList();
        var matching = candidates.stream().filter(source -> source.fields().contains(name)).toList();
        if (matching.size() > 1 || candidates.size() > 1 && candidates.stream().anyMatch(other -> !other.complete()))
            throw reject("ambiguous");
        if (matching.size() == 1) {
            var source = matching.getFirst();
            boolean ambiguous = source.fields().stream().filter(field -> identifiers.caseAmbiguous()
                    ? field.equalsIgnoreCase(name) : field.equals(name)).count() > 1;
            if (ambiguous || source.table() != null && identifiers.caseAmbiguous()
                    && scope.checkedTable(source.table()).ambiguousFields().contains(name))
                throw reject("ambiguous");
            if (source.table() != null) references.get(source.table()).add(name);
            return;
        }
        if (query.outer != null && (qualifier.isEmpty()
                ? candidates.stream().allMatch(Binding::complete) : candidates.isEmpty())) {
            bindField(name, qualifier, query.outer);
            return;
        }
        throw reject("column_unchecked");
    }

    private List<String> expand(AllColumns wildcard, Query query) {
        if (wildcard.getExceptColumns() != null || wildcard.getReplaceExpressions() != null)
            throw reject("unsupported_shape");
        var sources = wildcard instanceof AllTableColumns qualified
                ? query.sources.stream().filter(s -> s.qualifiedBy(identifiers.parts(qualified.getTable()))).toList() : query.sources;
        if (sources.isEmpty() || sources.stream().anyMatch(source -> !source.complete() || source.fields().isEmpty()
                || source.fields().stream().anyMatch(String::isEmpty)
                || source.table() != null && !identifiers.canProveWildcard()))
            throw reject("wildcard_scope");
        var outputs = new ArrayList<String>();
        for (var source : sources) {
            for (var name : source.fields()) {
                bindField(name, source.qualifier(), query);
                outputs.add(name);
            }
        }
        return outputs;
    }

    private void expression(Expression value, Query query) {
        if (value == null) return;
        check();
        switch (value) {
            case Column column -> field(column, query);
            case Function function -> function(function, query);
            case AnalyticExpression analytic -> analytic(analytic, query);
            case LikeExpression like -> {
                binary(like, query);
                expression(like.getEscape(), query);
            }
            case BinaryExpression binary -> binary(binary, query);
            case Between between -> {
                expression(between.getLeftExpression(), query);
                expression(between.getBetweenExpressionStart(), query);
                expression(between.getBetweenExpressionEnd(), query);
            }
            case InExpression in -> {
                expression(in.getLeftExpression(), query);
                expression(in.getRightExpression(), query);
            }
            case IsNullExpression isNull -> expression(isNull.getLeftExpression(), query);
            case IsBooleanExpression bool -> expression(bool.getLeftExpression(), query);
            case ExistsExpression exists -> expression(exists.getRightExpression(), query);
            case NotExpression not -> expression(not.getExpression(), query);
            case SignedExpression signed -> expression(signed.getExpression(), query);
            case Parenthesis group -> expression(group.getExpression(), query);
            case ExpressionList<?> list -> list.forEach(item -> expression(item, query));
            case CaseExpression choice -> {
                expression(choice.getSwitchExpression(), query);
                choice.getWhenClauses().forEach(branch -> expression(branch, query));
                expression(choice.getElseExpression(), query);
            }
            case WhenClause branch -> {
                expression(branch.getWhenExpression(), query);
                expression(branch.getThenExpression(), query);
            }
            case CastExpression cast -> cast(cast, query);
            case ExtractExpression extract -> expression(extract.getExpression(), query);
            case TrimFunction trim -> {
                expression(trim.getExpression(), query);
                expression(trim.getFromExpression(), query);
            }
            case Select subquery -> {
                if (identifiers.cross()) throw reject("unsupported_shape");
                select(subquery, query.ctes, query);
            }
            case LongValue ignored -> { }
            case DoubleValue ignored -> { }
            case StringValue ignored -> { }
            case NullValue ignored -> { }
            case JdbcParameter ignored -> { }
            case DateValue ignored -> { }
            case TimeValue ignored -> { }
            case TimestampValue ignored -> { }
            case DateTimeLiteralExpression ignored -> { }
            case TimeKeyExpression ignored -> { }
            default -> throw reject("unsupported_shape");
        }
    }

    private void binary(BinaryExpression binary, Query query) {
        if (binary instanceof ComparisonOperator comparison
                && (comparison.getOldOracleJoinSyntax() != 0 || comparison.getOraclePriorPosition() != 0))
            throw reject("unsupported_shape");
        expression(binary.getLeftExpression(), query);
        expression(binary.getRightExpression(), query);
    }

    private void cast(CastExpression cast, Query query) {
        if (cast.getColDataType() == null || cast.getColumnDefinitions() != null
                || !BUILT_IN_TYPES.contains(cast.getColDataType().getDataType().toUpperCase(Locale.ROOT)))
            throw reject("unsupported_shape");
        expression(cast.getLeftExpression(), query);
    }

    private void function(Function function, Query query) {
        String name = function.getName().toUpperCase(Locale.ROOT);
        if (function.getMultipartName().size() != 1 || !BUILT_IN_FUNCTIONS.contains(name)
                || function.getNamedParameters() != null || function.getAttribute() != null || function.getKeep() != null)
            throw reject("unsupported_shape");
        if (dialect.rejectsFunction(name)) throw reject("native_syntax");
        var arguments = function.getParameters();
        if (arguments != null) for (int index = 0; index < arguments.size(); index++) {
            var argument = arguments.get(index);
            if ("COUNT".equals(name) && argument.getClass() == AllColumns.class && arguments.size() == 1) continue;
            if (index == 0 && arguments.size() == 2 && "DATE_TRUNC".equals(name) && "h2".equals(identifiers.engine())
                    && argument instanceof Column unit && unit.getTable() == null
                    && H2_TRUNC_UNITS.contains(unit.getColumnName().toUpperCase(Locale.ROOT))) continue; // H2 treats this token as a date unit.
            expression(argument, query);
        }
        order(function.getOrderByElements(), query, false);
    }

    private void analytic(AnalyticExpression analytic, Query query) {
        String name = analytic.getName().toUpperCase(Locale.ROOT);
        if (!BUILT_IN_FUNCTIONS.contains(name) || analytic.getKeep() != null
                || analytic.getWindowName() != null || analytic.getWindowElement() != null)
            throw reject("unsupported_shape");
        if (dialect.rejectsFunction(name)) throw reject("native_syntax");
        if (!("COUNT".equals(name) && analytic.getExpression() != null && analytic.getExpression().getClass() == AllColumns.class))
            expression(analytic.getExpression(), query);
        expression(analytic.getOffset(), query);
        expression(analytic.getDefaultValue(), query);
        expression(analytic.getFilterExpression(), query);
        expression(analytic.getPartitionExpressionList(), query);
        order(analytic.getOrderByElements(), query, false);
        order(analytic.getFuncOrderBy(), query, false);
    }

    private void order(List<OrderByElement> ordering, Query query, boolean outputAliases) {
        if (ordering == null) return;
        for (var order : ordering) {
            if (outputAliases && order.getExpression() instanceof Column column && identifiers.parts(column.getTable()).isEmpty()) {
                String name = identifiers.name(column.getColumnName());
                int definitions = Collections.frequency(query.outputs, name);
                if (definitions > 1) throw reject("ambiguous");
                if (definitions == 1) continue;
            }
            expression(order.getExpression(), query);
        }
    }
}
