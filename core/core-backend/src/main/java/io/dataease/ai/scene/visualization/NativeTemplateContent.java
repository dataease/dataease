package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringDisplayUnit;
import io.dataease.i18n.Translator;

import java.util.*;

/** Close vacant positions before the data review. Never infer a quantity from the template. */
final class NativeTemplateContent {
    private final List<Chart> charts;
    private final List<Query> controls;
    private final Set<String> keys = new HashSet<>();
    private final int capacity;
    private final List<ReferenceBox> regions;

    private NativeTemplateContent(Open open, Plan plan) {
        charts = new ArrayList<>(plan.charts());
        controls = new ArrayList<>(plan.queries());
        charts.forEach(chart -> keys.add(chart.key()));
        controls.forEach(control -> keys.add(control.key()));
        capacity = CreationBrief.referenceChartCount(open);
        regions = open.creative().reference().regions();
    }

    static Plan complete(Open open, Plan input, CreationFindings findings) {
        if (findings == null || !CreationBrief.nativeTemplate(open) || input.charts().isEmpty()
                || input.charts().stream().anyMatch(c -> c.slot() != null || !c.questions().isEmpty())) return input;
        var page = new NativeTemplateContent(open, input);
        // Resolve display roles before the model checks the final titles and metrics.
        for (var source : findings.observations()) page.distribution(source);
        for (var source : findings.observations()) page.totals(source);
        for (var source : findings.observations()) page.breakdowns(source);
        for (var source : findings.observations()) page.comparisons(source);
        for (var source : findings.observations()) page.readings(source);
        if (page.charts.equals(input.charts())) return input;
        return input.withContent(List.copyOf(page.charts), List.copyOf(page.controls));
    }

    private static boolean supports(Chart c, CreationObservations source) {
        return source.plan.dataset().id().equals(c.datasetId())
                && CreationAnalysisPlan.sameFilters(c.filters(), source.plan.filters()) && source.plan.periods().isEmpty()
                && source.rows != null && source.rows > 0 && !source.limitations.contains("changed")
                && !source.limitations.contains("unavailable");
    }

    // An additive, complete, nonnegative distribution can supply the requested
    // share position. Do not turn a filtered Top-N, a rate or a time series into a pie.
    private void distribution(CreationObservations source) {
        if (!source.plan.additive() || !source.limitations.isEmpty() || source.rows == null || source.rows < 2) return;
        long needed = regions.stream().filter(b -> "share".equals(b.role())).count()
                - charts.stream().filter(c -> "pie".equals(c.type())).count();
        if (needed <= 0) return;
        for (int i = 0; i < charts.size(); i++) {
            Chart c = charts.get(i);
            if (!"bar".equals(c.type()) || c.limit() != null || c.metrics().size() != 1 || c.dimensions().size() != 1
                    || !supports(c, source) || !same(c.metrics().getFirst(), source.plan.primary())) continue;
            var dim = c.dimensions().getFirst();
            var leader = source.leaders.get(dim.fieldId());
            if (leader == null || leader.share() == null || dim.dateStyle() != null
                    || source.distinct.getOrDefault(dim.fieldId(), 0L) > 8) continue;
            var title = source.plan.field(dim.fieldId()).name() + " · " + source.plan.field(source.plan.primary().fieldId()).name();
            if (title.length() > 100) continue;
            charts.set(i, new Chart(c.key(), title, "pie", c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), Translator.get("i18n_ai_visualization_grouped_values", title), List.of()));
            if (--needed == 0) break;
        }
    }

    private static boolean same(Metric a, Metric b) {
        return a.fieldId().equals(b.fieldId()) && a.aggregation().equals(b.aggregation());
    }

    // Protect small readouts before allocating extra breakdowns. Use a measure
    // already observed across this exact scope, never a sum of group counts.
    private void totals(CreationObservations source) {
        if (source.rows == null || source.rows < 2 || charts.size() >= capacity) return;
        long vacant = regions.stream().filter(b -> "metric".equals(b.role())).count()
                - charts.stream().filter(c -> "indicator".equals(c.type())).count();
        if (vacant <= 0) return;
        var anchor = charts.stream().filter(c -> supports(c, source) && "indicator".equals(c.type())).findFirst();
        if (anchor.isEmpty()) return;
        var origin = anchor.get();
        var used = new HashSet<String>();
        for (var chart : charts) {
            if (origin.datasetId().equals(chart.datasetId()) && "indicator".equals(chart.type()))
                chart.metrics().forEach(m -> used.add(m.fieldId()));
        }
        for (var m : source.plan.metrics()) {
            if (vacant <= 0 || charts.size() >= capacity) return;
            if (!"sum".equals(m.aggregation()) || !source.values.containsKey(m.fieldId())
                    || used.contains(m.fieldId()) || source.plan.percentage(m)) continue;
            Field field = source.plan.field(m.fieldId());
            if (field == null || field.agg() || field.parameterized() || !CreationBrief.measure(field)) continue;
            String title = ReferenceMetricCards.label(field, m);
            if (add(origin, title, "indicator", List.of(), List.of(m),
                    Translator.get("i18n_ai_visualization_grouped_values", title))) {
                used.add(m.fieldId());
                vacant--;
            }
        }
        for (var entry : source.distinct.entrySet()) {
            if (vacant <= 0 || charts.size() >= capacity) break;
            String id = entry.getKey();
            Field field = source.plan.field(id);
            if (field == null || field.deType() != 0 || field.agg() || field.parameterized()
                    || used.contains(id) || entry.getValue() <= 1 || source.missing.getOrDefault(id, 0L) > 0
                    || CreationContentReview.fixedValue(origin, id)) continue;
            String title = Translator.get("i18n_ai_visualization_distinct_count", field.name());
            if (add(origin, title, "indicator", List.of(), List.of(new Metric(id, "count_distinct", null)),
                    Translator.get("i18n_ai_visualization_grouped_values", title))) vacant--;
        }
    }

    private boolean has(Chart original, String field, Metric measure) {
        return charts.stream().anyMatch(c -> original.datasetId().equals(c.datasetId())
                && CreationAnalysisPlan.sameFilters(c.filters(), original.filters())
                && c.dimensions().size() == 1 && c.dimensions().getFirst().fieldId().equals(field)
                && c.metrics().stream().anyMatch(m -> same(m, measure)));
    }

    // Only regroup an existing, verified aggregation. Never sum per-customer
    // counts, group ratios or a ranking result. Resolve query targets by chart key.
    private void breakdowns(CreationObservations source) {
        if (source.rows == null || source.rows < 2 || charts.size() >= capacity) return;
        var groups = new LinkedHashSet<>(source.leaders.keySet());
        groups.addAll(source.overall.keySet());
        var approved = charts.stream().filter(c -> supports(c, source) && c.limit() == null).toList();
        for (var chart : approved) {
            for (var group : chart.dimensions()) {
                if (group.dateStyle() == null && source.distinct.getOrDefault(group.fieldId(), 0L) > 1)
                    groups.add(group.fieldId());
            }
        }
        for (var c : approved) {
            if (c.metrics().size() != 1 || !c.dimensions().isEmpty()) continue;
            Metric m = c.metrics().getFirst();
            if (!Set.of("count_distinct", "count", "sum", "none").contains(m.aggregation()) || "-1".equals(m.fieldId())) continue;
            for (var group : groups) {
                if (charts.size() >= capacity) return;
                if (group.equals(m.fieldId()) || has(c, group, m) || CreationContentReview.fixedValue(c, group)
                        || source.distinct.getOrDefault(group, 0L) < 2 || source.distinct.get(group) > 15) continue;
                Field f = source.plan.field(group);
                if (f == null || f.deType() == 1 || f.agg() || f.parameterized()) continue;
                String title = f.name() + " · " + c.title();
                var metric = new Metric(m.fieldId(), m.aggregation(), m.unit(), m.percentPoints(), "desc");
                add(c, title, "bar", List.of(new Dimension(group, null)), metric,
                        Translator.get("i18n_ai_visualization_grouped_values", title));
            }
        }
    }

    static boolean comparison(Chart chart) {
        if (!"bar".equals(chart.type()) || chart.limit() != null || chart.dimensions().size() != 1
                || chart.metrics().size() < 2 || chart.metrics().size() > 6) return false;
        var first = chart.metrics().getFirst();
        return first.unit() != null && !first.unit().isBlank() && chart.metrics().stream().allMatch(m ->
                first.unit().equals(m.unit()) && Objects.equals(first.percentPoints(), m.percentPoints())
                        && first.aggregation().equals(m.aggregation()));
    }

    // Fill large vacant analytic positions before creating secondary cards.
    // A snapshot gets one category (its own year), never a fictitious timeline.
    // The original single-value KPI and all its targets remain on the page.
    private void comparisons(CreationObservations source) {
        if (!Long.valueOf(1).equals(source.rows) || !source.limitations.isEmpty() || !source.plan.periods().isEmpty()) return;
        long available = regions.stream().filter(b -> Set.of("plot", "rank", "trend").contains(b.role())).count()
                - charts.stream().filter(c -> Set.of("line", "dual", "bar").contains(c.type())).count();
        if (available <= 0) return;
        var years = source.plan.dataset().fields().stream().filter(CreationYear::yearColumn)
                .filter(f -> "d".equals(f.groupType())).toList();
        if (years.size() != 1) return;
        var year = new Dimension(years.getFirst().id(), null);
        var anchor = charts.stream().filter(c -> "indicator".equals(c.type()) && snapshot(c, source, year)).findFirst();
        if (anchor.isEmpty()) return;
        long displays = regions.stream().filter(b -> "metric".equals(b.role())).count();
        for (var series : NativeMeasureSeries.available(source.plan.dataset(), charts)) {
            if (available == 0) break;
            String title = series.title();
            var basis = Translator.get("i18n_ai_visualization_grouped_values", title);
            var related = charts.stream().filter(c -> "indicator".equals(c.type()) && snapshot(c, source, year)
                    && series.metrics().contains(c.metrics().getFirst())).toList();
            // Retain the key, unit, filter, operation and query targets of an
            // existing KPI when adding its peers, and leave dedicated dials free.
            if (!related.isEmpty() && charts.stream().filter(c -> "indicator".equals(c.type())).count() - related.size() >= displays) {
                var prior = related.getFirst();
                // Consolidation must preserve every existing measure, filter
                // and query target. Never combine independently filtered KPIs.
                if (related.stream().anyMatch(c -> !CreationAnalysisPlan.sameFilters(c.filters(), prior.filters())
                        || !controls.isEmpty() && c != prior)
                        || charts.stream().anyMatch(c -> title.equals(c.title()) && c != prior)) continue;
                charts.set(charts.indexOf(prior), new Chart(prior.key(), title, "bar", prior.datasetId(),
                        List.of(year), series.metrics(), prior.filters(), basis, List.of()));
                if (related.size() > 1) charts.removeAll(related.subList(1, related.size()));
                available--;
            } else if (related.isEmpty() && charts.size() < capacity
                    && add(anchor.get(), title, "bar", List.of(year), series.metrics(), basis)) {
                available--;
            }
        }
    }

    private static boolean snapshot(Chart c, CreationObservations source, Dimension year) {
        if (!c.datasetId().equals(source.plan.dataset().id())) return false;
        var scope = c.filters();
        if (scope.isEmpty()) return source.plan.filters().isEmpty();
        if (scope.size() != 1) return false;
        var filter = scope.getFirst();
        if (!year.fieldId().equals(filter.fieldId()) || !Set.of("eq", "in").contains(filter.operator())
                || filter.values().size() != 1 || filter.latestCompleteYear() != null && !filter.latestCompleteYear().isEmpty())
            return false;
        if (CreationAnalysisPlan.sameFilters(scope, source.plan.filters())) return true;
        // A planner sometimes keeps the sole observed snapshot year explicit.
        return source.plan.filters().isEmpty() && source.year != null && "snapshot".equals(source.year.mode())
                && year.fieldId().equals(source.year.field()) && filter.values().getFirst().equals(source.year.value());
    }

    // A one-row observation is required for every extra scalar. Use the native
    // max aggregation on that same scope; no values from the observed row are persisted.
    private void readings(CreationObservations source) {
        if (!Long.valueOf(1).equals(source.rows) || !source.limitations.isEmpty() || charts.size() >= capacity) return;
        var original = charts.stream().filter(c -> supports(c, source) && "indicator".equals(c.type())).findFirst();
        if (original.isEmpty()) return;
        var anchor = original.get();
        var seen = new HashSet<String>();
        for (var c : charts) {
            if (!anchor.datasetId().equals(c.datasetId()) || !"indicator".equals(c.type())) continue;
            c.metrics().forEach(m -> seen.add(m.fieldId()));
            c.dimensions().forEach(d -> seen.add(d.fieldId()));
        }
        for (Field f : source.plan.dataset().fields()) {
            if (charts.size() >= capacity) break;
            if (!CreationBrief.measure(f) || f.agg() || f.parameterized() || seen.contains(f.id()) || f.deType() != 2 && f.deType() != 3
                    || f.name() == null || f.name().isBlank() || CreationYear.yearColumn(f)) continue;
            String unit = AuthoringDisplayUnit.declaredUnit(f.name(), "max");
            if (unit == null || unit.isBlank()) continue;
            var metric = new Metric(f.id(), "max", unit, "%".equals(unit) ? f.percentPoints() : null);
            add(anchor, ReferenceMetricCards.label(f, metric), "indicator", List.of(), metric,
                    Translator.get("i18n_ai_visualization_single_value", f.name()));
        }
    }

    private void add(Chart anchor, String title, String type, List<Dimension> dimensions, Metric metric, String basis) {
        add(anchor, title, type, dimensions, List.of(metric), basis);
    }

    private boolean add(Chart anchor, String title, String type, List<Dimension> dimensions, List<Metric> measurements, String basis) {
        if (title.isBlank() || title.length() > 100 || charts.stream().anyMatch(c -> title.equals(c.title()))) return false;
        int i = charts.size();
        String key;
        do key = "nativePosition" + (++i); while (!keys.add(key));
        charts.add(new Chart(key, title, type, anchor.datasetId(), dimensions, measurements,
                anchor.filters(), basis, List.of()));
        for (int index = 0; index < controls.size(); index++) {
            var query = controls.get(index);
            if (!query.targets().contains(anchor.key())) continue;
            var targets = new ArrayList<>(query.targets());
            targets.add(key);
            controls.set(index, new Query(query.key(), query.title(), query.datasetId(), query.fieldId(),
                    query.control(), List.copyOf(targets), query.defaults(), query.row()));
        }
        return true;
    }
}
