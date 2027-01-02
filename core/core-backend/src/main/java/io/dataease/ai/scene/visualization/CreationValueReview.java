package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.stream.Collectors;

/** Compare the questions answered by plots, independently of their titles, colours and display units. */
final class CreationValueReview {
    private static final Set<String> BREAKDOWNS = Set.of("bar", "bar-horizontal", "pie", "pie-donut",
            "chart-mix-group", "bar-group", "dual", "treemap", "funnel");

    // An unrequested raw percentage must never stand in for a total. An
    // independent suggestion can be discarded only if the data reviewer
    // also confirms it was optional. Protect selected, pinned and linked data.
    static boolean optionalRateCard(Plan page, Chart chart, CreationFindings findings, String request) {
        if (request == null || !Set.of("brief", "indicator").contains(chart.type())
                || page.queries() == null || !page.queries().isEmpty()
                || !chart.dimensions().isEmpty() || chart.metrics().size() != 1
                || page.charts().stream().anyMatch(c -> c.slot() != null)
                || page.charts().stream().filter(c -> c.datasetId().equals(chart.datasetId())
                        && !c.dimensions().isEmpty()).count() < 2) return false;
        var style = page.design();
        if (style == null) return "indicator".equals(chart.type()) && supplementalField(chart, findings, request);
        if (style.report() == null || style.marks() == null) return false;
        if (style.cardImages() != null && style.cardImages().containsKey(chart.key())) return false;
        boolean independent = style.report().rows().stream().anyMatch(row -> row.size() > 1 && row.stream()
                .anyMatch(p -> "card".equals(p.kind()) && chart.key().equals(p.key()) && p.values().size() == 1));
        return independent && supplementalField(chart, findings, request);
    }

    private static boolean supplementalField(Chart chart, CreationFindings findings, String request) {
        String id = chart.metrics().getFirst().fieldId();
        var sources = findings.observations().stream().filter(o -> o.plan.dataset().id().equals(chart.datasetId())).toList();
        // Profiling may try a secondary ratio to see whether the source can
        // support it. Only the reviewer can confirm that it is unsolicited.
        // Protect named, primary and required measures even on a bad reply.
        String text = request.toLowerCase(Locale.ROOT);
        return !sources.isEmpty() && !text.contains(chart.title().toLowerCase(Locale.ROOT))
                && sources.stream().allMatch(obs -> CreationFindings.verified(obs) && obs.plan.tokens().containsKey(id)
                        && !obs.plan.requiredMetrics().contains(id) && !obs.plan.metrics().isEmpty()
                        && !id.equals(obs.plan.primary().fieldId())
                        && !text.contains(obs.plan.field(id).name().toLowerCase(Locale.ROOT)));
    }

    static Plan omitOptionalPanels(Plan plan, Set<String> keys) {
        if (keys.isEmpty()) return plan;
        var remaining = plan.charts().stream().filter(c -> !keys.contains(c.key())).toList();
        var style = plan.design();
        if (style == null) return plan.withCharts(remaining);
        var report = style.report();
        var rows = report.rows().stream()
                .map(row -> row.stream().filter(p -> !keys.contains(p.key())).toList()).toList();
        if (rows.stream().anyMatch(List::isEmpty)) throw new InvalidAnswer("同一行的全部卡片缺少可核实的指标，请重新规划此行。");
        var marks = new LinkedHashMap<>(style.marks());
        keys.forEach(marks::remove);
        var revised = new ScreenReport(report.badge(), report.kicker(), report.period(), report.source(), rows);
        return plan.withCharts(remaining).withDesign(new PageDesign(style.version(), style.pattern(), style.composition(),
                style.intensity(), style.accent(), style.caption(), Map.copyOf(marks), style.asset(),
                style.palettePattern(), style.cardImages(), style.effects(), revised));
    }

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

    // Native lines connect the first dimension. A verified time order on
    // the series axis would otherwise connect unrelated categories instead.
    static Plan alignReferenceTrends(Plan plan, CreationFindings findings) {
        if (findings == null) return plan;
        var charts = new ArrayList<>(plan.charts());
        boolean changed = false;
        for (int i = 0; i < charts.size(); i++) {
            var chart = charts.get(i);
            if (!"line".equals(chart.type()) || chart.limit() != null || !chart.questions().isEmpty()
                    || chart.dimensions().size() != 2 || chart.metrics().size() != 1
                    || order(chart.metrics().getFirst().sort()) != null) continue;
            var group = chart.dimensions().getFirst();
            var time = chart.dimensions().getLast();
            if (group.dateStyle() != null || order(group.sort()) != null || time.dateStyle() == null
                    || order(time.sort()) == null) continue;
            if (findings.observations().stream().noneMatch(o -> supportsTimeline(o, chart, group, time))) continue;
            charts.set(i, new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), List.of(time, group),
                    chart.metrics(), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit()));
            changed = true;
        }
        return changed ? plan.withCharts(List.copyOf(charts)) : plan;
    }

    private static boolean supportsTimeline(CreationObservations source, Chart chart, Dimension group, Dimension time) {
        var scope = source.plan;
        if (source.buckets < 2 || !source.limitations.isEmpty() || !scope.periods().isEmpty()
                || !scope.dataset().id().equals(chart.datasetId()) || scope.time() == null) return false;
        return time.fieldId().equals(scope.time().fieldId()) && time.dateStyle().equals(scope.time().dateStyle())
                && CreationAnalysisPlan.sameFilters(scope.filters(), chart.filters())
                && scope.dataset().fields().stream().anyMatch(f -> f.id().equals(group.fieldId()) && f.deType() != 1);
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
        // A time axis is part of the question. Reversing the two measures
        // or switching between a line and a bar cannot add a new breakdown.
        if (chart.dimensions().size() == 2)
            return chart.metrics().size() == 1 && chart.limit() == null
                    && Set.of("bar", "bar-group", "bar-horizontal", "line", "area").contains(chart.type());
        if (chart.dimensions().size() != 1) return false;
        if (chart.dimensions().getFirst().dateStyle() != null)
            return Set.of("line", "area", "bar", "bar-group", "dual", "chart-mix-group").contains(chart.type());
        return BREAKDOWNS.contains(chart.type());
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
                + "已展示时间趋势时请核对要求的分类是否真的放入 dimensions。增加其他分类分析，不能只改标题、交换指标或添加查询。"
                + "优先用 replaceCharts 换成能回答另一个问题的维度、指标或趋势，保留正确的查询关联。"
                + "分类对比已经齐全时，删除重复项或补充可核实的汇总，不要把保留图合成另一张重复的组合图。"
                + "不需要补图时可移除重复图并同步调整查询目标和分区。作者明确要求多种表现或指定图表数量时，"
                + "保留原图，在顶层 repeatQuote 摘录该项原话。");
    }

    // Tables may usefully complement a plot. A second table with identical
    // columns, formatting, sort and query scope only fills a reference slot.
    private static boolean sameTable(Chart left, Chart right, List<Query> queries) {
        return left.datasetId().equals(right.datasetId()) && left.type().equals(right.type())
                && left.dimensions().equals(right.dimensions()) && left.metrics().equals(right.metrics())
                && Objects.equals(left.limit(), right.limit())
                && CreationAnalysisPlan.sameFilters(left.filters(), right.filters())
                && queries.stream().allMatch(q -> q.targets().contains(left.key()) == q.targets().contains(right.key()));
    }

    private static void duplicateTables(Plan plan, Map<String, String> redundant) {
        var retained = new ArrayList<Chart>();
        for (var chart : plan.charts()) {
            if (!("table".equals(chart.type()) || "detail".equals(chart.type())) || !chart.questions().isEmpty()) continue;
            var first = retained.stream().filter(c -> sameTable(c, chart, plan.queries())).findFirst();
            if (first.isPresent()) redundant.put(chart.key(), first.get().key());
            else retained.add(chart);
        }
    }

    // The planner can offer two native views of the same measure. When the
    // reference has room for both a ranking and a share, retaining the first
    // view of every measure might leave all rankings and no shares (or vice versa).
    // Only choose between already proposed, equivalent views. Never infer
    // that an arbitrary bar can be represented as part of a whole.
    private static void preferReferenceViews(Plan plan, ReferenceDesign reference, Map<String, String> redundant,
                                             Map<String, Chart> retained) {
        var remaining = new HashMap<String, Integer>();
        for (var box : reference.regions()) remaining.merge(box.role(), 1, Integer::sum);
        for (var c : retained.values()) {
            String role = referenceRole(c);
            if (role != null) remaining.merge(role, -1, Integer::sum);
        }
        for (var candidate : plan.charts()) {
            var kept = retained.get(redundant.get(candidate.key()));
            if (kept == null) continue;
            String from = referenceRole(kept);
            String to = referenceRole(candidate);
            if (from == null || to == null || remaining.getOrDefault(from, 0) >= 0
                    || remaining.getOrDefault(to, 0) <= 0) continue;
            var replacement = equivalentView(kept, candidate);
            if (replacement == null) continue;
            retained.remove(kept.key());
            retained.put(candidate.key(), replacement);
            remaining.merge(from, 1, Integer::sum);
            remaining.merge(to, -1, Integer::sum);
        }
    }

    // redundant() already compared source, filters and query controls. A
    // complete distribution may omit the ranking's sort. Carry it across
    // without relaxing a limit, a conflicting order, unit or percentage scale.
    private static Chart equivalentView(Chart kept, Chart candidate) {
        if (kept.limit() != null || candidate.limit() != null || !kept.questions().isEmpty()
                || !candidate.questions().isEmpty() || kept.metrics().size() != 1 || candidate.metrics().size() != 1
                || kept.dimensions().size() != 1 || candidate.dimensions().size() != 1) return null;
        // The same category may be written with an omitted sort or an
        // explicit "none". Never discard a real category ordering.
        var group = kept.dimensions().getFirst();
        var alternative = candidate.dimensions().getFirst();
        if (!group.fieldId().equals(alternative.fieldId()) || !Objects.equals(group.dateStyle(), alternative.dateStyle())
                || !Objects.equals(order(group.sort()), order(alternative.sort()))) return null;
        var first = kept.metrics().getFirst();
        var other = candidate.metrics().getFirst();
        if (!first.fieldId().equals(other.fieldId()) || !Objects.equals(first.aggregation(), other.aggregation())
                || !Objects.equals(first.unit(), other.unit()) || !Objects.equals(first.percentPoints(), other.percentPoints()))
            return null;
        if (order(first.sort()) == null || first.sort().equals(other.sort())) return candidate;
        if (order(other.sort()) != null) return null;
        return new Chart(candidate.key(), candidate.title(), candidate.type(), candidate.datasetId(),
                candidate.dimensions(), kept.metrics(), candidate.filters(), candidate.basis(), candidate.questions());
    }

    private static String order(String value) {
        return "none".equals(value) ? null : value;
    }

    private static String referenceRole(Chart c) {
        return switch (c.type()) {
            case "bar", "bar-horizontal" -> "rank";
            case "pie", "pie-donut" -> "share";
            default -> null;
        };
    }

    static Plan compact(Plan plan) {
        return compact(plan, null);
    }

    /** If a correction still duplicates a question, drop only fully subsumed automatic plots. */
    static Plan compact(Plan plan, ReferenceDesign reference) {
        if (plan.design() != null || plan.charts().stream().anyMatch(c -> c.slot() != null)) return plan;
        var redundant = redundant(plan);
        if (reference != null) duplicateTables(plan, redundant);
        if (redundant.isEmpty()) return plan;
        var retained = new HashMap<String, Chart>();
        for (var c : plan.charts()) {
            if (!redundant.containsKey(c.key())) retained.put(c.key(), c);
        }
        if (reference != null && reference.features().contains("charts"))
            preferReferenceViews(plan, reference, redundant, retained);
        var charts = plan.charts().stream().map(c -> retained.get(c.key())).filter(Objects::nonNull).toList();
        var queries = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var kept = query.targets().stream().filter(retained::containsKey).toList();
            if (kept.isEmpty()) return plan;
            queries.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), query.control(),
                    kept, query.defaults(), query.row()));
        }
        return plan.withContent(charts, List.copyOf(queries));
    }
}
