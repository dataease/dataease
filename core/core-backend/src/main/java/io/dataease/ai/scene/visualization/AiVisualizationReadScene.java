package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.scene.visualization.CrossChartAnalysis.Source;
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
import io.dataease.i18n.Translator;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.visualization.server.DataVisualizationServer;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;
import static io.dataease.ai.scene.visualization.VisualizationReadQuery.list;

@Component
public class AiVisualizationReadScene implements AiConversationScene {
    private static final String INSTRUCTIONS = AiPromptResources.read("visualization-read.md");
    private static final String SELECTION = AiPromptResources.read("visualization-read-selection.md");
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
    private record State(String type, String resourceVersion, Map<String, Scope> scopes, List<Source> candidates,
                         String evidence, int skipped, Locale locale) implements SceneState { }
    public record Analysis(String instruction, String input, Function<String, AiConversationDtos.Result> finish,
                           AiConversationDtos.Result verified, boolean missingPeriods) { }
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
        var selected = items(read.charts(), CrossChartAnalysis.MAX_CANDIDATES);
        unique(selected, ReadChart::viewId);
        var page = published(request.resourceId(), read.canvasType());
        var visible = new HashSet<String>();
        collectVisible(io.dataease.utils.JsonUtil.parseObject(page.getComponentData(), JsonNode.class), visible);
        var scopes = new LinkedHashMap<String, Scope>();
        var candidates = new ArrayList<Source>();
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
                        .collect(Collectors.toMap(Field::id, Function.identity()));
                view.setChartExtRequest(VisualizationReadQuery.apply(view, item.chartExtRequest(), fields));
                candidates.add(new Source("c" + (candidates.size() + 1), view));
                scopes.put(dataset, scope);
            } catch (Exception unavailable) {
                // Each chart is independent. A denied binding, unsafe mode or failed native query supplies no evidence.
            }
        }
        if (candidates.isEmpty()) throw AiErrors.error("visualization_no_results");
        boolean planning = candidates.size() > CrossChartAnalysis.MAX_QUERIES
                || candidates.stream().anyMatch(time -> candidates.stream().anyMatch(time::comparesWith));
        int skipped = selected.size() - candidates.size();
        String envelope;
        if (planning) {
            envelope = serialize(Map.of("today", LocalDate.now().toString(),
                    "charts", candidates.stream().map(c -> c.entry(candidates)).toList()));
        } else {
            var results = new ArrayList<Map<String, Object>>();
            for (var candidate : candidates) {
                var view = candidate.view();
                var result = evidence(view, calculate(view));
                if (result != null) results.add(result);
            }
            if (results.isEmpty()) throw AiErrors.error("visualization_no_results");
            skipped = selected.size() - results.size();
            envelope = serialize(Map.of("charts", results, "skipped", skipped));
        }
        String revision = version(page);
        var state = new State(read.canvasType(), revision, Map.copyOf(scopes), planning ? List.copyOf(candidates) : List.of(),
                envelope, skipped, LocaleContextHolder.getLocale());
        return new Context(request.resourceId(), page.getName(), hash(revision + serialize(scopes)),
                planning ? SELECTION : INSTRUCTIONS, null, false, null, state);
    }

    private ChartViewDTO calculate(ChartViewDTO view) {
        try {
            return queries.calcData(view);
        } catch (Exception unavailable) {
            // A denied, stale or unavailable chart cannot supply aggregate evidence.
            return null;
        }
    }

    public boolean plansAnalysis(Context context) {
        return context.sceneState() instanceof State state && !state.candidates().isEmpty();
    }

    public Analysis analyze(Context context, String selection, String question, String editorId, String draftVersion,
                            Locale locale, Runnable active) {
        var state = (State) context.sceneState();
        var plan = CrossChartAnalysis.select(state.candidates(), parse(selection));
        if (!pendingQueries.tryAcquire()) throw AiErrors.error("concurrency");
        try {
            var results = new ArrayList<Map<String, Object>>();
            var contributions = new ArrayList<CrossChartAnalysis.Contribution>();
            var unverified = new ArrayList<String>();
            CrossChartAnalysis.Interval bounds = null;
            String verified = null;
            var timeline = plan.sources().getFirst();
            for (var source : plan.sources()) {
                active.run();
                // Native handlers enrich axes and filters in place. Replays must leave the authorized snapshot intact.
                var view = json.convertValue(source.view(), ChartViewDTO.class);
                if (plan.comparing() && source != timeline) {
                    CrossChartAnalysis.Contribution grouped = null;
                    if (bounds != null) {
                        if (!source.series()) {
                            var period = json.convertValue(timeline.dimension(), ChartViewFieldDTO.class);
                            view.setXAxis(new ArrayList<>(List.of(period, view.getXAxis().getFirst())));
                        }
                        var points = points(calculate(view));
                        grouped = CrossChartAnalysis.breakdown(timeline, source, bounds, points, locale);
                    }
                    if (grouped == null) unverified.add(clip(source.category().getName()));
                    else contributions.add(grouped);
                } else {
                    var data = calculate(view);
                    var result = evidence(view, data);
                    if (result != null) results.add(result);
                    if (plan.comparing()) {
                        var periods = CrossChartAnalysis.observations(timeline, points(data));
                        bounds = CrossChartAnalysis.interval(timeline, periods, plan.periods());
                        verified = CrossChartAnalysis.describe(timeline, periods, plan.periods(), bounds, locale);
                    }
                }
            }
            active.run();
            if (results.isEmpty()) throw AiErrors.error("visualization_no_results");
            int skipped = state.skipped() + plan.sources().size() - results.size() - contributions.size() - unverified.size();
            var facts = new LinkedHashMap<String, Object>();
            facts.put("charts", results);
            facts.put("skipped", skipped);
            if (plan.comparing()) {
                facts.put("requestedPeriods", plan.periods());
                facts.put("comparablePeriods", bounds != null);
                facts.put("verifiedBreakdowns", contributions.stream().map(CrossChartAnalysis.Contribution::evidence).toList());
                facts.put("unverifiedDimensions", unverified);
            }
            String input = serialize(Map.of("verifiedNativeResults", facts, "request", question));
            String instructions = INSTRUCTIONS + "\n" + AiPromptResources.section("conversation.md", "editorLocale").formatted(locale.toLanguageTag());
            boolean incomplete = plan.comparing() && bounds == null;
            Function<String, AiConversationDtos.Result> render = heading -> {
                StringBuilder details = new StringBuilder(heading);
                for (var contribution : contributions) details.append("\n\n").append(contribution.details());
                if (!incomplete && !unverified.isEmpty()) details.append("\n").append(Translator.getForLocale(locale,
                        "i18n_ai_visualization_unverified_groups", String.join(" / ", unverified)));
                return explanation(context, details.toString(), skipped, editorId, draftVersion, locale);
            };
            return new Analysis(instructions, input, answer -> render.apply(summary(answer)),
                    verified == null ? null : render.apply(verified), incomplete);
        } finally {
            pendingQueries.release();
        }
    }

    private JsonNode points(ChartViewDTO chart) {
        return json.valueToTree(chart == null || chart.getData() == null ? null : chart.getData().get("data"));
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
        String key = plansAnalysis(context) ? "availableCharts" : "verifiedNativeResults";
        return "{\"" + key + "\":" + ((State) context.sceneState()).evidence() + ",\"request\":" + serialize(text) + "}";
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
        return canonicalPeriod(axis, dimensions.path(0).path("value").asText(""));
    }

    // Normalize both the native keys and the planner's explicit bounds before sorting,
    // matching or deduplicating. Only unambiguous ISO weeks may cross a year boundary.
    static String canonicalPeriod(ChartViewFieldDTO axis, String value) {
        if (value == null || value.length() > 16) return null;
        String grain = Objects.toString(axis.getDateStyle(), "");
        String key = CreationComparison.period(value, grain);
        boolean valid = switch (grain) {
            case "y" -> key.matches("[0-9]{4}");
            case "y_M" -> key.matches("[0-9]{4}-(0[1-9]|1[0-2])");
            case "y_Q" -> key.matches("[0-9]{4}-Q[1-4]");
            case "y_W" -> CreationComparison.previous(key, grain, false) != null;
            default -> false;
        };
        return valid ? key : null;
    }

    static Map<String, Object> metric(ChartViewFieldDTO axis) {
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

    static BigDecimal displayNumber(ChartViewFieldDTO axis, BigDecimal raw) {
        var format = axis.getFormatterCfg();
        if (format == null) return raw;
        if ("percent".equals(format.getType())) return raw.movePointRight(2);
        return format.getUnit() == null || format.getUnit() <= 1 ? raw
                : raw.divide(BigDecimal.valueOf(format.getUnit()), java.math.MathContext.DECIMAL64);
    }

    static String clip(String label) {
        String value = Objects.toString(label, "");
        return value.substring(0, Math.min(value.length(), 100));
    }
    private JsonNode parse(String answer) {
        try {
            return json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(answer);
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
            throw AiErrors.error("response_invalid");
        }
    }

    private String summary(String answer) {
        var body = parse(answer);
        if (body == null || !body.isObject() || body.size() != 1 || !body.path("summary").isTextual())
            throw AiErrors.error("response_invalid");
        return text(body.path("summary").textValue(), 5000);
    }

    private AiConversationDtos.Result explanation(Context context, String summary, int skipped, String editorId,
                                                  String draftVersion, Locale locale) {
        if (skipped > 0) summary += "\n" + Translator.getForLocale(locale, "i18n_ai_visualization_read_skipped", skipped);
        return AiConversationScene.super.result(context, summary, List.of(), editorId, draftVersion);
    }

    @Override public AiConversationDtos.Result result(Context context, String answer, List<AiConversationDtos.Tool> tools,
                                                      String editorId, String draftVersion) {
        var state = (State) context.sceneState();
        return explanation(context, summary(answer), state.skipped(), editorId, draftVersion, state.locale());
    }
}
