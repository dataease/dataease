package io.dataease.ai.scene.sql;

import io.dataease.extensions.datasource.utils.SqlUtil;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.select.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Describes the author's question and draft through fixed facts. No model text is needed. */
record DatasetSqlDraftExplanation(Topic topic, List<String> outputNames, List<Feature> features) {
    private static final Pattern EXPLAIN = Pattern.compile(
            "(?iu)(?:解释|解釋|说明|說明|什么是|什麼是|含义|含義|有何区别|有何區別|\\b(?:explain|what (?:is|does|are)|how does|difference between)\\b)");
    private static final Pattern REVISION = Pattern.compile(
            "(?iu)(?:生成|改写|改寫|修改|修复|修復|\\b(?:generate|rewrite|modify|fix|revise)\\b)");
    private static final Pattern EXPLICIT_DRAFT = Pattern.compile(
            "(?iu)(?:这(?:条|段)|這(?:條|段)|当前|目前|草稿|\\b(?:this|current|draft|above)\\b)");
    private static final Set<String> AGGREGATES = Set.of("AVG", "COUNT", "MAX", "MIN", "SUM", "STDDEV", "VARIANCE");

    enum Topic {
        DRAFT, UNSUPPORTED, LEFT_JOIN, INNER_JOIN, GROUP_BY, COUNT, WHERE, HAVING, ORDER_BY, DISTINCT, PAGINATION
    }

    enum Feature { SOURCE, FILTER, JOIN, GROUP, AGGREGATE, HAVING, DISTINCT, ORDER, PAGINATION, CTE, SET_OPERATION }

    static boolean requested(String question) {
        return question != null && EXPLAIN.matcher(question).find() && !REVISION.matcher(question).find();
    }

    static DatasetSqlDraftExplanation describe(String question, String basis) {
        if (!requested(question)) return null;
        if (basis == null || basis.isBlank() || !EXPLICIT_DRAFT.matcher(question).find()) {
            var concept = concept(question);
            if (concept != null) return new DatasetSqlDraftExplanation(concept, List.of(), List.of());
        }
        if (basis == null || basis.isBlank()) return null;
        if (basis.length() > 16000 || basis.chars().filter(character -> character == '(').count() > 160)
            return unsupported();
        String prepared = DatasetSqlProposal.parameters(basis);
        if (!SqlUtil.isSingleReadQuery(prepared)) return unsupported();
        try {
            var statement = CCJSqlParserUtil.parse(prepared, parser -> parser.withTimeOut(250).withSquareBracketQuotation(true));
            if (statement instanceof Select select) {
                var plain = DatasetSqlProposal.firstOutputSelect(select);
                if (plain != null) return describe(select, plain);
            }
        } catch (JSQLParserException unparsed) {
            return unsupported();
        }
        return unsupported();
    }

    private static Topic concept(String question) {
        String folded = question.toLowerCase(Locale.ROOT);
        if (folded.contains("left join") || folded.contains("左连接") || folded.contains("左連接")) return Topic.LEFT_JOIN;
        if (folded.contains("inner join") || folded.contains("内连接") || folded.contains("內連接")) return Topic.INNER_JOIN;
        if (folded.contains("group by") || folded.contains("分组") || folded.contains("分組")) return Topic.GROUP_BY;
        if (DatasetSqlAuthorIntent.mentions(question, "count") || folded.contains("计数") || folded.contains("計數")) return Topic.COUNT;
        if (DatasetSqlAuthorIntent.mentions(question, "having")) return Topic.HAVING;
        if (DatasetSqlAuthorIntent.mentions(question, "where")) return Topic.WHERE;
        if (folded.contains("order by") || folded.contains("排序")) return Topic.ORDER_BY;
        if (DatasetSqlAuthorIntent.mentions(question, "distinct") || folded.contains("去重")) return Topic.DISTINCT;
        if (DatasetSqlAuthorIntent.mentions(question, "limit") || folded.contains("分页") || folded.contains("分頁"))
            return Topic.PAGINATION;
        return null;
    }

    private static DatasetSqlDraftExplanation unsupported() {
        return new DatasetSqlDraftExplanation(Topic.UNSUPPORTED, List.of(), List.of());
    }

    private static DatasetSqlDraftExplanation describe(Select select, PlainSelect plain) {
        var names = new ArrayList<String>();
        var features = new ArrayList<Feature>();
        boolean aggregate = false;
        for (var item : plain.getSelectItems()) {
            String output = item.getAlias() != null ? item.getAlias().getName()
                    : item.getExpression() instanceof Column column ? column.getColumnName() : null;
            String name = PhysicalTableCatalog.referenceName(output);
            if (name != null && name.length() <= 256) names.add(name);
            if (item.getExpression() instanceof Function function && AGGREGATES.contains(function.getName().toUpperCase(Locale.ROOT)))
                aggregate = true;
        }
        if (plain.getFromItem() != null) features.add(Feature.SOURCE);
        if (plain.getWhere() != null) features.add(Feature.FILTER);
        if (plain.getJoins() != null && !plain.getJoins().isEmpty()) features.add(Feature.JOIN);
        if (plain.getGroupBy() != null) features.add(Feature.GROUP);
        if (aggregate) features.add(Feature.AGGREGATE);
        if (plain.getHaving() != null) features.add(Feature.HAVING);
        if (plain.getDistinct() != null) features.add(Feature.DISTINCT);
        if (select.getOrderByElements() != null || plain.getOrderByElements() != null) features.add(Feature.ORDER);
        if (select.getLimit() != null || select.getFetch() != null || plain.getLimit() != null
                || plain.getFetch() != null || plain.getTop() != null) features.add(Feature.PAGINATION);
        if (select.getWithItemsList() != null) features.add(Feature.CTE);
        if (select instanceof SetOperationList) features.add(Feature.SET_OPERATION);
        return new DatasetSqlDraftExplanation(Topic.DRAFT, names.stream().limit(12).toList(), List.copyOf(features));
    }
}
