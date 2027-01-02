package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/** A valid axis can still answer a different question from its neighbouring plots. */
final class CreationGroupingReview {
    private CreationGroupingReview() { }

    private static boolean plain(Chart chart) {
        return chart.slot() == null && chart.limit() == null && chart.metrics().size() == 1
                && chart.filters().isEmpty() && chart.questions().isEmpty();
    }

    // Only offer existing, already bound measures. Never use a reviewer-provided field,
    // expression, dataset, filter, aggregation, unit or target list.
    static void offer(Plan page, List<Map<String, Object>> bindings, Map<String, Dataset> sources, String request) {
        var charts = page.charts();
        if (charts.size() < 2 || bindings.size() != charts.size() || request == null || request.isBlank()
                || !page.queries().isEmpty() || page.design() != null) return;
        for (int i = 0; i < charts.size(); i++) {
            var c = charts.get(i);
            var binding = bindings.get(i);
            if (!plain(c) || !binding.containsKey("confirmTitle") || c.dimensions().size() != 1
                    || !Set.of("bar", "bar-horizontal", "line", "area", "pie").contains(c.type())) continue;
            var current = c.metrics().getFirst();
            var options = new LinkedHashMap<String, String>();
            boolean covered = false;
            for (int j = 0; j < charts.size(); j++) {
                var peer = charts.get(j);
                if (i == j || !plain(peer) || !c.datasetId().equals(peer.datasetId())) continue;
                var m = peer.metrics().getFirst();
                boolean same = current.fieldId().equals(m.fieldId()) && current.aggregation().equals(m.aggregation());
                String ref = (String) bindings.get(j).get("ref");
                if (same && "sum".equals(m.aggregation()) && "funnel".equals(peer.type())
                        && peer.dimensions().size() == 1 && !"pie".equals(c.type())
                        && !peer.dimensions().getFirst().fieldId().equals(c.dimensions().getFirst().fieldId()))
                    binding.put("stageSource", ref);
                if (!peer.dimensions().isEmpty() || !"indicator".equals(peer.type())) continue;
                if (same) covered = true;
                else if ("sum".equals(m.aggregation()) && !bindings.get(j).containsKey("checkRateTotal")
                        && !bindings.get(j).containsKey("snapshotMetrics"))
                    sources.get(c.datasetId()).fields().stream().filter(f -> f.id().equals(m.fieldId())
                            && !f.agg() && !f.parameterized() && !CreationAnalysisPlan.percentage(f, m)
                            && f.name() != null && !f.name().isBlank() && request.contains(f.name()))
                            .findFirst().ifPresent(f -> options.put(ref, f.name()));
            }
            // A correction must keep the original overall number elsewhere.
            if (covered && !options.isEmpty() && !binding.containsKey("stageSource")
                    && c.dimensions().getFirst().dateStyle() == null
                    && Set.of("count", "count_distinct", "sum").contains(current.aggregation()))
                binding.put("measureOptions", options);
        }
    }

    static Plan apply(Plan page, ObjectNode verdict, List<Map<String, Object>> bindings, String request) {
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < page.charts().size() && i < bindings.size(); i++)
            indices.put((String) bindings.get(i).get("ref"), i);
        var charts = new ArrayList<>(page.charts());
        for (var item : verdict.path("reviews")) {
            if (!(item instanceof ObjectNode entry)) continue;
            var match = entry.remove("breakdown");
            if (match == null || match.isNull() || "keep".equals(match.textValue())) continue;
            var index = indices.get(entry.path("ref").asText(""));
            var peer = indices.get(match.path("from").asText(""));
            if (index == null || peer == null || !match.isObject() || match.size() != 2
                    || !VisualizationIntentRouter.quoted(match.get("quote"), request))
                throw invalid();
            var option = bindings.get(index);
            var source = page.charts().get(peer);
            var target = page.charts().get(index);
            var title = CreationBrief.line(entry.path("correctedTitle"), 60);
            if (!option.containsKey("stageSource") && !option.containsKey("measureOptions")
                    || !target.datasetId().equals(source.datasetId()) || title == null || title.contains("<")
                    || title.contains(">") || entry.hasNonNull("ranking")) throw invalid();
            String ref = match.get("from").textValue();
            var m = target.metrics().getFirst();
            List<Dimension> dimensions = target.dimensions();
            if (ref.equals(option.get("stageSource"))) {
                dimensions = List.of(dimensions.getFirst(), new Dimension(source.dimensions().getFirst().fieldId(), null));
                m = new Metric(m.fieldId(), m.aggregation(), m.unit(), m.percentPoints());
            } else if (option.get("measureOptions") instanceof Map<?, ?> choices
                    && choices.get(ref) instanceof String field && match.get("quote").textValue().contains(field)) {
                var other = source.metrics().getFirst();
                m = new Metric(other.fieldId(), other.aggregation(), other.unit(), other.percentPoints(), m.sort());
            } else throw invalid();
            charts.set(index, new Chart(target.key(), title, target.type(), target.datasetId(), dimensions,
                    List.of(m), target.filters(), target.basis(), target.questions(), target.slot(), target.limit()));
        }
        return page.charts().equals(charts) ? page : page.withCharts(List.copyOf(charts));
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("请逐图核对分类和指标。breakdown 只能引用本图提供的来源及作者原话，其他情况填 keep。");
    }
}
