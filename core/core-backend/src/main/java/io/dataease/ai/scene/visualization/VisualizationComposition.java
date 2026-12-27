package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** A compact, reversible view of the native chart menu for a multi-operation turn. */
final class VisualizationComposition {
    private final Map<String, String> labels = new LinkedHashMap<>();
    private final Map<String, String> types = new HashMap<>();

    VisualizationComposition(Map<String, String> menu) {
        var unique = new HashSet<String>();
        var duplicates = new HashSet<String>();
        for (var name : menu.values()) {
            if (!unique.add(name)) duplicates.add(name);
        }
        menu.forEach((key, name) -> {
            // Display names are local to this editor. Fall back to the actual key for ambiguous
            // translations or a plugin whose label collides with another native type.
            String label = duplicates.contains(name) || menu.containsKey(name) ? key : name;
            labels.put(key, label);
            types.put(label, key);
        });
    }

    void describe(Map<String, Object> context, NativeComponentAdditions additions, boolean adding) {
        if (!adding) {
            context.put("chartTypes", List.copyOf(labels.values()));
            return;
        }
        var menu = new LinkedHashMap<String, Object>(additions.directory());
        if (!labels.isEmpty()) menu.put("UserView", List.copyOf(labels.values()));
        context.put("addableComponents", menu);
        context.put("chartAxisGroups", additions.chartAxisGroups().stream().map(group ->
                Map.of("types", group.get("types").stream().map(labels::get).toList(), "axes", group.get("axes"))).toList());
    }

    // Translate only chart-type slots on the inbound, untrusted model proposal. Native
    // validation and subsequent receipts continue to use the original chart keys and IDs.
    void resolve(ObjectNode values, String path) {
        String type = types.get(values.path(path).textValue());
        if (type != null) values.put(path, type);
    }

    // Switching an existing chart already updates its component in the native editor.
    // Only fold an exact mirror of a view change. A standalone component write,
    // additional properties and unknown targets still go through normal validation.
    void foldMirroredTypes(JsonNode changes) {
        if (!(changes instanceof ArrayNode rows) || rows.size() > 384) return;
        var views = new HashMap<String, String>();
        for (var row : rows) {
            if (!"set".equals(row.path("op").textValue()) || !"canvasViewInfo".equals(row.path("scope").textValue())) continue;
            var type = row.path("values").path("/type").textValue();
            if (row.path("id").isTextual() && labels.containsKey(type)) views.put(row.get("id").textValue(), type);
        }
        if (views.isEmpty()) return;
        for (int i = rows.size() - 1; i >= 0; i--) {
            var row = rows.get(i);
            if (row.size() != 4 || !"set".equals(row.path("op").textValue())
                    || !"componentData".equals(row.path("scope").textValue()) || !row.path("id").isTextual()
                    || !(row.get("values") instanceof ObjectNode values) || !values.has("/innerType")) continue;
            var expected = views.get(row.get("id").textValue());
            if (expected == null) continue;
            var mirror = values.path("/innerType").textValue();
            if (!expected.equals(types.getOrDefault(mirror, mirror)))
                throw new InvalidAnswer("同一图表的类型不一致。修改原图只在 canvasViewInfo 中设置 /type。");
            values.remove("/innerType");
            if (values.isEmpty()) rows.remove(i);
        }
    }

    static void normalizeNewChart(ObjectNode values) {
        // New charts take their displayed title from /name. Never discard a distinct title.
        if (values.has("/title")) {
            var title = values.get("/title");
            if (!title.isTextual() || !title.equals(values.get("/name")))
                throw new InvalidAnswer("新增图表仅用 /name 指定标题。修改已有图表标题才写 /title。");
            values.remove("/title");
        }
        if (!(values.get(NativeComponentAdditions.BINDINGS) instanceof ObjectNode binding)) return;
        // Only the outer paths and individual axis paths use a slash. Preserve every field
        // and reject duplicate spellings instead of silently choosing one of the two.
        for (String key : List.of("datasetId", "axes", "dimensions", "metrics", "filters")) {
            JsonNode alias = binding.remove("/" + key);
            if (alias == null) continue;
            if (binding.has(key)) throw new InvalidAnswer("同一绑定字段不能出现两次：" + key);
            binding.set(key, alias);
        }
    }

    static void validateBindings(Open open, List<Dataset> sources, Map<?, ?> binding) {
        var source = binding.get("datasetId");
        if (open.datasetIds() != null && !open.datasetIds().isEmpty()
                && (source == null || !open.datasetIds().contains(source)))
            throw new InvalidAnswer("新图只使用作者已选的 selectedDatasetIds，原图保留自己的数据绑定。");
        boolean filteredPeers = items(open.components(), 128).stream()
                .anyMatch(c -> Boolean.TRUE.equals(c.hasFixedFilters()) && Objects.equals(source, c.datasetId()));
        if (filteredPeers && !(binding.get("filters") instanceof List<?>))
            throw new InvalidAnswer("原图含固定筛选。请核对作者的统计范围，逐张在 /bindings.filters 写完整固定条件。"
                    + "仅在新图确实统计所有行时显式填写空数组。查询栏筛选不能替代固定条件。");

        // Check the normalized field IDs. This covers both inline axis options and a
        // separate dimensions array without inferring date granularity from user text.
        if (!(binding.get("axes") instanceof Map<?, ?> axes) || !(axes.get("/xAxis") instanceof List<?> dimensions)
                || dimensions.isEmpty() || !(axes.get("/yAxis") instanceof List<?> measures) || measures.isEmpty()) return;
        var configured = new HashSet<>();
        if (binding.get("dimensions") instanceof List<?> options) {
            for (var option : options) {
                if (option instanceof Map<?, ?> row && row.get("dateStyle") != null) configured.add(row.get("fieldId"));
            }
        }
        for (var dataset : sources) {
            if (!dataset.id().equals(source)) continue;
            for (var field : dataset.fields()) {
                if (field.deType() == 1 && dimensions.contains(field.id()) && !configured.contains(field.id()))
                    throw new InvalidAnswer("时间维度必须用 dateStyle 标明实际分组粒度。按作者要求选择年、季、月、周、日或更细粒度，"
                            + "在 /bindings.dimensions 写 fieldId 和 dateStyle，标题不能代替分组。");
            }
        }
    }
}
