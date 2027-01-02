package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.*;

/** A reviewer can recover an explicitly requested display unit without modifying the statistic or its source. */
final class CreationDisplayReview {
    private CreationDisplayReview() { }

    static Plan apply(Plan plan, ObjectNode reply, List<Map<String, Object>> bindings, String request, List<Dataset> datasets) {
        // An unscoped unit has no trustworthy chart target. Ask the same
        // reviewer to attach it to a binding instead of replanning the page.
        if (reply.has("displayUnits")) throw invalid();
        var charts = new ArrayList<>(plan.charts());
        boolean changed = false;
        for (var node : reply.path("reviews")) {
            if (!(node instanceof ObjectNode review)) continue;
            var fixes = review.remove("displayUnits");
            if (fixes == null || fixes.isNull() || fixes.isArray() && fixes.isEmpty()) continue;
            int index = index(bindings, review.path("ref").asText());
            if (index < 0 || index >= charts.size() || !bindings.get(index).containsKey("displayRole")) throw invalid();
            var chart = charts.get(index);
            var metrics = new ArrayList<>(chart.metrics());
            if (!fixes.isArray() || fixes.size() > metrics.size()) throw invalid();
            var source = datasets.stream().filter(s -> s.id().equals(chart.datasetId())).findFirst()
                    .orElseThrow(CreationDisplayReview::invalid);
            var updated = new HashSet<Integer>();
            for (var fix : fixes) {
                if (!fix.isArray() || fix.size() != 3 || !fix.get(0).isInt() || !fix.get(1).isTextual()
                        || !fix.get(2).isTextual()) throw invalid();
                int position = fix.get(0).intValue() - 1;
                if (position < 0 || position >= metrics.size() || !updated.add(position)) throw invalid();
                var metric = metrics.get(position);
                var field = source.fields().stream().filter(f -> f.id().equals(metric.fieldId()))
                        .findFirst().orElseThrow(CreationDisplayReview::invalid);
                var unit = fix.get(1).textValue().strip().replace('％', '%');
                String annotated = AuthoringDisplayUnit.annotated(field.name(), field.description());
                var quote = fix.get(2);
                // Confirmations are idempotent. A reviewer sometimes repeats the
                // source unit with an empty citation. Accept it only as a no-op,
                // never as permission to write a unit or override a conversion.
                boolean blank = quote.textValue().isBlank();
                if (!blank && !VisualizationIntentRouter.quoted(quote, request)) throw invalid();
                if (!unit.isBlank() && unit.equals(metric.unit())) continue;
                boolean original = metric.unit() == null || metric.unit().isEmpty();
                if (blank) {
                    if (original && unit.equals(AuthoringDisplayUnit.declaredUnit(annotated, metric.aggregation())))
                        continue;
                    throw invalid();
                }
                // A computed ratio can have a verified fractional scale, but a
                // division alone (e.g. price per order) is not a percentage.
                // Require a semantic review and the author's exact metric name.
                boolean rate = "%".equals(unit) && Boolean.FALSE.equals(field.percentPoints())
                        && field.agg() && original
                        && quote.textValue().strip().equals(field.name())
                        && !Set.of("count", "count_distinct").contains(metric.aggregation());
                if (unit.isBlank() || unit.length() > 32 || !unit.matches("[\\p{L}%/²³]+")
                        || !rate && !quote.asText().replace('％', '%').contains(unit)
                        || !AuthoringDisplayUnit.compatible(annotated, unit, metric.aggregation())) throw invalid();
                var stored = AuthoringDisplayUnit.annotation(annotated, metric.aggregation());
                if ("%".equals(unit) && !"%".equals(stored) && field.percentPoints() == null
                        && metric.percentPoints() == null) throw invalid();
                if (!"%".equals(unit) && "%".equals(metric.unit())) throw invalid();
                metrics.set(position, new Metric(metric.fieldId(), metric.aggregation(), unit, metric.percentPoints(), metric.sort()));
                changed = true;
            }
            charts.set(index, new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), chart.dimensions(),
                    List.copyOf(metrics), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit()));
        }
        return changed ? plan.withCharts(List.copyOf(charts)) : plan;
    }

    private static int index(List<Map<String, Object>> bindings, String ref) {
        for (int i = 0; i < bindings.size(); i++) if (ref.equals(bindings.get(i).get("ref"))) return i;
        return -1;
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("displayUnits 只能给出本图的度量序号、明确要求的兼容单位和包含该单位的原话。没有依据时省略。");
    }
}
