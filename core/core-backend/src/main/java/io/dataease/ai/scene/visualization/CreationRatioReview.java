package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/** Review the grain before chart syntax or optional decorations can consume the retry budget. */
final class CreationRatioReview {
    private CreationRatioReview() { }

    // A repair sometimes swaps a rejected raw rate for its numerator and
    // keeps the old title. Compare the displayed claim to the authorized
    // fields, independently of any explanation or the model's confidence.
    static boolean mislabeled(Chart chart, Dataset dataset) {
        if (!"indicator".equals(chart.type()) || chart.title() == null || chart.metrics().size() != 1
                || !chart.questions().isEmpty()) return false;
        var metric = chart.metrics().getFirst();
        if (!"sum".equals(metric.aggregation())) return false;
        var field = dataset.fields().stream().filter(f -> f.id().equals(metric.fieldId())).findFirst().orElse(null);
        if (field == null || field.agg() || field.percentPoints() != null || field.name() == null
                || chart.title().contains(field.name())) return false;
        return dataset.fields().stream().anyMatch(f -> f.percentPoints() != null && f.name() != null
                && f.name().length() >= 2 && chart.title().contains(f.name()));
    }

    static AiVisualizationScene.AnalysisReview prepare(Open open, String request, CreationFindings findings) {
        if (!"create".equals(open.action()) || !CreationBrief.initial(open) || CreationBrief.placed(open)
                || VisualizationDataAgent.instruction(open).isEmpty() || request == null || request.isBlank()
                || open.datasetIds() != null && open.datasetIds().size() > 1) return null;
        var observations = findings.observations();
        if (observations.stream().map(o -> o.plan.dataset().id()).distinct().count() != 1) return null;
        var source = observations.getFirst().plan;
        if (open.datasetIds() != null && !open.datasetIds().isEmpty() && !open.datasetIds().contains(source.dataset().id()))
            return null;
        if (!VisualizationDataAgent.canPrepare(findings, source.dataset().id())
                || observations.stream().noneMatch(o -> CreationFindings.verified(o) && o.rows != null && o.rows > 1)) return null;
        var measures = new LinkedHashMap<String, String>();
        var ratios = new LinkedHashMap<String, String>();
        for (var field : source.dataset().fields()) {
            String alias = source.tokens().get(field.id());
            if (alias == null || field.parameterized() || field.agg() || !"q".equals(field.groupType())
                    || !Set.of(2, 3).contains(field.deType()) || field.name() == null || field.name().isBlank()
                    || "-1".equals(field.id())) continue;
            (CreationAnalysisPlan.percentage(field, new Metric(field.id(), "sum", null))
                    ? ratios : measures).put(alias, field.name());
        }
        if (ratios.isEmpty() || measures.size() < 2 || ratios.size() + measures.size() > 64) return null;
        String prompt = AiPromptResources.section("visualization-analysis.md", "合计之比复核");
        String input = AiVisualizationScene.json(Map.of("request", request, "measures", measures, "rowRates", ratios));
        if (input.length() > 8192) return null;
        var check = new AiVisualizationScene.Exploration(prompt, input, 3);
        return new AiVisualizationScene.AnalysisReview(check, answer ->
                confirm(answer, request, measures, source));
    }

    // Some providers return the display name they used in the explanation.
    // Resolve it only within this authorized source. Names shared by multiple
    // fields, or colliding with a local alias, cannot identify a calculation.
    static String resolve(JsonNode value, Map<String, String> measures, Dataset dataset) {
        if (!value.isTextual()) return null;
        String ref = value.textValue();
        String name = measures.get(ref);
        if (name == null) {
            if (!measures.containsValue(ref)) return null;
            name = ref;
        } else if (!ref.equals(name) && dataset.fields().stream().anyMatch(f -> ref.equals(f.name()))) {
            return null;
        }
        return dataset.fields().stream().map(Field::name).filter(name::equals).count() == 1 ? name : null;
    }

    private static String confirm(JsonNode answer, String request, Map<String, String> measures, CreationAnalysisPlan source) {
        if (answer.size() != 5 || !"ratioOfSums".equals(answer.path("decision").textValue())
                || !VisualizationIntentRouter.quoted(answer.get("quote"), request)) return null;
        String numerator = resolve(answer.path("numerator"), measures, source.dataset());
        String denominator = resolve(answer.path("denominator"), measures, source.dataset());
        String purpose = CreationBrief.line(answer.get("purpose"), 500);
        if (numerator == null || denominator == null || numerator.equals(denominator) || purpose == null
                || !purpose.contains(numerator) || !purpose.contains(denominator)
                || purpose.contains("<") || purpose.contains(">")) return null;
        // The only possible output is an ordinary, uncommitted calculation proposal.
        // Preparation, access, observation and final delivery checks still apply.
        var result = JsonNodeFactory.instance.objectNode();
        result.putObject("dataPreparation").put("kind", "calculation").put("datasetId", source.alias())
                .put("purpose", purpose);
        return result.toString();
    }
}
