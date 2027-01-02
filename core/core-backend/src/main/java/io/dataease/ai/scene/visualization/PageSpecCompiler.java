package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.util.*;

/**
 * A short authoring format only. Expand shared bindings before normal authorization,
 * never persist references or accept absolute coordinates. Presentation is optional
 * and cannot authorize artwork, stacking or changes to the verified data bindings.
 */
final class PageSpecCompiler {
    private static final Set<String> KEYS = Set.of("commonFilters", "metrics", "sections", "primary", "style", "caption");
    private static final Set<String> STYLES = Set.of("pattern", "composition", "marks", "metrics", "block", "icon",
            "accent", "intensity", "caption", "palette");
    private static final Set<String> PATTERNS = Set.of("landscape", "city", "flow", "geometry");

    private PageSpecCompiler() { }

    static void expand(ObjectNode page, Map<String, String> aliases) {
        var spec = page.remove("pageSpec");
        if (spec == null) return;
        require(spec.isObject() && page.path("charts").isArray() && page.path("charts").size() <= 64
                && !page.path("reuseContent").asBoolean(), "pageSpec 须与本轮完整图表清单一同提交。");
        spec.fieldNames().forEachRemaining(key -> require(KEYS.contains(key), "pageSpec 只接受公共筛选、指标、分区、主图和样式。"));
        if (spec.hasNonNull("caption")) require(spec.get("caption").isTextual()
                && spec.get("caption").textValue().length() <= 32, "简短口径用 pageSpec.style.caption，最长 32 字。");
        // A pattern repeated as the top-level layout is an unambiguous echo,
        // not a reason to discard the verified bindings or use a different theme.
        String layout = page.path("layout").asText("");
        if (PATTERNS.contains(layout) && layout.equals(spec.path("style").path("pattern").textValue()))
            page.put("layout", "overview");
        var sources = new HashSet<String>();
        for (var item : page.path("charts")) {
            if (!(item instanceof ObjectNode chart)) throw new InvalidAnswer("charts 各项必须是对象。");
            var dataset = item.path("datasetId").textValue();
            if (dataset == null && !item.path("questions").isEmpty()) continue;
            require(dataset != null && aliases.containsKey(dataset) && !dataset.contains("F"), "图表须使用本轮数据集别名。");
            sources.add(dataset);
        }
        if (sources.size() == 1) normalizeSingleSource((ObjectNode) spec, sources.iterator().next(), aliases);
        var localMetrics = chartDictionaries((ObjectNode) spec, sources, aliases);
        for (var item : page.path("charts")) {
            var chart = (ObjectNode) item;
            var dataset = chart.path("datasetId").textValue();
            if (dataset == null) continue;
            var local = localMetrics.remove(chart.path("key").asText(""));
            var metrics = local == null ? spec.path("metrics").path(dataset) : local;
            expandMetrics(chart, metrics, dataset, aliases, local != null);
            var filters = spec.path("commonFilters").get(dataset);
            if (filters != null) expandFilters(chart, filters, dataset, aliases);
        }
        require(localMetrics.isEmpty(), "指标字典必须属于本页实际制图的数据集或图表。");
        for (String field : List.of("commonFilters", "metrics")) {
            if (!spec.has(field)) continue;
            var group = spec.get(field);
            require(group.isObject(), "公共口径按数据集别名分别定义。");
            group.fieldNames().forEachRemaining(source -> {
                require(sources.contains(source), "公共口径只能使用本页实际制图的数据集。");
                if ("metrics".equals(field)) {
                    var metrics = group.get(source);
                    require(metrics.isObject(), "公共指标用短名称对应完整指标。");
                    // A model can emit both the dictionary and complete in-line metrics.
                    // Unreferenced entries may not add charts, but still check their scope.
                    for (var metric : metrics) verify(metric, source, aliases);
                }
            });
        }
    }

    private static void expandMetrics(ObjectNode chart, JsonNode metrics, String dataset,
                                      Map<String, String> aliases, boolean chartScoped) {
        if (chart.get("metrics") instanceof ArrayNode bindings) {
            for (int i = 0; i < bindings.size(); i++) {
                String key = bindings.path(i).textValue();
                if (key == null) continue;
                var metric = metrics.path(key);
                require(!metric.isMissingNode(), "图表引用的公共指标必须定义在 pageSpec.metrics 的对应数据集下，"
                        + "例如 {\"metrics\":{\"D1\":{\"v1\":{\"fieldId\":\"D1F1\",\"aggregation\":\"sum\"}}}}。");
                verify(metric, dataset, aliases);
                bindings.set(i, metric.deepCopy());
            }
        }
        if (chartScoped) {
            // A chart-specific group can only describe bindings in that chart.
            var bound = new HashSet<JsonNode>();
            chart.path("metrics").forEach(bound::add);
            for (var metric : metrics) {
                verify(metric, dataset, aliases);
                require(bound.contains(metric), "按图定义的指标与图内口径不一致，请使用相同的字段、聚合和单位。");
            }
        }
    }

    // Some responses repeat each chart's bindings under its own key. Keep those
    // namespaces separate: the same short name can mean a different metric per chart.
    private static Map<String, JsonNode> chartDictionaries(ObjectNode spec, Set<String> sources,
                                                            Map<String, String> aliases) {
        var metrics = spec.path("metrics");
        var local = new HashMap<String, JsonNode>();
        if (!metrics.isObject() || sources.stream().anyMatch(metrics::has)) return local;
        metrics.properties().forEach(entry -> {
            String key = entry.getKey();
            var group = entry.getValue();
            require(!key.isBlank() && !aliases.containsKey(key) && !key.matches("D[0-9]+")
                    && group.isObject() && !group.isEmpty(), "公共指标须按数据集定义，图内单独的指标须对应图表。");
            local.put(key, group);
        });
        spec.remove("metrics");
        return local;
    }

    // The dataset level is occasionally omitted on single-source pages. Restore
    // it only for an unambiguous collection of field bindings, then run the same
    // scope checks as the normal nested form, including unused entries.
    private static void normalizeSingleSource(ObjectNode spec, String dataset, Map<String, String> aliases) {
        var metrics = spec.path("metrics");
        if (metrics.isObject() && !metrics.isEmpty() && !metrics.has(dataset)
                && metrics.properties().stream().allMatch(entry -> !aliases.containsKey(entry.getKey())
                    && entry.getValue().path("fieldId").isTextual())) {
            spec.putObject("metrics").set(dataset, metrics);
        }
        var filters = spec.path("commonFilters");
        if (filters.isArray()) spec.putObject("commonFilters").set(dataset, filters);
    }

    private static void verify(JsonNode binding, String source, Map<String, String> aliases) {
        var field = binding.path("fieldId").textValue();
        require(field != null && field.startsWith(source + "F") && aliases.containsKey(field),
                "pageSpec 中的指标与条件均须使用图表所属数据集内的字段，不能跨集引用。");
    }

    private static void expandFilters(ObjectNode chart, JsonNode common, String source, Map<String, String> aliases) {
        var local = chart.path("filters");
        require(common.isArray() && common.size() <= 32 && (local.isMissingNode() || local.isArray()),
                "commonFilters 与图内 filters 必须是条件数组。");
        var merged = chart.putArray("filters");
        var shared = new HashSet<String>();
        var seen = new HashSet<JsonNode>();
        for (var filter : common) {
            verify(filter, source, aliases);
            if (seen.add(filter)) merged.add(filter.deepCopy());
            shared.add(filter.path("fieldId").textValue());
        }
        for (var filter : local) {
            if (seen.contains(filter)) continue;
            require(!shared.contains(filter.path("fieldId").textValue()),
                    "公共筛选与图内同字段条件不一致。局部口径分别写到各图，公共口径只写一次。");
            merged.add(filter);
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new InvalidAnswer(message);
    }

    // Layout validation and appearance are independent. If the placement
    // agent lost the design, keep permitted style tokens from the content
    // proposal. The normal designer still validates every value and mark.
    static JsonNode recoverStyle(JsonNode content, JsonNode placement) {
        if (placement != null && (placement.hasNonNull("pattern") || placement.hasNonNull("material")
                || placement.hasNonNull("drawing"))) return placement;
        if (!(content.path("pageSpec").path("style") instanceof ObjectNode source)
                || !PATTERNS.contains(source.path("pattern").asText(""))) return placement;
        var style = source.deepCopy().retain(STYLES);
        if (placement instanceof ObjectNode updates) style.setAll(updates);
        return style;
    }

    /** Invalid, crowded or bespoke sections go to the layout specialist with the verified chart directory. */
    static ObjectNode layout(JsonNode content, Open open, Plan plan, List<String> focus, String comparison) {
        var spec = content.path("pageSpec");
        var sections = spec.path("sections");
        var style = spec.path("style");
        if (open.plan() != null || open.illustration() != null || plan.charts().size() > 9
                || !sections.isArray() || sections.isEmpty() || sections.size() > 3
                || !style.isObject() || !PATTERNS.contains(style.path("pattern").asText(""))
                || !content.path("authorRows").isEmpty() || !content.path("visualBrief").isEmpty()
                || content.has("cardMaterials") || content.has("materialName") || content.has("templateName")
                || content.has("design") || content.has("reflow") || content.has("redesign")) return null;
        for (var keys = style.fieldNames(); keys.hasNext();) if (!STYLES.contains(keys.next())) return null;
        var charts = new LinkedHashMap<String, Chart>();
        for (var chart : plan.charts()) charts.put(chart.key(), chart);
        String primary = spec.path("primary").textValue();
        // A verified grouped comparison carries more information than a two-point
        // line. Specific authored positions are handled by the specialist above.
        if (comparison != null) primary = comparison;
        if (primary == null && !focus.isEmpty()) primary = focus.getFirst();
        if (primary != null && !charts.containsKey(primary)) return null;
        var layout = JsonNodeFactory.instance.objectNode();
        var slots = layout.putArray("slots");
        int number = 0;
        for (var row : sections) {
            if (!row.isArray() || row.isEmpty() || row.size() > 5) return null;
            number++;
            int cards = 0;
            boolean hero = false;
            for (var key : row) {
                var chart = charts.remove(key.textValue());
                if (chart == null) return null;
                boolean card = "indicator".equals(chart.type());
                if (card) cards++;
                if (chart.key().equals(primary) && !card) hero = true;
            }
            if (cards > 0 && cards != row.size() || cards == 0 && row.size() > 3) return null;
            for (var item : row) {
                var slot = slots.addObject().put("key", item.textValue()).put("row", number);
                boolean main = hero && item.textValue().equals(primary);
                // Keep the headline and its peer readable together on a grid.
                // A fixed screen gives more width to its focal chart.
                int weight = !hero ? 1 : !main ? 3 : "dataV".equals(open.canvasType()) ? 5 : 4;
                slot.put("weight", weight);
                if (main) slot.put("focus", true);
            }
        }
        if (!charts.isEmpty()) return null;
        if (plan.queries() != null && !plan.queries().isEmpty()) layout.put("queryRow", 0);
        ObjectNode design = ((ObjectNode) style).deepCopy();
        // A sibling caption is a presentation hint only. The same source-quote
        // verification as for style.caption is applied by CreationDesignAgent.
        if (!design.has("caption") && spec.path("caption").isTextual()) design.set("caption", spec.get("caption"));
        // A grid of short comparisons should wrap evenly on dashboards. The screen
        // can still use a larger central chart with its supporting trend alongside.
        if (comparison != null) design.put("composition", "dataV".equals(open.canvasType()) ? "feature" : "compare");
        layout.set("design", design);
        return layout;
    }
}
