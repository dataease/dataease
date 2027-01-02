package io.dataease.ai.scene.visualization;

import io.dataease.ai.support.AiErrors;
import io.dataease.chart.util.AuthoringDisplayUnit;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.time.*;
import java.util.*;
import java.util.function.Function;

final class VisualizationPlanValidator {
    static final Set<String> LAYOUTS = Set.of("keep", "overview", "comparison", "trend");
    static final Set<String> THEMES = Set.of("keep", "business", "teal");
    static final Set<String> CREATION_THEMES = Set.of("keep", "business", "teal", "dark", "light");
    private static final Set<String> TYPES = Set.of("indicator", "bar", "line", "pie", "funnel", "table", "detail", "dual");
    private static final Set<String> DATES = Set.of("y", "y_Q", "y_M", "y_W", "y_M_d", "H_m_s", "y_M_d_H", "y_M_d_H_m", "y_M_d_H_m_s");
    private static final Set<String> COUNTERS = Set.of("单", "件", "个", "笔", "条", "项", "张", "份", "套");
    private static final Set<String> AGGREGATIONS = Set.of("sum", "avg", "min", "max", "count", "count_distinct");
    private static final Set<String> OPERATORS = Set.of("eq", "not_eq", "in", "not_in", "between", "period", "latest");
    static final Set<String> SORTS = Set.of("asc", "desc", "none");

    private final Map<String, Dataset> datasets = new LinkedHashMap<>();
    private final Map<String, Map<String, Field>> fields = new LinkedHashMap<>();
    private final Open opening;

    VisualizationPlanValidator(List<Dataset> catalog, Open opening) {
        this.opening = opening;
        for (var dataset : catalog) {
            datasets.put(dataset.id(), dataset);
            var index = new LinkedHashMap<String, Field>();
            dataset.fields().forEach(field -> index.put(field.id(), field));
            fields.put(dataset.id(), index);
        }
    }

    /** Project one proposed chart onto an editor action. Native component IDs remain owned by the editor. */
    Plan forRequestedAction(Plan plan, String resourceName) {
        String action = opening.action();
        if (!Set.of("add", "modify").contains(action)) return plan;
        var proposed = items(plan.charts(), 64);
        var questions = new ArrayList<>(strings(plan.questions(), 32, 1000));
        var advice = new ArrayList<>(strings(plan.advice(), 64, 1000));
        var selected = proposed;
        var existing = new HashSet<String>();
        items(opening.components(), 128).forEach(c -> existing.add(c.id()));
        if (proposed.size() > 1) {
            selected = proposed.stream().filter(c -> "modify".equals(action)
                    ? Objects.equals(c.key(), opening.targetId()) : !existing.contains(c.key())).toList();
        }
        if (selected.size() != 1) {
            if (questions.isEmpty()) questions.add(io.dataease.i18n.Translator.get("i18n_ai_visualization_one_chart"));
            selected = List.of();
        } else {
            Chart c = selected.getFirst();
            String k = "modify".equals(action) ? opening.targetId() : c.key();
            if (k == null || !k.matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}") || Set.of("constructor", "prototype").contains(k)
                    || "add".equals(action) && existing.contains(k)) {
                k = "newChart";
                for (int i = 2; existing.contains(k); i++) k = "newChart" + i;
            }
            selected = List.of(new Chart(k, c.title(), c.type(), c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), c.basis(), c.questions(), null, c.limit()));
        }
        String name = plan.name() == null || plan.name().isBlank() ? resourceName : plan.name();
        return new Plan(name, "keep", "keep", selected, List.of(), questions, advice, null);
    }

    /** Keep independent, valid charts when the model proposes an unbindable chart or query. */
    Plan review(Plan proposed, boolean repairBindings) {
        return review(proposed, repairBindings, true);
    }

    Plan review(Plan proposed, boolean repairBindings, boolean initial) {
        check(proposed != null);
        var mode = initial && newChart() && opening.plan() == null ? ChartMode.GENERATED : ChartMode.STANDARD;
        if (mode == ChartMode.GENERATED && "create".equals(opening.action()) && CreationBrief.placed(opening))
            proposed = ReferenceMetricCards.expand(proposed, fields);
        var invalid = new ArrayList<String>();
        boolean rawRate = false;
        var reviewed = new ArrayList<Chart>();
        var blocked = new HashSet<String>();
        var warnings = new ArrayList<>(strings(proposed.advice(), 64, 1000));
        for (var item : items(proposed.charts(), 64)) {
            String key = key(item.key());
            try {
                Chart chart = chart(rawDetail(item, proposed.charts(), warnings), false, mode, true);
                if (!chart.questions().isEmpty()) blocked.add(key);
                reviewed.add(chart);
            } catch (AiErrors.Failure invalidBinding) {
                if (repairBindings && items(item.questions(), 12).isEmpty()) {
                    if (invalid.size() < 6) invalid.add(key + " " + bindingIssue(item));
                    if (mode == ChartMode.GENERATED && "create".equals(opening.action()) && rawRateCard(item))
                        rawRate = true;
                    continue;
                }
                String type = TYPES.contains(Objects.toString(item.type(), "")) ? item.type() : "table";
                String dataset = datasets.containsKey(item.datasetId()) ? item.datasetId() : "";
                String note = io.dataease.i18n.Translator.get("i18n_ai_visualization_review_chart");
                reviewed.add(new Chart(key, text(item.title(), 100), type, dataset,
                        List.of(), List.of(), List.of(), null, List.of(note), item.slot()));
                blocked.add(key);
            }
        }
        // A lost chart also removes its query targets. Repair the cause before inspecting
        // the resulting scope, without disclosing resolved field or data source identifiers.
        if (!invalid.isEmpty()) {
            throw new InvalidAnswer("图表绑定未通过校验，按 key 修正：" + String.join("；", invalid)
                    + "。保留其他已确定的图表、查询范围和作者指定的口径，修正后返回完整方案。"
                    + "可选图表应使用可核实的字段，只有确实需要作者决定的业务定义才放入 questions。"
                    + (rawRate ? CreationFindings.RATE_TOTAL_ISSUE : ""),
                    rawRate ? InvalidAnswer.Alternative.CALCULATED_FIELD : InvalidAnswer.Alternative.NONE);
        }
        if (mode == ChartMode.GENERATED && !CreationBrief.placed(opening)) resolveCategoryOrder(reviewed);
        if ("create".equals(opening.action()) && reviewed.stream().allMatch(c -> c.slot() != null)) {
            reviewed.sort(Comparator.comparingInt(c -> c.slot().row()));
        }
        var queries = new ArrayList<Query>();
        for (var query : items(proposed.queries(), 32)) {
            var targets = items(query.targets(), 64);
            var kept = targets.stream().filter(k -> !blocked.contains(k)).toList();
            if (kept.size() != targets.size()) {
                warnings.add(io.dataease.i18n.Translator.get("i18n_ai_visualization_review_query", text(query.title(), 100)));
            }
            String control = query.control();
            // A date can only use the native range picker. For an empty new picker
            // this changes no predicate. Never reinterpret preselected values.
            if (initial && "create".equals(opening.action()) && opening.plan() == null
                    && control != null && Set.of("single", "multiple", "text").contains(control)
                    && items(query.defaults(), 100).isEmpty()
                    && field(query.datasetId(), query.fieldId()).deType() == 1)
                control = "date-range";
            queries.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), control, kept, query.defaults(), query.row()));
        }
        return validate(new Plan(proposed.name(), proposed.layout(), proposed.theme(), reviewed,
                queries, proposed.questions(), warnings, proposed.fontSize()), false);
    }

    // Native grouping gives a dimension order priority over a measure order.
    // With both sorts a Top N could silently become the first N names. A set
    // of parallel comparisons sharing a category order across sources
    // (for example budget vs actual) instead keeps that common order.
    private void resolveCategoryOrder(List<Chart> charts) {
        var aligned = new HashMap<String, Set<String>>();
        for (var chart : charts) {
            if (chart.limit() != null || !categoryComparison(chart)) continue;
            var group = chart.dimensions().getFirst();
            String name = field(chart.datasetId(), group.fieldId()).name();
            aligned.computeIfAbsent(group.sort() + "/" + name, key -> new HashSet<>()).add(chart.datasetId());
        }
        charts.replaceAll(chart -> {
            if (!categoryComparison(chart)) return chart;
            var group = chart.dimensions().getFirst();
            var value = chart.metrics().getFirst();
            if (value.sort() == null || "none".equals(value.sort())) return chart;
            String name = field(chart.datasetId(), group.fieldId()).name();
            boolean paired = chart.limit() == null && name != null && !name.isBlank()
                    && aligned.getOrDefault(group.sort() + "/" + name, Set.of()).size() > 1;
            return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(),
                    paired ? chart.dimensions() : List.of(new Dimension(group.fieldId(), null, "none")),
                    paired ? List.of(new Metric(value.fieldId(), value.aggregation(), value.unit(), value.percentPoints(), null))
                            : chart.metrics(), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit());
        });
    }

    private boolean categoryComparison(Chart chart) {
        if (!chart.questions().isEmpty() || chart.dimensions().size() != 1 || chart.metrics().size() != 1)
            return false;
        if (chart.limit() == null && !Set.of("bar", "pie", "table").contains(chart.type())) return false;
        var group = chart.dimensions().getFirst();
        return group.sort() != null && !"none".equals(group.sort()) && group.dateStyle() == null
                && field(chart.datasetId(), group.fieldId()).deType() != 1;
    }

    private static List<Metric> metricItems(Chart chart) {
        return items(chart.metrics(), "brief".equals(chart.type()) ? ScreenReportCompiler.MAX_FIELDS : 16);
    }

    private boolean rawRateCard(Chart chart) {
        if (!"indicator".equals(chart.type()) || metricItems(chart).size() != 1) return false;
        var metric = metricItems(chart).getFirst();
        var directory = fields.get(chart.datasetId());
        var field = directory == null ? null : directory.get(metric.fieldId());
        return field != null && !field.agg() && "none".equalsIgnoreCase(metric.aggregation())
                && CreationAnalysisPlan.percentage(field, metric);
    }

    private String bindingIssue(Chart chart) {
        if (!standardChart(chart.type()) && !"brief".equals(chart.type())) return "图型不在当前协议中，请核对 type";
        var directory = fields.get(chart.datasetId());
        if (directory == null) return "datasetId 不在当前目录";
        if (Set.of("line", "bar", "dual", "pie", "funnel", "table").contains(chart.type()) && items(chart.dimensions(), 16).isEmpty())
            return "该图需要真实的分组维度。无分组的多个汇总值各用一张 indicator，保留筛选条件和单位";
        if (Set.of("line", "bar", "dual").contains(chart.type()) && items(chart.dimensions(), 16).size() > 2)
            return "折线、柱形、双轴图最多支持两个维度。趋势用时间和一个系列，其余分类另做对比或使用汇总表。"
                    + "需要逐阶段展示时，趋势保留时间和阶段，其他分类与阶段另做分组柱图，不能跨阶段求和";
        if (Set.of("line", "bar").contains(chart.type()) && items(chart.dimensions(), 16).size() == 2
                && metricItems(chart).size() != 1)
            return "两个维度的折线或柱图只支持一个指标。多个指标按指标拆图，保留分组字段和筛选范围";
        if ("indicator".equals(chart.type()) && (!items(chart.dimensions(), 16).isEmpty() || metricItems(chart).size() != 1))
            return "一张 indicator 只能绑定一个指标且不带维度。多项数据拆成独立指标卡。screen 中已做成 card 的指标不再列入 charts";
        if ("table".equals(chart.type()) && metricItems(chart).isEmpty())
            return "汇总表 table 需要分组维度和汇总度量。逐行展示原值请用 detail，单期快照优先用独立指标卡";
        for (var dimension : items(chart.dimensions(), 16)) {
            var field = directory.get(dimension.fieldId());
            if (field == null || field.agg() || "-1".equals(field.id())) return "dimensions 需要同源的非聚合字段";
            if (newChart() && !"detail".equals(chart.type()) && "q".equals(field.groupType())) {
                if (directory.values().stream().noneMatch(f -> "d".equals(f.groupType())
                        && f.deType() != 1 && f.deType() != 7 && !f.agg() && !f.parameterized()))
                    return "此数据集没有可用于分类的维度。数量、面积等度量放在 metrics，不能分组。"
                            + "快照概览请把各项拆成独立的 indicator（dimensions 为空，每张一个度量），保留相同的快照筛选和单位。"
                            + "仅当确有多期且需要趋势时才以时间分组";
                return "dimensions 中包含度量，请用维度字段分组，汇总项只放在 metrics 中。逐行原值使用 detail";
            }
            if (dimension.dateStyle() != null && (field.deType() != 1 || !DATES.contains(dimension.dateStyle())))
                return "dateStyle 只用于时间维度，按协议指定粒度";
        }
        for (var metric : metricItems(chart)) {
            var field = directory.get(metric.fieldId());
            if (field == null) return "metrics 的字段不在同一数据集";
            if (newChart() && "d".equals(field.groupType())
                    && !"count".equals(metric.aggregation()) && !"count_distinct".equals(metric.aggregation()))
                return "维度作为指标只支持 count 和 count_distinct，汇总请选度量字段";
            if ("-1".equals(field.id()) && !"count".equals(metric.aggregation()))
                return "recordCount 只能用 count，对象去重须对标识字段用 count_distinct";
            if (!field.agg() && field.deType() != 2 && field.deType() != 3
                    && !"count".equals(metric.aggregation()) && !"count_distinct".equals(metric.aggregation()))
                return "非数值字段作指标只可用 count 或 count_distinct";
            if (!field.agg() && "none".equalsIgnoreCase(metric.aggregation()))
                return "普通度量不能用 none。组内只有一个值时可用 max 保留原值，多行选择符合口径的聚合。";
        }
        return "核对图型的维度和指标数量、重复绑定、聚合、单位、排序及固定条件";
    }

    // A saved aggregate has no row-level value. The model may repeat it among the raw columns
    // of an overview even when it has already placed it on a KPI card. Keep its real binding
    // and disclose the projection. Never relax checks on an unknown field or application receipt.
    private Chart rawDetail(Chart item, List<Chart> charts, List<String> warnings) {
        if (!"create".equals(opening.action()) || !"detail".equals(item.type())
                || !items(item.questions(), 12).isEmpty()) return item;
        var columns = items(item.dimensions(), 16);
        var raw = new ArrayList<Dimension>();
        var omitted = new LinkedHashSet<String>();
        for (var column : columns) {
            var field = field(item.datasetId(), column.fieldId());
            if (!field.agg()) {
                raw.add(column);
                continue;
            }
            if (column.dateStyle() != null || column.sort() != null && !"none".equals(column.sort())) return item;
            boolean shown = charts.stream().anyMatch(chart -> !"detail".equals(chart.type())
                    && Objects.equals(item.datasetId(), chart.datasetId()) && items(chart.questions(), 12).isEmpty()
                    && metricItems(chart).stream().anyMatch(metric -> field.id().equals(metric.fieldId())));
            if (!shown) return item;
            omitted.add(field.name());
        }
        if (omitted.isEmpty() || raw.isEmpty()) return item;
        unique(columns, Dimension::fieldId);
        warnings.add(io.dataease.i18n.Translator.get("i18n_ai_visualization_detail_aggregate",
                text(item.title(), 100), String.join(", ", omitted)));
        return new Chart(item.key(), item.title(), item.type(), item.datasetId(), List.copyOf(raw),
                item.metrics(), item.filters(), item.basis(), item.questions(), item.slot(), item.limit());
    }

    // A dashboard anchor denotes two disjoint columns in a single analysis band.
    // Full-width tables, controls and author-pinned rows remain boundaries.
    private static boolean validDashboardColumns(Chart primary, List<Chart> charts) {
        if (!Set.of("left", "right").contains(primary.slot().anchor())) return false;
        var band = charts.stream().filter(c -> c.slot() != null && c.slot().row() == primary.slot().row()).toList();
        return band.size() > 1 && band.stream().filter(c -> c.slot().anchor() != null).count() == 1
                && band.stream().noneMatch(c -> Boolean.TRUE.equals(c.slot().fixedRow())
                        || c.type() == null || Set.of("indicator", "table", "detail").contains(c.type()));
    }

    static boolean validOverlays(String target, List<Chart> charts) {
        var hosts = new HashSet<String>();
        for (var chart : items(charts, 64)) {
            if (chart.slot() != null && chart.slot().anchor() != null) {
                if ("indicator".equals(chart.type()) || !Boolean.TRUE.equals(chart.slot().focus())) return false;
                if ("dashboard".equals(target)) {
                    if (!validDashboardColumns(chart, charts)) return false;
                } else if (!"dataV".equals(target) || !Set.of("left", "center", "right").contains(chart.slot().anchor()))
                    return false;
            }
            var layer = chart.slot() == null ? null : chart.slot().overlay();
            if (layer == null) continue;
            if (!"dataV".equals(target) || !"indicator".equals(chart.type()) || layer.host() == null
                    || !hosts.add(layer.host()) || layer.corner() == null
                    || !Set.of("topLeft", "topRight", "bottomLeft", "bottomRight").contains(layer.corner())) return false;
            if (charts.stream().noneMatch(host -> layer.host().equals(host.key()) && !"indicator".equals(host.type())
                    && host.slot() != null && host.slot().row() == chart.slot().row()
                    && host.slot().overlay() == null)) return false;
        }
        return true;
    }

    static boolean validCreationLayout(Plan input) {
        var charts = items(input.charts(), 64);
        var rows = new HashSet<Integer>();
        boolean designed = charts.stream().anyMatch(c -> c.slot() != null);
        if (designed) {
            for (var chart : charts) {
                var slot = chart.slot();
                if (slot == null || slot.row() < 1 || slot.row() > 64 || slot.weight() < 1 || slot.weight() > 12) return false;
                rows.add(slot.row());
            }
        }
        Integer queryRow = null;
        for (var query : items(input.queries(), 32)) {
            if (query.row() == null) continue;
            int row = query.row();
            if (row < 0 || row > 65 || rows.contains(row) || queryRow != null && queryRow != row
                    || row > 0 && !designed) return false;
            queryRow = row;
        }
        return true;
    }

    Plan validate(Plan input, boolean application) {
        check(input != null);
        String name = text(input.name(), 100);
        String layout = choice(input.layout(), LAYOUTS, "keep");
        String theme = choice(input.theme(), "create".equals(opening.action()) ? CREATION_THEMES : THEMES, "keep");
        var questions = strings(input.questions(), 32, 1000);
        var advice = strings(input.advice(), 64, 1000);
        Integer font = input.fontSize();
        check(font == null || font >= 10 && font <= 72);
        boolean creating = "create".equals(opening.action());
        if (creating) {
            check(validCreationLayout(input));
            check(validOverlays(opening.canvasType(), input.charts()));
        }
        var keys = new HashSet<String>();
        var charts = new LinkedHashMap<String, Chart>();
        for (var item : items(input.charts(), 64)) {
            check(creating || item.slot() == null);
            Chart c = chart(item, application);
            check(keys.add(c.key()));
            charts.put(c.key(), c);
        }
        var queries = new ArrayList<Query>();
        var proposedQueries = items(input.queries(), 32);
        Integer queryRow = proposedQueries.stream().map(Query::row).filter(Objects::nonNull).findFirst().orElse(null);
        check(creating || queryRow == null);
        for (var q : proposedQueries) {
            String key = key(q.key());
            check(keys.add(key));
            var f = field(q.datasetId(), q.fieldId());
            String control = choice(q.control(), Set.of("single", "multiple", "text", "date-range"), null);
            if (!application && f.deType() == 1 && !"date-range".equals(control))
                throw new InvalidAnswer(key + " 绑定日期字段，control 只能为 date-range。未设置默认区间时 defaults 为 []，"
                        + "明确区间写起止两个升序 ISO 日期。不要丢弃原有筛选限制。");
            check(!"-1".equals(f.id()) && !f.agg() && switch (f.deType()) {
                case 0, 5 -> !"date-range".equals(control);
                case 1 -> "date-range".equals(control);
                case 2, 3 -> "single".equals(control) || "multiple".equals(control);
                default -> false;
            });
            var defaults = strings(q.defaults(), 100, 512);
            unique(defaults, Function.identity());
            if ("date-range".equals(control)) {
                check(defaults.isEmpty() || defaults.size() == 2 && date(defaults.getFirst()) <= date(defaults.getLast()));
            } else if (!"multiple".equals(control)) {
                check(defaults.size() <= 1);
            }
            var targets = strings(q.targets(), 64, 64);
            unique(targets, Function.identity());
            // This contract has no cross-dataset mapping. Only explicit, compatible targets may be bound.
            for (var target : targets) {
                var chart = charts.get(target);
                if (!application && creating && (chart == null || !q.datasetId().equals(chart.datasetId())))
                    throw new InvalidAnswer("queries[" + queries.size() + "].targets 有不存在或不同源的图表。"
                            + "只用同源 charts.key 或有数据绑定的分区 key，不按序号猜测。"
                            + "同源全联动使用字符串 \"all\"，局部联动保留指定范围。保留其他配置。");
                check(chart != null && q.datasetId().equals(chart.datasetId()));
            }
            if (application) check(!targets.isEmpty());
            queries.add(new Query(key, text(q.title(), 100), q.datasetId(), f.id(), control, targets, defaults, queryRow));
        }
        String action = opening.action();
        if ("add".equals(action) || "modify".equals(action)) {
            check(charts.size() <= 1 && queries.isEmpty() && font == null);
            if ("modify".equals(action) && !charts.isEmpty()) {
                var selected = target();
                check(!Boolean.TRUE.equals(selected.locked())
                        && Objects.equals(selected.datasetId(), charts.values().iterator().next().datasetId()));
            }
        }
        if ("layout".equals(action) || "check".equals(action)) check(charts.isEmpty() && queries.isEmpty());
        if (application) {
            check(questions.isEmpty());
            if (Set.of("create", "add", "modify").contains(action)) check(!charts.isEmpty());
        }
        return new Plan(name, layout, theme, List.copyOf(charts.values()), List.copyOf(queries), questions, advice, font);
    }

    static boolean standardChart(String type) {
        return type != null && TYPES.contains(type);
    }

    Chart checkedChart(Chart chart) {
        return chart(chart, true);
    }

    Chart nativeFields(Chart chart) {
        return nativeFields(chart, false);
    }

    Chart nativeFields(Chart chart, boolean modelResponse) {
        return chart(chart, false, ChartMode.NATIVE, modelResponse);
    }

    Chart detailPoints(Chart chart, boolean modelResponse) {
        check("multi-scatter".equals(chart.type()));
        return chart(chart, false, ChartMode.DETAIL_POINTS, modelResponse);
    }

    private Chart chart(Chart c, boolean application) {
        return chart(c, application, ChartMode.STANDARD, !application);
    }

    private enum ChartMode { GENERATED, STANDARD, NATIVE, DETAIL_POINTS }

    private Chart chart(Chart c, boolean application, ChartMode mode, boolean modelResponse) {
        boolean nativeType = mode == ChartMode.NATIVE || mode == ChartMode.DETAIL_POINTS;
        String key = key(c.key());
        String title = text(c.title(), 100);
        String type = nativeType || "brief".equals(c.type()) && ScreenReportCompiler.supported(opening)
                ? key(c.type()) : choice(c.type(), TYPES, null);
        String basis = optional(c.basis(), 1600);
        var questions = strings(c.questions(), 12, 1000);
        boolean pending = !questions.isEmpty();
        if (application) check(!pending);
        var ds = Objects.toString(c.datasetId(), "");
        check(datasets.containsKey(ds) || pending && ds.isEmpty());
        var columns = items(c.dimensions(), 16);
        // A template table describes a visual slot, not a GROUP BY. If the
        // planner supplies raw columns including a value and no aggregate,
        // use the editor's row-level table. Do not change a dimension-only
        // grouping, invent a count or reinterpret a receipt or chart edit.
        if (mode == ChartMode.GENERATED && modelResponse && "create".equals(opening.action())
                && !pending && "table".equals(type) && metricItems(c).isEmpty()
                && columns.stream().allMatch(d -> d.dateStyle() == null)
                && columns.stream().anyMatch(d -> "q".equals(field(ds, d.fieldId()).groupType()))) {
            type = "detail";
        }
        var dimensions = new ArrayList<Dimension>();
        for (var d : columns) {
            Field f = field(ds, d.fieldId());
            check(!"-1".equals(f.id()) && !f.agg());
            if (nativeType && "q".equals(f.groupType()) && metricItems(c).stream()
                    .anyMatch(metric -> f.id().equals(metric.fieldId()))) {
                // Native numeric axes consume metric options even in detail mode.
                // A bare second reference has no effect. Keep real dimension/count
                // pairs, and never silently discard a date or sort instruction.
                if (modelResponse && d.dateStyle() == null && d.sort() == null) continue;
                throw new InvalidAnswer("同一数值字段已在 metrics 中配置，不能再列入 dimensions。"
                        + "保留原轴位置，指标排序写在对应的 metrics 项内。明细数值的 aggregation 用 none。");
            }
            if (!nativeType && newChart() && !"detail".equals(type) && "q".equals(f.groupType())) {
                // A redundant measure on the split axis creates an invalid native series.
                // Only drop it from a model draft with a real grouping and the same
                // measure already bound. Never alter an application receipt or raw detail.
                if (modelResponse && c.dimensions().size() == 2 && !dimensions.isEmpty()
                        && d.dateStyle() == null && d.sort() == null && metricItems(c).stream()
                        .anyMatch(metric -> f.id().equals(metric.fieldId()))) continue;
                check(false);
            }
            String dateStyle = optional(d.dateStyle(), 32);
            if (dateStyle != null) check(f.deType() == 1 && DATES.contains(dateStyle));
            // Use the native axis default when checking the scope of a generated time series.
            else if (modelResponse && newChart() && !nativeType && f.deType() == 1
                    && ("line".equals(type) || "dual".equals(type))) dateStyle = "y_M_d";
            dimensions.add(new Dimension(f.id(), dateStyle, creationSort(d.sort(), nativeType)));
        }
        // Connecting points in order of their values produces a fictitious trend. A time series
        // defaults to its time axis. Explicitly opting that axis out allows a measure ranking.
        boolean chronological = modelResponse && newChart() && !nativeType
                && ("line".equals(type) || "dual".equals(type)) && !dimensions.isEmpty()
                && !"none".equals(dimensions.getFirst().sort()) && field(ds, dimensions.getFirst().fieldId()).deType() == 1;
        var metrics = new ArrayList<Metric>();
        for (var m : metricItems(c)) {
            Field f = field(ds, m.fieldId());
            String agg = Objects.toString(m.aggregation(), "").toLowerCase(Locale.ROOT);
            // A saved aggregate has exactly one legal binding. Canonicalize model drafts
            // only; never accept a changed aggregation in an application receipt.
            if (modelResponse && f.agg()) agg = "none";
            // SUM of the synthetic one-per-row measure is exactly COUNT(*). Keep
            // distinct counts, ordinary fields and application receipts strictly separate.
            if (modelResponse && "-1".equals(f.id()) && "sum".equals(agg)) agg = "count";
            if (!nativeType && newChart() && "d".equals(f.groupType()))
                check("count".equals(agg) || "count_distinct".equals(agg));
            if (mode == ChartMode.DETAIL_POINTS) {
                // The native detail handler projects the raw numeric columns and
                // never aggregates them. Do not present a sum as verified evidence.
                check(!f.agg() && "q".equals(f.groupType()) && !"-1".equals(f.id()));
                if (modelResponse && (AGGREGATIONS.contains(agg) || agg.isEmpty())) agg = "none";
                check("none".equals(agg));
            } else if (f.agg()) check("none".equals(agg));
            else if ("-1".equals(f.id())) check("count".equals(agg));
            else if (f.deType() != 2 && f.deType() != 3) check("count".equals(agg) || "count_distinct".equals(agg));
            else check(AGGREGATIONS.contains(agg));
            String unit = optional(m.unit(), 32);
            if (modelResponse && unit != null) unit = unit.replace('％', '%');
            // A generated native chart has no separate unit element. Keep
            // the field's declared scale if the planner omitted the unit.
            // Rich-text cells already render that annotation separately.
            // Run once, before normalization turns an explicit "" into null.
            String annotated = AuthoringDisplayUnit.annotated(f.name(), f.description());
            String declared = AuthoringDisplayUnit.declaredUnit(annotated, agg);
            if (mode == ChartMode.GENERATED && !"brief".equals(type) && m.unit() == null) unit = declared;
            if (mode == ChartMode.GENERATED && modelResponse && CreationBrief.initial(opening)) {
                // Never substitute a counter guessed by the model for the one
                // declared by the source. Leave conversions and quoted units
                // to ordinary validation, including all magnitude prefixes.
                if (declared != null && unit != null && !declared.equals(unit)
                        && COUNTERS.contains(declared) && COUNTERS.contains(unit)
                        && !Objects.toString(opening.purpose(), "").contains(unit)
                        && !"brief".equals(type) && !CreationBrief.placed(opening)) unit = declared;
                // A stored fractional rate has a documented scale. A calculated
                // division alone (e.g. revenue per customer) does not. Respect
                // explicit raw display ("") and never scale record counts.
                if (m.unit() == null && declared == null && Boolean.FALSE.equals(f.percentPoints())
                        && ExtFieldConstant.EXT_NORMAL.equals(f.extField()) && !f.agg()
                        && !Set.of("count", "count_distinct").contains(agg)) unit = "%";
            }
            if (!AuthoringDisplayUnit.compatible(annotated, unit, agg)) {
                if (modelResponse) throw new InvalidAnswer("图表 " + key + " 的第 " + (metrics.size() + 1)
                        + " 个指标与展示单位不兼容。保留原始单位，不能改币种或物理量。"
                        + (declared == null ? "" : "该字段已标注单位为「" + declared + "」。")
                        + ("%".equals(unit) ? "原始数值的聚合不会因加 % 而变成比率，改单位和标题也不能实现跨期减法或除法。"
                        + "若有 totalTrendView 和 comparisonView，请保留这两张分期图，删除用原值冒充变化额、增幅或贡献的卡和排行，"
                        + "同步清理 sections、primary 和 marks。具体变化由系统复算并展示。" : ""));
                check(false);
            }
            // Report shorthand has no unit slot. Only inherit a positive
            // scale proof. An arbitrary division is not necessarily a rate.
            if (modelResponse && "brief".equals(type) && unit == null && !"count".equals(agg) && !"count_distinct".equals(agg)
                    && (Boolean.TRUE.equals(f.percentPoints()) || AuthoringDisplayUnit.alreadyIn(annotated, "%", agg))) unit = "%";
            Boolean scale = m.percentPoints();
            if (modelResponse && !"%".equals(unit) && Boolean.FALSE.equals(scale)) scale = null;
            if (scale != null) check("%".equals(unit) && (f.percentPoints() == null || scale.equals(f.percentPoints())));
            String sort = creationSort(m.sort(), nativeType);
            metrics.add(new Metric(f.id(), agg, unit, scale, chronological ? null : sort));
        }
        unique(dimensions, Dimension::fieldId);
        unique(metrics, m -> List.of(m.fieldId(), m.aggregation()));
        if (!pending && !nativeType) {
            int d = dimensions.size(), m = metrics.size();
            // A count without a suffix still has a different scale from a monetary
            // value or a rate. Resolve this before calculating the creation receipt.
            // Never change an existing chart, a single-chart edit or a signed plan.
            if (modelResponse && mode == ChartMode.GENERATED && "create".equals(opening.action())
                    && ("bar".equals(type) || "line".equals(type)) && d == 1 && m >= 2
                    && metrics.stream().anyMatch(metric -> needsSeparateAxes(metrics.getFirst(), metric))) {
                if (m == 2) type = "dual";
                else if (CreationBrief.placed(opening)) type = "table";
            }
            check(switch (type) {
                case "brief" -> d == 0 && m > 0
                        && metrics.stream().map(Metric::fieldId).distinct().count() == m;
                case "indicator" -> d == 0 && m == 1;
                case "pie", "funnel" -> d == 1 && m == 1;
                case "dual" -> d >= 1 && d <= 2 && m == 2;
                case "table" -> d >= 1 && m >= 1;
                case "detail" -> d >= 1 && m == 0;
                default -> (d == 1 && m >= 1 || d == 2 && m == 1)
                        && metrics.stream().map(Metric::unit).filter(Objects::nonNull).distinct().count() <= 1;
            });
        }
        var filters = new ArrayList<Filter>();
        for (var f : items(c.filters(), 32)) {
            Field bound = field(ds, f.fieldId());
            check(!"-1".equals(bound.id()) && !bound.agg());
            String op = choice(f.operator(), OPERATORS, "in");
            var values = strings(f.values(), 100, 512);
            if ("latest".equals(op)) {
                check("create".equals(opening.action()) && bound.deType() == 1 && !bound.parameterized()
                        && filters.stream().noneMatch(existing -> "latest".equals(existing.operator()))
                        && f.latestCompleteYear() == null && values.size() <= 1);
                if (values.isEmpty()) values = List.of("day");
                String date = values.getFirst();
                if (!"day".equals(date)) {
                    check(!modelResponse && date.length() == 10);
                    date(date);
                }
            }
            check(!values.isEmpty());
            if ("period".equals(op)) check(bound.deType() == 1 && f.periodGranularity() != null);
            if (Set.of("eq", "not_eq").contains(op)) check(values.size() == 1);
            if ("between".equals(op)) {
                check(values.size() == 2);
                if (bound.deType() == 1) check(date(values.getFirst()) <= date(values.getLast()));
                else {
                    check(bound.deType() == 2 || bound.deType() == 3);
                    try { check(new java.math.BigDecimal(values.getFirst()).compareTo(new java.math.BigDecimal(values.getLast())) <= 0); }
                    catch (NumberFormatException invalid) { throw AiErrors.error("invalid"); }
                }
            }
            var annual = f.latestCompleteYear();
            if (annual != null) {
                check(!modelResponse && "eq".equals(op) && Set.of(0, 2).contains(bound.deType())
                        && io.dataease.chart.util.AnnualSnapshot.valid(values.getFirst())
                        && !annual.isEmpty() && annual.size() <= io.dataease.chart.util.AnnualSnapshot.MAX_FIELDS
                        && new HashSet<>(annual).size() == annual.size());
                for (var requiredId : annual) {
                    var required = field(ds, requiredId);
                    check(!requiredId.equals(bound.id()) && !"-1".equals(requiredId) && !required.agg()
                            && !required.parameterized() && Set.of(2, 3).contains(required.deType()));
                }
            }
            filters.add(new Filter(bound.id(), op, values, annual));
        }
        if (c.limit() != null) {
            check((newChart() || nativeType) && !"indicator".equals(type)
                    && c.limit() >= 1 && c.limit() <= 1_000_000);
        }
        return new Chart(key, title, type, ds, List.copyOf(dimensions), List.copyOf(metrics), List.copyOf(filters),
                basis, questions, c.slot(), c.limit());
    }

    static boolean needsSeparateAxes(Metric first, Metric second) {
        if (Objects.equals(first.unit(), second.unit())) return false;
        if (first.unit() != null && second.unit() != null) return true;
        var counts = Set.of("count", "count_distinct");
        var plain = first.unit() == null ? first : second;
        var labeled = first.unit() == null ? second : first;
        return counts.contains(plain.aggregation()) && !counts.contains(labeled.aggregation());
    }

    Component target() {
        return items(opening.components(), 128).stream().filter(c -> c.id().equals(opening.targetId()))
                .findFirst().orElseThrow(() -> AiErrors.error("scope_changed"));
    }

    Field field(String dataset, String id) {
        var f = fields.getOrDefault(dataset, Map.of()).get(id);
        if (f == null) throw AiErrors.error("scope_changed");
        return f;
    }

    private static long date(String value) {
        try {
            if (value.matches("[0-9]{13}")) return Long.parseLong(value);
            LocalDate d;
            if (value.length() == 7) d = YearMonth.parse(value).atDay(1);
            else if (value.length() == 4) d = Year.parse(value).atDay(1);
            else d = LocalDate.parse(value);
            return d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        } catch (DateTimeException invalid) { throw AiErrors.error("invalid"); }
    }

    static <T> List<T> items(List<T> list, int max) {
        if (list == null) return List.of();
        check(list.size() <= max && list.stream().noneMatch(Objects::isNull));
        return list;
    }
    static List<String> strings(List<String> list, int max, int length) {
        return items(list, max).stream().map(v -> text(v, length)).toList();
    }
    static String key(String value) {
        check(value != null && value.matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}") && !Set.of("constructor", "prototype").contains(value));
        return value;
    }
    static String text(String value, int limit) {
        check(value != null && !value.isBlank() && value.length() <= limit && value.chars().noneMatch(c -> c < 32 && c != 10 && c != 13 && c != 9));
        return value.strip();
    }
    private boolean newChart() {
        return "create".equals(opening.action()) || "add".equals(opening.action());
    }

    private String creationSort(String value, boolean nativeType) {
        if (value == null) return null;
        // A native addition within a multi-step composition has the outer action "layout".
        check((newChart() || nativeType) && SORTS.contains(value));
        return value;
    }

    static String optional(String value, int limit) { return value == null || value.isBlank() ? null : text(value, limit); }
    static String choice(String value, Set<String> allowed, String fallback) {
        String v = value == null || value.isBlank() ? fallback : value;
        check(v != null && allowed.contains(v)); return v;
    }
    static <T> void unique(List<T> list, Function<T, ?> key) {
        check(list.stream().map(key).distinct().count() == list.size());
    }
    static void check(boolean ok) { if (!ok) throw AiErrors.error("invalid"); }
}
