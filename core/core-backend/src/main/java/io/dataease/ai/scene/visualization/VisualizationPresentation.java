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
        // Header copy and artwork are presentation fields on this subtype only.
        if ("decoration".equals(field.group()) && field.chartTypes() != null
                && field.chartTypes().contains("DePageHeader")) return true;
        // A visible label/legend toggle is a chart appearance property. Expose
        // only the existing typed switches, never arbitrary component visibility.
        if (Set.of("labels", "legend", "tooltip", "axes", "title").contains(field.group())
                && "boolean".equals(field.kind()) && path.endsWith("/show") && !path.contains("*")) return true;
        return STYLE_GROUPS.contains(field.group()) && !path.contains("*") &&
                (STYLE_KINDS.contains(field.kind()) || STYLE_PROPS.contains(path.substring(path.lastIndexOf('/') + 1)));
    }

    // Only expanded, permitted style sets reach this step. Leave unknown, ambiguous or
    // conflicting values in place so the normal catalog check asks for a targeted repair.
    // childrenShow is only a sub-label option on grouped bars and gauges.
    // Other charts carry it in their defaults but never read it when rendering.
    static void normalizeLabels(ObjectNode values, String type, Set<String> available) {
        String parent = "/customAttr/label/show";
        String children = "/customAttr/label/childrenShow";
        if (!values.path(children).isBoolean() || type == null || Set.of("bar-group", "gauge").contains(type)
                || !available.contains(parent)) return;
        var requested = values.remove(children);
        if (!values.has(parent)) values.set(parent, requested);
    }

    static void correctStyleOptions(ObjectNode values, List<NativeVisualEdit.FieldDef> allowed) {
        var options = allowed.stream().filter(field -> "enum".equals(field.kind()) && style(field)
                && !field.path().contains("*")).toList();
        for (var field : options) {
            var value = values.path(field.path());
            if (!value.isTextual() || field.accepts(value.textValue())) continue;
            String parent = field.path().substring(0, field.path().lastIndexOf('/'));
            var matches = options.stream().filter(other -> field.scope().equals(other.scope())
                    && field.group().equals(other.group())
                    && parent.equals(other.path().substring(0, other.path().lastIndexOf('/')))
                    && other.accepts(value.textValue())).limit(2).toList();
            if (matches.size() != 1) continue;
            String destination = matches.getFirst().path();
            if (values.has(destination) && !value.equals(values.get(destination))) continue;
            values.remove(field.path());
            values.set(destination, value);
        }
    }

    static ArrayNode styleChanges(JsonNode groups, Predicate<JsonNode> permitted, List<String> chartTitles) {
        require(groups != null && groups.isArray() && !groups.isEmpty() && groups.size() <= 384, "请返回非空的 changes。");
        var result = new ArrayList<StyleRow>();
        for (int index = 0; index < groups.size(); index++) {
            var raw = groups.get(index);
            require(raw instanceof ObjectNode, "每条修改需要指定操作和原生路径。");
            var group = normalizeScope((ObjectNode) raw);
            if (!group.has("ids")) {
                require(permitted.test(group), "仅能修改 styles 列出的当前目标路径或使用 formatMetric。");
                result.add(new StyleRow(index, false, group));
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
            // Mixed groups can share a palette even when only some charts have axes.
            // Do not discard a target or a property that no target can accept.
            var keys = new LinkedHashSet<String>();
            var values = group.path("values");
            boolean split = ids.size() > 1 && "set".equals(group.path("op").asText())
                    && "canvasViewInfo".equals(group.path("scope").asText()) && values.isObject()
                    && !values.isEmpty() && values.size() <= 128;
            if (split) values.fieldNames().forEachRemaining(keys::add);
            var used = new HashSet<String>();
            var seen = new HashSet<String>();
            for (var id : ids) {
                require(id.isTextual() && seen.add(id.textValue()) && result.size() < 384,
                        "changes[" + index + "] 的组件编号重复或分组数量无效。");
                ObjectNode change = group.deepCopy();
                change.remove("ids");
                change.put("id", id.textValue());
                if (split) {
                    var accepted = change.objectNode();
                    if (permitted.test(change)) {
                        used.addAll(keys);
                    } else {
                        var one = change.putObject("values");
                        for (String key : keys) {
                            one.removeAll();
                            one.set(key, values.get(key));
                            if (permitted.test(change)) {
                                accepted.set(key, values.get(key));
                                used.add(key);
                            }
                        }
                        require(!accepted.isEmpty(), "组件 " + id.asText() + " 不支持这组属性，请按该组件的 canvasViewInfo 重新分组。");
                        change.set("values", accepted);
                    }
                }
                require(permitted.test(change), "请核对组件 " + id.asText() + " 的可写样式，按当前组件支持的路径分组。");
                result.add(new StyleRow(index, split || group.path("ids").isTextual(), change));
            }
            require(used.containsAll(keys), "组内没有图表支持部分样式，请核对路径和目标并保留其余有效改动。");
        }
        return chartOverrides(result);
    }

    private record StyleRow(int index, boolean shared, ObjectNode change) { }
    private record ChartPath(String id, String path) { }

    // An explicit per-chart style is more specific than a shared default, regardless of order.
    // Only combine authorized view styles. Units, bindings, material lookups and other operations
    // retain their own validation. Conflicting peers require a decision from the model.
    private static ArrayNode chartOverrides(List<StyleRow> rows) {
        require(rows.size() <= 384, "样式操作展开后过多。");
        var defaults = new HashMap<ChartPath, StyleRow>();
        var overrides = new HashMap<ChartPath, StyleRow>();
        var result = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.arrayNode();
        var charts = new LinkedHashMap<String, ObjectNode>();
        int count = 0;
        for (var row : rows) {
            var change = row.change();
            if (!"set".equals(change.path("op").asText()) || !"canvasViewInfo".equals(change.path("scope").asText())) {
                result.add(change);
                continue;
            }
            var values = change.path("values");
            require(change.size() == 4 && change.path("id").isTextual() && values.isObject() && !values.isEmpty(),
                    "changes[" + row.index() + "] 需要图表编号和非空样式。");
            String id = change.get("id").textValue();
            var merged = charts.computeIfAbsent(id, ignored -> {
                var target = change.deepCopy();
                result.add(target);
                return target.putObject("values");
            });
            var paths = values.fieldNames();
            while (paths.hasNext()) {
                require(++count <= 2048, "图表样式字段过多。");
                String path = paths.next();
                var key = new ChartPath(id, path);
                var prior = (row.shared() ? defaults : overrides).putIfAbsent(key, row);
                if (prior != null && !values.get(path).equals(prior.change().get("values").get(path)))
                    throw new InvalidAnswer("changes[" + prior.index() + "] 和 changes[" + row.index() + "] 对 "
                            + id + " 的 " + path + " 设置冲突。只保留一个符合要求的值，其他属性保持不变。");
                if (!row.shared() || !overrides.containsKey(key)) merged.set(path, values.get(path));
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
        boolean append = plan.has("appendRows");
        var rows = plan.path(append ? "appendRows" : "rows");
        var hidden = plan.path("hidden");
        require(rows.isArray() && !rows.isEmpty() && rows.size() <= items.size(), "手机布局需要有效的行。");
        if (append) require(root && plan.size() == 4, "追加行仅返回 appendRows 和版本、状态。");
        else require(plan.size() == 5 && hidden.isArray() && hidden.size() <= items.size() && (root || hidden.isEmpty()),
                "返回 rows 和 hidden。子容器不支持单独隐藏。");
        var remaining = new LinkedHashSet<String>();
        var occupied = new ArrayList<int[]>();
        for (var item : items.values()) {
            var values = item.values();
            if (values == null || !values.containsKey("/mx")) continue;
            boolean excluded = Boolean.FALSE.equals(values.get("/inMobile"));
            if (writable.test(item.id()) && (!append || excluded)) remaining.add(item.id());
            else if (!excluded) {
                int y = ((Number) values.get("/my")).intValue();
                occupied.add(new int[]{y, y + ((Number) values.get("/mSizeY")).intValue()});
            }
        }
        occupied.sort(Comparator.comparingInt(b -> b[0]));
        var changes = new ArrayList<NativeChange>();
        changes.add(new NativeChange("set", "dvInfo", null, Map.of("/mobileLayout", true), null, null));
        // An existing mobile dashboard can have unequal columns and arbitrary spacing.
        // Retain it verbatim, including locked items, instead of reflowing untouched rows.
        int y = append ? occupied.stream().mapToInt(box -> box[1]).max().orElse(1) : 1;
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
        require(append || remaining.isEmpty(), "每个可编辑组件均需编排或明确隐藏。");
        NativeMobileLayout.validate(items.values(), changes);
        return changes;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new InvalidAnswer(message);
    }
}
