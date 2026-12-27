package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** The model chooses the workflow. This read-only step never produces an applicable canvas edit. */
final class VisualizationIntentRouter {
    static final String INSTRUCTION = AiPromptResources.read("visualization-route.md");
    private static final String EMPTY_CANVAS = AiPromptResources.read("visualization-route-blank.md");
    private static final Set<String> ACTIONS = Set.of("create", "add", "modify", "layout", "check", "arrange");
    private static final Set<String> DELIVERIES = Set.of("preview", "apply", "chooseFields");
    private static final Map<String, String> SPECIALISTS = Map.of(
            "style", "layout", "filters", "layout", "interactions", "layout",
            "mobile", "layout", "rebind", "layout", "data", "add", "derive", "add", "compose", "layout");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private VisualizationIntentRouter() { }

    static String instruction(Open open) {
        if (items(open.components(), 128).isEmpty() && open.routeContext().layers().size() == 1) return EMPTY_CANVAS;
        if (!"dashboard".equals(open.canvasType())) return INSTRUCTION;
        return INSTRUCTION + "\n仪表板复合编辑中，若只要求把整页排好、紧凑对齐，未指定位置、侧重或结构，"
                + "在 batch 中保留 arrange 并附 \"placementIntent\":\"balanced\"，允许编辑器核对标准布局。"
                + "只有所有位置和尺寸已与标准布局一致时才保留现状。作者要求换一种排布、突出主图、"
                + "指定行列、大小或限制移动范围时不能使用 balanced。";
    }

    static Map<String, Object> context(Open open, List<Dataset> sources) {
        return context(open, sources, new ArrayList<>());
    }

    static Map<String, Object> context(Open open, List<Dataset> sources, List<String> unavailable) {
        var route = open.routeContext();
        check(route != null && open.route() == null && open.nativeEdit() == null && open.plan() == null);
        var layers = items(route.layers(), 128);
        var components = items(open.components(), 128);
        unique(components, Component::id);
        var byId = components.stream().collect(Collectors.toMap(Component::id, Function.identity()));
        var fields = sources.stream().collect(Collectors.toMap(Dataset::id,
                d -> d.fields().stream().map(Field::id).collect(Collectors.toSet())));
        var keys = new HashSet<String>();
        var seen = new HashSet<String>();
        var directory = new ArrayList<Map<String, Object>>();
        for (var layer : layers) {
            check(layerKey(layer.key()) && keys.add(layer.key()));
            var entries = new ArrayList<Map<String, Object>>();
            int ordinal = 0;
            for (var item : items(layer.components(), 128)) {
                ordinal++;
                var c = byId.get(item.id());
                check(c != null && seen.add(item.id()));
                var ids = items(c.fieldIds(), 64);
                var allowed = fields.get(c.datasetId());
                boolean readable = allowed != null && allowed.containsAll(ids)
                        || (c.datasetId() == null || c.datasetId().isBlank()) && ids.isEmpty();
                if (readable) {
                    var entry = new LinkedHashMap<String, Object>();
                    entry.put("ref", "c" + ordinal);
                    entry.put("name", optional(c.title(), 100));
                    entry.put("type", optional(c.type(), 64));
                    if (Boolean.TRUE.equals(c.locked())) entry.put("locked", true);
                    if (Boolean.TRUE.equals(item.selected())) entry.put("selected", true);
                    entries.add(entry);
                } else {
                    unavailable.add(c.id());
                }
            }
            directory.add(Map.of("key", layer.key(), "name", Objects.toString(optional(layer.name(), 256), ""),
                    "components", entries));
        }
        for (var component : components) if (!seen.contains(component.id())) unavailable.add(component.id());
        check(keys.contains(route.activeLayer()) && (route.previousLayer() == null || keys.contains(route.previousLayer())));
        var data = new LinkedHashMap<String, Object>();
        data.put("canvasType", open.canvasType());
        data.put("layers", directory);
        data.put("activeLayer", route.activeLayer());
        if (route.previousLayer() != null) data.put("previousLayer", route.previousLayer());
        if (route.preferredAction() != null) {
            check(ACTIONS.contains(route.preferredAction()));
            if ("layout".equals(route.preferredAction())) data.put("toolbar", "布局与风格");
            else data.put("preferredAction", route.preferredAction());
        }
        return data;
    }

    static Map<String, Object> hint(Open open) {
        Route r = open.route();
        if (r == null) return Map.of();
        // chartId is an output of routing only. The subsequent single-chart request
        // must independently pass the selected chart, its fields and the native scope.
        check(valid(r) && r.chartId() == null);
        check(!"balanced".equals(r.placementIntent()) || "dashboard".equals(open.canvasType()));
        VisualizationTaskPlanner.validateScope(open, r);
        if (r.specialist() != null) {
            check(r.action().equals(open.action()));
            check(!"mobile".equals(r.specialist()) || "dashboard".equals(open.canvasType()));
        }
        // The editor provides the selected display name after resolving the model's layer alias.
        // It is descriptive context only. Access remains scoped to the actual canvas and its bindings.
        String layerName = optional(r.layerName(), 256);
        var hint = new LinkedHashMap<String, Object>();
        hint.put("action", r.action());
        hint.put("delivery", r.delivery());
        if (r.specialist() != null) hint.put("specialist", r.specialist());
        var operations = VisualizationTaskPlanner.stepOperations(r);
        if (!operations.isEmpty()) hint.put("operations", operations);
        if (layerName != null) hint.put("layerName", layerName);
        if (r.placementIntent() != null) hint.put("placementIntent", r.placementIntent());
        if (Boolean.TRUE.equals(r.rearrange())) hint.put("rearrange", true);
        if (Boolean.TRUE.equals(r.review())) hint.put("review", true);
        return hint;
    }

    static Plan answer(String text, String name, Open open) {
        return answer(text, name, open, List.of());
    }

    static Plan answer(String text, String name, Open open, List<String> unavailable) {
        var content = text.strip();
        if (content.startsWith("```json\n") && content.endsWith("\n```"))
            content = content.substring(8, content.length() - 4);
        try {
            var result = JSON.readTree(content);
            if (result != null && result.isObject()) {
                if (result.size() == 1 && result.path("question").isTextual()) {
                    var question = result.get("question").textValue().strip();
                    if (!question.isEmpty() && question.length() <= 1000)
                        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(question), List.of(), null);
                }
                boolean positioned = result.has("placementIntent");
                String placement = result.path("placementIntent").textValue();
                boolean balanced = "balanced".equals(placement) && "dashboard".equals(open.canvasType())
                        && !items(open.components(), 128).isEmpty();
                if (positioned && !balanced && !"specified".equals(placement))
                    throw new InvalidAnswer("Use placementIntent=specified only for an explicit positioning request; otherwise omit it.");
                String modelAction = result.path("action").textValue();
                String specialist = result.has("specialist") ? result.path("specialist").asText("") : null;
                if ("modify".equals(modelAction) && !result.has("tasks") && specialist != null)
                    throw new InvalidAnswer("修改单张图表只返回 action、layer、target、delivery，目标取当前目录 ref。");
                if (specialist != null && !SPECIALISTS.containsKey(specialist))
                    throw new InvalidAnswer("只能选择当前任务支持的专项。普通编辑省略 specialist。");
                if ("mobile".equals(specialist) && !"dashboard".equals(open.canvasType()))
                    return new Plan(name, "keep", "keep", List.of(), List.of(),
                            List.of(io.dataease.i18n.Translator.get("i18n_ai_mobile_dashboard_only")), List.of(), null);
                // Keep the native and historical action contract while using distinct names in the router prompt.
                String action = "editProperties".equals(modelAction) ? "layout" : modelAction;
                var layer = open.routeContext().layers().stream()
                        .filter(l -> l.key().equals(result.path("layer").textValue())).findFirst().orElse(null);
                if (layer == null) throw new InvalidAnswer("Choose a layer in the current directory.");
                Boolean rearrange = flag(result, "rearrange");
                // arrange already runs the layout step. A redundant flag must not schedule it twice.
                if ("arrange".equals(action) && "preview".equals(result.path("delivery").textValue())) rearrange = null;
                Boolean review = flag(result, "review");
                TaskPlan taskPlan = null;
                Boolean appendOnly = null;
                String single = singleOperation(action, result.get("tasks"));
                boolean remove = "remove".equals(single);
                boolean filter = "filters".equals(single) || "appendFilters".equals(single);
                if (remove) {
                    // A standalone deletion uses the existing native edit preview. Do not drop
                    // a supplied target or accept extra steps under the one-operation alias.
                    if (layer.components().isEmpty() || specialist != null || result.has("target")
                            || positioned || result.has("rearrange") || result.has("review") || result.has("moveOnly"))
                        throw new InvalidAnswer("仅删除组件时只返回 action=remove、实际 layer 和 delivery=preview，具体组件由下一步核对。");
                    action = "layout";
                } else if (filter) {
                    if (specialist != null && !"filters".equals(specialist))
                        throw new InvalidAnswer("单独编辑查询条件只能交给 filters。");
                    if ("filters".equals(single) && "chooseFields".equals(result.path("delivery").textValue())) {
                        // The field picker belongs to a new query. The filters specialist
                        // returns bound conditions and would discard the author's choice.
                        action = "add";
                        specialist = null;
                    } else {
                        action = "layout";
                        specialist = "filters";
                        if ("appendFilters".equals(single)) appendOnly = true;
                    }
                } else if (result.has("tasks")) {
                    if (!Set.of("batch", "create", "layout", "add", "modify").contains(Objects.toString(action, ""))
                            || result.has("target"))
                        throw new InvalidAnswer("复合任务只返回 action、layer、delivery 和 tasks，专项和具体目标在后续步骤核对。");
                    taskPlan = VisualizationTaskPlanner.read(result.get("tasks"), "create".equals(action),
                            rearrange != null, review != null, items(open.components(), 128).isEmpty()
                                    && open.routeContext().layers().size() == 1);
                    var first = VisualizationTaskPlanner.first(taskPlan);
                    if (specialist != null && !VisualizationTaskPlanner.includesSpecialist(taskPlan, specialist))
                        throw new InvalidAnswer("专项与任务清单不符。复合任务只列出 tasks，省略 specialist。");
                    action = "create".equals(first) ? "create" : "layout";
                    specialist = "create".equals(first) ? null : first;
                    rearrange = taskPlan.steps().stream().anyMatch(step -> "arrange".equals(step.kind())) ? true : null;
                    review = taskPlan.operations().contains("check") ? true : null;
                } else if ("compose".equals(specialist)) {
                    throw new InvalidAnswer("用 tasks 列出本轮操作。");
                }
                verifyInteractionTriggers(taskPlan, result.get("triggers"), open.purpose());
                var scope = result.get("moveOnly");
                List<String> moveOnly = null;
                if (scope != null) {
                    if (!scope.isArray() || scope.size() > layer.components().size()
                            || ("arrange".equals(action) ? scope.isEmpty() : rearrange == null))
                        throw new InvalidAnswer("moveOnly must list the explicitly permitted component refs of the chosen layer.");
                    var ids = new LinkedHashSet<String>();
                    for (var ref : scope) {
                        if (!ids.add(resolveComponent(layer, ref, unavailable)))
                            throw new InvalidAnswer("Use distinct component refs from this layer.");
                    }
                    moveOnly = List.copyOf(ids);
                }
                String chartId = null;
                if (result.has("target")) {
                    String target = resolveComponent(layer, result.get("target"), unavailable);
                    if ("modify".equals(action) && rearrange == null && review == null) chartId = target;
                    // A repeat of the only allowed move cannot change the operation's scope.
                    else if (!"arrange".equals(action) || !List.of(target).equals(moveOnly))
                        throw new InvalidAnswer("只在修改单张图表时填写 target。布局调整用 moveOnly，删除等编辑省略 target。");
                }
                // If a model omits delivery on an addition or a targeted chart edit, a preview is safe.
                // Do not infer permission to apply, even on a blank canvas.
                boolean defaultPreview = !result.has("delivery")
                        && (chartId != null || "add".equals(action) || taskPlan != null || filter || remove);
                String delivery = defaultPreview ? "preview" : result.path("delivery").textValue();
                if (DELIVERIES.contains(Objects.toString(delivery, "")) &&
                        (remove || chartId != null || specialist != null || rearrange != null || review != null || "arrange".equals(action)))
                    delivery = "preview";
                if (taskPlan != null && !"create".equals(action)) delivery = "preview";
                Route route = new Route(action, layer.key(), delivery, null, placement,
                        rearrange, review, moveOnly, specialist, chartId, taskPlan, appendOnly);
                if (result.size() == (defaultPreview ? 2 : 3) + (positioned ? 1 : 0) + (result.has("review") ? 1 : 0)
                        + (result.has("target") ? 1 : 0)
                        + (result.has("rearrange") ? 1 : 0) + (scope == null ? 0 : 1)
                        + (result.has("specialist") ? 1 : 0) + (result.has("tasks") ? 1 : 0)
                        + (result.has("triggers") ? 1 : 0) && valid(route)) {
                    return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                            null, null, null, null, null, route);
                }
            }
        } catch (JsonProcessingException malformed) {
            throw new InvalidAnswer("Return a JSON routing object.");
        }
        throw new InvalidAnswer("Return action, a layer key from the directory and delivery, or a single clarification question.");
    }

    // Query targets and click targets can coincide. Require independent source
    // evidence before scheduling both writes. Only the model interprets the text.
    private static void verifyInteractionTriggers(TaskPlan plan, JsonNode triggers, String request) {
        var actions = plan == null ? List.<String>of() : plan.operations();
        var allowed = new HashSet<String>();
        // A page's own query bar is part of creation. A redundant "filters" tag
        // must not turn a valid create + drill/click request into a batch of adds.
        boolean separateFilters = plan != null && plan.steps().stream().anyMatch(step -> "filters".equals(step.kind()));
        if (separateFilters || actions.contains("create")) allowed.add("query");
        if (actions.contains("link")) allowed.add("click");
        if (actions.contains("drill")) allowed.add("drill");
        boolean mixed = separateFilters && allowed.contains("click");
        if (!mixed && triggers == null) return;
        // An amended plan may retain evidence for an operation it still performs.
        // Evidence can never add an operation or change the authorization scope.
        if (triggers != null && triggers.isObject() && !triggers.isEmpty() && request != null
                && (!mixed || triggers.size() == allowed.size())) {
            var quotes = new ArrayList<String>();
            for (var entry : triggers.properties()) {
                String quote = entry.getValue().asText("").strip();
                if (!allowed.contains(entry.getKey()) || !entry.getValue().isTextual() || quote.isEmpty()
                        || !request.contains(quote) || quotes.stream().anyMatch(other ->
                        other.contains(quote) || quote.contains(other))) break;
                quotes.add(quote);
            }
            if (quotes.size() == triggers.size()) return;
        }
        throw new InvalidAnswer("查询栏筛选全页、下钻都不增加 chartClick。移除多余操作和 triggers。"
                + "确需同时配置查询栏和图间点击联动时，triggers 的 query、click 以及涉及的 drill 分别摘录独立的原话。");
    }

    // A single operation may be returned in the action slot or as a one-item batch.
    private static String singleOperation(String action, JsonNode tasks) {
        if (tasks == null) return action;
        return "batch".equals(action) && tasks.isArray() && tasks.size() == 1 ? tasks.get(0).textValue() : null;
    }

    private static String resolveComponent(RouteLayer layer, JsonNode ref, List<String> unavailable) {
        String value = ref.asText("");
        if (value.matches("c[1-9][0-9]{0,2}")) {
            int index = Integer.parseInt(value.substring(1)) - 1;
            if (index < layer.components().size()) {
                String id = layer.components().get(index).id();
                if (!unavailable.contains(id)) return id;
            }
        }
        throw new InvalidAnswer("请使用所选图层中可见的组件 ref。");
    }

    private static Boolean flag(JsonNode result, String name) {
        var value = result.get(name);
        if (value == null) return null;
        if (!value.isBoolean()) throw new InvalidAnswer(name + " must be a boolean.");
        return value.booleanValue() ? true : null;
    }

    private static boolean layerKey(String key) {
        return key != null && key.matches("L(?:0|[1-9][0-9]{0,2})");
    }

    private static boolean valid(Route r) {
        return r.action() != null && ACTIONS.contains(r.action()) && layerKey(r.layer())
                && r.delivery() != null && DELIVERIES.contains(r.delivery())
                && (r.specialist() == null || "preview".equals(r.delivery())
                    && r.action().equals(SPECIALISTS.get(r.specialist())))
                && (r.appendOnly() == null || Boolean.TRUE.equals(r.appendOnly())
                    && r.taskPlan() == null && "filters".equals(r.specialist()))
                && (!Boolean.TRUE.equals(r.rearrange()) || Set.of("add", "layout", "modify").contains(r.action()))
                && (!Boolean.TRUE.equals(r.review()) || !"check".equals(r.action()))
                && ("preview".equals(r.delivery()) || !Boolean.TRUE.equals(r.rearrange()) && !Boolean.TRUE.equals(r.review()) && !"arrange".equals(r.action()))
                && (r.moveOnly() == null || ("arrange".equals(r.action()) && !r.moveOnly().isEmpty() || Boolean.TRUE.equals(r.rearrange()))
                    && r.moveOnly().size() <= 128 && r.moveOnly().stream().allMatch(id -> id != null && !id.isBlank() && id.length() <= 100)
                    && new HashSet<>(r.moveOnly()).size() == r.moveOnly().size())
                && (r.placementIntent() == null || "specified".equals(r.placementIntent())
                    || "balanced".equals(r.placementIntent()) && "layout".equals(r.action())
                        && r.taskPlan() != null && Boolean.TRUE.equals(r.rearrange()) && r.moveOnly() == null);
    }
}
