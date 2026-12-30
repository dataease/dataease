package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Resolve redundant presentation hints only for native chart pages, before normal validation. */
final class ChartPageBindings {
    private static final Set<String> DECORATION = Set.of("badge", "title", "subtitle", "kicker", "art", "scene",
            "accent", "datasetId", "aggregation", "period");
    private static final Set<String> CELL = Set.of("key", "type", "plot", "span");
    private static final Set<String> GROUPED = Set.of("bar", "bar-horizontal", "pie", "pie-donut", "line");

    private ChartPageBindings() { }

    static String complete(String text, CreationFindings findings) {
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        var charts = page.path("charts");
        boolean changed = page.hasNonNull("screen");
        if (changed) {
            var screen = page.get("screen");
            if (!(screen.isObject() && screen.isEmpty()) && !redundant(screen, charts))
                throw new InvalidAnswer("已选原生图表页。请只返回完整的顶层 charts、queries 及页面基础属性，去掉 screen。"
                        + "独立的数据绑定要转成原生指标卡、分组图或明细，保留有效字段、排序、筛选和作者要求。"
                        + "装饰和布局交给设计步骤，不要把数值、图表或图片放在分区里。");
            page.remove("screen");
        }
        if (page.path("queries").isEmpty()) {
            for (var chart : charts) changed |= restoreGrouping(chart, findings);
        }
        return changed ? AiVisualizationScene.json(page) : text;
    }

    // A chart-only reply may repeat all native chart keys in a decorative
    // sketch. Keep genuine panel bindings, incomplete or ambiguous references
    // for validation. Row constraints still have to come from the author.
    private static boolean redundant(JsonNode screen, JsonNode charts) {
        if (!screen.path("rows").isArray() || !charts.isArray() || charts.isEmpty()) return false;
        for (var entry : screen.properties()) {
            String key = entry.getKey();
            var value = entry.getValue();
            if ("rows".equals(key)) continue;
            if ("art".equals(key) && value.isObject() && value.properties().stream()
                    .allMatch(v -> Set.of("scene", "description").contains(v.getKey()) && v.getValue().isTextual()))
                continue;
            if (!value.isValueNode() || !DECORATION.contains(key)) return false;
        }
        var remaining = new HashMap<String, String>();
        for (var chart : charts) {
            String key = chart.path("key").asText("");
            if (key.isBlank() || remaining.put(key, chart.path("type").asText("")) != null) return false;
        }
        for (var row : screen.path("rows")) {
            if (row.isArray()) {
                if (row.isEmpty()) return false;
                for (var cell : row) if (!reference(cell, remaining)) return false;
            } else if (!reference(row, remaining)) return false;
        }
        return remaining.isEmpty();
    }

    private static boolean reference(JsonNode cell, Map<String, String> remaining) {
        var keys = cell.path("charts");
        if (cell.size() == 1 && keys.isArray() && !keys.isEmpty()) {
            for (var key : keys) if (!key.isTextual() || remaining.remove(key.textValue()) == null) return false;
            return true;
        }
        if (!cell.isObject() || cell.properties().stream()
                .anyMatch(e -> !CELL.contains(e.getKey()) || !e.getValue().isValueNode())) return false;
        String key = cell.path("key").asText("");
        String type = remaining.remove(key);
        return type != null && type.equals(cell.path("type").asText()) && key.equals(cell.path("plot").asText(key));
    }

    // "none" on an ordinary grouped value is not a legal native aggregation.
    // Reuse an observed min/max only with a proof of exactly one row per group
    // and identical source, scope, series and grain. Never guess a reducer.
    private static boolean restoreGrouping(JsonNode chart, CreationFindings findings) {
        var axes = chart.path("dimensions");
        var metrics = chart.path("metrics");
        if (!GROUPED.contains(chart.path("type").asText("")) || chart.hasNonNull("limit")
                || !chart.path("filters").isEmpty() || axes.size() != 1 || metrics.size() != 1
                || axes.path(0).hasNonNull("dateStyle") || !(metrics.path(0) instanceof ObjectNode metric)
                || !"none".equals(metric.path("aggregation").textValue())) return false;
        String dimension = axes.path(0).path("fieldId").asText("");
        String field = metric.path("fieldId").asText("");
        for (var obs : findings.observations()) {
            var plan = obs.plan;
            var primary = plan.primary();
            if (!plan.alias().equals(chart.path("datasetId").textValue()) || !plan.filters().isEmpty()
                    || plan.time() != null || !field.equals(plan.tokens().get(primary.fieldId()))
                    || !Set.of("min", "max").contains(primary.aggregation())
                    || !obs.values.containsKey(primary.fieldId())) continue;
            if (plan.groups().stream().anyMatch(id -> dimension.equals(plan.tokens().get(id)) && obs.singleRowPerGroup(id))) {
                metric.put("aggregation", primary.aggregation());
                return true;
            }
        }
        return false;
    }
}
