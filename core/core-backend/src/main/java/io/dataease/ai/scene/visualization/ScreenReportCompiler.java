package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/**
 * A panel is a set of typed metric bindings and optionally a native plot. Expand it before
 * normal field and query authorization. Only axis indices survive in the visual description.
 */
final class ScreenReportCompiler {
    // Eight entries can each have a value, a comparison and a secondary measure.
    static final int MAX_FIELDS = 24;
    private static final Set<String> KINDS = Set.of("card", "mix", "feature", "ledger", "matrix", "plot");
    private final ObjectNode spec;
    private final Map<String, String> aliases;
    private final ArrayNode charts;
    private final Set<String> plots = new HashSet<>();
    private final List<List<ScreenPanel>> rows = new ArrayList<>();
    private final Map<String, String> marks = new LinkedHashMap<>();
    private final String purpose;
    private JsonNode feature;

    private ScreenReportCompiler(ObjectNode spec, ArrayNode charts, Map<String, String> aliases, String purpose) {
        this.spec = spec;
        this.charts = charts;
        this.aliases = aliases;
        this.purpose = Objects.toString(purpose, "");
    }

    static boolean supported(Open open) {
        if (!"dataV".equals(open.canvasType()) || !"create".equals(open.action())) return false;
        var frame = CreationSurface.of(open.canvasType(), open.creationFrame());
        double ratio = frame.width() / (double) frame.height();
        return frame.width() >= 1200 && frame.height() >= 675 && ratio >= 1.45 && ratio <= 2.2;
    }

    static ScreenReportCompiler expand(ObjectNode page, Open open, Map<String, String> aliases) {
        var screen = page.remove("screen");
        var data = page.path("charts");
        for (var chart : data) require(!"brief".equals(chart.path("type").asText()), "富文本数据块只写在 screen.rows 内。");
        if (screen == null || screen.isNull()) return null;
        require(supported(open) && screen.isObject() && !page.path("reuseContent").asBoolean()
                && !page.hasNonNull("templateName") && !page.hasNonNull("materialName")
                && !page.hasNonNull("cardMaterials") && !page.hasNonNull("pageSpec") && page.path("authorRows").isEmpty(),
                "当前画布条件不适合 screen，请使用常规 charts 和布局步骤。");
        if (data.isMissingNode()) data = page.putArray("charts");
        require(data.isArray() && data.size() <= 12, "charts 仅提供分区引用的原生图表。");
        var compiler = new ScreenReportCompiler((ObjectNode) screen, (ArrayNode) data, aliases, open.purpose());
        compiler.read();
        return compiler;
    }

    private void read() {
        var bands = spec.path("rows");
        require(bands.isArray() && !bands.isEmpty() && bands.size() <= 4, "screen.rows 使用二维数组，优先三行内排完。多主题用并排分区。");
        var graphs = new LinkedHashMap<String, JsonNode>();
        for (var chart : charts) {
            String key = chart.path("key").asText("");
            require(!key.isEmpty() && graphs.put(key, chart) == null, "原生图表 key 必须唯一。");
        }
        for (var band : bands) {
            boolean cards = "card".equals(band.path(0).path("kind").asText());
            require(band.isArray() && !band.isEmpty() && band.size() <= (cards ? 6 : 3),
                    "卡片最多六个同排，其余每行最多三个分区。");
            var panels = new ArrayList<ScreenPanel>();
            for (var item : band) {
                try {
                    panels.add(readPanel(item, cards, graphs));
                } catch (InvalidAnswer invalid) {
                    throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + panels.size() + "] "
                            + invalid.getMessage() + " 局部修正时用 replacePanels，row=" + rows.size()
                            + "，column=" + panels.size() + "。panel 需包含修正后的完整分区。");
                }
            }
            rows.add(List.copyOf(panels));
        }
        if (plots.size() < graphs.size()) completePlot(graphs);
        require(plots.equals(graphs.keySet()), "所有 charts 须在 screen.rows 的 plot 或 mix 各引用一次。");
    }

    // A complete chart binding can lack its placement. Fill a unique free slot at the
    // end of a row without changing any existing panel address or inventing a metric.
    private void completePlot(Map<String, JsonNode> graphs) {
        if (graphs.size() - plots.size() != 1) return;
        int slot = -1;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (row.size() == 3 || "card".equals(row.getFirst().kind())) continue;
            if (slot >= 0 || row.size() != 2) return;
            slot = i;
        }
        if (slot < 0) return;
        var key = graphs.keySet().stream().filter(k -> !plots.contains(k)).findFirst().orElseThrow();
        var plot = spec.objectNode().put("kind", "plot").put("plot", key);
        var completed = new ArrayList<>(rows.get(slot));
        completed.add(readPanel(plot, false, graphs));
        rows.set(slot, List.copyOf(completed));
    }

    private ScreenPanel readPanel(JsonNode item, boolean cards, Map<String, JsonNode> graphs) {
        String kind = item.path("kind").asText("");
        require(KINDS.contains(kind) && cards == "card".equals(kind), "card 独立成行，其余分区选 mix、feature、ledger、matrix、plot。");
        if ("feature".equals(kind)) {
            require(feature == null, "一页只设置一个插画主视觉。");
            feature = item;
            // Validate both possible locations here so a malformed art brief can be
            // corrected by the content step instead of failing at illustration time.
            text(item, "art", 320);
            text(spec, "art", 320);
        }
        String plot = text(item, "plot", 64);
        if ("mix".equals(kind) || "plot".equals(kind)) {
            require(plot != null && graphs.containsKey(plot) && plots.add(plot), "mix、plot 的 plot 指向不同的 charts.key。");
            String type = graphs.get(plot).path("type").asText();
            if ("plot".equals(kind)) {
                String title = text(item, "title", 64);
                if (title != null) ((ObjectNode) graphs.get(plot)).put("title", title);
                var items = item.path("items");
                require(!item.hasNonNull("items") || items.isArray() && items.isEmpty(),
                        "独立 plot 不接受附属指标，请移除 items。需要在环图旁展示指标时用 mix。");
            }
            if ("mix".equals(kind)) require(Set.of("pie", "pie-donut").contains(type), "mix 的 plot 需要单维度环形图。");
            if ("pie-donut".equals(type) || "mix".equals(kind)) marks.put(plot, "donut");
            if ("bar-horizontal".equals(type) || "bar".equals(type) && item.hasNonNull("rank"))
                marks.put(plot, "horizontal");
        } else require(plot == null, "只有 mix、plot 可以引用一个原生图表。");
        String key = "plot".equals(kind) ? plot : text(item, "key", 64);
        if (key == null || "mix".equals(kind) && key.equals(plot)) key = "panel" + (charts.size() + 1);
        var items = item.path("items");
        boolean artOnly = "feature".equals(kind) && (!item.hasNonNull("items") || items.isArray() && items.isEmpty());
        String artTitle = null;
        if (artOnly) {
            artTitle = text(item, "title", 64);
            require(artTitle != null && !item.hasNonNull("filters") && !item.hasNonNull("rank"),
                    "独立插画需要标题，不能包含筛选或排名。需要查数时在 items 绑定指标。");
            // This reserved key never enters a query or collides with a chart key.
            key = "__report_artwork";
        }
        var values = "plot".equals(kind) || artOnly ? List.<ScreenValue>of() : bind(item, kind, key);
        int weight = item.path("weight").asInt("feature".equals(kind) ? 5 : 3);
        require(!item.hasNonNull("weight") || item.path("weight").isIntegralNumber()
                && item.path("weight").canConvertToInt() && weight > 0 && weight <= 12,
                "分区 weight 应为 1 至 12 的整数。");
        return new ScreenPanel(kind, key, plot, text(item, "tag", 38),
                text(item, "note", 26), cards ? 1 : weight, values, ranking(item, graphs.get(plot)), artTitle);
    }

    private static ScreenRank ranking(JsonNode item, JsonNode graph) {
        if (!item.hasNonNull("rank")) return null;
        var rank = item.path("rank");
        require(rank.isObject() && graph != null && Set.of("bar", "bar-horizontal").contains(graph.path("type").asText())
                && graph.path("dimensions").size() == 1 && graph.path("metrics").size() == 1
                && graph.path("metrics").get(0) instanceof ObjectNode,
                "rank 仅用于单维度、单指标的横向排名图。");
        var top = rank.path("top");
        require(top.isIntegralNumber() && top.canConvertToInt() && top.intValue() >= 0 && top.intValue() <= 20,
                "rank.top 为 0 至 20 的整数。");
        String accent = text(rank, "accent", 7);
        require(accent == null || accent.matches("#[0-9a-fA-F]{6}"), "rank.accent 使用六位十六进制颜色。");
        var measure = (ObjectNode) graph.path("metrics").get(0);
        require("desc".equals(measure.path("sort").asText("desc"))
                        && "none".equals(graph.path("dimensions").path(0).path("sort").asText("none")),
                "rank 按度量降序，不能同时指定其他排序。");
        measure.put("sort", "desc");
        return new ScreenRank(top.intValue(), accent);
    }

    private List<ScreenValue> bind(JsonNode panel, String kind, String key) {
        String source = panel.path("datasetId").asText(spec.path("datasetId").asText(""));
        require(source.matches("D[0-9]+") && aliases.containsKey(source), "分区的 datasetId 必须是本轮目录中的来源别名。");
        String title = text(panel, "title", 64);
        String agg = panel.path("aggregation").asText(spec.path("aggregation").asText(""));
        require(title != null && !agg.isBlank(), "富文本分区需给出 title 及 aggregation。");
        var chart = charts.addObject().put("datasetId", source).put("key", key).put("title", title).put("type", "brief");
        if (panel.hasNonNull("filters")) chart.set("filters", panel.get("filters"));
        chart.putArray("dimensions");
        var metrics = chart.putArray("metrics");
        var items = panel.path("items");
        int max = switch (kind) {
            case "card" -> 1;
            case "feature" -> 6;
            case "mix" -> 7;
            default -> 8;
        };
        require(items.isArray() && !items.isEmpty() && items.size() <= max,
                kind + " 当前有 " + items.size() + " 项，items 需要 1 至 " + max + " 项。"
                        + "同一指标的总量和增速放进同一项。不同主题分开编排，调整多个分区时一起返回。");
        require(!"mix".equals(kind) || items.size() >= 3, "mix 需要至少三项。plot 绑定分类表，items 从包含逐项占比的宽表取字段，二者数据集可以不同。前三项 v 取各自占比，detail 取金额，delta 取增速。缺少占比字段才使用独立 plot。");
        var values = new ArrayList<ScreenValue>();
        var used = new HashSet<String>();
        var primary = new HashMap<String, String>();
        for (var raw : items) {
            // A missing optional tile after the three shares carries no field binding.
            if ("mix".equals(kind) && values.size() >= 3 && raw.isNull()) continue;
            var cell = expandValue(raw);
            String field = text(cell, "v", 32);
            require(field != null, "items 每项用 v 提供字段别名，不能直接返回数值。");
            var aggregation = cell.path("aggregation").asText(agg);
            String main = alias(source, field);
            String delta = text(cell, "delta", 32);
            String extra = text(cell, "detail", 32);
            // Some lists repeat an already displayed total for each additional
            // fact. Keep the total once, then show the distinct secondary field
            // under its own source name and unit. Never guess at a comparison.
            boolean separate = ("ledger".equals(kind) || "matrix".equals(kind))
                    && aggregation.equals(primary.get(main)) && delta == null && extra != null;
            if (separate) {
                main = alias(source, extra);
                extra = null;
            }
            int index = metric(metrics, source, main, aggregation, used);
            primary.put(main, aggregation);
            Integer change = metric(metrics, source, delta, aggregation, used);
            Integer detail = metric(metrics, source, extra, aggregation, used);
            Integer digits = cell.hasNonNull("digits") ? cell.path("digits").asInt(-1) : null;
            require(digits == null || cell.path("digits").isIntegralNumber() && cell.path("digits").canConvertToInt()
                    && digits >= 0 && digits <= 4, "digits 为 0 至 4 的小数位数。");
            String code = text(cell, "code", 12);
            if (code == null && "card".equals(kind)) code = text(panel, "code", 12);
            String label = text(cell, "label", 36);
            values.add(separate ? new ScreenValue(index, null, null, null, null, null)
                    : new ScreenValue(index, change, detail, label, code, digits));
        }
        return List.copyOf(values);
    }

    private static final List<String> VALUE_KEYS = List.of("v", "delta", "detail", "label", "code", "digits");

    // Compact cells and explicit bindings follow exactly the same validation and authorization path.
    private static JsonNode expandValue(JsonNode value) {
        if (value.isObject()) return value;
        var cell = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        if (value.isTextual()) return cell.put("v", value.textValue());
        require(value.isArray() && !value.isEmpty() && value.size() <= VALUE_KEYS.size(),
                "指标简写为 [主值,变化,补充,短标签,代码,小数位数]，缺项用 null。");
        // Some models pad an explicit object with the tuple's optional nulls.
        // Accept that lossless representation, never merge conflicting bindings.
        if (value.get(0).isObject()) {
            for (int i = 1; i < value.size(); i++)
                require(value.get(i).isNull(), "items 每项用对象或简写数组，不能在指标对象之外附加其他字段。");
            return value.get(0);
        }
        for (int i = 0; i < value.size(); i++) cell.set(VALUE_KEYS.get(i), value.get(i));
        return cell;
    }

    private static String alias(String source, String field) {
        return field.matches("F[0-9]+") ? source + field : field;
    }

    private Integer metric(ArrayNode metrics, String source, String field, String agg, Set<String> used) {
        if (field == null) return null;
        String alias = alias(source, field);
        require(alias.startsWith(source + "F") && aliases.containsKey(alias),
                "分区内的 v、delta、detail 只能是同一数据集中的真实度量别名。");
        require(used.add(alias), "同一分区的度量只绑定一次，请核对 " + alias + "。");
        require(metrics.size() < MAX_FIELDS, "单个富文本分区最多绑定 " + MAX_FIELDS + " 个字段。");
        int index = metrics.size();
        metrics.addObject().put("fieldId", alias).put("aggregation", agg);
        return index;
    }

    Plan finish(Plan plan) {
        if (!CreationLayoutAgent.eligible(plan)) return plan;
        require(plan.queries().size() <= 5, "分区大屏可容纳一行五个查询项，更多查询请使用普通图表布局。");
        var byKey = new HashMap<String, Chart>();
        for (var chart : plan.charts()) byKey.put(chart.key(), chart);
        for (var row : rows) for (var panel : row) {
            if (panel.artTitle() != null) continue;
            var chart = byKey.get(panel.key());
            require(chart != null && ("plot".equals(panel.kind()) || "brief".equals(chart.type())),
                    "请保留每个分区的原始绑定。");
        }
        var report = new ScreenReport(text(spec, "badge", 3), text(spec, "kicker", 72),
                quoted("period", 12), quoted("source", 64), List.copyOf(rows));
        String accent = text(spec, "accent", 7);
        if (accent != null && !accent.matches("#[a-fA-F0-9]{6}")) accent = null;
        String scene = feature == null ? "" : spec.path("scene").asText(feature.path("scene").asText(""));
        String pattern = Set.of("city", "landscape", "geometry", "flow").contains(scene) ? scene : "geometry";
        return plan.withDesign(new PageDesign(1, pattern, "balanced", 75, accent, null, Map.copyOf(marks),
                null, null, Map.of(), feature != null ? new PageEffects("panorama", null, null, null, null) : null, report));
    }

    static ObjectNode artwork(JsonNode spec, PageDesign design) {
        var style = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        if (design.effects() == null) return style;
        JsonNode panel = spec;
        for (var row : spec.path("rows")) for (var cell : row)
            if ("feature".equals(cell.path("kind").asText())) panel = cell;
        String scene = spec.path("scene").asText(panel.path("scene").asText(""));
        var drawing = style.putObject("drawing");
        drawing.put("scene", IllustrationSpec.SCENES.contains(scene) ? scene : design.pattern());
        var brief = text(spec, "art", 320);
        if (brief == null) brief = text(panel, "art", 320);
        if (brief == null) brief = text(panel, "title", 64);
        if (brief != null) drawing.put("description", brief);
        return style;
    }

    private String quoted(String key, int limit) {
        String value = text(spec, key, limit);
        return value != null && purpose.contains(value) ? value : null;
    }

    private static String text(JsonNode node, String field, int max) {
        var value = node.get(field);
        if (value == null || value.isNull()) return null;
        String raw = value.asText("").strip();
        require(value.isTextual(), "screen." + field + " 只能是单个字符串。");
        require(raw.length() <= max && raw.chars().noneMatch(c -> c < 32 || "<>[]".indexOf(c) >= 0),
                "screen." + field + " 最多 " + max + " 个字符，不可包含 HTML、变量标记或控制字符。");
        return raw.isEmpty() ? null : raw;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new InvalidAnswer(reason);
    }
}
