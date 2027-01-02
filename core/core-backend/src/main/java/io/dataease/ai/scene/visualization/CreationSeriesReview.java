package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;

import java.util.*;

/** Confirm whether time and category were requested together, before any query is run. */
record CreationSeriesReview(ObjectNode proposal, int source, int entry, String grain, String dimension,
                            Map<String, String> options) {

    static CreationSeriesReview find(ObjectNode proposal, List<Dataset> datasets, Map<String, String> aliases,
                                     String request) {
        var sources = proposal.path("sources");
        if (!sources.isArray() || sources.size() > CreationAnalysisPlan.MAX_SOURCES * 2) return null;
        for (int i = 0; i < sources.size(); i++) {
            var item = sources.get(i);
            var time = item.path("time");
            var quotes = item.path("groupQuotes");
            var period = item.has("timeQuote") ? item.get("timeQuote") : time.path(2);
            if (!time.isArray() || time.size() < 2 || !VisualizationIntentRouter.quoted(period, request)
                    || !quotes.isArray() || quotes.size() > 2 || !item.path("groups").isArray()
                    || !item.path("periods").isEmpty() || item.hasNonNull("stages") || item.hasNonNull("annual")
                    || !item.path("metrics").isArray() || item.path("metrics").size() > 12) continue;
            String alias = item.path("dataset").asText("");
            var dataset = datasets.stream().filter(d -> d.id().equals(aliases.get(alias))).findFirst().orElse(null);
            if (dataset == null || CreationAnalysisPlan.reviewField(dataset, alias, time.get(0), aliases) == null) continue;
            for (int j = 0; j < quotes.size(); j++) {
                var pair = quotes.get(j);
                if (!pair.isArray() || pair.size() != 2 || !VisualizationIntentRouter.quoted(pair.get(1), request)
                        || item.get("groups").valueStream().noneMatch(pair.get(0)::equals)) continue;
                var field = CreationAnalysisPlan.reviewField(dataset, alias, pair.get(0), aliases);
                String text = pair.get(1).textValue();
                if (field == null || !text.contains(field.name()) || !text.contains(period.textValue())) continue;
                var options = new LinkedHashMap<String, String>();
                for (var metric : item.get("metrics")) {
                    var value = CreationAnalysisPlan.reviewField(dataset, alias, metric.path(0), aliases);
                    if (value != null && !value.name().isBlank() && text.contains(value.name()))
                        options.put(metric.get(0).textValue(), value.name());
                }
                if (!options.isEmpty())
                    return new CreationSeriesReview(proposal, i, j, period.textValue(), field.name(), Map.copyOf(options));
            }
        }
        return null;
    }

    // Only fill the omitted measure list in the cited clause. Never overwrite a
    // declared list, alter a predicate or turn a field outside that clause into a series.
    String confirm(JsonNode reply) {
        var selection = reply.path("joint");
        if (reply.size() != 1 || !selection.isArray() || selection.isEmpty() || selection.size() > options.size())
            return null;
        var seen = new HashSet<String>();
        for (var value : selection)
            if (!value.isTextual() || !options.containsKey(value.textValue()) || !seen.add(value.textValue())) return null;
        var checked = proposal.deepCopy();
        var pair = (ArrayNode) checked.path("sources").get(source).path("groupQuotes").get(entry);
        pair.add(selection);
        return checked.toString();
    }
}
