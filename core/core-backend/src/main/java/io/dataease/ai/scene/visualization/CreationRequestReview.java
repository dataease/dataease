package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringCategoryOrder;

import java.util.*;

/** Reconcile quoted constraints with actual queries and report slots before rendering. */
final class CreationRequestReview {
    private CreationRequestReview() { }

    static void describe(Chart chart, Map<String, Object> binding) {
        if (!Set.of("bar", "bar-horizontal", "table").contains(chart.type())
                || chart.metrics().size() != 1 || chart.dimensions().size() != 1
                || chart.dimensions().getFirst().dateStyle() != null) return;
        var order = new LinkedHashMap<String, Object>();
        order.put("groupSort", Objects.toString(chart.dimensions().getFirst().sort(), "none"));
        order.put("metricSort", Objects.toString(chart.metrics().getFirst().sort(), "none"));
        order.put("limit", chart.limit() == null ? "all" : chart.limit());
        binding.put("groupRanking", order);
    }

    // The reviewer identifies the chart, measure, direction and count.
    // Verify its count against the quoted literal, never infer it from a title.
    private static boolean confirmed(String quote, int count) {
        if (CreationDetailReview.quotedNumber(quote, Integer.toString(count))) return true;
        String word = AuthoringCategoryOrder.chineseOrdinal(count);
        if (word == null) return false;
        String digits = "零〇一二两三四五六七八九十百千万亿";
        for (int i = quote.indexOf(word); i >= 0; i = quote.indexOf(word, i + 1)) {
            int end = i + word.length();
            if ((i == 0 || digits.indexOf(quote.charAt(i - 1)) < 0)
                    && (end == quote.length() || digits.indexOf(quote.charAt(end)) < 0)) return true;
        }
        return false;
    }

    private static Chart ranked(Chart chart, JsonNode rank, String request) {
        var count = rank.path("limit");
        var sort = rank.path("sort").asText("");
        if (!rank.isObject() || rank.size() != 3 || !count.isInt() || count.intValue() < 1 || count.intValue() > 1_000_000
                || !Set.of("desc", "asc").contains(sort)
                || !VisualizationIntentRouter.quoted(rank.get("quote"), request)
                || !confirmed(rank.get("quote").textValue(), count.intValue()))
            throw new InvalidAnswer("ranking 仅用于原话中有明确名次和数量的分组排行。核对 quote、整数 limit 和指标 sort。");
        var d = chart.dimensions().getFirst();
        var m = chart.metrics().getFirst();
        var dimension = new Dimension(d.fieldId(), d.dateStyle(), "none");
        var metric = new Metric(m.fieldId(), m.aggregation(), m.unit(), m.percentPoints(), sort);
        return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), List.of(dimension),
                List.of(metric), chart.filters(), chart.basis(), chart.questions(), chart.slot(), count.intValue());
    }

    static Plan apply(Plan plan, ObjectNode verdict, List<Map<String, Object>> bindings, String request) {
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < plan.charts().size() && i < bindings.size(); i++) {
            var binding = bindings.get(i);
            if (binding.containsKey("groupRanking")) indices.put((String) binding.get("ref"), i);
        }
        var charts = new ArrayList<>(plan.charts());
        for (var item : verdict.path("reviews")) {
            if (!(item instanceof ObjectNode entry)) continue;
            var rank = entry.remove("ranking");
            if (rank == null || rank.isNull() || rank.isBoolean() && !rank.booleanValue()) continue;
            var index = indices.remove(entry.path("ref").asText(""));
            if (index == null) throw new InvalidAnswer("仅在带 groupRanking 的图表上给出一次 ranking。");
            charts.set(index, ranked(charts.get(index), rank, request));
        }
        return charts.equals(plan.charts()) ? plan : plan.withCharts(List.copyOf(charts));
    }

    // Native reports already have a physical layout and skip the layout agent.
    // Expose only movable plot references. Never permit edits to artwork, KPI
    // sections, rich text bindings, linked legends or the size of a slot.
    static List<List<String>> plotRows(Plan plan, List<Map<String, Object>> bindings) {
        if (plan.design() == null || plan.design().report() == null || bindings.size() < plan.charts().size())
            return List.of();
        var refs = new HashMap<String, String>();
        for (int i = 0; i < plan.charts().size(); i++)
            refs.put(plan.charts().get(i).key(), (String) bindings.get(i).get("ref"));
        var rows = new ArrayList<List<String>>();
        for (var row : plan.design().report().rows()) {
            var available = row.stream().filter(CreationRequestReview::movable).map(p -> refs.remove(p.plot())).toList();
            if (available.stream().anyMatch(Objects::isNull)) return List.of();
            if (!available.isEmpty()) rows.add(available);
        }
        return rows.size() < 2 ? List.of() : List.copyOf(rows);
    }

    private static boolean movable(ScreenPanel panel) {
        return "plot".equals(panel.kind()) && panel.plot() != null && !Boolean.TRUE.equals(panel.linkedLegend())
                && (panel.values() == null || panel.values().isEmpty());
    }

    static Plan arrange(Plan plan, List<List<String>> slots, JsonNode arrangement, String request) {
        if (arrangement == null || arrangement.isNull()) return plan;
        var rows = arrangement.path("rows");
        if (slots.isEmpty() || arrangement.size() != 2 || !rows.isArray() || rows.size() != slots.size()
                || !VisualizationIntentRouter.quoted(arrangement.get("quote"), request)) throw invalidRows();
        var originals = plan.design().report().rows();
        var names = slots.stream().flatMap(List::stream).iterator();
        var plots = new HashMap<String, ScreenPanel>();
        for (var row : originals)
            for (var panel : row) if (movable(panel)) plots.put(names.next(), panel);
        var order = new ArrayDeque<ScreenPanel>();
        for (int r = 0; r < rows.size(); r++) {
            if (!rows.get(r).isArray() || slots.get(r).size() != rows.get(r).size()) throw invalidRows();
            for (var ref : rows.get(r)) {
                var panel = plots.remove(ref.textValue());
                if (panel == null) throw invalidRows();
                order.add(panel);
            }
        }
        var result = new ArrayList<List<ScreenPanel>>();
        for (var row : originals) {
            var revised = new ArrayList<ScreenPanel>();
            for (var slot : row) {
                if (!movable(slot)) {
                    revised.add(slot);
                    continue;
                }
                var panel = order.remove();
                revised.add(new ScreenPanel(panel.kind(), panel.key(), panel.plot(), panel.tag(), panel.note(),
                        slot.weight(), panel.values(), panel.rank(), panel.artTitle(), panel.linkedLegend()));
            }
            result.add(List.copyOf(revised));
        }
        return originals.equals(result) ? plan : ScreenCoverageReview.withRows(plan, result);
    }

    private static InvalidAnswer invalidRows() {
        return new InvalidAnswer("plotOrder 只能在作者明确要求位置时填写。保留 plotRows 的行数、每行图数和全部编号，"
                + "每个编号使用一次。quote 摘录本轮明确要求图表位置的原话。");
    }
}
