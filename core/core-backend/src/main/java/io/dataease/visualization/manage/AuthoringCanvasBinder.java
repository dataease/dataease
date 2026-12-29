package io.dataease.visualization.manage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Query;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.api.visualization.request.VisualizationDraftRequest.Canvas;
import io.dataease.chart.manage.ChartViewQueryManage;
import io.dataease.commons.constants.DataVisualizationConstants;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.utils.IDUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Materializes a confirmed authoring plan using native view defaults and current authorized field metadata. */
@Component
public class AuthoringCanvasBinder {
    private static final String QUERY = "__query_container";
    private static final String HEADER = "__page_header";
    static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };
    private final ObjectMapper mapper;
    private final ChartViewQueryManage charts;
    private final ObjectNode defaults;
    private final JsonNode patterns;
    private final Map<String, ObjectNode> appearances = new HashMap<>();

    public AuthoringCanvasBinder(ObjectMapper mapper, ChartViewQueryManage charts) throws IOException {
        this.mapper = mapper;
        this.charts = charts;
        try (var input = new ClassPathResource("ai/visualization-native-defaults.json").getInputStream()) {
            defaults = (ObjectNode) mapper.readTree(input);
        }
        try (var input = new ClassPathResource("ai/visualization-creation-styles.json").getInputStream()) {
            var source = mapper.readTree(input);
            patterns = source.required("patterns");
            source.path("palettes").fields().forEachRemaining(palette -> {
                ObjectNode sheet = source.required("style").deepCopy();
                expandColors(sheet, palette.getValue());
                appearances.put(palette.getKey(), sheet);
            });
        }
    }

    // Expand the same bundled native fragments used in creationAppearance.ts, never submitted styles.
    private static void expandColors(ObjectNode part, JsonNode palette) {
        part.fields().forEachRemaining(entry -> {
            var value = entry.getValue();
            if (value instanceof ObjectNode child) expandColors(child, palette);
            else if (value.isTextual() && value.textValue().startsWith("$")) {
                entry.setValue(palette.required(value.textValue().substring(1)));
            }
        });
    }

    private static void applyAppearance(ObjectNode visual, ObjectNode sheet, Chart chart, boolean screen) {
        merge(visual, sheet.path("chart"));
        merge(visual, sheet.path("detail".equals(chart.type()) ? "table" : chart.type()));
        if (screen) {
            merge(visual, sheet.path("screenChart"));
            if ("indicator".equals(chart.type())) merge(visual, sheet.path("screenIndicator"));
            else if (chart.slot() != null && Boolean.TRUE.equals(chart.slot().focus())) {
                merge(visual, sheet.path("primaryChart"));
                if ("line".equals(chart.type())) merge(visual, sheet.path("primaryLine"));
            }
        }
        for (String axis : List.of("xAxis", "yAxis", "yAxisExt")) {
            merge(visual.withObject("/customStyle/" + axis), sheet.path("axis"));
            if (screen) merge(visual.withObject("/customStyle/" + axis), sheet.path("screenAxis"));
        }
        if (Set.of("line", "bar").contains(chart.type()) && chart.dimensions().size() == 1 && chart.metrics().size() == 1) {
            merge(visual, sheet.path("singleSeries"));
        }
    }

    // Rebuild from trusted fragments and the applicable receipt, never from client decoration properties.
    private static ObjectNode pageHeader(Plan plan, ObjectNode sheet, JsonNode templates, boolean dark, long id) {
        var design = plan.design();
        var header = ((ObjectNode) templates.path("UserView")).deepCopy();
        header.remove(List.of("render", "isPlugin", "innerType"));
        merge(header, sheet.path("header"));
        header.put("id", Long.toString(id)).put("name", plan.name()).put("label", plan.name());
        header.putObject("propValue").put("pattern", design.pattern()).put("title", plan.name())
                .put("caption", Objects.toString(design.caption(), "")).put("intensity", design.intensity())
                .put("night", dark).put("titleSize", 100);
        if (design.effects() != null) {
            var effects = design.effects();
            header.withObject("/propValue").put("block", effects.block()).put("icon", effects.icon()).put("motion", effects.motion());
        }
        if (design.accent() != null) header.withObject("/style").put("color0", design.accent());
        if (design.asset() != null) {
            header.withObject("/commonBackground").put("backgroundImageEnable", true)
                    .put("backgroundType", "outerImage").put("outerImage", design.asset().reference());
            if (design.asset().reference().startsWith("/static-resource/ai-art-banner-")
                    || design.asset().reference().startsWith("/static-resource/ai-art-panorama-")
                    || design.asset().materialName().matches(".* · AI-[a-z]+-B[DL]-[a-f0-9]{8}"))
                header.withObject("/commonBackground").putObject("illustration")
                        .put("treatment", "banner").put("reference", design.asset().reference());
        }
        return header;
    }

    private static void cardArt(PageDesign design, Chart chart, ObjectNode sheet, ObjectNode background) {
        var picture = design.cardImages().get(chart.key());
        if (picture == null) return;
        merge(background, sheet.path("cardArt"));
        background.put("outerImage", picture.reference());
    }

    public DataVisualizationBaseRequest bind(Plan plan, Canvas canvas, Map<String, String> componentIds) {
        check(plan.name().equals(canvas.name()) && Set.of("dashboard", "dataV").contains(canvas.busiFlag()));
        var ids = new LinkedHashMap<String, Long>();
        var chartByKey = new LinkedHashMap<String, Chart>();
        for (var chart : plan.charts()) {
            check(chartByKey.put(chart.key(), chart) == null);
            allocate(ids, chart.key(), componentIds);
        }
        if (!plan.queries().isEmpty()) allocate(ids, QUERY, componentIds);
        var design = plan.design();
        boolean decorated = design != null && design.version() == 1 && patterns.has(design.pattern());
        boolean header = decorated && componentIds.containsKey(HEADER);
        if (header) allocate(ids, HEADER, componentIds);
        for (var query : plan.queries()) allocate(ids, query.key(), componentIds);
        check(ids.keySet().equals(componentIds.keySet()) && new HashSet<>(componentIds.values()).size() == ids.size());
        var expectedViews = new HashSet<Long>();
        var byClientId = new HashMap<String, String>();
        componentIds.forEach((key, value) -> byClientId.put(value, key));
        var fields = new HashMap<String, Map<String, ChartViewFieldDTO>>();
        Function<String, Map<String, ChartViewFieldDTO>> dataset = id -> fields.computeIfAbsent(id, this::fields);
        var components = mapper.createArrayNode();
        var views = new LinkedHashMap<Long, ChartViewDTO>();
        var parsed = json(canvas.componentData());
        var style = variant("canvases", canvas.busiFlag());
        var submittedStyle = json(canvas.canvasStyleData());
        check(submittedStyle.path("dvType").asText().equals(canvas.busiFlag())
                && submittedStyle.path("width").asInt() == style.path("width").asInt()
                && submittedStyle.path("height").asInt() == style.path("height").asInt());
        style.put("dvType", canvas.busiFlag());
        boolean dark = "dark".equals(plan.theme()) || "keep".equals(plan.theme()) && "dataV".equals(canvas.busiFlag());
        String palette = dark ? "dark" : "teal".equals(plan.theme()) ? "teal" : "business";
        if (design != null && design.version() == 1 && patterns.has(design.paletteKey())
                && (!"teal".equals(plan.theme()) || "landscape".equals(design.paletteKey()))) {
            palette = patterns.required(design.paletteKey()).required(dark ? "dark" : "light").textValue();
        }
        var sheet = appearances.get(palette);
        String variant = dark ? "dataV" : "dashboard";
        var base = variant("canvases", variant);
        style.set("themeId", base.get("themeId"));
        style.withObject("/dashboard").put("themeColor", dark ? "dark" : "light");
        style.set("component", base.get("component"));
        merge(style, sheet.path("canvas"));
        if (design != null && design.effects() != null && design.effects().backdrop() != null)
            style.put("backgroundImageEnable", true).put("background", design.effects().backdrop().reference());
        var templates = variant("components", variant);
        var occupied = new LinkedHashMap<String, Rect>();
        var backgrounds = new HashMap<String, ObjectNode>();
        int count = plan.charts().size() + (plan.queries().isEmpty() ? 0 : 1);
        check(parsed.isArray() && parsed.size() == count + (header ? 1 : 0) && canvas.canvasViewInfo().size() == count);
        for (JsonNode item : parsed) {
            String old = item.path("id").asText(), key = byClientId.get(old);
            check(key != null && "canvas-main".equals(item.path("canvasId").asText()));
            long oldId = positiveId(old), newId = ids.get(key);
            if (HEADER.equals(key)) {
                check(header && occupied.isEmpty() && "DeDecoration".equals(item.path("component").asText())
                        && "DePageHeader".equals(item.path("innerType").asText()));
                var banner = pageHeader(plan, sheet, templates, dark, newId);
                occupied.put(key, geometry(canvas.busiFlag(), style, banner, item));
                components.add(banner);
                continue;
            }
            var input = canvas.canvasViewInfo().get(oldId);
            check(expectedViews.add(oldId) && input != null && Objects.equals(input.getId(), oldId));
            boolean query = QUERY.equals(key);
            String kind = query ? "VQuery" : "UserView";
            check(kind.equals(item.path("component").asText()));
            ObjectNode component = ((ObjectNode) templates.path(kind)).deepCopy();
            component.put("id", Long.toString(newId));
            component.put("canvasId", "canvas-main");
            ObjectNode background = style.at("/component/chartCommonStyle").deepCopy();
            backgrounds.put(key, background);
            component.set("commonBackground", background);
            var rect = geometry(canvas.busiFlag(), style, component, item);
            var spec = chartByKey.get(key);
            var overlay = spec == null || spec.slot() == null ? null : spec.slot().overlay();
            if (overlay != null) {
                check("dataV".equals(canvas.busiFlag()) && "indicator".equals(spec.type()));
                var host = occupied.get(overlay.host());
                check(host != null && rect.equals(host.inset(overlay.corner())));
                merge(background, sheet.path("insetCard"));
                String edge = overlay.corner().startsWith("top") ? "top" : "bottom";
                backgrounds.get(overlay.host()).putObject("innerPadding").put("mode", "per_edge")
                        .put("top", 12).put("bottom", 12).put("left", 12).put("right", 12).put(edge, 100);
            }
            occupied.forEach((other, prior) -> check(!rect.overlaps(prior)
                    || overlay != null && overlay.host().equals(other)));
            occupied.put(key, rect);
            ChartViewDTO view;
            if (query) {
                check("VQuery".equals(input.getType()) && "VQuery".equals(item.path("innerType").asText())
                        && input.getTableId() == null);
                view = NativeAuthoringChart.base(newId, "VQuery", "VQuery");
                NativeAuthoringChart.emptyBindings(input, true);
                component.put("name", "Query").put("label", "Query");
                var conditions = component.putArray("propValue");
                var incoming = item.path("propValue");
                check(incoming.isArray() && incoming.size() == plan.queries().size());
                for (int i = 0; i < plan.queries().size(); i++) {
                    var q = plan.queries().get(i);
                    conditions.add(condition(q, incoming.get(i), componentIds, ids, chartByKey, dataset.apply(q.datasetId())));
                }
                var visual = defaults.withObject("/base").deepCopy();
                var queryStyle = ((ObjectNode) templates.path("queryStyle")).deepCopy();
                var controls = queryStyle.withObject("/component");
                merge(controls, sheet.at("/canvas/component/filterStyle"));
                merge(controls, sheet.path("query"));
                visual.set("customStyle", queryStyle);
                applyVisual(view, visual);
            } else {
                var chart = chartByKey.get(key);
                check(chart != null);
                String mark = design == null ? null : design.marks().get(key);
                var nativeType = NativeAuthoringChart.type(chart, mark);
                check(nativeType.equals(item.path("innerType").asText()) && NativeAuthoringChart.render(nativeType).equals(item.path("render").asText()));
                component.put("state", "ready").put("innerType", nativeType).put("name", chart.title()).put("label", chart.title())
                        .put("icon", nativeType).put("render", NativeAuthoringChart.render(nativeType)).put("isPlugin", false);
                component.putObject("propValue").put("textValue", "").putArray("urlList");
                view = NativeAuthoringChart.bind(chart, input, newId, dataset.apply(chart.datasetId()), mark);
                var visual = defaults.withObject("/base").deepCopy();
                if (dark) merge(visual, defaults.path("screenBase"));
                // Both native tables share visual defaults. The raw table keeps its
                // own type and column-only bindings above, including repeated rows.
                String visualType = switch (nativeType) {
                    case "table-info" -> "table-normal";
                    case "pie-donut" -> "pie";
                    case "bar-horizontal" -> "bar";
                    default -> nativeType;
                };
                merge(visual, defaults.path(dark ? "screenTypes" : "types").path(visualType));
                boolean screen = "dataV".equals(canvas.busiFlag());
                if (screen && !"indicator".equals(chart.type()) && chart.slot() != null && Boolean.TRUE.equals(chart.slot().focus()))
                    merge(background, sheet.path("primaryCard"));
                applyAppearance(visual, sheet, chart, screen);
                if (decorated && "line".equals(chart.type())) merge(visual.withObject("/customStyle/xAxis"), sheet.path("trendAxis"));
                if ("pie-donut".equals(nativeType)) merge(visual, sheet.path("donut"));
                if ("bar-horizontal".equals(nativeType)) merge(visual, sheet.path("horizontal"));
                if (screen && plan.fontSize() == null) {
                    if ("indicator".equals(chart.type())) {
                        var metric = visual.withObject("/customAttr/indicator");
                        int maxSize = (int) Math.round(rect.h() / 3);
                        if (maxSize > 0 && metric.path("fontSize").asInt() > maxSize) {
                            metric.put("fontSize", maxSize);
                            background.withObject("/innerPadding").put("mode", "uniform").put("top", 8);
                        }
                    } else if (rect.w() < 320) {
                        merge(visual, sheet.path("narrowChart"));
                        if ("pie-donut".equals(nativeType) && rect.w() < 260) merge(visual, sheet.path("narrowDonut"));
                        for (String axis : List.of("xAxis", "yAxis", "yAxisExt"))
                            if (visual.at("/customStyle/" + axis).isObject())
                                merge(visual.withObject("/customStyle/" + axis), sheet.path("narrowAxis"));
                    }
                }
                if (overlay == null && design != null && design.version() == 1) {
                    var metrics = design.effects() == null ? "standard" : design.effects().metrics();
                    if (!"indicator".equals(chart.type()) || !"clean".equals(metrics)) cardArt(design, chart, sheet, background);
                    if ("indicator".equals(chart.type()) && "soft".equals(metrics)) merge(background, sheet.path("softMetric"));
                }
                if (overlay != null) merge(visual, sheet.path("insetChart"));
                NativeAuthoringChart.style(mapper, view, visual, plan.fontSize());
                applyVisual(view, visual);
            }
            components.add(component);
            views.put(newId, view);
        }
        check(expectedViews.equals(canvas.canvasViewInfo().keySet()));
        var result = new DataVisualizationBaseRequest();
        result.setName(plan.name());
        result.setPid(canvas.pid());
        result.setType(canvas.busiFlag());
        result.setBusiFlag(canvas.busiFlag());
        result.setNodeType(DataVisualizationConstants.NODE_TYPE.LEAF);
        result.setStatus(0);
        result.setComponentData(components.toString());
        result.setCanvasStyleData(style.toString());
        result.setCanvasViewInfo(views);
        return result;
    }

    private ObjectNode condition(Query q, JsonNode input, Map<String, String> old, Map<String, Long> ids,
                                 Map<String, Chart> chartByKey, Map<String, ChartViewFieldDTO> fields) {
        var field = fields.get(q.fieldId());
        check(field != null && old.get(q.key()).equals(input.path("id").asText())
                && q.datasetId().equals(input.at("/dataset/id").asText()) && q.fieldId().equals(input.at("/field/id").asText())
                && q.fieldId().equals(input.path("displayId").asText()) && q.title().equals(input.path("name").asText()));
        boolean multiple = Set.of("multiple", "date-range").contains(q.control());
        String display = switch (q.control()) {
            case "single", "multiple" -> Set.of(2, 3, 4).contains(field.getDeType()) ? "2" : "0";
            case "text" -> "8";
            case "date-range" -> "7";
            default -> throw invalid();
        };
        check(display.equals(input.path("displayType").asText()) && multiple == input.path("multiple").asBoolean()
                && !q.targets().isEmpty() && q.targets().size() == new HashSet<>(q.targets()).size());
        var targets = q.targets().stream().map(old::get).toList();
        var dest = input.path("checkedFieldsMap");
        check(mapper.valueToTree(targets).equals(input.path("checkedFields")) && dest.isObject() && dest.size() == targets.size());
        var out = ((ObjectNode) defaults.path("condition")).deepCopy();
        out.put("id", ids.get(q.key()).toString()).put("showError", false).put("name", q.title()).put("displayId", q.fieldId())
                .put("multiple", multiple).put("displayType", display).put("timeGranularityMultiple", "daterange");
        out.put("arbitraryTime", Instant.now().toString()).put("arbitraryTimeRange", Instant.now().toString());
        out.putObject("field").put("id", q.fieldId()).put("type", field.getType()).put("name", field.getName()).put("deType", field.getDeType());
        out.putObject("dataset").put("id", q.datasetId()).put("name", "").putArray("fields");
        var checked = out.putArray("checkedFields");
        var mapping = out.putObject("checkedFieldsMap");
        for (String target : q.targets()) {
            var chart = chartByKey.get(target);
            check(chart != null && q.datasetId().equals(chart.datasetId()) && q.fieldId().equals(dest.path(old.get(target)).asText()));
            String id = ids.get(target).toString();
            checked.add(id);
            mapping.put(id, q.fieldId());
        }
        var values = q.defaults() == null ? List.<String>of() : q.defaults();
        check(input.path("defaultValueCheck").asBoolean() == !values.isEmpty());
        out.put("defaultValueCheck", !values.isEmpty());
        if (multiple) {
            var array = mapper.createArrayNode();
            for (String value : values) {
                if ("date-range".equals(q.control()) && value.matches("[0-9]{13}")) array.add(Long.parseLong(value));
                else array.add(value);
            }
            if ("date-range".equals(q.control()) && !values.isEmpty() && values.stream().allMatch(v -> v.matches("[0-9]{4}-[0-9]{2}"))) {
                out.put("timeGranularityMultiple", "monthrange");
            }
            check(array.equals(input.path("defaultValue")));
            out.set("defaultValue", array);
        } else if (!values.isEmpty()) {
            check(values.size() == 1 && values.getFirst().equals(input.path("defaultValue").asText()));
            out.put("defaultValue", values.getFirst());
        } else {
            check(!input.hasNonNull("defaultValue"));
        }
        if ("text".equals(q.control())) {
            out.put("conditionType", 0).put("defaultConditionValueOperatorF", "like")
                    .put("conditionValueOperatorF", "like").put("defaultConditionValueF", values.isEmpty() ? "" : values.getFirst());
        }
        return out;
    }

    private void applyVisual(ChartViewDTO view, ObjectNode visual) {
        view.setCustomAttr(mapper.convertValue(visual.get("customAttr"), MAP));
        view.setCustomStyle(mapper.convertValue(visual.get("customStyle"), MAP));
        view.setSenior(mapper.convertValue(visual.get("senior"), MAP));
    }

    private Map<String, ChartViewFieldDTO> fields(String id) {
        return charts.listByDQ(positiveId(id), null, null).values().stream().flatMap(List::stream)
                .filter(f -> f.getId() != null && !Boolean.TRUE.equals(f.getDesensitized()) && f.getDeType() != null && f.getDeType() != 6)
                .collect(Collectors.toMap(f -> f.getId().toString(), Function.identity(), (a, b) -> a));
    }

    private record Rect(double x, double y, double w, double h) {
        // The foreground tile is drawn after its approved host. No other intersection is authorized.
        Rect inset(String corner) {
            double width = Math.max(240, Math.min(380, Math.round(w * 0.25)));
            double height = 88;
            check(width + 24 <= w && h >= 360);
            return new Rect(x + (corner.endsWith("Right") ? w - width - 12 : 12),
                    y + (corner.startsWith("bottom") ? h - height - 6 : 6), width, height);
        }

        boolean overlaps(Rect b) {
            return x < b.x + b.w && x + w > b.x && y < b.y + b.h && y + h > b.y;
        }
    }

    private static Rect geometry(String type, JsonNode style, ObjectNode component, JsonNode raw) {
        int width = style.path("width").asInt(), height = style.path("height").asInt();
        var s = (ObjectNode) component.path("style");
        if ("dashboard".equals(type)) {
            int cols = 18 * style.at("/dashboard/matrixBase").asInt();
            int x = grid(raw, "x"), y = grid(raw, "y"), w = grid(raw, "sizeX"), h = grid(raw, "sizeY");
            check(x + w <= cols + 1 && y + h <= 10000);
            component.put("x", x).put("y", y).put("sizeX", w).put("sizeY", h);
            double unit = (double) width / cols, rowHeight = (double) height / (cols / 2);
            s.put("left", (x - 1) * unit).put("top", (y - 1) * rowHeight).put("width", w * unit).put("height", h * rowHeight);
            return new Rect(x, y, w, h);
        }
        var position = raw.path("style");
        for (var k : List.of("left", "top", "width", "height")) check(position.path(k).isNumber());
        var r = new Rect(position.path("left").asDouble(), position.path("top").asDouble(),
                position.path("width").asDouble(), position.path("height").asDouble());
        check(r.x >= 0 && r.y >= 0 && r.w > 0 && r.h > 0 && r.x + r.w <= width && r.y + r.h <= height);
        s.put("left", r.x).put("top", r.y).put("width", r.w).put("height", r.h);
        return r;
    }

    private static int grid(JsonNode parent, String key) {
        var n = parent.path(key);
        check(n.isIntegralNumber() && n.canConvertToInt() && n.asInt() > 0 && n.asInt() <= 10000);
        return n.asInt();
    }

    private ObjectNode variant(String section, String target) {
        var data = defaults.path(section);
        var base = ((ObjectNode) data.path("dashboard")).deepCopy();
        return "dataV".equals(target) ? merge(base, data.path("dataV")) : base;
    }

    private static ObjectNode merge(ObjectNode base, JsonNode delta) {
        delta.fields().forEachRemaining(entry -> {
            var old = base.get(entry.getKey());
            if (old instanceof ObjectNode object && entry.getValue().isObject()) merge(object, entry.getValue());
            else base.set(entry.getKey(), entry.getValue().deepCopy());
        });
        return base;
    }

    private JsonNode json(String text) {
        try {
            return mapper.readTree(text);
        } catch (JsonProcessingException e) {
            throw invalid();
        }
    }

    private static void allocate(Map<String, Long> ids, String key, Map<String, String> input) {
        check(key != null && input.containsKey(key) && !ids.containsKey(key));
        positiveId(input.get(key));
        ids.put(key, IDUtils.snowID());
    }

    static long positiveId(String s) {
        check(s != null && s.matches("[1-9][0-9]{0,18}"));
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            throw invalid();
        }
    }

    static void check(boolean valid) {
        if (!valid) throw invalid();
    }

    static DEException invalid() {
        return DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
    }
}
