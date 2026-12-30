package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;
import java.util.regex.Pattern;

/**
 * A panel is a set of typed metric bindings and optionally a native plot. Expand it before
 * normal field and query authorization. Only axis indices survive in the visual description.
 */
final class ScreenReportCompiler {
    // Eight entries can each have a value, a comparison and a secondary measure.
    static final int MAX_FIELDS = 24;
    private static final Set<String> CARD_FORMAT = Set.of("v", "unit", "percentPoints", "digits");
    private static final Set<String> KINDS = Set.of("card", "mix", "feature", "ledger", "matrix", "plot");
    private static final Pattern EDITION = Pattern.compile("(?<!\\d)(?:19|20)\\d{2}(?!\\d)");
    private final ObjectNode spec;
    private final Map<String, String> aliases;
    private final ArrayNode charts;
    private final Set<String> plots = new HashSet<>();
    private final List<List<ScreenPanel>> rows = new ArrayList<>();
    private final Map<String, String> marks = new LinkedHashMap<>();
    private final String purpose;
    private final boolean automatic;
    private JsonNode feature;

    private ScreenReportCompiler(ObjectNode spec, ArrayNode charts, Map<String, String> aliases, Open open) {
        this.spec = spec;
        this.charts = charts;
        this.aliases = aliases;
        this.purpose = Objects.toString(open.purpose(), "");
        this.automatic = open.creative() != null && Boolean.TRUE.equals(open.creative().automatic());
    }

    static boolean supported(Open open) {
        if (!"dataV".equals(open.canvasType()) || !"create".equals(open.action())) return false;
        var frame = CreationSurface.of(open.canvasType(), open.creationFrame());
        double ratio = frame.width() / (double) frame.height();
        return frame.width() >= 1200 && frame.height() >= 675 && ratio >= 1.45 && ratio <= 2.2;
    }

    // Restore only information the current request proves. Never infer an aggregation
    // from a field name or the absence of a dimension. The ordinary validator still
    // checks every field, role, aggregation and permission after this shorthand.
    static String completeBindings(String text, Set<String> singleRowSources, CreationBrief.ReportHints hints) {
        return completeBindings(text, singleRowSources, hints, null);
    }

    static String completeBindings(String text, Set<String> singleRowSources, CreationBrief.ReportHints hints,
                                   CreationFindings findings) {
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        var screen = page.path("screen");
        if (!screen.path("rows").isArray()) return text;
        boolean changed = false;
        String scene = hints.scene();
        // Keep a verified all-measures request through partial and full rewrites.
        if (!hints.allMeasures().isEmpty()) {
            ObjectNode requirements = screen.path("allMeasures") instanceof ObjectNode existing
                    ? existing : ((ObjectNode) screen).putObject("allMeasures");
            hints.allMeasures().forEach(requirements::put);
            changed = true;
        }
        // A specific landscape selected during planning is more informative
        // than a generic custom renderer. Never override a different subject.
        if (scene != null && Set.of("city", "harbor", "landscape", "energy").contains(scene)
                && Set.of("", "custom", "geometry").contains(screen.path("scene").asText(""))) {
            ((ObjectNode) screen).put("scene", scene);
            changed = true;
        }
        for (var row : screen.path("rows")) for (var item : row) {
            if (!(item instanceof ObjectNode panel) || !panel.path("items").isArray()
                    || panel.path("items").isEmpty() || "plot".equals(panel.path("kind").asText())) continue;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            if (source.isEmpty() && !panel.hasNonNull("datasetId") && !screen.hasNonNull("datasetId")) {
                source = explicitSource(panel.path("items"));
                if (source.isEmpty()) continue;
                panel.put("datasetId", source);
                changed = true;
            }
            if (singleRowSources.contains(source) && !panel.hasNonNull("aggregation")
                    && !screen.hasNonNull("aggregation") && panel.path("filters").isEmpty()) {
                panel.put("aggregation", "max");
                changed = true;
            }
        }
        if (findings != null && !hints.allMeasures().isEmpty() && page.path("queries").isEmpty())
            completeCoverage((ObjectNode) screen, hints, findings);
        if (page.path("queries").isEmpty() && !page.hasNonNull("repeatQuote") && !screen.hasNonNull("repeatQuote"))
            changed |= ScreenMetricAllocation.keepHeadlinePairs(screen, singleRowSources, hints.groups());
        return changed ? AiVisualizationScene.json(page) : text;
    }

    // A composition slice keeps its share and amount. Only an unused, source-qualified
    // change can occupy the empty middle slot. The ordinary role review checks it again.
    record Slice(ArrayNode items, int index, ObjectNode cell, String share, String amount) {
        void addChange(String alias) {
            items.set(index, cell.deepCopy().put("delta", alias));
        }
    }

    record Coverage(Set<String> bound, List<Slice> slices, ArrayNode band, ObjectNode matrix) { }

    static Coverage coverage(JsonNode screen, String source) {
        var bound = new LinkedHashSet<String>();
        var slices = new ArrayList<Slice>();
        ArrayNode band = null;
        ObjectNode matrix = null;
        for (var row : screen.path("rows")) {
            if (!(row instanceof ArrayNode panels) || panels.isEmpty()) return null;
            for (var cell : panels) {
                if (!(cell instanceof ObjectNode panel) || !(panel.path("items") instanceof ArrayNode items)
                        || !source.equals(panel.path("datasetId").asText(screen.path("datasetId").asText()))) continue;
                if (!panel.path("filters").isEmpty()) return null;
                String kind = panel.path("kind").asText();
                for (int i = 0; i < items.size(); i++) {
                    var fields = expandValue(items.get(i), panel);
                    for (var slot : List.of("v", "delta", "detail")) {
                        if (fields.path(slot).isTextual()) bound.add(alias(source, fields.path(slot).textValue()));
                    }
                    if (i < 3 && "mix".equals(kind) && fields instanceof ObjectNode value
                            && fields.path("v").isTextual() && fields.path("detail").isTextual()
                            && !fields.hasNonNull("delta") && !fields.hasNonNull("aggregation")
                            && "max".equals(panel.path("aggregation").asText(screen.path("aggregation").asText()))) {
                        slices.add(new Slice(items, i, value, alias(source, fields.path("v").textValue()),
                                alias(source, fields.path("detail").textValue())));
                    }
                }
                if (panels.size() < 3 && "matrix".equals(kind)) {
                    band = panels;
                    matrix = panel;
                }
            }
        }
        return new Coverage(bound, slices, band, matrix);
    }

    // Only an explicit, verified all-measures request may extend a model's proposal.
    // Fill a bounded gap with the actual authorized field aliases from a single-row
    // source. The result goes through the ordinary compiler, permission and role checks.
    private static void completeCoverage(ObjectNode screen, CreationBrief.ReportHints hints, CreationFindings findings) {
        for (var observation : findings.observations()) {
            var plan = observation.plan;
            String source = plan.alias();
            if (!observation.singleRow() || !hints.allMeasures().containsKey(source)
                    || !Collections.disjoint(observation.limitations, Set.of("changed", "unavailable", "budget"))) continue;
            var names = new LinkedHashMap<String, String>();
            for (var field : plan.dataset().fields()) {
                if (CreationBrief.measure(field) && plan.tokens().containsKey(field.id()))
                    names.put(plan.tokens().get(field.id()), field.name());
            }
            var missing = new LinkedHashSet<>(names.keySet());
            var coverage = coverage(screen, source);
            if (coverage == null) continue;
            missing.removeAll(coverage.bound);
            if (missing.isEmpty() || missing.size() > MAX_FIELDS) continue;
            for (var group : hints.groups()) {
                if (group.change() == null || !missing.contains(group.change())) continue;
                var eligible = coverage.slices.stream()
                        .filter(slot -> slot.amount.equals(group.value()) && (group.detail() == null
                                || slot.share.equals(group.detail()))).toList();
                if (eligible.size() == 1) {
                    eligible.getFirst().addChange(group.change());
                    missing.remove(group.change());
                }
            }
            var band = coverage.band;
            var matrix = coverage.matrix;
            if (missing.isEmpty() || band == null) continue;
            var additions = screen.arrayNode();
            for (var group : hints.groups()) {
                if (!missing.contains(group.value())) continue;
                var cell = additions.addObject().put("v", group.value());
                missing.remove(group.value());
                if (missing.remove(group.change())) cell.put("delta", group.change());
                if (missing.remove(group.detail())) cell.put("detail", group.detail());
            }
            missing.forEach(additions::add);
            extendHeadline(screen, source, additions, names);
            if (additions.size() > capacity("matrix")) continue;
            // Avoid a single tiny tile next to an overcrowded matrix. Move
            // intact source-qualified cells only, never change their aggregation.
            var original = (ArrayNode) matrix.get("items");
            var aggregation = matrix.path("aggregation").asText(screen.path("aggregation").asText());
            if ("max".equals(aggregation)) {
                while (original.size() > additions.size() + 1 && original.size() > 3)
                    additions.insert(0, original.remove(original.size() - 1));
            }
            if (additions.size() < 3 && original.size() + additions.size() <= capacity("matrix")
                    && "max".equals(aggregation)) {
                original.addAll(additions);
                continue;
            }
            var panel = band.addObject().put("kind", "matrix").put("aggregation", "max")
                    .put("datasetId", source).put("title", Translator.get("i18n_ai_visualization_other_measures"));
            // A four-column supplement must not get less width than an adjacent
            // three-column matrix. Keep the author's existing panel weights intact.
            int columns = (additions.size() + 1) / 2;
            int peer = matrix.path("weight").asInt(3);
            int width = columns >= 4 ? peer + Math.max(0, columns - (original.size() + 1) / 2) : columns;
            panel.put("weight", Math.clamp(width, 3, 12));
            panel.set("items", additions);
        }
    }

    // A matrix has eight visual cells, not eight fields. Keep analyst-approved
    // totals and changes paired, and use free headline slots before asking for
    // a new composition. Never promote a rate or a raw unmatched column.
    private static void extendHeadline(ObjectNode screen, String source, ArrayNode additions, Map<String, String> names) {
        int needed = additions.size() - capacity("matrix");
        if (needed <= 0 || !(screen.path("rows").path(0) instanceof ArrayNode cards)
                || cards.size() < 3 || cards.size() + needed > 6) return;
        for (var card : cards) {
            if (!"card".equals(card.path("kind").asText()) || !card.path("filters").isEmpty()
                    || !source.equals(card.path("datasetId").asText(screen.path("datasetId").asText()))
                    || !"max".equals(card.path("aggregation").asText(screen.path("aggregation").asText()))) return;
        }
        var extra = new ArrayList<JsonNode>();
        for (var item : additions) {
            String title = names.get(item.path("v").asText());
            if (!item.hasNonNull("delta") || title == null || title.isBlank() || title.length() > 64) continue;
            extra.add(item);
            if (extra.size() == needed) break;
        }
        if (extra.size() != needed) return;
        for (var cell : extra) {
            cards.addObject().put("kind", "card").put("datasetId", source).put("aggregation", "max")
                    .put("title", names.get(cell.path("v").asText())).putArray("items").add(cell);
        }
        for (int i = additions.size() - 1; i >= 0; i--) {
            if (extra.contains(additions.get(i))) additions.remove(i);
        }
    }

    private static String explicitSource(JsonNode items) {
        String source = "";
        for (var item : items) {
            if (item.isNull()) continue;
            var main = item.isArray() ? item.path(0) : item;
            var alias = (main.isObject() ? main.path("v") : main).asText("");
            if (!alias.matches("D[0-9]+F[0-9]+")) return "";
            String dataset = alias.substring(0, alias.indexOf('F'));
            if (!source.isEmpty() && !source.equals(dataset)) return "";
            source = dataset;
        }
        return source;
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
        var compiler = new ScreenReportCompiler((ObjectNode) screen, (ArrayNode) data, aliases, open);
        compiler.read();
        if (page.path("queries").isEmpty() && !VisualizationIntentRouter.quoted(page.path("repeatQuote"), compiler.purpose)
                && !VisualizationIntentRouter.quoted(screen.path("repeatQuote"), compiler.purpose))
            ScreenMetricAllocation.compact(compiler.rows, compiler.charts);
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
            require(!band.has("charts"), "screen.rows 不接受 charts 列表。普通图表页只返回完整的顶层 charts 和 queries，"
                    + "去掉 screen，保留已有数据绑定和筛选。确需独立的富文本数据分区时，使用二维数组与 plot 引用，不重复嵌套 charts。");
            boolean cards = "card".equals(band.path(0).path("kind").asText());
            require(band.isArray() && !band.isEmpty() && band.size() <= (cards ? 6 : 3),
                    "仅修正分区结构，保留已确定的字段、计算、筛选与业务口径。不要为样式、原值或展示顺序新增问题。"
                            + "卡片最多六个同排，其余每行最多三个分区。多余的分区另起一行。"
                            + "若使用 mix 且作者要在环图下方放小卡和说明，应直接作为 mix 第四至第七项，不再独立成区。");
            var panels = new ArrayList<ScreenPanel>();
            for (var item : band) {
                String plot = claimPlot(item, graphs, panels.size());
                try {
                    panels.add(readPanel(item, cards, graphs, plot));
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
        plots.add(key);
        completed.add(readPanel(plot, false, graphs, key));
        rows.set(slot, List.copyOf(completed));
    }

    // The partial panel protocol preserves chart keys and references. When a
    // link itself is broken, asking for a partial repair cannot fix the page.
    private String claimPlot(JsonNode panel, Map<String, JsonNode> graphs, int column) {
        String kind = panel.path("kind").asText("");
        String plot = text(panel, "plot", 64);
        boolean linked = "mix".equals(kind) || "plot".equals(kind);
        boolean available = plot != null && graphs.containsKey(plot) && !plots.contains(plot);
        if (linked ? !available : plot != null) {
            throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + column + "] 的原生图表引用缺失、重复或不允许。"
                    + "请直接返回完整修正方案，不用 replacePanels。逐一核对 charts 与 screen.rows。"
                    + "每个原生图表 key 只能在一个 plot 或 mix 分区中引用一次，其余分区不带 plot。"
                    + "需要另一张图时，用目录中已选来源的实际字段创建独立图表并绑定新 key。保留其他分区、数据口径和筛选。");
        }
        if (linked) plots.add(plot);
        return plot;
    }

    private ScreenPanel readPanel(JsonNode item, boolean cards, Map<String, JsonNode> graphs, String plot) {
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
        if (plot != null) {
            String type = graphs.get(plot).path("type").asText();
            if ("plot".equals(kind)) {
                String title = text(item, "title", 64);
                if (title != null) ((ObjectNode) graphs.get(plot)).put("title", title);
                var items = item.path("items");
                require(!item.hasNonNull("items") || items.isArray() && items.isEmpty(),
                        "独立 plot 不接受附属指标，请移除 items。需要在环图旁展示指标时用 mix。");
            }
            if ("mix".equals(kind)) {
                require(Set.of("pie", "pie-donut").contains(type), "mix 的 plot 需要单维度环形图。");
                normalizeShareOrder(graphs.get(plot));
            }
            if ("pie-donut".equals(type) || "mix".equals(kind)) marks.put(plot, "donut");
            if ("bar-horizontal".equals(type) || "bar".equals(type) && item.hasNonNull("rank"))
                marks.put(plot, "horizontal");
        }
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

    // The ring legend in a mix is ordered by descending share. The only
    // unambiguous chart-level shorthand is desc on its sole measure.
    private static void normalizeShareOrder(JsonNode graph) {
        if (graph instanceof ObjectNode chart && "desc".equals(chart.path("sort").textValue())
                && chart.path("dimensions").size() == 1 && chart.path("metrics").size() == 1
                && chart.path("metrics").get(0) instanceof ObjectNode metric
                && "desc".equals(metric.path("sort").asText("desc"))
                && "none".equals(chart.path("dimensions").path(0).path("sort").asText("none"))) {
            chart.remove("sort");
            metric.put("sort", "desc");
        }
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

    static int capacity(String kind) {
        return switch (kind) {
            case "card" -> 1;
            case "feature" -> 6;
            case "mix" -> 7;
            default -> 8;
        };
    }

    private record Measure(String field, String aggregation) { }

    // Resolve optional repeated details before creating the axis. A ring legend
    // cannot lose a slice. Otherwise a measure stays with its own companions, or
    // with a measure that has no other companion. Ties retain reading order.
    private static Map<Measure, JsonNode> detailOwners(List<JsonNode> cells, String source, String agg, String kind) {
        var owners = new HashMap<Measure, JsonNode>();
        var reserved = new HashSet<Measure>();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            String aggregation = cell.path("aggregation").asText(agg);
            String main = alias(source, text(cell, "v", 32));
            String detail = text(cell, "detail", 32);
            if (cell.hasNonNull("delta") || detail != null) reserved.add(new Measure(main, aggregation));
            if (detail == null) continue;
            var key = new Measure(alias(source, detail), aggregation);
            if ("mix".equals(kind) && i < 3) reserved.add(key);
            owners.merge(key, cell, (prior, next) ->
                    prior.hasNonNull("delta") && !next.hasNonNull("delta") ? next : prior);
        }
        reserved.forEach(owners::remove);
        return owners;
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
        // A model may separate the small cards below the ring from its three
        // keyed slices. Merge only this exact shape, before any binding checks.
        if ("mix".equals(kind) && panel.hasNonNull("extra")) {
            var extra = panel.get("extra");
            require(items instanceof ArrayNode && items.size() == 3 && extra instanceof ArrayNode && extra.size() <= 4,
                    "请将环图三项和下方补充项依次写入一个 items 数组，共三至七项。");
            items = ((ArrayNode) items).deepCopy().addAll((ArrayNode) extra);
        }
        int max = capacity(kind);
        require(items.isArray() && !items.isEmpty() && items.size() <= MAX_FIELDS,
                kind + " 的 items 需要 1 至 " + max + " 项。");
        require(!"mix".equals(kind) || items.size() >= 3, "mix 需要至少三项。plot 绑定分类表，items 从包含逐项占比的宽表取字段，二者数据集可以不同。前三项 v 取各自占比，detail 取金额，delta 取增速。缺少占比字段才使用独立 plot。");
        var values = new ArrayList<ScreenValue>();
        var used = new HashMap<String, String>();
        var primary = new HashMap<String, String>();
        var cells = new ArrayList<JsonNode>();
        for (var raw : items) {
            // Some responses pad optional mix tiles with nulls or an empty caption slot.
            boolean optional = "mix".equals(kind) && cells.size() >= 3;
            if (optional && raw.isNull()) continue;
            var cell = expandValue(raw, panel);
            if (optional && !cell.hasNonNull("v") && !cell.hasNonNull("delta") && !cell.hasNonNull("detail")
                    && cell.properties().stream().allMatch(e -> e.getValue().isNull() || e.getKey().equals("label"))) {
                text(cell, "label", 36);
                continue;
            }
            String field = text(cell, "v", 32);
            require(field != null, "items 每项用 v 提供字段别名，不能直接返回数值。");
            cells.add(cell);
        }
        if ("card".equals(kind) && cells.size() == 2) combineCardFormat(cells, source, agg);
        var details = detailOwners(cells, source, agg, kind);
        for (var cell : cells) {
            var aggregation = cell.path("aggregation").asText(agg);
            String main = alias(source, text(cell, "v", 32));
            String delta = text(cell, "delta", 32);
            String extra = text(cell, "detail", 32);
            boolean optional = !"card".equals(kind) && (!"mix".equals(kind) || values.size() >= 3);
            if (optional && extra != null && (main.equals(alias(source, extra))
                    || details.get(new Measure(alias(source, extra), aggregation)) != cell)) extra = null;
            // Some lists repeat an already displayed total for each additional
            // fact. Keep the total once, then show the distinct secondary field
            // under its own source name and unit. Never guess at a comparison.
            boolean separate = ("ledger".equals(kind) || "matrix".equals(kind))
                    && aggregation.equals(primary.get(main)) && delta == null && extra != null;
            if (separate) {
                main = alias(source, extra);
                extra = null;
            }
            Integer digits = precision(cell.path("digits"));
            String code = text(cell, "code", 12);
            if (code == null && "card".equals(kind)) code = text(panel, "code", 12);
            String label = text(cell, "label", 36);
            // A secondary figure may reappear as a separate tile. Remove only
            // completely redundant bindings. Preserve the three ordered slices.
            if (optional && aggregation.equals(used.get(main))
                    && (delta == null || aggregation.equals(used.get(alias(source, delta))))
                    && (extra == null || aggregation.equals(used.get(alias(source, extra))))) continue;
            int index = metric(metrics, source, main, aggregation, used);
            // Only the original primary may carry a requested display unit.
            // Normal field, unit and scale validation runs on the resulting metric.
            if (!separate && cell.hasNonNull("unit")) {
                ObjectNode axis = (ObjectNode) metrics.get(index);
                axis.set("unit", cell.get("unit"));
                if (cell.hasNonNull("percentPoints")) axis.set("percentPoints", cell.get("percentPoints"));
            }
            primary.put(main, aggregation);
            Integer change = metric(metrics, source, delta, aggregation, used);
            Integer detail = metric(metrics, source, extra, aggregation, used);
            values.add(separate ? new ScreenValue(index, null, null, null, null, null)
                    : new ScreenValue(index, change, detail, label, code, digits));
        }
        require(values.size() <= max,
                kind + " 当前有 " + values.size() + " 项，items 需要 1 至 " + max + " 项。"
                        + "同一指标的总量和增速放进同一项。不同主题分开编排，调整多个分区时一起返回。");
        return List.copyOf(values);
    }

    // A single-value card sometimes arrives as a binding tuple followed
    // by its format object. Never combine two business bindings. Conflicts
    // still go through the usual duplicate check and proposal correction.
    private static void combineCardFormat(List<JsonNode> cells, String source, String aggregation) {
        for (int i = 0; i < 2; i++) {
            var format = cells.get(i);
            if (!format.hasNonNull("unit")
                    || format.properties().stream().anyMatch(entry -> !CARD_FORMAT.contains(entry.getKey()))) continue;
            var binding = cells.get(1 - i);
            if (!alias(source, text(format, "v", 32)).equals(alias(source, text(binding, "v", 32)))
                    || !aggregation.equals(binding.path("aggregation").asText(aggregation))) return;
            ObjectNode merged = binding.deepCopy();
            for (var entry : format.properties()) {
                String key = entry.getKey();
                if ("v".equals(key)) continue;
                if (binding.hasNonNull(key) && !binding.get(key).equals(entry.getValue())) return;
                merged.set(key, entry.getValue());
            }
            cells.clear();
            cells.add(merged);
            return;
        }
    }

    private static Integer precision(JsonNode number) {
        if (number.isMissingNode() || number.isNull()) return null;
        if (number.isTextual() && number.textValue().matches("[0-4]")) return Integer.valueOf(number.textValue());
        require(number.isIntegralNumber() && number.canConvertToInt() && number.intValue() >= 0 && number.intValue() <= 4,
                "digits 为 0 至 4 的小数位数。");
        return number.intValue();
    }

    private static final List<String> VALUE_KEYS = List.of("v", "delta", "detail", "label", "code", "digits");

    // Compact cells and explicit bindings follow exactly the same validation and authorization path.
    static JsonNode expandValue(JsonNode value, JsonNode panel) {
        if (value.isObject()) return value;
        var cell = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        if (value.isTextual()) return cell.put("v", value.textValue());
        require(value.isArray() && !value.isEmpty() && value.size() <= VALUE_KEYS.size(),
                "指标简写为 [主值,变化,补充,短标签,代码,小数位数]，缺项用 null。");
        // A precise metric object may occupy the first slot of a tuple.
        // Accept its separate caption, code or precision when unambiguous.
        // A second binding or conflicting caption still requires correction.
        if (value.get(0) instanceof ObjectNode metric) {
            var expanded = metric.deepCopy();
            for (int i = 1; i < value.size(); i++) {
                var entry = value.get(i);
                if (entry.isNull()) continue;
                var key = VALUE_KEYS.get(i);
                require(i >= 3 && (!metric.hasNonNull(key) || metric.path(key).equals(entry)),
                        "指标对象外只允许不冲突的短标签、代码和小数位数。变化量和补充字段均须写在对象内。");
                expanded.set(key, entry);
            }
            return expanded;
        }
        // A three-slot card may repeat its caption or code instead of a
        // third field. Only accept text already attested by the card itself.
        if (value.size() == 3 && "card".equals(panel.path("kind").asText()) && value.get(2).isTextual()) {
            String caption = value.get(2).textValue();
            if (caption.matches(".*\\p{L}.*") && !caption.matches("(?i)(?:D[0-9]+)?F[0-9]+")
                    && (caption.equals(panel.path("code").textValue()) || panel.path("title").asText("").contains(caption))) {
                cell.set("v", value.get(0));
                cell.set("delta", value.get(1));
                if (!caption.equals(panel.path("code").textValue())) cell.put("label", caption);
                return cell;
            }
        }
        // A label followed by a short code unambiguously identifies a missing
        // null before the label. An alias (including an unknown one) stays a
        // field and must pass the normal source and metric checks.
        boolean shortLabel = (value.size() == 4 || value.size() == 5 && value.get(4).isIntegralNumber())
                && value.get(2).isTextual() && value.get(2).textValue().matches(".*\\p{L}.*")
                && !value.get(2).textValue().matches("(?i)(?:D[0-9]+)?F[0-9]+")
                && value.get(3).asText("").matches("[A-Z][A-Z0-9_-]{0,11}");
        for (int i = 0; i < value.size(); i++) cell.set(VALUE_KEYS.get(shortLabel && i >= 2 ? i + 1 : i), value.get(i));
        return cell;
    }

    static String alias(String source, String field) {
        return field.matches("F[0-9]+") ? source + field : field;
    }

    private Integer metric(ArrayNode metrics, String source, String field, String agg, Map<String, String> used) {
        if (field == null) return null;
        String alias = alias(source, field);
        require(alias.startsWith(source + "F") && aliases.containsKey(alias),
                "分区内的 v、delta、detail 只能是同一数据集中的真实度量别名。");
        require(used.putIfAbsent(alias, agg) == null, "同一分区的度量只绑定一次，请核对 " + alias + "。");
        require(metrics.size() < MAX_FIELDS, "单个富文本分区最多绑定 " + MAX_FIELDS + " 个字段。");
        int index = metrics.size();
        metrics.addObject().put("fieldId", alias).put("aggregation", agg);
        return index;
    }

    Plan finish(Plan plan, List<Dataset> datasets) {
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
                period(plan, datasets), quoted("source", 64), List.copyOf(rows));
        String accent = text(spec, "accent", 7);
        if (accent != null && !accent.matches("#[a-fA-F0-9]{6}")) accent = null;
        String scene = feature == null ? "" : spec.path("scene").asText(feature.path("scene").asText(""));
        String pattern = Set.of("city", "landscape", "geometry", "flow").contains(scene) ? scene : "geometry";
        var display = new LinkedHashMap<>(marks);
        if (automatic) {
            for (var chart : plan.charts()) {
                if (categoryRanking(chart, datasets)) display.putIfAbsent(chart.key(), "horizontal");
            }
        }
        return plan.withDesign(new PageDesign(1, pattern, "balanced", 75, accent, null, Map.copyOf(display),
                null, null, Map.of(), feature != null ? new PageEffects("panorama", null, null, null, null) : null, report));
    }

    // Native vertical bars skip category labels under pressure. Let automatic
    // rankings use the label column, without changing the query or its order.
    private static boolean categoryRanking(Chart chart, List<Dataset> datasets) {
        if (!"bar".equals(chart.type()) || chart.dimensions().size() != 1 || chart.metrics().size() != 1
                || !"desc".equals(chart.metrics().getFirst().sort())) return false;
        var axis = chart.dimensions().getFirst();
        return axis.dateStyle() == null && datasets.stream().filter(d -> d.id().equals(chart.datasetId()))
                .flatMap(d -> d.fields().stream())
                .anyMatch(f -> f.id().equals(axis.fieldId()) && f.deType() == 0);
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

    // A version badge may use the single common year in the bound dataset
    // titles. Never create a filter, publication date or attribution from a name.
    private String period(Plan plan, List<Dataset> datasets) {
        String value = text(spec, "period", 12);
        // An empty free-generation response may still have a verifiable
        // common edition. In an authored request an explicit null opts out.
        if (value == null && spec.has("period") && !automatic) return null;
        if (value != null && purpose.contains(value)) return value;
        if (value != null && !EDITION.matcher(value).matches()) return null;
        var bound = new HashSet<String>();
        plan.charts().forEach(chart -> bound.add(chart.datasetId()));
        if (bound.size() < 2) return null;
        for (var dataset : datasets) {
            if (!bound.remove(dataset.id())) continue;
            var years = EDITION.matcher(Objects.toString(dataset.name(), ""));
            if (!years.find()) return null;
            if (value == null) value = years.group();
            if (!value.equals(years.group()) || years.find()) return null;
        }
        return bound.isEmpty() ? value : null;
    }

    private String quoted(String key, int limit) {
        String value = text(spec, key, limit);
        return value != null && purpose.contains(value) ? value : null;
    }

    static String text(JsonNode node, String field, int max) {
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
