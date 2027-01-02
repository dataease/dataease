package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;

/**
 * Show the actual values behind a verified share or ranking in a reference table.
 * Never derive a second aggregation, assume a date or use a template field.
 */
final class ReferenceTables {
    private ReferenceTables() { }

    // Called only for a new automatic composition, after explicit chart
    // counts, placement constraints, reports and repeat requests opted out.
    static Plan complete(Open open, Plan plan, CreationFindings findings) {
        if (findings == null || !CreationBrief.placed(open)
                || !open.creative().reference().features().contains("charts")) return plan;
        long missing = open.creative().reference().regions().stream().filter(r -> "table".equals(r.role())).count();
        var covered = new HashSet<String>();
        var names = new HashSet<String>();
        var keys = new HashSet<String>();
        for (var chart : plan.charts()) {
            if ("detail".equals(chart.type()) || "table".equals(chart.type())) {
                covered.add(chart.datasetId());
                missing--;
            }
            names.add(chart.title());
            keys.add(chart.key());
        }
        if (missing <= 0) return plan;
        var charts = new ArrayList<>(plan.charts());
        var controls = new ArrayList<>(plan.queries());
        controls.forEach(q -> keys.add(q.key()));
        // Prioritize the original amounts behind a ring over a second
        // presentation of bars whose value labels may already be visible.
        var candidates = plan.charts().stream().filter(ReferenceTables::eligible)
                .sorted(Comparator.comparing(c -> !"pie".equals(c.type()))).toList();
        int next = 1;
        for (var chart : candidates) {
            if (missing <= 0 || charts.size() >= 64) break;
            if (covered.contains(chart.datasetId())) continue;
            var source = findings.observations().stream().filter(o -> supports(o, chart)).findFirst().orElse(null);
            if (source == null) continue;
            String title = source.plan.field(chart.dimensions().getFirst().fieldId()).name()
                    + " · " + source.plan.field(chart.metrics().getFirst().fieldId()).name();
            if (title.length() > 100 || !names.add(title)) continue;
            String key;
            do key = "referenceTable" + next++; while (!keys.add(key));
            var slot = chart.slot() == null ? null : new CreationSlot(chart.slot().row(), chart.slot().weight(), false, null);
            charts.add(new Chart(key, title, "table", chart.datasetId(), chart.dimensions(), chart.metrics(),
                    chart.filters(), Translator.get("i18n_ai_visualization_grouped_values", chart.title()), List.of(), slot));
            for (int i = 0; i < controls.size(); i++) {
                var q = controls.get(i);
                if (!q.targets().contains(chart.key())) continue;
                var targets = new ArrayList<>(q.targets());
                targets.add(key);
                controls.set(i, new Query(q.key(), q.title(), q.datasetId(), q.fieldId(), q.control(),
                        List.copyOf(targets), q.defaults(), q.row()));
            }
            covered.add(chart.datasetId());
            missing--;
        }
        return charts.size() == plan.charts().size() ? plan : plan.withContent(List.copyOf(charts), List.copyOf(controls));
    }

    private static boolean eligible(Chart chart) {
        var slot = chart.slot();
        if (slot != null && (slot.overlay() != null || slot.anchor() != null || Boolean.TRUE.equals(slot.fixedRow())))
            return false;
        return ("pie".equals(chart.type()) || "bar".equals(chart.type()))
                && chart.limit() == null && chart.dimensions().size() == 1 && chart.metrics().size() == 1
                && chart.dimensions().getFirst().dateStyle() == null && chart.questions().isEmpty();
    }

    private static boolean supports(CreationObservations source, Chart chart) {
        var metric = chart.metrics().getFirst();
        var scope = source.plan;
        return scope.dataset().id().equals(chart.datasetId()) && scope.periods().isEmpty()
                && CreationAnalysisPlan.sameFilters(scope.filters(), chart.filters())
                && source.limitations.isEmpty() && source.singleRowPerGroup(chart.dimensions().getFirst().fieldId())
                && scope.metrics().stream().anyMatch(m -> m.fieldId().equals(metric.fieldId())
                    && m.aggregation().equals(metric.aggregation()));
    }
}
