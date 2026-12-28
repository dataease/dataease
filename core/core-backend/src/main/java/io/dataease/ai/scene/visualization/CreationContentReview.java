package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Filter;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Query;

import java.util.*;
import java.util.stream.Collectors;

/** Review the first complete content proposal before spending a request on layout.
 * The author may intentionally repeat an indicator or retain a previously agreed scope.
 * Ask the model to check both once, without silently changing an aggregation or a filter.
 */
final class CreationContentReview {
    private CreationContentReview() { }

    private record Indicator(String dataset, String field, String aggregation, Set<Filter> filters, Set<String> controls) { }

    static void check(Plan plan, String request, boolean quotedScope) {
        var charts = plan.charts();
        var issues = new ArrayList<String>();
        var seen = new HashMap<Indicator, Integer>();
        for (int i = 0; i < charts.size(); i++) {
            var chart = charts.get(i);
            if (!"indicator".equals(chart.type()) || chart.metrics().size() != 1 || !chart.dimensions().isEmpty()) continue;
            var metric = chart.metrics().getFirst();
            var controls = plan.queries().stream().filter(query -> query.targets().contains(chart.key()))
                    .map(Query::key).collect(Collectors.toSet());
            var key = new Indicator(chart.datasetId(), metric.fieldId(), metric.aggregation(), Set.copyOf(chart.filters()), controls);
            var first = seen.putIfAbsent(key, i);
            if (first != null) {
                issues.add("charts[" + first + "] 与 charts[" + i + "] 是相同数据源、字段、聚合和筛选范围的指标卡。"
                        + "除非作者明确要求重复展示，保留一张，其余换成可计算的互补指标。不能只改标题、单位或编造公式。"
                        + "若无合适指标，去掉自行补充的重复卡并同步更新 queries.targets。");
                break;
            }
        }
        if (frozenDefault(plan))
            issues.add("查询默认值同时被写成了同一字段的固定筛选，用户切换选项后可能没有结果。"
                    + "若只要求初始选中值，保留 queries.defaults 并移除对应的 charts.filters。仅保留作者独立要求的固定范围。");
        if (!quotedScope && unconfirmedScope(charts, Objects.toString(request, "")))
            issues.add("同一固定 filters 条件限制了整页数据，原话中未找到对应取值。字段说明和枚举只说明有哪些值。"
                    + "请移除自行添加的限制，同步修正标题、basis 和建议，保留交互查询。"
                    + "若有明确依据，请保留条件并在顶层用 fixedFilterQuote 摘录本轮的限定要求，历史已确认的要求继续沿用。");
        if (!issues.isEmpty()) throw new InvalidAnswer(String.join(" ", issues));
    }

    // A first draft has no previous selection to inherit. Different invented values
    // across charts can bypass an identical-page-filter check and silently produce zeroes.
    static void checkNewFilters(List<Chart> charts, String request) {
        String text = Objects.toString(request, "");
        for (int i = 0; i < charts.size(); i++) {
            var chart = charts.get(i);
            if (chart.filters() == null || chart.questions() != null && !chart.questions().isEmpty()) continue;
            for (var filter : chart.filters()) {
                if (filter.values().stream().allMatch(text::contains)) continue;
                throw new InvalidAnswer("charts[" + i + "].filters 含本轮未给出的固定取值。请一并核对所有图表。"
                        + "不要按字段名或示例猜测状态、分类等数据值。需要对比时按原字段分组，保留整页可切换的查询，"
                        + "移除自行添加的固定限制并同步修正标题和依据。若原话明确要求限定统计范围，"
                        + "在页面顶层 fixedFilterQuote 逐字摘录限定要求，不能用整页主题代替。");
            }
        }
    }

    private static boolean frozenDefault(Plan plan) {
        for (var query : plan.queries()) {
            if (query.defaults().isEmpty()) continue;
            for (var chart : plan.charts()) {
                if (!query.targets().contains(chart.key()) || !query.datasetId().equals(chart.datasetId())) continue;
                if (chart.filters().stream().anyMatch(filter -> query.fieldId().equals(filter.fieldId())
                        && Set.of("eq", "in", "between").contains(filter.operator())
                        && filter.values().equals(query.defaults()))) return true;
            }
        }
        return false;
    }

    private static boolean unconfirmedScope(List<Chart> charts, String request) {
        var first = charts.getFirst();
        for (var filter : first.filters()) {
            if (filter.values().stream().allMatch(request::contains)) continue;
            if (charts.stream().allMatch(chart -> Objects.equals(first.datasetId(), chart.datasetId())
                    && chart.filters().contains(filter))) return true;
        }
        return false;
    }
}
