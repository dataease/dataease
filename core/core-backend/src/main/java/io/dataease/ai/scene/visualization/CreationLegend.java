package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** A narrative panel and a native ring can use different authorized datasets.
 * Link their colours only after matching all names and independently recomputing all three shares. */
final class CreationLegend {
    private CreationLegend() { }

    static Plan link(Plan page, CreationFindings findings) {
        var design = page.design();
        if (design == null || design.report() == null) return page;
        var report = design.report();
        var charts = new HashMap<String, Chart>();
        for (var chart : page.charts()) charts.put(chart.key(), chart);
        var rows = report.rows().stream().map(row -> row.stream().map(panel -> {
            if (!"mix".equals(panel.kind())) return panel;
            var plot = charts.get(panel.plot());
            var text = charts.get(panel.key());
            var linked = verify(page, findings, plot, text, panel.values());
            if (linked == null && plot != null) {
                findings.observations().stream().filter(o -> o.plan.dataset().id().equals(plot.datasetId()))
                        .forEach(o -> o.limitations.add("independentLegend"));
            }
            return new ScreenPanel(panel.kind(), panel.key(), panel.plot(), panel.tag(), panel.note(), panel.weight(),
                    linked == null ? panel.values() : linked, panel.rank(), panel.artTitle(), linked != null);
        }).toList()).toList();
        return page.withDesign(new PageDesign(design.version(), design.pattern(), design.composition(), design.intensity(),
                design.accent(), design.caption(), design.marks(), design.asset(), design.palettePattern(),
                design.cardImages(), design.effects(), new ScreenReport(report.badge(), report.kicker(),
                report.period(), report.source(), rows)));
    }

    private static List<ScreenValue> verify(Plan page, CreationFindings findings, Chart plot,
                                            Chart text, List<ScreenValue> values) {
        if (plot == null || text == null || plot.dimensions().size() != 1 || plot.metrics().size() != 1
                || values.size() < 3 || !text.dimensions().isEmpty()
                || page.queries().stream().anyMatch(q -> q.targets().contains(plot.key())
                || q.targets().contains(text.key()))) return null;
        String dimension = plot.dimensions().getFirst().fieldId();
        var members = findings.observations().stream()
                .filter(o -> o.compositions.containsKey(dimension) && valid(o)
                        && CreationFindings.covers(o, o.plan.primary(), page, plot))
                .map(o -> o.compositions.get(dimension)).findFirst().orElse(null);
        if (members == null) return null;
        var total = members.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0) return null;
        var remaining = new HashSet<>(members.keySet());
        var matched = new ArrayList<>(values);
        for (int i = 0; i < 3; i++) {
            var value = values.get(i);
            if (value.index() < 0 || value.index() >= text.metrics().size()) return null;
            var metric = text.metrics().get(value.index());
            var evidence = findings.observations().stream().filter(o -> valid(o)
                    && o.values.containsKey(metric.fieldId()) && CreationFindings.covers(o, metric, page, text)
                    && o.singleRow() && (o.year == null || !o.year.dynamic()))
                    .findFirst().orElse(null);
            if (evidence == null) return null;
            var field = evidence.plan.field(metric.fieldId());
            var names = members.keySet().stream().filter(n -> field.name().contains(n)).toList();
            if (names.size() != 1 || !remaining.remove(names.getFirst())) return null;
            String name = names.getFirst();
            var points = field.percentPoints() != null ? field.percentPoints() : metric.percentPoints();
            if (points == null && AuthoringDisplayUnit.alreadyIn(field.name(), "%", metric.aggregation())) points = true;
            if (points == null) return null;
            var observed = evidence.values.get(metric.fieldId()).movePointRight(points ? 0 : 2);
            var computed = members.get(name).movePointRight(2).divide(total, 8, RoundingMode.HALF_UP);
            // A published share can have been rounded to a tenth of a percentage point.
            if (computed.subtract(observed).abs().compareTo(new BigDecimal("0.05")) > 0) return null;
            matched.set(i, new ScreenValue(value.index(), value.change(), value.detail(), name, value.code(), value.digits()));
        }
        return List.copyOf(matched);
    }

    private static boolean valid(CreationObservations observation) {
        return Collections.disjoint(observation.limitations, Set.of("changed", "budget", "unavailable", "mismatch"));
    }
}
