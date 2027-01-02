package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenPanel;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** A panel title and the individual captions inside a live rich-text panel are independent. */
final class ScreenCaptionReview {
    private ScreenCaptionReview() { }

    static void describe(Plan plan, Chart chart, Map<String, Object> binding, String request) {
        if (!"brief".equals(chart.type()) || plan.design() == null || plan.design().report() == null
                || !(binding.get("fields") instanceof Map<?, ?> fields)
                || !Boolean.TRUE.equals(fields.get("multipleSourceRows"))) return;
        for (var row : plan.design().report().rows()) for (var panel : row) {
            if (!chart.key().equals(panel.key()) || !editable(panel)) continue;
            var labels = new LinkedHashMap<String, String>();
            for (var cell : panel.values()) {
                if (cell.label() == null || cell.label().isBlank() || cell.change() != null || cell.detail() != null
                        || Objects.toString(request, "").contains(cell.label())) continue;
                labels.put(key(cell), cell.label());
            }
            if (!labels.isEmpty()) binding.put("valueLabels", Map.copyOf(labels));
            return;
        }
    }

    private static boolean editable(ScreenPanel panel) {
        return !Boolean.TRUE.equals(panel.linkedLegend()) && panel.values() != null
                && Set.of("ledger", "matrix", "feature", "card").contains(panel.kind());
    }

    private static String key(ScreenValue cell) {
        return "metric" + (cell.index() + 1);
    }

    static Plan apply(Plan plan, ObjectNode verdict, List<Map<String, Object>> bindings) {
        var proposals = new HashMap<String, JsonNode>();
        for (var item : verdict.path("reviews")) {
            if (!(item instanceof ObjectNode review)) continue;
            var labels = review.remove("correctedLabels");
            if (labels != null && labels.isObject()) proposals.put(review.path("ref").asText(), labels);
        }
        if (proposals.isEmpty() || plan.design() == null || plan.design().report() == null) return plan;
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < Math.min(plan.charts().size(), bindings.size()); i++) {
            if (bindings.get(i).containsKey("valueLabels")) indices.put(plan.charts().get(i).key(), i);
        }
        if (indices.isEmpty()) return plan;
        var original = plan.design().report().rows();
        var rows = new ArrayList<>(original);
        for (int r = 0; r < rows.size(); r++) {
            var row = new ArrayList<>(rows.get(r));
            for (int c = 0; c < row.size(); c++) {
                var panel = row.get(c);
                var index = indices.get(panel.key());
                if (index == null || !editable(panel)) continue;
                var binding = bindings.get(index);
                var labels = proposals.get(binding.get("ref"));
                if (labels == null || !(binding.get("valueLabels") instanceof Map<?, ?> offered)) continue;
                var values = new ArrayList<>(panel.values());
                for (int i = 0; i < values.size(); i++) {
                    var cell = values.get(i);
                    // A coverage repair may already have paired or relocated this value.
                    if (cell.label() == null || !cell.label().equals(offered.get(key(cell)))
                            || cell.change() != null || cell.detail() != null) continue;
                    var caption = CreationBrief.line(labels.get(key(cell)), 36);
                    if (caption == null || caption.contains("<") || caption.contains(">") || caption.equals(cell.label()))
                        continue;
                    values.set(i, new ScreenValue(cell.index(), null, null, caption, cell.code(), cell.digits()));
                }
                if (!values.equals(panel.values())) row.set(c, ScreenCoverageReview.withValues(panel, values));
            }
            if (!row.equals(rows.get(r))) rows.set(r, List.copyOf(row));
        }
        return rows.equals(original) ? plan : ScreenCoverageReview.withRows(plan, rows);
    }
}
