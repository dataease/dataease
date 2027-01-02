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
            case "match", "suggest" -> section("匹配模板");
            case "locate" -> section("指定方位");
            case "captions" -> section("分区命名");
            case "populate" -> section("原生模板绑定");
            case "sections" -> section("分区绑定");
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
            if (selection.grouping() != null) context.put("grouping", selection.grouping());
            if (selection.templates() != null) {
                var catalog = new LinkedHashMap<String, String>();
                for (var label : selection.templates()) catalog.put("T" + (catalog.size() + 1), label);
                context.put("templates", catalog);
                context.put("automatic", "suggest".equals(open.purpose()));
            }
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
            case "palette" -> new PageGuidance(null, null, profile(reply.path("style"), json));
            case "reference" -> reference(reply, json);
            case "locate" -> new PageGuidance(null, null, null, null, null, null,
                    anchors(open.creative().grouping(), reply.path("anchors")), null);
            case "captions" -> new PageGuidance(null, null, null, null, null, null, null,
                    captions(open.creative().grouping(), reply.path("captions")));
            case "populate" -> populate(open.creative().grouping(), reply);
            case "sections" -> new PageGuidance(null, null, null, null, null,
                    sections(open.creative().grouping(), reply.path("sections")));
            case "match", "suggest" -> {
                var selected = new LinkedHashSet<Integer>();
                var choices = reply.path("choices");
                var directory = open.creative().templates();
                if (!choices.isArray()) throw new InvalidAnswer("请仅返回 choices 数组，每项包含 key 和 label。");
                for (var choice : choices) {
                    // Long catalogues contain numbers and years of their own. A bare ordinal
                    // can silently select a different topic. Resolve by the exact label and
                    // require its key for duplicate labels, including local / market copies.
                    String name = choice.path("label").asText("").strip();
                    int index = directory.indexOf(name);
                    if (index < 0) continue;
                    if (index == directory.lastIndexOf(name)) selected.add(index + 1);
                    else {
                        String key = choice.path("key").asText("");
                        for (int i = index; i < directory.size(); i++) {
                            if (key.equals("T" + (i + 1)) && name.equals(directory.get(i))) selected.add(i + 1);
                        }
                    }
                    if (selected.size() == ("match".equals(open.purpose()) ? 5 : 3)) break;
                }
                if (selected.isEmpty() && (!choices.isEmpty() || "match".equals(open.purpose())))
                    throw new InvalidAnswer("请从 templates 中选择，逐字返回对应的 key 和完整的 label，保留分类与标点。");
                yield new PageGuidance(null, null, null, null, List.copyOf(selected));
            }
            default -> throw AiErrors.error("invalid");
        };
    }

    /** Translate the picked fields again against the current authorized catalog. Recommendation aliases expire. */
    static JsonNode creative(Open open, Map<String, String> aliases, ObjectMapper json) {
        var selection = open.creative();
        var data = json.valueToTree(selection);
        if (!(data instanceof com.fasterxml.jackson.databind.node.ObjectNode context)) throw AiErrors.error("invalid");
        context.remove("recommendedFields");
        if (placed(open)) {
            // Summarize the requested composition independently of dataset cardinality.
            // A region is presentation capacity, never permission to invent another metric.
            var roles = new LinkedHashMap<String, Integer>();
            for (var region : selection.reference().regions()) roles.merge(region.role(), 1, Integer::sum);
            context.set("referenceCapacity", json.valueToTree(roles));
            if (selection.reference().regions().stream().anyMatch(r -> "metric".equals(r.role()) && "primary".equals(r.type()))) {
                context.put("primaryMetric", true);
            }
            int cards = subjectCards(open);
            if (cards > 0) {
                context.put("primaryIllustration", true);
                context.put("primaryCards", cards);
            }
            context.put("referenceChartCount", CreationBrief.referenceChartCount(open));
            if (templateArt(open)) context.put("templateHeader", true);
        }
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

    // Each choice refers to a verified chart, never a field or a template binding.
    // Empty positions are resolved in the same region by the editor.
    static PageGuidance populate(SectionBrief grouping, JsonNode reply) {
        var list = reply.path("choices");
        if (!list.isArray() || list.size() != grouping.regions().size())
            throw new InvalidAnswer("choices 中每个模板位置都要有一个编号，保留位置顺序。无法匹配时填 0。");
        var selected = new ArrayList<Integer>();
        var labels = new ArrayList<String>();
        var seen = new LinkedHashSet<Integer>();
        for (var n : list) {
            int i = alias(n, grouping.charts().size());
            if ((i == 0 && !"0".equals(n.asText())) || (i != 0 && !seen.add(i)))
                throw new InvalidAnswer("使用 charts 中的编号。一个图表只能绑定一个位置，空位填 0。");
            String text = line(reply.path("captions").path(selected.size()), 20);
            labels.add(text == null || i == 0 ? "" : text);
            selected.add(i);
        }
        return new PageGuidance(null, null, null, null, List.copyOf(selected), null, null, List.copyOf(labels));
    }

    static List<String> captions(SectionBrief grouping, JsonNode result) {
        if (!result.isArray() || result.size() != grouping.regions().size())
            throw new InvalidAnswer("按分区顺序返回 captions 字符串数组，每区只给一个标题。");
        var titles = new ArrayList<String>();
        for (var item : result) {
            String title = line(item, 24);
            if (title == null || title.matches(".*[<>\\[\\]].*"))
                throw new InvalidAnswer("分区标题仅使用简短的纯文本。");
            titles.add(title);
        }
        return List.copyOf(titles);
    }

    // Identifiers are one-based aliases over at most forty current entries.
    // Some structured model replies quote these integers. Accept only the
    // canonical decimal spelling, never floats, prefixes or arbitrary IDs.
    private static int alias(JsonNode n, int count) {
        if (!n.isInt() && !n.isTextual()) return 0;
        String value = n.asText();
        for (int index = 1; index <= count; index++)
            if (Integer.toString(index).equals(value)) return index;
        return 0;
    }

    static List<RegionAnchor> anchors(SectionBrief grouping, JsonNode result) {
        // The model cannot create a new chart or region through a position request.
        int count = grouping.charts().size();
        if (!result.isArray() || result.size() > count)
            throw new InvalidAnswer("只返回 anchors 数组。未指定位置时返回空数组。");
        var anchors = new ArrayList<RegionAnchor>();
        var assigned = new LinkedHashSet<Integer>();
        for (var item : result) {
            int chart = alias(item.path("chart"), count);
            int region = alias(item.path("region"), grouping.regions().size());
            String quote = item.path("quote").textValue();
            if (chart == 0 || region == 0 || !assigned.add(chart)
                    || quote == null || quote.isBlank() || quote.length() > 256)
                throw new InvalidAnswer("每张图只指定一次。chart 和 region 必须来自各自目录，quote 逐字摘录位置和对象。");
            anchors.add(new RegionAnchor(chart, region, quote));
        }
        return List.copyOf(anchors);
    }

    static List<Section> sections(SectionBrief grouping, JsonNode result) {
        int count = grouping.charts().size();
        if (!result.isArray() || result.size() != grouping.regions().size())
            throw new InvalidAnswer("按给定分区顺序返回同样数量的 sections。");
        var output = new ArrayList<Section>();
        var assigned = new LinkedHashSet<Integer>();
        for (var item : result) {
            String label = line(item.path("title"), 24);
            var charts = item.path("charts");
            if (label == null || !charts.isArray() || charts.isEmpty() || charts.size() > count || label.matches(".*[<>\\[\\]].*"))
                throw new InvalidAnswer("每个分区都要有简短的纯文本标题和 charts 序号数组。");
            var indices = new ArrayList<Integer>();
            for (var n : charts) {
                int index = alias(n, count);
                if (index == 0 || !assigned.add(index))
                    throw new InvalidAnswer("所有图表编号必须是 1 到 " + count + " 的整数，每个只出现一次。");
                indices.add(index);
            }
            output.add(new Section(label, List.copyOf(indices)));
        }
        if (assigned.size() != count) throw new InvalidAnswer("请把所有现有图表各安排一次，不要遗漏。");
        return List.copyOf(output);
    }

    // A bad colour, size or style enum should not discard a verified layout.
    // Only inferred image metadata is optional. Never relax submitted page bindings.
    static PageGuidance reference(JsonNode reply, ObjectMapper json) {
        var boxes = regions(reply.path("regions"), json);
        DesignProfile style;
        try {
            style = profile(reply.path("style"), json);
        } catch (InvalidAnswer invalid) {
            if (boxes.stream().filter(b -> !"header".equals(b.role()) && !"query".equals(b.role())).count() < 2)
                throw invalid;
            style = null;
        }
        return new PageGuidance(null, null, style, boxes, null);
    }

    private static List<ReferenceBox> regions(JsonNode nodes, ObjectMapper json) {
        if (!nodes.isArray() || nodes.size() > 40) return List.of();
        var result = new ArrayList<ReferenceBox>();
        for (var node : nodes) {
            if (!node.isObject() || !node.hasNonNull("x") || !node.hasNonNull("y")) continue;
            try {
                var region = json.treeToValue(node, ReferenceBox.class);
                if (validBox(region)) {
                    result.add(region);
                    continue;
                }
            } catch (JsonProcessingException ignored) {
                // Ignore optional annotations and validate just the role and geometry below.
            }
            if (!node.path("x").canConvertToInt() || !node.path("y").canConvertToInt()
                    || !node.path("w").canConvertToInt() || !node.path("h").canConvertToInt()) continue;
            var box = new ReferenceBox(node.path("role").textValue(), node.path("type").textValue(),
                    node.path("x").asInt(), node.path("y").asInt(), node.path("w").asInt(), node.path("h").asInt(), null, null);
            if (validBox(box)) result.add(box);
        }
        return List.copyOf(result);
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
