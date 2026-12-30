package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenPanel;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenValue;

import java.util.*;

/**
 * Assign repeated measures once before decoding, using source-qualified aliases
 * and aggregations. Filtered values and requested repetitions are not comparable.
 * Never trade away a unique measure, a required slice, a headline or an illustration.
 */
final class ScreenMetricAllocation {
    private ScreenMetricAllocation() { }

    // A verified headline pair takes precedence over a standalone copy of its
    // change. Resolve this before compact() treats every standalone as primary.
    // Keep explicit formatting, filtered populations and the ordered mix slices.
    static boolean keepHeadlinePairs(JsonNode screen, Set<String> snapshots, List<CreationBrief.MetricGroup> groups) {
        if (snapshots.isEmpty() || groups.isEmpty()) return false;
        var paired = new HashSet<String>();
        var candidates = new ArrayList<JsonNode>();
        for (var row : screen.path("rows")) for (var panel : row) {
            var items = panel.path("items");
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            if (!items.isArray() || !snapshots.contains(source) || !panel.path("filters").isEmpty()
                    || !"max".equals(panel.path("aggregation").asText(screen.path("aggregation").asText()))) continue;
            var kind = panel.path("kind").asText("");
            if ("card".equals(kind) && items.size() == 1) {
                var cell = ScreenReportCompiler.expandValue(items.get(0), panel);
                if (cell.hasNonNull("aggregation") || !cell.path("delta").isTextual()) continue;
                var value = ScreenReportCompiler.alias(source, cell.path("v").asText(""));
                var change = ScreenReportCompiler.alias(source, cell.get("delta").textValue());
                if (value.startsWith(source + "F") && groups.stream()
                        .anyMatch(group -> value.equals(group.value()) && change.equals(group.change())))
                    paired.add(change);
            } else if (Set.of("matrix", "ledger", "mix", "feature").contains(kind)) candidates.add(panel);
        }
        if (paired.isEmpty()) return false;
        boolean changed = false;
        for (var panel : candidates) {
            var items = (ArrayNode) panel.get("items");
            int slices = "mix".equals(panel.path("kind").asText()) ? 3 : 0;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText());
            for (int i = items.size() - 1; i >= slices && items.size() > 1; i--) {
                var cell = ScreenReportCompiler.expandValue(items.get(i), panel);
                var field = ScreenReportCompiler.alias(source, cell.path("v").asText(""));
                if (!field.startsWith(source + "F") || !paired.contains(field)) continue;
                if (cell.hasNonNull("delta") || cell.hasNonNull("detail")) continue;
                ObjectNode options = cell.deepCopy();
                options.remove(List.of("v", "label", "delta", "detail"));
                if (!options.isEmpty()) continue;
                items.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    static void compact(List<List<ScreenPanel>> rows, ArrayNode charts) {
        var axes = new HashMap<String, ObjectNode>();
        for (var chart : charts) {
            if (!(chart instanceof ObjectNode item) || !"brief".equals(chart.path("type").textValue())) continue;
            var filters = chart.get("filters");
            if (filters != null && (!filters.isArray() || !filters.isEmpty())) continue;
            if (axes.put(chart.path("key").asText(), item) != null) return;
        }
        var panels = new LinkedHashMap<String, Allocation>();
        var primary = new HashSet<JsonNode>();
        for (var row : rows) for (var panel : row) {
            var chart = axes.get(panel.key());
            if (chart == null || panel.values().isEmpty()) continue;
            var allocation = new Allocation(panel, chart);
            if (panels.put(panel.key(), allocation) != null) return;
            panel.values().forEach(value -> primary.add(allocation.axis.get(value.index())));
        }
        var counts = new HashMap<JsonNode, Integer>();
        panels.values().forEach(panel -> panel.count(primary, counts));
        // Prefer shortening the most crowded section. Stop as soon as all of
        // a cell's measures could no longer be read from the other sections.
        int largest = panels.values().stream().mapToInt(panel -> panel.values.size()).max().orElse(0);
        for (int n = largest; n > 1; n--) {
            for (var panel : panels.values()) {
                if (panel.values.size() >= n) panel.trim(counts);
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            var row = new ArrayList<>(rows.get(i));
            for (int j = 0; j < row.size(); j++) {
                var allocation = panels.get(row.get(j).key());
                if (allocation != null) row.set(j, allocation.finish());
            }
            // A plot can use the whole band. Do not reserve a column for
            // a single number already displayed on a headline card.
            if (row.stream().anyMatch(panel -> "plot".equals(panel.kind()))) {
                for (var it = row.iterator(); it.hasNext();) {
                    var panel = it.next();
                    var extra = panels.get(panel.key());
                    if (extra == null || !extra.panel.kind().equals(panel.kind())
                            || !extra.repeatsHeadline(panels.values())) continue;
                    charts.removeIf(chart -> chart == extra.chart);
                    it.remove();
                }
            }
            rows.set(i, List.copyOf(row));
        }
    }

    // Compare the first proposal with the actual post-compaction bindings.
    // An intentional one-metric hero and a purely illustrative panel are valid.
    // Only replan when duplicates removed the substance of a multi-metric section.
    static void reviewSections(Plan plan, JsonNode screen, List<Dataset> catalog, Map<String, String> aliases) {
        if (plan.design() == null || plan.design().report() == null || !plan.queries().isEmpty()) return;
        var rows = plan.design().report().rows();
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).size(); c++) {
                var panel = rows.get(r).get(c);
                if (!Set.of("feature", "ledger", "matrix").contains(panel.kind()) || panel.values().size() != 1) continue;
                var original = screen.path("rows").path(r).path(c);
                if (!panel.kind().equals(original.path("kind").asText()) || original.path("items").size() < 3) continue;
                var chart = plan.charts().stream().filter(item -> item.key().equals(panel.key())).findFirst().orElse(null);
                if (chart == null || !chart.filters().isEmpty()) continue;
                var suggestion = suggestAlternatives(plan, chart, catalog, aliases);
                if (suggestion == null) continue;
                throw new InvalidAnswer("screen.rows[" + r + "][" + c + "] " + suggestion);
            }
        }
    }

    private static String suggestAlternatives(Plan plan, Chart chart, List<Dataset> catalog, Map<String, String> aliases) {
        var source = aliases.entrySet().stream().filter(e -> e.getValue().equals(chart.datasetId())
                && e.getKey().matches("D[0-9]+")).map(Map.Entry::getKey).findFirst().orElse(null);
        if (source == null) return null;
        var coverage = ScreenCoverageReview.prepare(plan, catalog, aliases, false);
        if (coverage == null) return null;
        var available = coverage.unassigned().keySet().stream()
                .filter(k -> k.startsWith(source + "F")).limit(16).toList();
        if (available.isEmpty()) return null;
        var remaining = new ArrayList<String>();
        for (var metric : chart.metrics()) {
            aliases.forEach((key, id) -> {
                if (key.startsWith(source + "F") && id.equals(metric.fieldId())) remaining.add(key);
            });
        }
        return "与其他分区大量重复，去重后只剩一组 " + String.join("、", remaining)
                + "。用 replacePanels 只重编这个分区，保留这组独有数据。从同源尚未使用的 "
                + String.join("、", available) + " 中选择能共同解释一个主题的指标，同步调整 title、tag 和 note。"
                + "禁止复制首行和其他分区的指标。没有相关项时只保留原组并准确命名。";
    }

    private static final class Allocation {
        final ScreenPanel panel;
        final ObjectNode chart;
        final JsonNode axis;
        final List<ScreenValue> values;
        final int slices;

        Allocation(ScreenPanel panel, ObjectNode chart) {
            this.panel = panel;
            this.chart = chart;
            axis = chart.path("metrics");
            values = new ArrayList<>(panel.values());
            slices = "mix".equals(panel.kind()) ? 3 : 0;
        }

        boolean repeatsHeadline(Collection<Allocation> panels) {
            if ((!panel.kind().equals("ledger") && !panel.kind().equals("matrix")) || values.size() != 1
                    || panel.values().size() != 1 || axis.size() != 1 || values.getFirst().digits() != null) return false;
            var measure = axis.get(0);
            for (var other : panels) {
                if (!other.panel.kind().equals("card") || !chart.path("datasetId").equals(other.chart.path("datasetId")))
                    continue;
                var head = other.axis.get(other.values.getFirst().index());
                if (!measure.path("fieldId").equals(head.path("fieldId"))
                        || !measure.path("aggregation").equals(head.path("aggregation"))) continue;
                // Only the card may add a display unit. Never drop a second,
                // explicitly different conversion or precision.
                if (measure.equals(head) || !measure.hasNonNull("unit") && !measure.hasNonNull("percentPoints"))
                    return true;
            }
            return false;
        }

        void count(Set<JsonNode> primary, Map<JsonNode, Integer> counts) {
            for (int i = 0; i < values.size(); i++) {
                var value = values.get(i);
                if (i >= slices) {
                    // A standalone fact should not acquire a sign because a
                    // neighbouring section also used it as a secondary number.
                    Integer change = value.change();
                    Integer detail = value.detail();
                    if (change != null && primary.contains(axis.get(change))) change = null;
                    if (detail != null && primary.contains(axis.get(detail))) detail = null;
                    value = new ScreenValue(value.index(), change, detail, value.label(), value.code(), value.digits());
                    values.set(i, value);
                }
                fields(value).forEach(field -> counts.merge(field, 1, Integer::sum));
            }
        }

        private List<JsonNode> fields(ScreenValue value) {
            var result = new ArrayList<JsonNode>(3);
            result.add(axis.get(value.index()));
            if (value.change() != null) result.add(axis.get(value.change()));
            if (value.detail() != null) result.add(axis.get(value.detail()));
            return result;
        }

        void trim(Map<JsonNode, Integer> counts) {
            if (values.size() <= Math.max(1, slices)) return;
            for (int i = values.size() - 1; i >= slices; i--) {
                var fields = fields(values.get(i));
                if (fields.stream().anyMatch(field -> counts.get(field) <= 1)) continue;
                values.remove(i);
                fields.forEach(field -> counts.merge(field, -1, Integer::sum));
                return;
            }
        }

        ScreenPanel finish() {
            if (values.equals(panel.values())) return panel;
            var next = chart.arrayNode();
            var remapped = new ArrayList<ScreenValue>();
            for (var value : values) {
                remapped.add(new ScreenValue(copy(next, value.index()), copy(next, value.change()),
                        copy(next, value.detail()), value.label(), value.code(), value.digits()));
            }
            chart.set("metrics", next);
            return new ScreenPanel(panel.kind(), panel.key(), panel.plot(), panel.tag(), panel.note(),
                    panel.weight(), List.copyOf(remapped), panel.rank(), panel.artTitle());
        }

        private Integer copy(ArrayNode next, Integer index) {
            if (index == null) return null;
            next.add(axis.get(index));
            return next.size() - 1;
        }
    }
}
