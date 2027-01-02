package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
            "chart", "add", "style", "layout", "filters", "layout", "interactions", "layout",
            "mobile", "layout", "rebind", "layout", "data", "add", "derive", "add", "compose", "layout");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private VisualizationIntentRouter() { }

    static String instruction(Open open) {
        if (items(open.components(), 128).isEmpty() && open.routeContext().layers().size() == 1) return EMPTY_CANVAS;
        String instruction = INSTRUCTION;
        if (items(open.components(), 128).stream().anyMatch(c -> "DePageHeader".equals(c.type())))
            instruction += "\nDePageHeader 是视觉页头。只改页头文字、内置图案、强度、颜色、指标图标等都属于同一项样式任务，"
                    + "用 editProperties 和 specialist=style，省略 target 和 tasks。要求保留坐标时也不需要位置参数。";
        if (!"dashboard".equals(open.canvasType())) return instruction;
        return instruction + "\n仪表板复合编辑中，若只要求把整页排好、紧凑对齐，未指定位置、侧重或结构，"
                + "在 batch 中保留 arrange 并附 \"placementIntent\":\"balanced\"，允许编辑器核对标准布局。"
                + "只有所有位置和尺寸已与标准布局一致时才保留现状。作者要求换一种排布、突出主图、"
                + "指定行列、大小或限制移动范围时不能使用 balanced。仅排版和检查用 arrange、review=true，省略 balanced。";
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
            boolean hasData = false;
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
                    if (dataChart(c)) hasData = true;
                } else {
                    unavailable.add(c.id());
                }
            }
            directory.add(Map.of("key", layer.key(), "name", Objects.toString(optional(layer.name(), 256), ""),
                    "hasQuery", entries.stream().anyMatch(item -> "VQuery".equals(item.get("type"))),
                    "hasData", hasData, "components", entries));
        }
        for (var component : components) if (!seen.contains(component.id())) unavailable.add(component.id());
        check(keys.contains(route.activeLayer()) && (route.previousLayer() == null || keys.contains(route.previousLayer())));
        var data = new LinkedHashMap<String, Object>();
        data.put("canvasType", open.canvasType());
        long selected = items(open.datasetIds(), 128).stream().distinct().count();
        if (selected > 0) data.put("selectedDatasetCount", selected);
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
        check(valid(r) && r.chartId() == null && r.inspectionIds() == null);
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
        if ("compose".equals(r.specialist()) && operations.contains("add"))
            hint.put("availableSpace", VisualizationTaskPlanner.availableSpace(open));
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
                // Some models echo this context field. It must never select or
                // override the target canvas supplied by the editor.
                if (result.has("canvasType")) {
                    if (!result.path("canvasType").isTextual()
                            || !result.path("canvasType").textValue().equals(open.canvasType()))
                        throw new InvalidAnswer("画布类型与当前编辑器不一致。沿用当前画布，省略 canvasType。");
                    ((ObjectNode) result).remove("canvasType");
                }
                if (result.size() == 1 && result.path("question").isTextual()) {
                    var question = result.get("question").textValue().strip();
                    if (open.components() != null && open.components().stream().anyMatch(VisualizationIntentRouter::dataChart)
                            && !question.contains("?") && !question.contains("？"))
                        throw new InvalidAnswer("目录仅有标题，不能回答图表数据或统计口径。只读询问请返回 inspect 和相关 targets。"
                                + "确需澄清时只写一个带问号的问题，不得提供未经核实的读数。");
                    if (!question.isEmpty() && question.length() <= 1000)
                        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(question), List.of(), null);
                }
                normalizeOperations((ObjectNode) result, open);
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
                if ("inspect".equals(action)) return inspection(name, open, layer, result, unavailable);
                if ("illustrate".equals(action)) {
                    String delivery = result.path("delivery").asText("");
                    if (result.size() != 3 || !Set.of("preview", "apply").contains(delivery))
                        throw new InvalidAnswer("插画只返回 action、layer、delivery。");
                    return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                            null, null, null, null, null, new Route(action, layer.key(), delivery));
                }
                Boolean rearrange = flag(result, "rearrange");
                // arrange already runs the layout step. A redundant flag must not schedule it twice.
                if ("arrange".equals(action) && "preview".equals(result.path("delivery").textValue())) rearrange = null;
                Boolean review = flag(result, "review");
                TaskPlan taskPlan = null;
                Boolean appendOnly = null;
                // Resolve prerequisites against the selected layer, never previous dialogue or another tab.
                var layerIds = layer.components().stream().map(RouteItem::id).collect(Collectors.toSet());
                var current = items(open.components(), 128).stream().filter(c -> layerIds.contains(c.id())).toList();
                boolean hasQuery = current.stream().anyMatch(c -> "VQuery".equals(c.type()));
                boolean hasData = current.stream().anyMatch(c -> dataChart(c) && !unavailable.contains(c.id()));
                boolean hasQueryScope = hasData && current.stream()
                        .anyMatch(c -> "VQuery".equals(c.type()) && !unavailable.contains(c.id()));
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
                        // A missing target can only become a new query when there are actual charts to filter.
                        if ("appendFilters".equals(single) && (hasQuery || !hasData)) appendOnly = true;
                    }
                } else if (result.has("tasks")) {
                    if (!Set.of("batch", "create", "layout", "add", "modify").contains(Objects.toString(action, ""))
                            || result.has("target"))
                        throw new InvalidAnswer("复合任务只返回 action、layer、delivery 和 tasks，专项和具体目标在后续步骤核对。");
                    taskPlan = VisualizationTaskPlanner.read(result.get("tasks"), "create".equals(action),
                            rearrange != null, review != null, items(open.components(), 128).isEmpty()
                                    && open.routeContext().layers().size() == 1, hasQuery, hasData);
                    var first = VisualizationTaskPlanner.first(taskPlan);
                    if (specialist != null && !VisualizationTaskPlanner.includesSpecialist(taskPlan, specialist))
                        throw new InvalidAnswer("专项与任务清单不符。复合任务只列出 tasks，省略 specialist。");
                    action = "create".equals(first) ? "create" : "layout";
                    specialist = "create".equals(first) ? null : first;
                    rearrange = taskPlan.steps().stream().anyMatch(step -> "arrange".equals(step.kind())) ? true : null;
                    review = taskPlan.operations().contains("check") ? true : null;
                    if ("create".equals(action) && review != null && "apply".equals(result.path("delivery").asText()))
                        throw new InvalidAnswer("新建时已自动核对数据与视觉。仅作者明确要求另做页面检查时才附加 check 并交付 preview，否则省略 check，按原话判断是否直接应用。");
                } else if ("compose".equals(specialist)) {
                    throw new InvalidAnswer("用 tasks 列出本轮操作。");
                }
                verifyQueryPlan(hasQuery, hasQueryScope, taskPlan, "add".equals(action) && rearrange != null,
                        result.get("keepQueryScope"));
                verifyExistingEdit(taskPlan, result.get("editQuote"), open.purpose());
                if ((taskPlan != null && taskPlan.operations().containsAll(List.of("add", "style"))) || result.has("styleQuote")) {
                    if (taskPlan == null || !taskPlan.operations().contains("style") || !quoted(result.get("styleQuote"), open.purpose()))
                        throw new InvalidAnswer("只有本轮明确要求改动配色或外观才加入 style 并用 styleQuote 摘录原话。"
                                + "新增内容和重新排版保留现有风格，省略 style 及 styleQuote。保留其余明确操作。");
                }
                verifyInteractionTriggers(taskPlan, result.get("triggers"), open.purpose());
                if (result.has("placementQuote")) {
                    // A verbatim placement constraint is sufficient to restrict an existing
                    // layout step. It must never authorize an extra step or free reflow.
                    if (!positioned && taskPlan != null && taskPlan.operations().contains("arrange"))
                        placement = "specified";
                    if (!"specified".equals(placement) || !quoted(result.get("placementQuote"), open.purpose()))
                        throw new InvalidAnswer("placementQuote 只能逐字摘录本轮明确的几何要求，自动排版时省略它和 placementIntent。");
                }
                var scope = result.get("moveOnly");
                // A style-only preview cannot change geometry. A redundant empty move scope
                // has exactly that meaning and must not schedule a layout pass.
                if ("editProperties".equals(modelAction) && "style".equals(specialist)
                        && taskPlan == null && rearrange == null && review == null
                        && scope != null && scope.isArray() && scope.isEmpty() && !balanced) {
                    ((ObjectNode) result).remove(List.of("moveOnly", "placementIntent"));
                    scope = null;
                    positioned = false;
                    placement = null;
                }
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
                if ("chart".equals(specialist) && (positioned || rearrange != null || review != null))
                    specialist = null;
                if (result.has("selectionQuote")) {
                    if (!"chooseFields".equals(delivery) || !quoted(result.get("selectionQuote"), open.purpose()))
                        throw new InvalidAnswer("默认用 apply 自动绑定可用筛选字段，要求先预览时用 preview。"
                                + "只有明确要求亲自挑选字段时才用 chooseFields，并用 selectionQuote 逐字摘录自选要求。");
                }
                // The quote is evidence of an explicit request. No implicit lookup for short prompts.
                String templateQuote = "create".equals(action) && items(open.components(), 128).isEmpty()
                        && quoted(result.get("templateQuote"), open.purpose())
                        ? result.path("templateQuote").asText().strip() : null;
                Route route = new Route(action, layer.key(), delivery, null, placement,
                        rearrange, review, moveOnly, specialist, chartId, taskPlan, appendOnly, templateQuote);
                if (result.size() == (defaultPreview ? 2 : 3) + (positioned ? 1 : 0) + (result.has("review") ? 1 : 0)
                        + (result.has("target") ? 1 : 0)
                        + (result.has("rearrange") ? 1 : 0) + (scope == null ? 0 : 1)
                        + (result.has("specialist") ? 1 : 0) + (result.has("tasks") ? 1 : 0)
                        + (result.has("triggers") ? 1 : 0) + (result.has("editQuote") ? 1 : 0)
                        + (result.has("selectionQuote") ? 1 : 0) + (result.has("styleQuote") ? 1 : 0)
                        + (result.has("keepQueryScope") ? 1 : 0) + (result.has("templateQuote") ? 1 : 0)
                        + (result.has("placementQuote") ? 1 : 0) && valid(route)) {
                    return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                            null, null, null, null, null, route);
                }
            }
        } catch (JsonProcessingException malformed) {
            throw new InvalidAnswer("Return a JSON routing object.");
        }
        throw new InvalidAnswer("Return action, a layer key from the directory and delivery, or a single clarification question.");
    }

    // The router chooses visible aliases only. The editor reads its own
    // native, currently displayed results, never model-written numbers.
    private static Plan inspection(String name, Open open, RouteLayer layer, JsonNode result, List<String> unavailable) {
        var targets = result.path("targets");
        if (!targets.isArray() || targets.isEmpty() || targets.size() > 16
                || result.size() != (result.has("delivery") ? 4 : 3)
                || result.has("delivery") && !"preview".equals(result.path("delivery").asText()))
            throw new InvalidAnswer("只读请求仅返回 action=inspect、layer 和 targets 数组，列出 1 至 16 个当前图层的相关数据图表编号。");
        var allowed = items(open.components(), 128).stream().filter(VisualizationIntentRouter::dataChart)
                .map(Component::id).filter(id -> !unavailable.contains(id)).collect(Collectors.toSet());
        var refs = new HashMap<String, String>();
        int index = 0;
        for (var entry : layer.components()) {
            index++;
            if (allowed.contains(entry.id())) refs.put("c" + index, entry.id());
        }
        var ids = new LinkedHashSet<String>();
        for (var target : targets) {
            String id = refs.get(target.textValue());
            if (id == null) throw new InvalidAnswer("targets 只能引用当前图层目录内可读的数据图表，排除标题、装饰和查询栏。");
            ids.add(id);
        }
        var route = new Route("inspect", layer.key(), "preview", null, null, null, null, null,
                null, null, null, null, null, List.copyOf(ids));
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                null, null, null, null, null, route);
    }

    static boolean dataChart(Component chart) {
        return chart.datasetId() != null && !chart.datasetId().isBlank() && !"VQuery".equals(chart.type());
    }

    // A compound chart edit cannot update the query bar in its content step. Require
    // an explicit decision before the editor builds a partial but otherwise valid draft.
    private static void verifyQueryPlan(boolean hasQuery, boolean hasQueryScope, TaskPlan plan,
                                        boolean addAndArrange, JsonNode keep) {
        boolean adding = addAndArrange || plan != null && plan.operations().contains("add");
        boolean editing = plan != null && plan.operations().contains("edit");
        boolean filters = plan != null && plan.steps().stream().anyMatch(step -> "filters".equals(step.kind()));
        if (hasQueryScope && (adding || editing) && !filters) {
            if (addAndArrange && keep == null)
                throw new InvalidAnswer("新增并排版的答复缺少查询栏处理方式。若新增普通组件或保留查询栏不变，"
                        + "在原 JSON 顶层补充 \"keepQueryScope\":true，交付设为 preview，保留布局要求。"
                        + "若还需绑定或修改筛选则改为 batch，包含 add、filters 或 appendFilters 和 arrange。");
            if (keep == null || !keep.isBoolean() || !keep.booleanValue())
                throw new InvalidAnswer("请核对整条指令。edit 不能更改查询栏，新增图也不会自动绑定查询栏。"
                        + "保留其他任务，往原栏增加字段用 appendFilters，新建、替换或调整绑定用 filters。"
                        + "本轮不改查询栏时在 tasks 同级写 keepQueryScope:true。图表固定统计口径属于 edit。");
        } else if (keep != null) {
            // Pure chart interactions cannot change query conditions. An explicit
            // request to keep that scope does not introduce a filter operation.
            if (hasQueryScope && plan != null && keep.isBoolean() && keep.booleanValue()
                    && !plan.operations().isEmpty() && Set.of("link", "drill").containsAll(plan.operations())) return;
            // There are no old bindings to preserve when adding the first query. An unavailable
            // query still exists, so never infer absence from hasQueryScope alone.
            if (filters && keep.isBoolean() && (!keep.booleanValue() || (adding && !hasQuery))) return;
            throw new InvalidAnswer("仅在本层同时有图表、查询栏且复合新增或编辑不改查询栏时才填 keepQueryScope:true。涉及查询时保留筛选任务并省略此标记。");
        }
    }

    static boolean quoted(JsonNode quote, String request) {
        if (quote == null || !quote.isTextual() || request == null) return false;
        String phrase = quote.textValue().strip();
        return !phrase.isEmpty() && phrase.length() <= 256 && request.contains(phrase);
    }

    // A request for more content can be satisfied entirely by adding components. Resolve
    // ambiguous plans here, before any expensive drawing step, never by dropping an edit
    // from an already approved plan. Receipts contain operations only, not the author's quote.
    private static void verifyExistingEdit(TaskPlan plan, JsonNode quote, String request) {
        var operations = plan == null ? List.<String>of() : plan.operations();
        boolean mixed = operations.contains("add") && operations.contains("edit");
        if (quote == null && !(mixed && operations.contains("filters"))) return;
        if (operations.contains("edit") && quoted(quote, request)) return;
        throw new InvalidAnswer("请重新核对本轮原话。新增图表、增加信息量、配置查询或给新内容腾位置无需 edit。"
                + "仅当还要改动原组件内容时保留 edit，在 tasks 同级用 editQuote 逐字摘录修改要求。"
                + "保留其他明确的操作。当前层无查询栏时用 filters 新建。");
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
        // A fixed chart predicate and a switchable query have different reset semantics.
        // A request for the former must not silently introduce an interactive control.
        if (actions.contains("edit") && actions.contains("filters") && !actions.contains("add")
                && (triggers == null || !quoted(triggers.get("query"), request)))
            throw new InvalidAnswer("编辑已有图并配置查询栏时，在 triggers.query 逐字摘录新增或修改交互查询的要求。"
                    + "只追加字段用 appendFilters。仅限定图表统计范围、保留原查询栏时去掉 filters 和 triggers.query，"
                    + "保留其他操作。仅剩编辑用 action=editProperties，省略 tasks 和 keepQueryScope。");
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

    // Removing a redundant batch wrapper must preserve the same capability. For example,
    // a lone "style" cannot become an unrestricted edit, or turn a preview into a write.
    private static void normalizeOperations(ObjectNode result, Open open) {
        String action = result.path("action").asText("");
        String request = open.purpose();
        boolean batch = "batch".equals(action);
        if (batch) {
            var names = VisualizationTaskPlanner.taskNames(result.get("tasks"));
            // Arrangement already accepts a review on its final draft. Neither
            // operation needs a separate content writer to start the chain.
            if (names.equals(Set.of("arrange", "check")) && !result.has("specialist")
                    && !result.has("target") && !result.has("review") && !result.has("rearrange")) {
                result.put("review", true);
                result.put("action", "arrange");
                result.remove("tasks");
                if (!result.has("delivery") || "apply".equals(result.path("delivery").textValue()))
                    result.put("delivery", "preview");
                normalizeLayoutHints(result, open, true);
                return;
            }
            if (names.size() == 1) result.putArray("tasks").add(names.iterator().next());
        }
        String operation = singleOperation(action, result.get("tasks"));
        if (operation == null || result.has("review") || result.has("rearrange")) return;
        if ("style".equals(operation)) {
            if (result.has("specialist") && !"style".equals(result.path("specialist").textValue())) return;
            result.put("action", "editProperties").put("specialist", "style");
        } else if (batch && "edit".equals(operation)) {
            // Multiple changes to existing charts use the native batch property
            // editor. Never turn a chart target or a specialist into a wider edit.
            if (result.has("target") || result.has("specialist") || items(open.components(), 128).isEmpty())
                throw new InvalidAnswer("批量修改已有属性用 editProperties，单图用 modify 并指定 target。");
            result.put("action", "editProperties");
            if (quoted(result.get("editQuote"), request)) result.remove("editQuote");
        } else if (batch) {
            if (result.has("specialist") || !(Set.of("arrange", "check", "add").contains(operation)
                    || "modify".equals(operation) && result.has("target"))) return;
            result.put("action", operation);
        }
        if (batch) {
            result.remove("tasks");
            if (!result.has("delivery") || "apply".equals(result.path("delivery").textValue())) result.put("delivery", "preview");
        }
        boolean style = "editProperties".equals(result.path("action").textValue())
                && "style".equals(result.path("specialist").textValue());
        if (style && quoted(result.get("styleQuote"), request)) result.remove("styleQuote");
        if (style || Set.of("arrange", "check").contains(operation))
            normalizeLayoutHints(result, open, "arrange".equals(operation));
    }

    private static void normalizeLayoutHints(ObjectNode result, Open open, boolean arrange) {
        // A style, position or read-only check cannot change query bindings.
        if (result.path("keepQueryScope").isBoolean() && result.get("keepQueryScope").booleanValue())
            result.remove("keepQueryScope");
        // The standard-layout shortcut belongs to batches with a content step.
        // A plain arrangement still runs the layout agent with the original request.
        if (arrange && "dashboard".equals(open.canvasType()) && !items(open.components(), 128).isEmpty()
                && "balanced".equals(result.path("placementIntent").textValue())
                && !result.has("moveOnly") && !result.has("placementQuote"))
            result.remove("placementIntent");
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
