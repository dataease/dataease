package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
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

    // Check the first page only. A follow-up may intentionally remove the last chart of a dataset.
    // Chart bindings have been decoded. An unused source is identified by its alias, never by
    // substring matching in prose, since different folders may have datasets with identical names.
    static void checkSelectedSources(ObjectNode answer, List<String> selected, List<Dataset> catalog, Map<String, String> aliases) {
        var unused = answer.remove("unusedDatasets");
        if (selected == null || selected.size() < 2 || !answer.path("questions").isEmpty()) return;
        var missing = new LinkedHashSet<>(selected);
        for (var chart : answer.path("charts")) {
            if (!chart.path("questions").isEmpty()) return;
            missing.remove(chart.path("datasetId").textValue());
        }
        if (unused != null && !unused.isNull()) {
            // A list of alias-to-reason objects is equivalent to one map. Consume each
            // missing ID once so duplicates or reasons for a used source cannot pass.
            if (!unused.isContainerNode() || unused.size() > selected.size())
                throw new InvalidAnswer("unusedDatasets 应按未用数据集别名说明具体原因。");
            Iterable<JsonNode> groups = unused.isArray() ? unused : List.of(unused);
            var names = catalog.stream().collect(Collectors.toMap(Dataset::id, Dataset::name));
            if (answer.hasNonNull("advice") && !answer.path("advice").isArray())
                throw new InvalidAnswer("advice 应为文字数组。");
            var notes = answer.withArray("advice");
            for (var group : groups) {
                if (!group.isObject()) throw new InvalidAnswer("unusedDatasets 只填写数据集别名和未用原因。");
                for (var entry : group.properties()) {
                    var id = aliases.get(entry.getKey());
                    var reason = entry.getValue().textValue();
                    if (id == null || entry.getKey().contains("F") || !missing.remove(id)
                            || reason == null || reason.isBlank() || reason.length() > 400)
                        throw new InvalidAnswer("unusedDatasets 只填写确实未用的已选数据集别名和具体原因，每条不超过 400 字。");
                    notes.add("#" + (selected.indexOf(id) + 1) + " · " + names.get(id) + " — " + reason.strip());
                }
            }
        }
        if (missing.isEmpty()) return;
        var tokens = aliases.entrySet().stream().filter(e -> !e.getKey().contains("F") && missing.contains(e.getValue()))
                .map(Map.Entry::getKey).sorted().toList();
        throw new InvalidAnswer("整页方案遗漏了作者已选的数据集 " + tokens
                + "。保留已确定的需求和图表，根据遗漏数据集自己的字段补齐有用的分析，返回完整方案。"
                + "确受作者要求或可用字段限制时，在 unusedDatasets 中按数据集别名逐项说明具体原因。");
    }

    static void check(Plan plan, String request, boolean quotedScope) {
        var charts = plan.charts();
        var issues = new ArrayList<String>();
        // A composition panel displays one heading for both its bound text and its ring.
        // The embedded plot still participates in all source, filter and metric checks.
        var embedded = new HashSet<String>();
        if (plan.design() != null && plan.design().report() != null) {
            for (var row : plan.design().report().rows()) for (var panel : row)
                if ("mix".equals(panel.kind())) embedded.add(panel.plot());
        }
        var byTitle = charts.stream().filter(chart -> !embedded.contains(chart.key()))
                .collect(Collectors.groupingBy(c -> c.title().strip().toLowerCase(Locale.ROOT),
                        Collectors.mapping(Chart::datasetId, Collectors.toSet())));
        if (byTitle.values().stream().anyMatch(sources -> sources.size() > 1))
            issues.add("不同数据集存在同名图表。整页按业务问题分工，避免为每个来源复制一套相同的图。"
                    + "保留每个所选集的有效分析和用户指定的全部内容，同一指标跨集比较时用简短、真实的来源限定词区分。"
                    + "如作者明确要求同名则保留原题，同步更新筛选目标和布局要求。");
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
        if (!quotedScope && unconfirmedScope(charts, Objects.toString(request, "")))
            issues.add("同一固定 filters 条件限制了整页数据，原话中未找到对应取值。字段说明和枚举只说明有哪些值。"
                    + "请移除自行添加的限制，同步修正标题、basis 和建议，保留交互查询。"
                    + "若有明确依据，请保留条件并在顶层用 fixedFilterQuote 摘录本轮的限定要求，历史已确认的要求继续沿用。");
        if (!issues.isEmpty()) throw new InvalidAnswer(String.join(" ", issues));
    }

    // Unlike a style suggestion, an impossible intersection remains invalid after a corrective reply.
    static boolean conflictingPeriods(List<Filter> filters) {
        var periods = new HashMap<List<String>, String>();
        for (var filter : filters) {
            String grain = filter.periodGranularity();
            if (grain == null) continue;
            var period = filter.values().getFirst();
            var existing = periods.putIfAbsent(List.of(filter.fieldId(), grain), period);
            if (existing != null && !period.equals(existing)) return true;
        }
        return false;
    }

    static void checkPeriods(List<Chart> charts) {
        for (var chart : charts) {
            if (chart.filters() != null && conflictingPeriods(chart.filters()))
                throw new InvalidAnswer("同一日期字段上互斥的 period 经过且运算会导致空图。最近两期变化分析使用一条连续时间轴，"
                        + "不要同时绑定本期和上期。仅在作者明确要求固定日历范围时才限制图表日期。");
        }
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

    // Validate the expanded plan, including inherited pageSpec conditions. Run
    // this after each correction. A retry can otherwise reintroduce a frozen
    // selector, or turn the only axis of a trend into a single point.
    static void checkScopes(Plan plan) {
        var issues = new ArrayList<String>();
        for (int i = 0; i < plan.charts().size(); i++) {
            var chart = plan.charts().get(i);
            if (!Set.of("line", "area").contains(chart.type()) || chart.dimensions().size() != 1) continue;
            if (fixedValue(chart, chart.dimensions().getFirst().fieldId())) {
                issues.add("charts[" + i + "] 把唯一趋势维度固定成单个值，最多只能画一个点。"
                        + "检查 pageSpec.commonFilters 以及各图 filters。若指标卡限定单期而趋势跨期，"
                        + "去掉该公共条件，只给相应指标卡保留局部筛选，趋势保留完整的分析范围。"
                        + "若作者要求全页固定范围，保留限定，用范围内可变化的维度或合适的其他图型。");
                break;
            }
        }
        if (frozenDefault(plan))
            issues.add("查询默认值同时被写成了同一字段的固定筛选，用户切换选项后可能没有结果。"
                    + "若只要求初始选中值，保留 queries.defaults 并移除对应的 charts.filters。仅保留作者独立要求的固定范围。");
        else if (plan.queries().stream().anyMatch(query -> plan.charts().stream().anyMatch(chart ->
                query.targets().contains(chart.key()) && query.datasetId().equals(chart.datasetId())
                        && fixedValue(chart, query.fieldId()))))
            issues.add("查询目标把同一字段固定成了单个值，其他选项会把图表查空。保留作者要求的固定指标和标题，"
                    + "从 queries.targets 排除这些固定图，只关联范围可变化的图表。未要求交互查询则移除该查询组件，设 queries=[]。"
                    + "若作者只要求初始选中，改用 queries.defaults，移除重复的固定条件。");
        if (!issues.isEmpty()) throw new InvalidAnswer(String.join(" ", issues));
    }

    // Ranges, including a selected year of a finer-grained date field, can
    // contain several distinct values and remain eligible for interaction.
    static boolean fixedValue(Chart chart, String field) {
        return chart.filters() != null && chart.filters().stream().anyMatch(filter ->
                field.equals(filter.fieldId()) && Set.of("eq", "in").contains(filter.operator())
                        && filter.values().size() == 1);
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
