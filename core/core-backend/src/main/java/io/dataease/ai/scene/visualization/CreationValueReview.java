package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.stream.Collectors;

/** Compare the questions answered by plots, independently of their titles, colours and display units. */
final class CreationValueReview {
    private static final Set<String> BREAKDOWNS = Set.of("bar", "bar-horizontal", "pie", "pie-donut",
            "chart-mix-group", "bar-group", "dual", "treemap");
    private record Measure(String id, String aggregation) { }
    private record Grain(String field, String dateStyle) { }
    private record Question(Chart chart, List<Grain> groups, Set<Measure> measures, Set<String> controls) {
        boolean fixedBreakdown() {
            return groups.size() == 1 && CreationContentReview.fixedValue(chart, groups.getFirst().field());
        }

        boolean sameScope(Question other) {
            return chart.datasetId().equals(other.chart.datasetId()) && controls.equals(other.controls)
                    && CreationAnalysisPlan.sameFilters(chart.filters(), other.chart.filters());
        }

        boolean samePopulation(Question other) {
            return groups.equals(other.groups) && sameScope(other);
        }

        boolean covers(Question other) {
            // A permanent single-category filter makes a breakdown equivalent to
            // its scalar KPI. An interactive default or a sampled category does not.
            if (!groups.equals(other.groups) && !(groups.isEmpty() && other.fixedBreakdown())) return false;
            if (!sameScope(other) || !measures.containsAll(other.measures)) return false;
            if (chart.limit() == null || other.chart.limit() == null)
                return chart.limit() == null && other.chart.limit() == null;
            // A shorter prefix of the same ordered ranking adds no information.
            // Keep opposite directions, differently sorted groups, and full-population comparisons.
            if (chart.metrics().size() != 1 || other.chart.metrics().size() != 1
                    || chart.limit() < other.chart.limit()) return false;
            String order = chart.metrics().getFirst().sort();
            return ("asc".equals(order) || "desc".equals(order)) && order.equals(other.chart.metrics().getFirst().sort());
        }
    }

    private CreationValueReview() { }

    private static List<Question> questions(Plan plan) {
        var questions = new ArrayList<Question>();
        for (var c : plan.charts()) {
            if (c.metrics().isEmpty() || !eligible(c)) continue;
            var groups = c.dimensions().stream().map(d -> new Grain(d.fieldId(), d.dateStyle())).toList();
            var measures = c.metrics().stream().map(m -> new Measure(m.fieldId(), m.aggregation())).collect(Collectors.toSet());
            var controls = plan.queries().stream().filter(q -> q.targets().contains(c.key())).map(Query::key).collect(Collectors.toSet());
            questions.add(new Question(c, groups, measures, controls));
        }
        // Prefer a plot containing a second measure over an identical single-metric ranking.
        return questions;
    }

    /** Unordered GROUP BY results can reverse two adjacent legends, even on refresh.
     * Use a shared native category order without fixing any observed values in the plan. */
    static Plan alignPieCategories(Plan plan) {
        var pies = questions(plan).stream().filter(q -> {
            var c = q.chart;
            return ("pie".equals(c.type()) || "pie-donut".equals(c.type())) && c.limit() == null
                    && c.questions().isEmpty() && c.dimensions().getFirst().sort() == null
                    && c.metrics().stream().allMatch(m -> m.sort() == null);
        }).toList();
        if (pies.size() < 2) return plan;
        var paired = new HashSet<String>();
        for (var pie : pies) {
            if (pies.stream().anyMatch(other -> other != pie && pie.samePopulation(other))) paired.add(pie.chart.key());
        }
        if (paired.isEmpty()) return plan;
        return plan.withCharts(plan.charts().stream().map(c -> {
            if (!paired.contains(c.key())) return c;
            var category = c.dimensions().getFirst();
            var ordered = new Dimension(category.fieldId(), category.dateStyle(), "asc");
            return new Chart(c.key(), c.title(), c.type(), c.datasetId(), List.of(ordered), c.metrics(),
                    c.filters(), c.basis(), c.questions(), c.slot(), c.limit());
        }).toList());
    }

    static Map<String, String> redundant(Plan plan) {
        return redundant(questions(plan));
    }

    private static Map<String, String> redundant(List<Question> questions) {
        questions.sort(Comparator.comparingInt((Question q) -> q.measures.size())
                .thenComparingInt(q -> Objects.requireNonNullElse(q.chart.limit(), 0)).reversed()
                .thenComparing(Question::fixedBreakdown));
        var retained = new ArrayList<Question>();
        var duplicates = new LinkedHashMap<String, String>();
        for (var q : questions) {
            var richer = retained.stream().filter(prior -> prior.covers(q)).findFirst();
            if (richer.isEmpty()) retained.add(q);
            else duplicates.put(q.chart.key(), richer.get().chart.key());
        }
        return duplicates;
    }

    private static boolean eligible(Chart chart) {
        if (chart.dimensions().isEmpty()) return "indicator".equals(chart.type());
        // Tables can expose exact values. Time series and drill-downs answer different questions.
        return chart.dimensions().size() == 1 && BREAKDOWNS.contains(chart.type())
                && chart.dimensions().getFirst().dateStyle() == null;
    }

    static void suggest(Plan plan) {
        var questions = questions(plan);
        var fixed = questions.stream().filter(Question::fixedBreakdown).map(q -> q.chart.key()).toList();
        if (!fixed.isEmpty())
            throw new InvalidAnswer(String.join("、", fixed) + " 的唯一分组字段已被固定为一个值，无法比较类别。"
                    + "保留筛选和查询范围，用 replaceCharts 改为其他有信息量的分类、趋势或尚未展示的指标。"
                    + "已有同口径指标时可移除该图并同步查询目标和分区。"
                    + "仅当作者明确指定这种展示时，在顶层 repeatQuote 摘录对应原话。");
        var repeated = redundant(questions);
        if (repeated.isEmpty()) return;
        var pairs = repeated.entrySet().stream().limit(5)
                .map(e -> e.getKey() + " 的数据已包含在 " + e.getValue()).toList();
        throw new InvalidAnswer("重复分析：" + String.join("、", pairs) + "。按数据集、筛选、时间粒度和聚合已核对。"
                + "同一排序的较短榜单也会重复。保留作者要求的项数，不新增同向截短的排名。"
                + "优先用 replaceCharts 换成能回答另一个问题的维度、指标或趋势，保留正确的查询关联。"
                + "不需要补图时可移除重复图并同步调整查询目标和分区。作者明确要求多种表现或指定图表数量时，"
                + "保留原图，在顶层 repeatQuote 摘录该项原话。");
    }

    /** If a correction still duplicates a question, drop only fully subsumed automatic plots. */
    static Plan compact(Plan plan) {
        if (plan.design() != null || plan.charts().stream().anyMatch(c -> c.slot() != null)) return plan;
        var redundant = redundant(plan);
        if (redundant.isEmpty()) return plan;
        var charts = plan.charts().stream().filter(c -> !redundant.containsKey(c.key())).toList();
        var queries = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var kept = query.targets().stream().filter(key -> !redundant.containsKey(key)).toList();
            if (kept.isEmpty()) return plan;
            queries.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), query.control(),
                    kept, query.defaults(), query.row()));
        }
        return plan.withContent(charts, List.copyOf(queries));
    }
}
