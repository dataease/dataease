package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringDisplayUnit;
import io.dataease.i18n.Translator;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Preserve independently meaningful aggregates when a comparison lacks a usable grouping. */
final class ReferenceMetricCards {
    private ReferenceMetricCards() { }

    // The observed row count comes from count(*), not a sampled preview.
    // It is presentation evidence for this scope only. In particular it never
    // changes the global singleRow flag or any aggregate in the proposed plan.
    private static boolean oneRecord(CreationObservations source) {
        return Long.valueOf(1).equals(source.rows) && source.plan.periods().isEmpty()
                && source.limitations.isEmpty();
    }

    record CardSource(String source, int measures, boolean filtered) { }

    static List<CardSource> cardSources(CreationFindings findings) {
        return findings.observations().stream().filter(ReferenceMetricCards::oneRecord)
                .map(s -> new CardSource(s.plan.alias(), (int) s.plan.dataset().fields().stream()
                        .filter(CreationBrief::measure).count(), !s.plan.filters().isEmpty()))
                .filter(s -> s.measures() >= 3).toList();
    }

    // A layout can have many analytic positions while a model returns just
    // the top strip of KPIs. Only offer dimensions observed at the same scope.
    // A category count alone does not prove a complete distribution.
    private static final Set<String> ANALYTIC = Set.of("rank", "trend", "share", "plot", "table", "map");

    private static List<String> observedAxes(CreationObservations source, List<Chart> charts, boolean unusedOnly) {
        if (source.rows == null || source.rows < 2 || !source.plan.periods().isEmpty()
                || source.limitations.contains("changed") || source.limitations.contains("unavailable"))
            return List.of();
        var matching = charts.stream().filter(c -> source.plan.dataset().id().equals(c.datasetId())
                && CreationAnalysisPlan.sameFilters(source.plan.filters(), c.filters())).toList();
        if (matching.isEmpty()) return List.of();
        var axes = new LinkedHashSet<String>();
        if (source.buckets >= 2 && source.plan.time() != null) axes.add(source.plan.time().fieldId());
        axes.addAll(source.contributors.keySet());
        axes.addAll(source.leaders.keySet());
        if (unusedOnly) {
            for (var chart : matching)
                for (var dimension : chart.dimensions()) axes.remove(dimension.fieldId());
        }
        return axes.stream().map(source.plan.tokens()::get).filter(Objects::nonNull).toList();
    }

    private static void suggestBreakdowns(List<Chart> charts, CreationFindings findings,
                                          List<ReferenceBox> regions, List<String> issues) {
        long slots = regions.stream().filter(r -> ANALYTIC.contains(r.role())).count();
        long grouped = charts.stream().filter(c -> !c.dimensions().isEmpty()).count();
        if (slots == 0 || grouped > 1 || grouped * 4 >= slots) return;
        var axes = new ArrayList<String>();
        for (var source : findings.observations()) {
            var unused = observedAxes(source, charts, true);
            if (!unused.isEmpty()) axes.add(source.plan.alias() + "（" + String.join("、", unused) + "）");
        }
        if (axes.isEmpty()) return;
        issues.add("参考图有 " + slots + " 个分析位置，当前只有 " + grouped + " 张带维度的图表。"
                + String.join("，", axes) + " 在原筛选下有已核实且尚未展示的时间或分类维度。"
                + "请对照 analysisProfile 和各分区补全趋势、分组比较或明细，保留总体指标、原筛选和统计口径。"
                + "逐个核对去重计数对应的标识字段，不要将不同统计对象绑定到同一字段。"
                + "没有可靠依据时合并空位，不拆分或累加比率、去重数。");
    }

    // A wide filter strip is a useful cue. A small label or an isolated
    // badge in the reference should not cause a new page-wide control.
    private static void suggestQueryStrip(Plan plan, CreationFindings findings, List<ReferenceBox> regions,
                                          List<String> issues) {
        if (!plan.queries().isEmpty() || regions.stream().noneMatch(r -> "query".equals(r.role())
                && r.w() >= 500 && r.w() >= 3 * r.h())) return;
        for (var source : findings.observations()) {
            if (!source.plan.filters().isEmpty() || !source.limitations.isEmpty()) continue;
            var axes = observedAxes(source, plan.charts(), false);
            if (axes.isEmpty()) continue;
            issues.add("参考图有通栏查询区。请核对 " + source.plan.alias() + " 的时间或分类维度 "
                    + String.join("、", axes) + "。若适用，用 queries 提供可操作的筛选，关联同源且适用的图表。"
                    + "不从图片搬入具体筛选值，不设置默认值或固定条件。作者明确不要筛选或无合适维度时保留原方案。");
            return;
        }
    }

    // A first-proposal nudge only. The author may have requested a particular
    // view or count. Never manufacture totals, remove groupings or add fields.
    static void suggestOverview(Open open, Plan plan, CreationFindings findings) {
        if (!CreationBrief.placed(open)) return;
        var charts = plan.charts();
        var issues = new ArrayList<String>();
        var regions = open.creative().reference().regions();
        long cards = regions.stream().filter(r -> "metric".equals(r.role())).count() + CreationBrief.subjectCards(open);
        long supplied = charts.stream().filter(c -> "indicator".equals(c.type())).count();
        int capacity = CreationBrief.referenceChartCount(open);
        if (cards > 0 && capacity >= 5 && supplied > cards + 2 && charts.size() > capacity + 1) {
            issues.add("参考中共 " + capacity + " 个图表位置，其中 " + cards + " 个数值位。当前有 "
                    + supplied + " 张指标卡，挤占了分析图空间。请重新分配，保留作者点名的内容、"
                    + "已核实的构成和比较、所有来源与查询关联，优先精简与现有图表重复的次要数字。"
                    + "有足够明细时用表格或比较图承接真实条目，不必列出宽表每个字段。");
        }
        if (cards >= 3 && charts.stream().noneMatch(c -> "indicator".equals(c.type()) || "brief".equals(c.type()))
                && charts.stream().flatMap(c -> items(c.metrics(), 16).stream()).map(Metric::fieldId).distinct().limit(2).count() == 2) {
            issues.add("参考设计有 " + cards + " 个指标位置，本次没有总览卡。若有可独立汇总的度量，"
                    + "用 indicator 恢复这组指标，使用原有筛选和经核对的总体口径。不要相加各分组的去重数或比率。");
        }
        if (regions.stream().anyMatch(r -> "metric".equals(r.role()) && "primary".equals(r.type()))
                && charts.stream().noneMatch(c -> "indicator".equals(c.type()))) {
            issues.add("参考主视觉为大数字。若存在可核实的总体度量，请将最重要的总体 indicator 排在首位，"
                    + "主区域不能用明细表代替。保留其他已核实的图表和筛选。");
        }
        if (regions.stream().anyMatch(r -> "share".equals(r.role()))
                && charts.stream().noneMatch(c -> "pie".equals(c.type()) || "pie-donut".equals(c.type()))
                && charts.stream().anyMatch(c -> "bar".equals(c.type()) && items(c.dimensions(), 16).size() == 1
                    && items(c.metrics(), 16).size() == 1 && "sum".equals(c.metrics().getFirst().aggregation()))) {
            issues.add("参考图有构成区。若分类互斥完整且数值非负可加，请优先使用 pie 展示其比重，原值可在表格中核对。"
                    + "百分率、增速或含负值的类别仍用原有比较图，不能当成构成。");
        }
        if (findings != null) {
            suggestBreakdowns(charts, findings, regions, issues);
            suggestQueryStrip(plan, findings, regions, issues);
            long details = regions.stream().filter(r -> "table".equals(r.role())).count();
            if (details > 0) suggestDetails(charts, findings, details).ifPresent(issues::add);
            int spaces = capacity;
            boolean sparse = spaces >= 6 && charts.size() * 5 < spaces * 4;
            for (var source : findings.observations()) {
                if (!oneRecord(source)) continue;
                var dataset = source.plan.dataset();
                var id = dataset.id();
                var matching = charts.stream().filter(c -> id.equals(c.datasetId())
                        && CreationAnalysisPlan.sameFilters(source.plan.filters(), c.filters())).toList();
                if (matching.isEmpty()) continue;
                if (CreationBrief.nativeTemplate(open) && supplied > cards + 1
                        && matching.stream().noneMatch(NativeTemplateContent::comparison)
                        && !NativeMeasureSeries.available(dataset, charts).isEmpty()) {
                    issues.add(source.plan.alias() + " 只有一个年度，但有多个可比较的同单位字段。原模板有宽图位置，"
                            + "请保留独立的核心指标，把不同分项的同类度量以统计年为单一维度，放到一张多度量 bar，"
                            + "按实际字段与单位保留系列，不做合计或跨年趋势。大面板优先做构成、比较、排名而非放大单一数字。");
                }
                if (sparse && dataset.fields().stream().filter(CreationBrief::measure).count() >= spaces) {
                    issues.add("参考分区可放 " + spaces + " 张图，已有 " + charts.size() + " 张。"
                            + source.plan.alias() + " 在本次分析条件下为单行宽表。保持筛选条件，优先规划 "
                            + cards + " 个有依据的独立指标。复核已授权的其他数值字段，"
                            + "优先用有明确口径的不同指标替代没有数据的地图、历史趋势，保留侧栏和中心分区。"
                            + "不要重复同一指标、虚构地区或期间，内容不足可合并。");
                    sparse = false;
                }
                if (matching.stream().anyMatch(c -> !(CreationBrief.nativeTemplate(open) && NativeTemplateContent.comparison(c))
                        && !items(c.dimensions(), 16).isEmpty()
                        && Set.of("line", "dual", "bar", "table", "detail").contains(c.type()))) {
                    issues.add(source.plan.alias() + " 在该筛选范围已核实只有一条记录，分组后也只能产生一个点或一行。"
                            + "除非作者要求明细，否则将其可读数值列改为各自独立的 indicator，保留原值、单位及原筛选。"
                            + "趋势、比较或表格请使用合适的多行来源，不增加辅助计数或无依据的聚合。");
                }
            }
        }
        if (!issues.isEmpty()) throw new InvalidAnswer(String.join(" ", issues)
                + "复核本轮原话，作者的明确要求、图型和数量优先。若有限定或没有合适数据，可保持原方案。"
                + "返回完整 JSON，保留正确的分析、来源和查询关联。");
    }

    // Check each observed source in the final scope. A table for one source
    // need not satisfy every distinct detail panel on a reference page.
    private static Optional<String> suggestDetails(List<Chart> charts, CreationFindings findings, long capacity) {
        long placed = charts.stream().filter(ReferenceMetricCards::table).count();
        if (placed >= capacity) return Optional.empty();
        var candidates = new LinkedHashSet<String>();
        for (var source : findings.observations()) {
            if (source.rows == null || source.rows <= 1 || !source.limitations.isEmpty()) continue;
            var items = charts.stream().filter(c -> source.plan.dataset().id().equals(c.datasetId())
                    && CreationAnalysisPlan.sameFilters(source.plan.filters(), c.filters())).toList();
            if (items.stream().anyMatch(ReferenceMetricCards::table)) continue;
            if (items.stream().anyMatch(c -> !c.dimensions().isEmpty() && !c.metrics().isEmpty()))
                candidates.add(source.plan.alias());
            if (candidates.size() >= capacity - placed) break;
        }
        if (candidates.isEmpty()) return Optional.empty();
        return Optional.of("参考图有 " + capacity + " 个明细区域，现有 " + placed + " 张表。"
                + String.join("、", candidates) + " 在当前筛选下已核实有多行记录。"
                + "若图只展示比重，可保留构成图，用原有类别与金额做原值表。也可用带补充字段的明细核对排名。"
                + "优先保留不同来源的明细，不能人为增加记录数。没有互补信息时可保留原图表，避免重复。");
    }

    private static boolean table(Chart chart) {
        return "table".equals(chart.type()) || "detail".equals(chart.type());
    }

    // The analyst may have explored a different period. Only a verified native
    // chart binding can authorize a second observation under the final filters.
    static Map<String, CreationAnalysisPlan> checkScopes(Plan plan, CreationFindings findings,
                                                        List<Dataset> catalog, Map<String, String> aliases) {
        var extra = new LinkedHashMap<String, CreationAnalysisPlan>();
        for (var chart : plan.charts()) {
            if (!flexible(chart) || chart.dimensions().size() != 1 || chart.metrics().size() != 1
                    || !Set.of("line", "bar").contains(chart.type()) || extra.containsKey(chart.datasetId())) continue;
            if (findings.observations().stream().anyMatch(s -> s.plan.dataset().id().equals(chart.datasetId())
                    && CreationAnalysisPlan.sameFilters(s.plan.filters(), chart.filters()))) continue;
            var probe = CreationAnalysisPlan.forChart(chart, catalog, aliases);
            if (probe != null) extra.put(chart.datasetId(), probe);
        }
        // A wide table may refer to a different filtered year than the
        // exploration. Reuse an authorized metric with that exact scope.
        for (var chart : plan.charts()) {
            if (!"detail".equals(chart.type()) || !flexible(chart) || chart.dimensions().size() < 4
                    || extra.containsKey(chart.datasetId())) continue;
            if (findings.observations().stream().anyMatch(s -> s.plan.dataset().id().equals(chart.datasetId())
                    && CreationAnalysisPlan.sameFilters(s.plan.filters(), chart.filters()))) continue;
            plan.charts().stream().filter(c -> "indicator".equals(c.type()) && c.datasetId().equals(chart.datasetId())
                            && CreationAnalysisPlan.sameFilters(c.filters(), chart.filters()))
                    .map(c -> CreationAnalysisPlan.forChart(c, catalog, aliases)).filter(Objects::nonNull).findFirst()
                    .ifPresent(probe -> extra.put(chart.datasetId(), probe));
        }
        return extra;
    }

    static Plan expand(Plan plan, Map<String, Map<String, Field>> catalog) {
        return expand(plan, catalog, null);
    }

    // Only an unrestricted, complete source count can prove that a chart
    // cannot have a second point. A preview limit or one row per group cannot.
    // A lone group is not a trend. Keep different measures in the author's
    // own units without making them share an arbitrary horizontal axis.
    static Plan snapshotValues(Plan plan, CreationFindings findings) {
        if (findings == null || plan.design() != null) return plan;
        var sources = new HashMap<String, Map<String, Field>>();
        var split = new HashMap<String, List<Metric>>();
        for (var observation : findings.observations()) {
            var source = observation.plan;
            if (!observation.singleRow() || !observation.limitations.isEmpty() || source.requiredTime()
                    || !source.requestedGroups().isEmpty() || source.stages() != null || !source.series().isEmpty())
                continue;
            var id = source.dataset().id();
            var fields = new HashMap<String, Field>();
            source.dataset().fields().forEach(f -> fields.put(f.id(), f));
            for (var chart : plan.charts()) {
                if (!id.equals(chart.datasetId()) || !chart.filters().isEmpty() || !flexible(chart)
                        || chart.dimensions().size() != 1 || chart.metrics().isEmpty()
                        || !Set.of("bar", "bar-horizontal", "dual", "chart-mix-group", "area", "line").contains(chart.type())
                        || !independentValues(chart.metrics(), fields, true)) continue;
                // A set of comparable bars can be useful even within one year.
                if (NativeTemplateContent.comparison(chart)
                        || "bar-horizontal".equals(chart.type()) && chart.metrics().size() > 1) continue;
                sources.put(id, fields);
                split.put(chart.key(), chart.metrics());
            }
        }
        return split.isEmpty() ? plan : expand(plan, sources, split.keySet(), split);
    }

    static Plan singleRowValues(Plan plan, CreationFindings findings) {
        return singleRowValues(plan, findings, false);
    }

    static Plan singleRowValues(Plan plan, CreationFindings findings, boolean template) {
        if (findings == null) return plan;
        var sources = new HashMap<String, Map<String, Field>>();
        var verified = new HashSet<String>();
        var headings = new HashMap<String, String>();
        for (var observation : findings.observations()) {
            if (!oneRecord(observation)) continue;
            var dataset = observation.plan.dataset();
            var fields = new LinkedHashMap<String, Field>();
            dataset.fields().forEach(field -> fields.put(field.id(), field));
            for (var chart : plan.charts()) {
                if (dataset.id().equals(chart.datasetId())
                        && CreationAnalysisPlan.sameFilters(observation.plan.filters(), chart.filters())
                        && chart.filters().stream().allMatch(f -> Set.of("eq", "in").contains(f.operator())
                            && f.values().size() == 1 && (f.latestCompleteYear() == null || f.latestCompleteYear().isEmpty()))) {
                    // One category can still show several directly comparable bars.
                    if (template && NativeTemplateContent.comparison(chart)) continue;
                    verified.add(chart.key());
                    sources.put(dataset.id(), fields);
                    // A verified snapshot year already shown in the heading
                    // need not force an entire one-record table to stay.
                    var year = observation.year;
                    if (year != null && "snapshot".equals(year.mode())
                            && ReferenceYearScope.mentions(plan.name(), year.value())
                            && plan.queries().stream().noneMatch(q -> q.targets().contains(chart.key())))
                        headings.put(chart.key(), year.field());
                }
            }
        }
        if (verified.isEmpty()) return plan;
        var expanded = expand(plan, sources, verified);
        // After splitting, some table columns can already be individually
        // represented by native cards. Compute the difference in this scope.
        var remaining = new HashMap<String, List<Metric>>();
        for (var chart : expanded.charts()) {
            if (!verified.contains(chart.key())) continue;
            var year = headings.get(chart.key());
            if ("detail".equals(chart.type())) {
                var values = detailValues(expanded, chart, sources.get(chart.datasetId()), year);
                values.ifPresent(metrics -> remaining.put(chart.key(), metrics));
            } else if ("table".equals(chart.type()) && year != null) {
                var values = annualValues(expanded, chart, sources.get(chart.datasetId()), year);
                values.ifPresent(metrics -> remaining.put(chart.key(), metrics));
            }
        }
        if (remaining.isEmpty()) return expanded;
        return expand(expanded, sources, remaining.keySet(), remaining);
    }

    // A verified single-year snapshot can be wider than the reference
    // side column. Only unfold a short set of independently labelled
    // measures when the heading already supplies its sole grouping key.
    private static Optional<List<Metric>> annualValues(Plan plan, Chart chart, Map<String, Field> fields, String year) {
        if (!flexible(chart) || chart.dimensions().size() != 1 || chart.metrics().isEmpty()) return Optional.empty();
        var group = chart.dimensions().getFirst();
        if (!year.equals(group.fieldId()) || group.dateStyle() != null
                || group.sort() != null && !"none".equals(group.sort())) return Optional.empty();
        var covered = displayedValues(plan, chart);
        var values = chart.metrics().stream().filter(m -> !covered.contains(m)).toList();
        if (values.isEmpty()) return Optional.of(values);
        if (covered.isEmpty() || chart.metrics().size() < 3 || values.size() > 4
                || !independentValues(chart.metrics(), fields, true)) return Optional.empty();
        return Optional.of(values);
    }

    private static Set<Metric> displayedValues(Plan plan, Chart detail) {
        var covered = new HashSet<Metric>();
        for (var chart : plan.charts()) {
            if (!"indicator".equals(chart.type()) || !chart.datasetId().equals(detail.datasetId())
                    || !chart.dimensions().isEmpty() || chart.metrics().size() != 1
                    || !CreationAnalysisPlan.sameFilters(chart.filters(), detail.filters())
                    || plan.queries().stream().anyMatch(q ->
                        q.targets().contains(detail.key()) != q.targets().contains(chart.key()))) continue;
            var m = chart.metrics().getFirst();
            if (Set.of("min", "max", "sum", "avg").contains(Objects.toString(m.aggregation(), ""))) covered.add(m);
        }
        return covered;
    }

    // This only runs on a complete count of one. Keep a table if it contains
    // any free dimension, unsupported expression, sort or unique context.
    // A count of a field does not stand for its original value.
    private static Optional<List<Metric>> detailValues(Plan plan, Chart detail, Map<String, Field> fields,
                                                       String snapshotField) {
        if (!flexible(detail) || !detail.metrics().isEmpty() || detail.dimensions().isEmpty()) return Optional.empty();
        var covered = displayedValues(plan, detail);
        var values = new ArrayList<Metric>();
        int measures = 0;
        for (var column : detail.dimensions()) {
            var f = fields.get(column.fieldId());
            if (f == null || f.agg() || f.parameterized() || "-1".equals(f.id())
                    || column.dateStyle() != null || column.sort() != null) return Optional.empty();
            if (!"q".equals(f.groupType())) {
                boolean pinned = detail.filters().stream().anyMatch(filter -> filter.fieldId().equals(f.id())
                        && filter.values().size() == 1 && !filter.values().getFirst().isBlank()
                        && plan.name() != null && (CreationYear.yearColumn(f)
                            ? ReferenceYearScope.mentions(plan.name(), filter.values().getFirst())
                            : plan.name().contains(filter.values().getFirst())));
                if (pinned || f.id().equals(snapshotField)) continue;
                return Optional.empty();
            }
            measures++;
            if (covered.stream().anyMatch(metric -> f.id().equals(metric.fieldId()))) continue;
            if (f.deType() != 2 && f.deType() != 3 || f.name() == null || f.name().isBlank()) return Optional.empty();
            String unit = AuthoringDisplayUnit.declaredUnit(f.name(), "max");
            var value = new Metric(f.id(), "max", unit, "%".equals(unit) ? f.percentPoints() : null);
            if (label(f, value).length() > 100) return Optional.empty();
            values.add(value);
        }
        if (measures == 0 || !values.isEmpty() && (measures < 3 || values.size() > 4 || covered.isEmpty()))
            return Optional.empty();
        return Optional.of(List.copyOf(values));
    }

    private static Plan expand(Plan plan, Map<String, Map<String, Field>> catalog, Set<String> verified) {
        return expand(plan, catalog, verified, Map.of());
    }

    private static Plan expand(Plan plan, Map<String, Map<String, Field>> catalog, Set<String> verified,
                               Map<String, List<Metric>> detailValues) {
        boolean singleRow = verified != null;
        var charts = items(plan.charts(), 64);
        var queries = items(plan.queries(), 32);
        var reserved = new HashSet<String>();
        charts.forEach(chart -> reserved.add(chart.key()));
        for (var query : queries) {
            reserved.add(query.key());
            reserved.addAll(items(query.targets(), 64));
        }
        var groups = new HashMap<String, List<String>>();
        var result = new ArrayList<Chart>();
        for (var chart : charts) {
            var source = catalog.get(chart.datasetId());
            var detail = detailValues.get(chart.key());
            if (source == null || singleRow && !verified.contains(chart.key())
                    || detail == null && !canSplit(chart, source, singleRow)) {
                result.add(chart);
                continue;
            }
            var keys = new ArrayList<String>();
            int next = 1;
            var metrics = detail == null ? chart.metrics() : detail;
            for (var metric : metrics) {
                String key = chart.key();
                if (!keys.isEmpty()) {
                    do key = "referenceMetric" + next++; while (!reserved.add(key));
                }
                keys.add(key);
                var slot = chart.slot();
                if (slot != null) slot = new CreationSlot(slot.row(),
                        Math.max(1, slot.weight() / metrics.size()), false, null);
                var field = source.get(metric.fieldId());
                String title = singleRow || metrics.size() > 1 ? label(field, metric) : chart.title();
                String basis = singleRow && chart.filters().isEmpty()
                        ? Translator.get("i18n_ai_visualization_single_value", field.name()) : chart.basis();
                result.add(new Chart(key, title, "indicator", chart.datasetId(), List.of(), List.of(metric),
                        chart.filters(), basis, List.of(), slot));
            }
            groups.put(chart.key(), keys);
        }
        if (groups.isEmpty() || result.size() > 64) return plan;
        var linked = queries.stream().map(q -> new Query(q.key(), q.title(), q.datasetId(), q.fieldId(), q.control(),
                items(q.targets(), 64).stream().flatMap(key -> groups.getOrDefault(key, List.of(key)).stream()).toList(),
                q.defaults(), q.row())).toList();
        return plan.withContent(List.copyOf(result), linked);
    }

    private static boolean flexible(Chart c) {
        return c.limit() == null && items(c.questions(), 12).isEmpty() && (c.slot() == null
                || c.slot().overlay() == null && c.slot().anchor() == null && !Boolean.TRUE.equals(c.slot().fixedRow()));
    }

    private static boolean canSplit(Chart c, Map<String, Field> source, boolean singleRow) {
        if (c.type() == null || !flexible(c)) return false;
        var dimensions = items(c.dimensions(), 16);
        if (singleRow) {
            if (!Set.of("bar", "line", "dual").contains(c.type()) || dimensions.size() != 1) return false;
        } else if (!dimensions.isEmpty() || !Set.of("bar", "line", "dual", "table", "indicator").contains(c.type())) {
            return false;
        }
        var metrics = items(c.metrics(), 16);
        if (metrics.isEmpty() || metrics.size() == 1 && "indicator".equals(c.type())) return false;
        return independentValues(metrics, source, singleRow);
    }

    private static boolean independentValues(List<Metric> metrics, Map<String, Field> source, boolean singleRow) {
        var fields = new HashSet<String>();
        for (var m : metrics) {
            var field = source.get(m.fieldId());
            if (field == null || !fields.add(m.fieldId()) || m.sort() != null && !"none".equals(m.sort())) return false;
            // A field label cannot express arbitrary aggregation or distinct-count semantics.
            if (!singleRow && metrics.size() == 1) continue;
            if (!"q".equals(field.groupType()) || "-1".equals(field.id())
                    || !field.agg() && !Set.of("sum", "min", "max").contains(Objects.toString(m.aggregation(), "")))
                return false;
            if (field.name() == null || field.name().isBlank() || label(field, m).length() > 100) return false;
        }
        return true;
    }

    static String label(Field f, Metric metric) {
        String name = f.name();
        String unit = AuthoringDisplayUnit.annotation(name, metric.aggregation());
        if (unit.isEmpty()) return name;
        int end = Math.max(name.lastIndexOf('['), Math.max(name.lastIndexOf('('), name.lastIndexOf('（')));
        return end > 0 ? name.substring(0, end).strip() : name;
    }
}
