package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/**
 * A calendar predicate can still cover many periods or business units.
 * Reconcile only verified multi-row groups and the specific raw measures
 * reviewed in this proposal. No field, date or grouping can be substituted.
 */
final class CreationSnapshotReview {
    private static final String CANDIDATES = "snapshotMetrics";
    private static final String CHOICES = "snapshotAggregation";

    private CreationSnapshotReview() { }

    static void describe(Plan plan, Chart chart, Dataset dataset, CreationFindings findings, Map<String, Object> binding) {
        if (findings == null || dataset == null
                || Boolean.TRUE.equals(binding.get("annualSingleRow")) || !timeBound(chart, dataset)
                || plan.queries().stream().anyMatch(q -> !q.defaults().isEmpty() && q.targets().contains(chart.key()))
                || !(chart.dimensions().isEmpty() ? findings.multipleRows(chart) : findings.repeatedGroup(plan, chart)))
            return;
        var candidates = new ArrayList<Integer>();
        for (int i = 0; i < chart.metrics().size(); i++) {
            var m = chart.metrics().get(i);
            if (m.aggregation() == null || !Set.of("max", "min", "avg").contains(m.aggregation())
                    || m.percentPoints() != null) continue;
            var field = dataset.fields().stream().filter(f -> f.id().equals(m.fieldId())).findFirst().orElse(null);
            if (field != null && !field.agg() && (field.deType() == 2 || field.deType() == 3)
                    && !CreationAnalysisPlan.percentage(field, m))
                candidates.add(i + 1);
        }
        if (!candidates.isEmpty()) binding.put(CANDIDATES, List.copyOf(candidates));
    }

    private static boolean timeBound(Chart chart, Dataset dataset) {
        for (var filter : items(chart.filters(), 32)) {
            if ("latest".equals(filter.operator())) return true;
            var bounded = switch (filter.operator()) {
                case "period", "between", "eq" -> true;
                case "in" -> filter.values().size() == 1;
                default -> false;
            };
            if (bounded && dataset.fields().stream().anyMatch(field ->
                    field.id().equals(filter.fieldId()) && field.deType() == 1)) return true;
        }
        return false;
    }

    static Plan apply(Plan plan, ObjectNode reply, List<Map<String, Object>> bindings) {
        if (reply.has("question")) return plan;
        if (reply.has(CHOICES)) throw invalid();
        var charts = new ArrayList<>(plan.charts());
        boolean changed = false;
        // ReviewDirectory has verified that each reference appears exactly once.
        for (var row : reply.path("reviews")) {
            if (!(row instanceof ObjectNode review)) throw invalid();
            var choices = review.remove(CHOICES);
            int i = 0;
            while (i < bindings.size() && !review.path("ref").asText().equals(bindings.get(i).get("ref"))) i++;
            if (i == bindings.size()) throw invalid();
            if (!(bindings.get(i).get(CANDIDATES) instanceof List<?> indexes)) {
                if (choices != null && !(choices.isArray() && choices.isEmpty())) throw invalid();
                continue;
            }
            if (i >= charts.size() || choices == null || !choices.isArray() || choices.size() != indexes.size())
                throw invalid();
            var chart = charts.get(i);
            var metrics = new ArrayList<>(chart.metrics());
            for (int j = 0; j < indexes.size(); j++) {
                var action = choices.get(j).asText("");
                if ("keep".equals(action)) continue;
                if (!"sum".equals(action)) throw invalid();
                int index = (int) indexes.get(j) - 1;
                var old = metrics.get(index);
                metrics.set(index, new Metric(old.fieldId(), "sum", old.unit(), old.percentPoints(), old.sort()));
            }
            if (metrics.equals(chart.metrics())) continue;
            changed = true;
            charts.set(i, new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), chart.dimensions(),
                    List.copyOf(metrics), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit()));
        }
        return changed ? plan.withCharts(List.copyOf(charts)) : plan;
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("仅有 snapshotMetrics 的条目必须逐项填写 snapshotAggregation 数组，按给定序号顺序每项取 sum 或 keep。"
                + "同日可加明细需要汇总时用 sum。明确极值、均值或非可加口径用 keep。不要只在 basis 建议修改。");
    }
}
