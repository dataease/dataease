package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static io.dataease.ai.scene.visualization.CreationBrief.*;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Read-only suggestions share the normal conversation, field authorization and model audit. */
final class CreationGuidance {
    private CreationGuidance() { }

    static String instruction(String purpose) {
        return switch (purpose) {
            case "recommend" -> section("方向") + "\n" + CATALOG;
            case "expand" -> section("完善") + "\n" + CATALOG;
            case "palette" -> section("配色") + "\n" + section("视觉特征");
            case "reference" -> section("读图") + "\n" + section("视觉特征");
            default -> throw AiErrors.error("invalid");
        };
    }

    record Choice(String label, FilterField binding) { }

    static String metadata(Open open, List<Dataset> datasets, Map<String, Choice> directory) {
        var context = new LinkedHashMap<String, Object>();
        context.put("canvas", open.canvasType());
        if (open.creative() != null) {
            var selection = open.creative();
            context.put("style", selection.style());
            context.put("designCase", selection.designCase());
            context.put("excluded", selection.excluded());
        }
        var sources = new ArrayList<Map<String, Object>>();
        var selected = items(open.datasetIds(), 128);
        int limit = Math.max(3, 360 / Math.max(1, selected.size()));
        for (String id : selected) {
            var source = datasets.stream().filter(item -> id.equals(item.id())).findFirst()
                    .orElseThrow(() -> AiErrors.error("scope_changed"));
            String token = "D" + (sources.size() + 1) + "F";
            var fields = new ArrayList<List<Object>>();
            var available = source.fields().stream().filter(f -> !"-1".equals(f.id())).toList();
            // A wide table often keeps all measures at the end. Reserve space for both roles.
            var sample = new LinkedHashSet<Field>();
            available.stream().filter(f -> "q".equals(f.groupType())).limit(limit / 2).forEach(sample::add);
            available.stream().filter(f -> !sample.contains(f)).limit(limit - sample.size()).forEach(sample::add);
            for (var field : sample) {
                String alias = token + (fields.size() + 1);
                fields.add(List.of(alias, field.name(), field.deType(), Objects.toString(field.groupType(), "")));
                // The picker resolves the authorized dataset path separately,
                // including duplicate name disambiguation. Keep labels concise.
                directory.put(alias, new Choice(field.name(), new FilterField(id, field.id())));
            }
            sources.add(Map.of("name", source.name(), "fields", fields));
        }
        context.put("datasets", sources);
        String metadata = AiVisualizationScene.json(context);
        if (metadata.length() > 80000) throw AiErrors.error("input_limit");
        return metadata;
    }

    static PageGuidance answer(Open open, JsonNode reply, Map<String, Choice> fieldNames, ObjectMapper json) {
        return switch (open.purpose()) {
            case "recommend" -> new PageGuidance(directions(reply.path("directions"), fieldNames,
                    open.creative() == null ? null : open.creative().excluded()), null, null);
            case "expand" -> {
                String suggestion = line(reply.path("expansion"), 360);
                if (suggestion == null) throw new InvalidAnswer("请只返回一个 expansion 字段，内容为一段简短的自然语言。");
                yield new PageGuidance(null, suggestion, null);
            }
            case "palette", "reference" -> new PageGuidance(null, null, profile(reply.path("style"), json));
            default -> throw AiErrors.error("invalid");
        };
    }

    /** Translate the picked fields again against the current authorized catalog. Recommendation aliases expire. */
    static JsonNode creative(Open open, Map<String, String> aliases, ObjectMapper json) {
        var selection = open.creative();
        var data = json.valueToTree(selection);
        if (!(data instanceof com.fasterxml.jackson.databind.node.ObjectNode context)) throw AiErrors.error("invalid");
        context.remove("recommendedFields");
        if (selection.recommendedFields() == null || aliases.isEmpty()) return context;
        var fields = context.putArray("recommendedFields");
        for (var binding : selection.recommendedFields()) {
            var token = aliases.entrySet().stream()
                    .filter(e -> e.getKey().matches("D[0-9]+") && e.getValue().equals(binding.datasetId()))
                    .map(Map.Entry::getKey).findFirst().orElseThrow(() -> AiErrors.error("scope_changed"));
            var field = aliases.entrySet().stream()
                    .filter(e -> e.getKey().startsWith(token + "F") && e.getValue().equals(binding.fieldId()))
                    .map(Map.Entry::getKey).findFirst().orElseThrow(() -> AiErrors.error("scope_changed"));
            fields.add(field);
        }
        return context;
    }

    private static DesignProfile profile(JsonNode node, ObjectMapper json) {
        if (!node.isObject()) throw new InvalidAnswer("请只返回含 style 的对象。");
        try {
            var style = json.treeToValue(node, DesignProfile.class);
            validateStyle(style);
            if (style.theme() == null || style.focus() == null || style.density() == null)
                throw new InvalidAnswer("请返回主题、密度和构图。");
            return style;
        } catch (JsonProcessingException | AiErrors.Failure invalid) {
            throw new InvalidAnswer("请按视觉特征协议返回合法枚举、色值和分区比例，不增加字段。");
        }
    }

    private static List<PageDirection> directions(JsonNode proposals, Map<String, Choice> fieldNames, List<String> excluded) {
        var titles = new LinkedHashSet<>(items(excluded, 12));
        var result = new ArrayList<PageDirection>();
        for (var item : proposals) {
            String title = line(item.path("title"), 80);
            String focus = line(item.path("focus"), 160);
            String method = item.path("designCase").asText("");
            var fields = new LinkedHashSet<Choice>();
            for (var alias : item.path("fields")) {
                var field = fieldNames.get(alias.asText(""));
                if (field == null) {
                    fields.clear();
                    break;
                }
                fields.add(field);
            }
            if (title != null && focus != null && CASES.contains(method) && !fields.isEmpty()
                    && fields.size() <= 5 && titles.add(title)) {
                result.add(new PageDirection(title, focus, method, fields.stream().map(Choice::label).toList(),
                        fields.stream().map(Choice::binding).toList()));
                if (result.size() == 3) break;
            }
        }
        if (result.isEmpty()) throw new InvalidAnswer("请使用目录中的真实字段别名。designCase 必须是 civic、executive、command、regions、showcase、concise 或 analytical 单个英文编号。");
        return List.copyOf(result);
    }
}
