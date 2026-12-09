package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.dataset.manage.DatasetGroupManage;
import io.dataease.dataset.manage.PermissionManage;
import io.dataease.extensions.view.dto.*;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.visualization.server.DataVisualizationServer;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;
import static io.dataease.ai.scene.visualization.VisualizationReadQuery.list;

@Component
public class AiVisualizationReadScene implements AiConversationScene {
    private static final String INSTRUCTIONS = AiPromptResources.read("visualization-read.md");
    private final ObjectProvider<DataVisualizationServer> canvases;
    private final VisualizationCatalog catalog;
    private final ChartViewManege views;
    private final ChartDataManage queries;
    private final DatasetGroupManage datasets;
    private final PermissionManage permissions;
    private final ObjectMapper json;
    private final java.util.concurrent.Semaphore pendingQueries = new java.util.concurrent.Semaphore(4);

    public AiVisualizationReadScene(ObjectProvider<DataVisualizationServer> canvases, VisualizationCatalog catalog,
                                   ChartViewManege views, ChartDataManage queries, DatasetGroupManage datasets,
                                   PermissionManage permissions, ObjectMapper json) {
        this.canvases = canvases;
        this.catalog = catalog;
        this.views = views;
        this.queries = queries;
        this.datasets = datasets;
        this.permissions = permissions;
        this.json = json;
    }

    private record Scope(VisualizationCatalog.Snapshot columns, String rowPolicy) { }
    private record State(String type, String resourceVersion, Map<String, Scope> scopes, String evidence, int skipped) implements SceneState { }
    @Override public String code() { return "visualization-read"; }
    @Override public SharedPrompt sharedPrompt() { return SharedPrompt.VISUALIZATION; }
    @Override public List<Resource> resources() { return List.of(); }
    @Override public boolean structuredAnswer() { return true; }
    @Override public Context resolve(String resourceId, String input) { throw AiErrors.error("invalid"); }

    @Override public Context resolve(AiConversationDtos.Open request) {
        if (!pendingQueries.tryAcquire()) throw AiErrors.error("concurrency");
        try { return resolveRead(request); }
        finally { pendingQueries.release(); }
    }

    private Context resolveRead(AiConversationDtos.Open request) {
        var read = request.interpretation();
        check(read != null && request.visualization() == null && request.calcField() == null && request.preview() == null
                && request.systemVariableNames() == null && request.isCross() == null && Objects.toString(request.sql(), "").isBlank());
        var selected = items(read.charts(), 4);
        unique(selected, ReadChart::viewId);
        var page = published(request.resourceId(), read.canvasType());
        var visible = new HashSet<String>();
        collectVisible(io.dataease.utils.JsonUtil.parseObject(page.getComponentData(), JsonNode.class), visible);
        var scopes = new LinkedHashMap<String, Scope>();
        var evidence = new ArrayList<Map<String, Object>>();
        for (var item : selected) {
            if (!visible.contains(item.viewId())) continue;
            var view = views.getDetails(VisualizationCatalog.id(item.viewId()), "core");
            if (view == null || !Objects.equals(view.getSceneId(), page.getId()) || view.getTableId() == null
                    || !VisualizationReadQuery.TYPES.contains(Objects.toString(view.getType(), ""))) continue;
            try {
                String dataset = view.getTableId().toString();
                var scope = scopes.containsKey(dataset) ? scopes.get(dataset) : scope(dataset);
                if (!list(datasets.getSqlParams(List.of(view.getTableId()))).isEmpty() || !list(view.getCalParams()).isEmpty()) continue;
                var fields = scope.columns().datasets().getFirst().fields().stream()
                        .collect(Collectors.toMap(Field::id, java.util.function.Function.identity()));
                view.setChartExtRequest(VisualizationReadQuery.apply(view, item.chartExtRequest(), fields));
                var result = evidence(view, queries.calcData(view));
                if (result != null) {
                    evidence.add(result);
                    scopes.put(dataset, scope);
                }
            } catch (Exception unavailable) {
                // Each chart is independent. A denied binding, unsafe mode or failed native query supplies no evidence.
            }
        }
        if (evidence.isEmpty()) throw AiErrors.error("visualization_no_results");
        String revision = version(page);
        String envelope = serialize(Map.of("charts", evidence, "skipped", selected.size() - evidence.size()));
        var state = new State(read.canvasType(), revision, Map.copyOf(scopes), envelope, selected.size() - evidence.size());
        return new Context(request.resourceId(), page.getName(), hash(revision + serialize(scopes)), INSTRUCTIONS, null, false, null, state);
    }

    private DataVisualizationInfo published(String id, String type) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes http) {
            for (String header : List.of("X-EMBEDDED-TOKEN", "X-DE-LINK-TOKEN", "X-DE-ASK-TOKEN"))
                if (http.getRequest().getHeader(header) != null) throw AiErrors.error("forbidden");
        }
        var page = canvases.getObject().requirePublishedVisualizationRead(VisualizationCatalog.id(id));
        if (!Set.of("dashboard", "dataV").contains(Objects.toString(type, "")) || !type.equals(page.getType()))
            throw AiErrors.error("forbidden");
        return page;
    }

    private static void collectVisible(JsonNode nodes, Set<String> ids) {
        if (nodes == null || !nodes.isArray()) return;
        for (var node : nodes) {
            if (!node.path("isShow").asBoolean(true)) continue;
            switch (node.path("component").asText()) {
                case "UserView" -> {
                    if (!"prepare".equals(node.path("state").asText())) ids.add(node.path("id").asText());
                }
                case "Group" -> collectVisible(node.path("propValue"), ids);
                case "DeTabs" -> {
                    for (var tab : node.path("propValue")) {
                        if (!tab.path("hidden").asBoolean(false)) collectVisible(tab.path("componentData"), ids);
                    }
                }
                default -> { }
            }
        }
    }

    private Scope scope(String dataset) {
        var columns = catalog.read(List.of(dataset));
        var rowPolicy = permissions.getRowPermissionsTree(VisualizationCatalog.id(dataset), V3UserUtil.getUid());
        return new Scope(columns, hash(serialize(rowPolicy)));
    }
    private static String version(DataVisualizationInfo page) {
        return page.getId() + "/" + page.getPid() + "/" + page.getContentId() + "/" + page.getUpdateTime();
    }
    private String serialize(Object value) {
        try { return json.writeValueAsString(value); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw AiErrors.error("invalid"); }
    }
    private static String hash(String value) { return AiPromptFingerprint.of(new Prompt(value)); }

    @Override public void authorize(Context context) {
        var state = (State) context.sceneState();
        if (!version(published(context.resourceId(), state.type())).equals(state.resourceVersion())) throw AiErrors.error("scope_changed");
        for (var entry : state.scopes().entrySet()) if (!entry.getValue().equals(scope(entry.getKey()))) throw AiErrors.error("scope_changed");
    }
    @Override public String question(Context context, String text) {
        return "{\"verifiedNativeResults\":" + ((State) context.sceneState()).evidence() + ",\"request\":" + serialize(text) + "}";
    }

    /** Project only numeric aggregate measures. Native rows, member identifiers, SQL and filter literals never leave DataEase. */
    private Map<String, Object> evidence(ChartViewDTO view, ChartViewDTO calculated) {
        if (calculated == null || calculated.getData() == null) return null;
        var data = calculated.getData();
        var measures = new ArrayList<Map<String, Object>>();
        if ("indicator".equals(view.getType())) {
            JsonNode series = json.valueToTree(data.get("series"));
            for (int i = 0; i < Math.min(series.size(), list(view.getYAxis()).size()); i++) {
                var value = series.path(i).path("data").path(0);
                if (value.isNumber()) {
                    var axis = view.getYAxis().get(i);
                    var measure = metric(axis);
                    measure.put("value", displayNumber(axis, value.decimalValue()));
                    measures.add(measure);
                }
            }
        } else {
            var dimension = list(view.getXAxis()).size() == 1 && list(view.getXAxisExt()).isEmpty()
                    ? view.getXAxis().getFirst() : null;
            if (VisualizationReadQuery.mixed(view.getType())) {
                for (String side : List.of("left", "right")) {
                    if (!(data.get(side) instanceof Map<?, ?> sideData)) continue;
                    var axes = "left".equals(side) ? view.getYAxis() : view.getYAxisExt();
                    JsonNode series = json.valueToTree(sideData.get("data"));
                    for (var item : series) {
                        summarizeGroups(measures, list(axes), dimension, item.path("data"), side);
                    }
                }
            } else {
                summarizeGroups(measures, list(view.getYAxis()), dimension, json.valueToTree(data.get("data")), null);
            }
        }
        if (measures.isEmpty()) return null;
        var ext = view.getChartExtRequest();
        boolean interactive = !ext.getFilter().isEmpty() || !ext.getLinkageFilters().isEmpty();
        boolean saved = view.getCustomFilter() != null && !list(view.getCustomFilter().getItems()).isEmpty();
        return Map.of("chart", clip(view.getTitle()), "type", view.getType(), "metrics", measures,
                "dashboardFiltersApplied", interactive, "savedChartFiltersApplied", saved,
                "drilled", !list(ext.getDrill()).isEmpty(), "groupLimit", VisualizationReadQuery.MAX_GROUPS);
    }

    private static void summarizeGroups(List<Map<String, Object>> measures, List<ChartViewFieldDTO> axes,
                                        ChartViewFieldDTO dimension, JsonNode points, String side) {
        var numeric = new LinkedHashMap<String, List<BigDecimal>>();
        var timeline = new HashMap<String, SortedMap<String, BigDecimal>>();
        var ambiguous = new HashSet<String>();
        var permitted = axes.stream().map(ChartViewFieldDTO::getId).map(String::valueOf).collect(Collectors.toSet());
        for (var point : points) {
            String field = point.path("quotaList").path(0).path("id").asText();
            if (permitted.contains(field) && point.path("value").isNumber()) {
                var vals = numeric.computeIfAbsent(field, unused -> new ArrayList<>());
                if (vals.size() < VisualizationReadQuery.MAX_GROUPS) {
                    var value = point.path("value").decimalValue();
                    vals.add(value);
                    var period = timeBucket(dimension, point.path("dimensionList"));
                    if (period == null || timeline.computeIfAbsent(field, ignored -> new TreeMap<>()).put(period, value) != null)
                        ambiguous.add(field);
                }
            }
        }
        for (var y : axes) {
            var vals = numeric.get(String.valueOf(y.getId()));
            if (vals != null && !vals.isEmpty()) {
                var measure = metric(y);
                measure.put("observedGroups", vals.size());
                measure.put("minimum", displayNumber(y, Collections.min(vals)));
                measure.put("maximum", displayNumber(y, Collections.max(vals)));
                var periods = timeline.get(String.valueOf(y.getId()));
                if (periods != null && periods.size() >= 2 && !ambiguous.contains(String.valueOf(y.getId()))) {
                    String first = periods.firstKey(), last = periods.lastKey();
                    measure.put("earliestObservedPeriod", Map.of("period", first, "value", displayNumber(y, periods.get(first))));
                    measure.put("latestObservedPeriod", Map.of("period", last, "value", displayNumber(y, periods.get(last))));
                    measure.put("changeBetweenObservedEndpoints", displayNumber(y, periods.get(last).subtract(periods.get(first))));
                }
                if (side != null) measure.put("axis", side);
                measures.add(measure);
            }
        }
    }

    /** Only an actual native date dimension at a coarse visible grain can label a model observation. */
    static String timeBucket(ChartViewFieldDTO axis, JsonNode dimensions) {
        if (axis == null || !Objects.equals(axis.getDeType(), 1) || dimensions.size() != 1
                || !String.valueOf(axis.getId()).equals(dimensions.path(0).path("id").asText())) return null;
        String label = dimensions.path(0).path("value").asText("");
        if (label.length() > 16) return null;
        String pattern = switch (Objects.toString(axis.getDateStyle(), "")) {
            case "y" -> "[0-9]{4}";
            case "y_M" -> "[0-9]{4}-(0[1-9]|1[0-2])";
            case "y_Q" -> "[0-9]{4}-?Q[1-4]";
            case "y_W" -> "[0-9]{4}-?W(0[1-9]|[1-4][0-9]|5[0-3])";
            default -> null;
        };
        return pattern != null && label.matches(pattern) ? label : null;
    }

    private static Map<String, Object> metric(ChartViewFieldDTO axis) {
        var metric = new LinkedHashMap<String, Object>();
        metric.put("metric", clip(axis.getName()));
        metric.put("aggregation", clip(axis.getSummary()));
        var format = axis.getFormatterCfg();
        if (format != null) {
            if ("percent".equals(format.getType())) metric.put("unit", "%");
            else {
                metric.put("suffix", clip(format.getSuffix()));
                metric.put("displayScale", format.getUnit() == null ? 1 : format.getUnit());
            }
        }
        return metric;
    }

    private static BigDecimal displayNumber(ChartViewFieldDTO axis, BigDecimal raw) {
        var format = axis.getFormatterCfg();
        if (format == null) return raw;
        if ("percent".equals(format.getType())) return raw.movePointRight(2);
        return format.getUnit() == null || format.getUnit() <= 1 ? raw
                : raw.divide(BigDecimal.valueOf(format.getUnit()), java.math.MathContext.DECIMAL64);
    }

    private static String clip(String label) {
        String value = Objects.toString(label, "");
        return value.substring(0, Math.min(value.length(), 100));
    }
    @Override public AiConversationDtos.Result result(Context context, String answer, List<AiConversationDtos.Tool> tools,
                                                      String editorId, String draftVersion) {
        try {
            var body = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(answer);
            if (body == null || !body.isObject() || body.size() != 1 || !body.path("summary").isTextual()) throw AiErrors.error("response_invalid");
            String summary = text(body.path("summary").textValue(), 5000);
            int skipped = ((State) context.sceneState()).skipped();
            if (skipped > 0) summary += "\n" + io.dataease.i18n.Translator.get("i18n_ai_visualization_read_skipped", skipped);
            return AiConversationScene.super.result(context, summary, List.of(), editorId, draftVersion);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw AiErrors.error("response_invalid"); }
    }
}
