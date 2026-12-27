package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/** Specialists return groups, never arbitrary mutations. Expand against the current signed directory. */
final class VisualizationPresentation {
    private static final Set<String> STYLE_GROUPS = Set.of("title", "theme", "background", "labels", "legend",
            "palette", "indicator", "card", "axes", "filterStyle", "queryStyle", "text", "table", "tooltip",
            "clock", "decoration", "tabs", "chartTitle", "chartCommonStyle", "indicatorName", "tableHeader", "tableCell");
    private static final Set<String> STYLE_KINDS = Set.of("color", "colors");
    private static final Set<String> STYLE_PROPS = Set.of("fontSize", "suffixFontSize", "isBolder", "isItalic",
            "borderRadius", "radius", "padding", "backgroundColorSelect", "fontWeight", "hPosition", "position");

    private VisualizationPresentation() { }

    static boolean style(NativeVisualEdit.FieldDef field) {
        String path = field.path();
        return STYLE_GROUPS.contains(field.group()) && !path.contains("*") &&
                (STYLE_KINDS.contains(field.kind()) || STYLE_PROPS.contains(path.substring(path.lastIndexOf('/') + 1)));
    }

    static ArrayNode styleChanges(JsonNode groups, Predicate<JsonNode> permitted, List<String> chartTitles) {
        require(groups != null && groups.isArray() && !groups.isEmpty() && groups.size() <= 384, "请返回非空的 changes。");
        var result = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
        for (var raw : groups) {
            require(raw instanceof ObjectNode, "每条修改需要指定操作和原生路径。");
            var group = normalizeScope((ObjectNode) raw);
            if (!group.has("ids")) {
                require(permitted.test(group), "仅能修改 styles 列出的当前目标路径或使用 formatMetric。");
                result.add(group);
                continue;
            }
            var ids = group.path("ids");
            if ("allCharts".equals(ids.textValue())) {
                // Only an explicit request for the whole group expands. Keep subsets and exceptions intact.
                var values = group.path("values");
                require("set".equals(group.path("op").asText()) && "canvasViewInfo".equals(group.path("scope").asText())
                        && values.isObject() && !values.isEmpty(), "allCharts 仅适用于统一图表标题样式。");
                var paths = values.fieldNames();
                while (paths.hasNext()) require(paths.next().startsWith("/customStyle/text/"), "请单独指定非标题样式的组件。");
                var aliases = group.arrayNode();
                chartTitles.forEach(aliases::add);
                ids = aliases;
            }
            require(!group.has("id") && ids.isArray() && !ids.isEmpty() && ids.size() <= 128, "按同类组件分组，提供 ids。");
            for (var id : ids) {
                require(id.isTextual() && result.size() < 384, "组件编号或分组数量无效。");
                ObjectNode change = group.deepCopy();
                change.remove("ids");
                change.put("id", id.textValue());
                require(permitted.test(change), "该组内部分组件不支持所选样式，请按 styles 分组。");
                result.add(change);
            }
        }
        return result;
    }

    // Some providers echo the containing key as a JSON Pointer prefix. Only an unambiguous
    // single native scope can be unwrapped. Every resulting path still passes the catalog check.
    private static ObjectNode normalizeScope(ObjectNode group) {
        if (!"set".equals(group.path("op").asText()) || !group.path("values").isObject()) return group;
        var values = (ObjectNode) group.get("values");
        for (String scope : List.of("canvasStyleData", "componentData", "canvasViewInfo")) {
            if (!Set.of(scope, "styles").contains(group.path("scope").asText())) continue;
            String prefix = "/" + scope + "/";
            var next = values.objectNode();
            values.fields().forEachRemaining(e -> {
                if (e.getKey().startsWith(prefix)) next.set(e.getKey().substring(scope.length()+1), e.getValue());
            });
            if (!next.isEmpty() && next.size() == values.size()) {
                ObjectNode result = group.deepCopy();
                result.put("scope", scope);
                result.set("values", next);
                return result;
            }
        }
        return group;
    }

    static List<NativeChange> mobile(JsonNode plan, Map<String, NativeItem> items, Function<String,String> resolve,
                                     Predicate<String> writable, boolean root) {
        var rows = plan.path("rows");
        var hidden = plan.path("hidden");
        require(plan.size() == 5 && rows.isArray() && !rows.isEmpty() && rows.size() <= items.size()
                && hidden.isArray() && hidden.size() <= items.size() && (root || hidden.isEmpty()),
                "返回 rows 和 hidden。子容器不支持单独隐藏。");
        var remaining = new LinkedHashSet<String>();
        var occupied = new ArrayList<int[]>();
        for (var item : items.values()) {
            var values = item.values();
            if (values == null || !values.containsKey("/mx")) continue;
            if (writable.test(item.id())) remaining.add(item.id());
            else if (!Boolean.FALSE.equals(values.get("/inMobile"))) {
                int y = ((Number) values.get("/my")).intValue();
                occupied.add(new int[]{y, y + ((Number) values.get("/mSizeY")).intValue()});
            }
        }
        occupied.sort(Comparator.comparingInt(b -> b[0]));
        var changes = new ArrayList<NativeChange>();
        changes.add(new NativeChange("set", "dvInfo", null, Map.of("/mobileLayout", true), null, null));
        int y = 1;
        for (var row : rows) {
            var ids = row.path("ids");
            var height = row.path("height");
            require(row.size() == 2 && ids.isArray() && !ids.isEmpty() && ids.size() <= 3 && height.isIntegralNumber()
                    && height.canConvertToInt() && height.intValue() >= 6 && height.intValue() <= 144,
                    "手机布局每行 1 至 3 项，高度为 6 至 144 行。");
            int h = height.intValue(), w = 72 / ids.size();
            for (var interval : occupied)
                if (y < interval[1] && y + h > interval[0]) y = interval[1];
            int x = 1;
            for (var alias : ids) {
                String id = resolve.apply(alias.asText(""));
                require(remaining.remove(id), "请检查重复、锁定或不支持的手机组件。");
                Map<String,Object> values = new LinkedHashMap<>();
                if (root) values.put("/inMobile", true);
                values.put("/mx", x);
                values.put("/my", y);
                values.put("/mSizeX", w);
                values.put("/mSizeY", h);
                changes.add(new NativeChange("set", "componentData", id, values, null, null));
                x += w;
            }
            y += h;
        }
        for (var alias : hidden) {
            String id = resolve.apply(alias.asText(""));
            require(remaining.remove(id), "仅可隐藏尚未编排的可编辑组件。");
            changes.add(new NativeChange("set", "componentData", id, Map.of("/inMobile", false), null, null));
        }
        require(remaining.isEmpty(), "每个可编辑组件均需编排或明确隐藏。");
        NativeMobileLayout.validate(items.values(), changes);
        return changes;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new InvalidAnswer(message);
    }
}
