package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenPanel;

import java.util.*;

/** The read-only audit may flag omissions and unrelated comparisons, never construct a binding. */
record ScreenCoverageReview(List<List<String>> panels, Map<String, String> unassigned, Map<String, Pair> pairs) {
    record Pair(int row, int column, int item, String value, String delta) { }
    private static final int MAX_CANDIDATES = 96;
    private static final int MAX_CHARS = 6000;
    static final String INSTRUCTION = AiPromptResources.read("visualization-screen-review.md");

    static ScreenCoverageReview prepare(Plan plan, List<Dataset> catalog, Map<String, String> aliases) {
        if (plan.design() == null || plan.design().report() == null) return null;
        var arranged = plan.design().report().rows().stream()
                .map(row -> row.stream().map(ScreenPanel::kind).toList()).toList();
        var used = new HashMap<String, Set<String>>();
        var byKey = new HashMap<String, Chart>();
        for (var chart : plan.charts()) {
            byKey.put(chart.key(), chart);
            var assigned = used.computeIfAbsent(chart.datasetId(), ignored -> new HashSet<>());
            chart.metrics().forEach(metric -> assigned.add(metric.fieldId()));
            chart.dimensions().forEach(dimension -> assigned.add(dimension.fieldId()));
        }
        var sources = new HashMap<String, String>();
        var identifiers = new HashMap<String, String>();
        aliases.forEach((name, id) -> {
            if (name.matches("D[0-9]+")) sources.put(id, name);
            else if (name.matches("D[0-9]+F[0-9]+")) identifiers.put(name.substring(0, name.indexOf('F')) + ":" + id, name);
        });
        var names = new HashMap<String, Map<String, String>>();
        var unused = new LinkedHashMap<String, String>();
        int remaining = MAX_CHARS;
        for (var dataset : catalog) {
            var assigned = used.get(dataset.id());
            if (assigned == null || !sources.containsKey(dataset.id())) continue;
            var fields = new HashMap<String, String>();
            names.put(dataset.id(), fields);
            for (var field : dataset.fields()) {
                if (field.name() == null || field.name().length() > 128) continue;
                if (assigned.contains(field.id())) {
                    fields.put(field.id(), field.name());
                    continue;
                }
                if (remaining <= 0 || unused.size() >= MAX_CANDIDATES || "-1".equals(field.id())
                        || !Boolean.TRUE.equals(field.agg()) && !"q".equals(field.groupType())) continue;
                var alias = identifiers.get(sources.get(dataset.id()) + ":" + field.id());
                if (alias == null) continue;
                remaining -= alias.length() + field.name().length();
                if (remaining >= 0) unused.put(alias, field.name());
            }
        }
        var pairs = comparisons(plan.design().report().rows(), byKey, names);
        return unused.isEmpty() && pairs.isEmpty() ? null : new ScreenCoverageReview(arranged, unused, pairs);
    }

    // A chart audit sees a flat axis list. Preserve the actual value / delta relationship
    // so an unrelated rate cannot pass solely because both fields exist on the same axis.
    private static Map<String, Pair> comparisons(List<List<ScreenPanel>> rows, Map<String, Chart> charts,
                                                  Map<String, Map<String, String>> names) {
        var result = new LinkedHashMap<String, Pair>();
        int remaining = MAX_CHARS;
        for (int row = 0; row < rows.size(); row++) {
            var panels = rows.get(row);
            for (int col = 0; col < panels.size(); col++) {
                var panel = panels.get(col);
                var chart = charts.get(panel.key());
                if (chart == null || !"brief".equals(chart.type())) continue;
                var fields = names.get(chart.datasetId());
                if (fields == null) continue;
                for (int i = 0; i < panel.values().size(); i++) {
                    var item = panel.values().get(i);
                    if (item.change() == null) continue;
                    var primary = fields.get(chart.metrics().get(item.index()).fieldId());
                    var delta = fields.get(chart.metrics().get(item.change()).fieldId());
                    if (primary == null || delta == null) continue;
                    remaining -= primary.length() + delta.length();
                    if (remaining < 0 || result.size() >= MAX_CANDIDATES) return result;
                    result.put("p" + (result.size() + 1), new Pair(row, col, i, primary, delta));
                }
            }
        }
        return result;
    }

    // Require a verbatim pair or a verbatim author request with an unused, in-scope measure.
    // Do not interpolate the model's free text into the correction.
    void check(ObjectNode answer, String request) {
        var mismatch = answer.remove("mismatch");
        if (mismatch != null && mismatch.isObject()) {
            var pair = pairs.get(mismatch.path("id").asText(""));
            if (pair != null && pair.value().equals(mismatch.path("value").textValue())
                    && pair.delta().equals(mismatch.path("delta").textValue())) {
                throw new InvalidAnswer("screen.rows[" + pair.row() + "][" + pair.column() + "] 的 items["
                        + pair.item() + "] 变化量与主值不匹配。请核对这一分区所有 v 和 delta 的业务对象。"
                        + "占比、里程等补充量放入 detail 或独立成项。只用 replacePanels 修正涉及的分区。");
            }
        }
        JsonNode missing = answer.remove("missing");
        if (missing == null || !missing.isObject() || !VisualizationIntentRouter.quoted(missing.get("quote"), request))
            return;
        var row = missing.path("row");
        var col = missing.path("column");
        if (!valid(row, panels.size()) || !valid(col, panels.get(row.intValue()).size())) return;
        var fields = missing.path("fields");
        if (!fields.isArray() || fields.isEmpty() || fields.size() > ScreenReportCompiler.MAX_FIELDS) return;
        var candidates = new LinkedHashSet<String>();
        for (var item : fields) {
            if (!item.isTextual() || !unassigned.containsKey(item.textValue())) return;
            candidates.add(item.textValue());
        }
        throw new InvalidAnswer("作者明确要求的内容在 screen.rows[" + row.intValue() + "][" + col.intValue()
                + "] 未完整呈现。请按原话和目录核对被遗漏的字段 " + String.join("、", candidates)
                + "。已有构成环图旁还要展示各类占比、变化和补充指标时用 mix，保留 plot，"
                + "items 所在数据集可以不同于环图。只用 replacePanels 修正相关分区，保留已有正确项。");
    }

    private static boolean valid(JsonNode index, int length) {
        return index.isIntegralNumber() && index.canConvertToInt() && index.intValue() >= 0 && index.intValue() < length;
    }
}
