package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Resolve a conflict between a declared stage count and its operation before the first read. */
record StageAggregationReview(ObjectNode proposal, int index, String group, String quantity, String operation) {
    private static final Set<String> CONFLICTS = Set.of("max", "min", "avg");

    static StageAggregationReview find(ObjectNode proposal, List<Dataset> datasets, Map<String, String> aliases,
                                       String request) {
        var sources = proposal.path("sources");
        if (!sources.isArray() || sources.size() > CreationAnalysisPlan.MAX_SOURCES * 2) return null;
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            var stage = source.path("stages");
            if (!stage.isArray() || stage.size() != 4 || source.hasNonNull("stageColumns")
                    || !Set.of("compare", "funnel").contains(stage.path(2).asText(""))
                    || !VisualizationIntentRouter.quoted(stage.path(3), request)) continue;
            var key = source.path("dataset").asText("");
            if (!key.matches("D[0-9]+")) continue;
            var dataset = datasets.stream().filter(d -> d.id().equals(aliases.get(key))).findFirst().orElse(null);
            if (dataset == null || !source.path("groups").isArray()
                    || source.path("groups").valueStream().noneMatch(stage.get(0)::equals)) continue;
            var group = CreationAnalysisPlan.reviewField(dataset, key, stage.path(0), aliases);
            var quantity = CreationAnalysisPlan.reviewField(dataset, key, stage.path(1), aliases);
            if (group == null || quantity == null || !"d".equals(group.groupType()) || group.deType() == 1
                    || !"q".equals(quantity.groupType()) || !Set.of(2, 3).contains(quantity.deType())) continue;
            var metric = binding(source, stage.get(1));
            if (metric == null) continue;
            var operation = metric.path(metric.size() - 1).asText("");
            if (CONFLICTS.contains(operation))
                return new StageAggregationReview(proposal, i, group.name(), quantity.name(), operation);
        }
        return null;
    }

    private static ArrayNode binding(JsonNode source, JsonNode key) {
        var metrics = source.path("metrics");
        if (!metrics.isArray() || metrics.size() > 12) return null;
        ArrayNode result = null;
        for (var pair : metrics) {
            if (!key.equals(pair.path(0))) continue;
            if (result != null || !(pair instanceof ArrayNode fields) || fields.size() < 2 || fields.size() > 3)
                return null;
            result = fields;
        }
        return result;
    }

    private static boolean sameFilters(JsonNode a, JsonNode b) {
        return a.equals(b) || (a.isMissingNode() || a.isArray() && a.isEmpty())
                && (b.isMissingNode() || b.isArray() && b.isEmpty());
    }

    // A planner may give each grouping its own entry. A review changes only
    // the same measure and operation on the same population. Never copy a
    // model-provided binding, filter, partition or aggregate into the plan.
    String confirm(JsonNode verdict, String question) {
        if (!"stageTotals".equals(verdict.path("decision").textValue())
                || !VisualizationIntentRouter.quoted(verdict.path("quote"), question)) return null;
        var copy = proposal.deepCopy();
        var primary = copy.path("sources").path(index);
        var stage = primary.path("stages");
        for (var source : copy.path("sources")) {
            if (!primary.path("dataset").equals(source.path("dataset"))
                    || primary.path("inheritScope").asBoolean() != source.path("inheritScope").asBoolean()
                    || !sameFilters(primary.path("filters"), source.path("filters"))
                    || !primary.path("periods").equals(source.path("periods"))
                    || !primary.path("annual").equals(source.path("annual"))
                    || !primary.path("split").equals(source.path("split"))
                    || source.hasNonNull("stageColumns")
                    || source.hasNonNull("stages") && !stage.equals(source.path("stages"))) continue;
            var pair = binding(source, stage.get(1));
            if (pair != null && operation.equals(pair.get(pair.size() - 1).textValue()))
                pair.set(pair.size() - 1, pair.textNode("sum"));
        }
        return copy.toString();
    }
}
