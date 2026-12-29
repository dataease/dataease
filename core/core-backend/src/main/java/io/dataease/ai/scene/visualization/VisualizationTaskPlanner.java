package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** The router identifies work. Only the editor's own operations can be scheduled. */
final class VisualizationTaskPlanner {
    private static final List<String> OPERATIONS = List.of("create", "remove", "add", "edit",
            "filters", "appendFilters", "drill", "link", "style", "arrange", "check");
    private static final Set<String> CONTENT = Set.of("remove", "add", "edit");
    private static final Map<String, String> INTERACTION_OPERATIONS = Map.of(
            "/drillFields", "drill", "/linkages", "link", "/linkageActive", "link");
    private static final int RECOVERY_EXECUTIONS = 3;

    private VisualizationTaskPlanner() { }

    static TaskPlan read(JsonNode tasks, boolean create, boolean arrange, boolean review, boolean empty) {
        return read(tasks, create, arrange, review, empty, !empty, false);
    }

    // A model can name the same operation for every affected chart. Bound the raw
    // response first and count distinct operations before choosing a workflow.
    static Set<String> taskNames(JsonNode tasks) {
        if (tasks == null || !tasks.isArray() || tasks.isEmpty() || tasks.size() > OPERATIONS.size()) throw invalid();
        var names = new LinkedHashSet<String>();
        for (var task : tasks) {
            if (!task.isTextual()) throw invalid();
            // editProperties is the single-action name of the same editor. A targeted
            // "modify" still needs its own route and must not be widened here.
            names.add("editProperties".equals(task.textValue()) ? "edit" : task.textValue());
        }
        return names;
    }

    static TaskPlan read(JsonNode tasks, boolean create, boolean arrange, boolean review, boolean empty,
                         boolean hasQuery, boolean hasData) {
        var operations = new LinkedHashSet<String>();
        for (String task : taskNames(tasks)) {
            // The single-operation routing protocol names these operations differently.
            String operation = switch (task) {
                case "modify" -> "edit";
                case "delete" -> "remove";
                case "chartClick" -> "link";
                default -> task;
            };
            if (!OPERATIONS.contains(operation)) throw invalid();
            operations.add(operation);
        }
        // A batch can create both the first data chart and the first query bar. Keep an
        // existing query's append-only contract even if it is locked or currently unreadable.
        boolean adding = operations.contains("add");
        if (!hasQuery && (hasData || adding) && operations.remove("appendFilters")) operations.add("filters");
        // With a first query bar or existing analysis charts, reserve a placement step for
        // the combined draft. A query-only layer can keep its current controls in place.
        if (adding && (!hasQuery || hasData)
                && (operations.contains("filters") || operations.contains("appendFilters"))) operations.add("arrange");
        // Repeated intents describe one specialist, not repeated writes. Preserve the narrower
        // append contract if the router also reported the general filter category.
        if (operations.contains("appendFilters")) operations.remove("filters");
        if (create) operations.add("create");
        if (arrange) operations.add("arrange");
        if (review) operations.add("check");
        if (operations.contains("create") && !empty || empty && operations.contains("appendFilters") ||
                empty && (operations.contains("remove") || operations.contains("edit"))) throw invalid();
        return compile(operations);
    }

    // Dependencies are derived, never executed in the model's order. Every writer consumes the
    // preceding authorized snapshot, including its new component IDs. The final review sees all edits.
    private static TaskPlan compile(Set<String> operations) {
        boolean create = operations.contains("create");
        boolean content = !Collections.disjoint(operations, CONTENT);
        if (operations.size() < 2 || create && content || operations.contains("appendFilters")
                && (create || operations.contains("filters"))) throw invalid();
        var stages = new ArrayList<String>();
        stages.add("sources");
        if (create) stages.add("create");
        if (content) stages.add("compose");
        // Whole-page creation already binds its filters and plans its layout in the creation agent.
        if (!create && (operations.contains("filters") || operations.contains("appendFilters"))) stages.add("filters");
        if (operations.contains("link") || operations.contains("drill")) stages.add("interactions");
        if (operations.contains("style")) stages.add("style");
        if (stages.size() == 1) throw invalid();
        if (!create && operations.contains("arrange")) stages.add("arrange");
        if (operations.contains("check")) stages.add("check");
        var steps = new ArrayList<TaskStep>();
        for (var kind : stages) {
            steps.add(new TaskStep(kind, steps.isEmpty() ? List.of() : List.of(steps.getLast().kind())));
        }
        // One execution per specialist, plus a shared reserve for context expansion, validation retry,
        // optional reflow or visual review. The AI service also enforces its per-execution policy.
        int maxExecutions = stages.size() - 1 + RECOVERY_EXECUTIONS;
        return new TaskPlan(OPERATIONS.stream().filter(operations::contains).toList(), List.copyOf(steps), maxExecutions);
    }

    static String first(TaskPlan plan) {
        return plan.steps().get(1).kind();
    }

    // A redundant selector cannot add work. Whole-page creation already selects data.
    static boolean includesSpecialist(TaskPlan plan, String specialist) {
        return "create".equals(first(plan)) && "data".equals(specialist)
                || plan.steps().stream().anyMatch(step -> step.kind().equals(specialist));
    }

    static List<String> operations(Route route) {
        if (route == null) return List.of();
        if (route.taskPlan() != null) return route.taskPlan().operations();
        return Boolean.TRUE.equals(route.appendOnly()) ? List.of("appendFilters") : List.of();
    }

    static boolean requested(Open open, String operation) {
        return operations(open.route()).contains(operation);
    }

    static boolean followUpStyle(Open open) {
        var route = open.route();
        return route != null && "style".equals(route.specialist()) && route.taskPlan() != null
                && !"style".equals(first(route.taskPlan()));
    }

    // The model and the result validator must see the same work for this step.
    static List<String> stepOperations(Route route) {
        var operations = operations(route);
        if ("compose".equals(route.specialist())) return operations.stream().filter(CONTENT::contains).toList();
        if ("filters".equals(route.specialist()))
            return operations.stream().filter(op -> "filters".equals(op) || "appendFilters".equals(op)).toList();
        if ("style".equals(route.specialist())) return operations.stream().filter("style"::equals).toList();
        if ("interactions".equals(route.specialist()))
            return operations.stream().filter(INTERACTION_OPERATIONS::containsValue).toList();
        return operations;
    }

    // A soft guideline for open-ended requests, not a packing proof or a limit on explicit
    // requirements. The layout specialist will see the actual rectangles and lock state.
    static Map<String, Object> availableSpace(Open open) {
        var edit = open.nativeEdit();
        if (edit == null) return Map.of();
        var items = VisualizationPlanValidator.items(edit.items(), 128);
        boolean dashboard = "dashboard".equals(open.canvasType());
        int width = (int) Math.clamp(edit.width(), 1, 65535);
        int height = (int) Math.clamp(edit.height(), 1, 65535);
        var surface = new CreationSurface(dashboard, width, height, dashboard ? 72 : 0);
        int gap = surface.gap(), span = width - 2 * surface.margin() + gap;
        int free = height - 2 * surface.margin() + gap;
        int charts = 0, indicators = 0, queries = 0;
        for (var item : items) {
            if ("VQuery".equals(item.kind())) queries++;
            else if ("UserView".equals(item.kind())) {
                if ("indicator".equals(item.chartType())) indicators++;
                else charts++;
            } else if ("DePageHeader".equals(item.chartType())) {
                var h = item.values() == null ? null : item.values().get("/style/height");
                free -= (!dashboard && h instanceof Number n ? (int) Math.clamp(n.doubleValue(), 0, height)
                        : surface.indicatorHeight()) + gap;
            }
        }
        if (queries == 0 && requested(open, "filters")) queries++;
        free -= queries * (surface.queryHeight(1) + gap);
        int cardsPerRow = Math.max(1, span / (surface.indicatorWidth() + gap));
        free -= Math.ceilDiv(indicators, cardsPerRow) * (surface.indicatorHeight() + gap);
        int columns = Math.clamp(span / (surface.chartWidth() + gap), 1, 4);
        int rows = Math.max(1, free / (surface.chartHeight() + gap));
        // Leave room for a wider focal chart on a screen. A grid can extend vertically.
        int spare = columns * rows - charts - (!dashboard && charts > 0 && columns > 1 ? 1 : 0);
        int suggested = Math.clamp(spare, dashboard ? 2 : 1, 3);
        return Map.of("analysisCharts", charts, "indicators", indicators, "queryBars", queries,
                "suggestedAdditionalCharts", suggested);
    }

    static boolean interactionPath(Open open, String path) {
        if (open.route() == null || open.route().taskPlan() == null) return NativeJumpRules.INTERACTIONS.contains(path);
        String operation = INTERACTION_OPERATIONS.get(path);
        return operation != null && requested(open, operation);
    }

    static void validateScope(Open open, Route route) {
        var plan = route.taskPlan();
        if (plan == null) {
            check(!"compose".equals(route.specialist()));
            return;
        }
        // A plan is never an authorization. Reject altered graphs and budgets even when the caller
        // supplied a valid specialist. Each individual step reopens the real resource and bindings.
        check(plan.operations() != null && plan.operations().size() <= OPERATIONS.size()
                && plan.operations().stream().allMatch(op -> op != null && OPERATIONS.contains(op)));
        try {
            check(compile(new HashSet<>(plan.operations())).equals(plan));
        } catch (InvalidAnswer invalid) {
            check(false);
        }
        check(open.nativeEdit() != null && "preview".equals(route.delivery()) && route.action().equals(open.action())
                && !Boolean.TRUE.equals(open.presetOnly()) && open.filterChoice() == null && open.chartChoice() == null);
        if ("arrange".equals(open.action())) {
            check(route.specialist() == null && plan.operations().contains("arrange"));
        } else {
            check("layout".equals(open.action()) && route.specialist() != null
                    && plan.steps().stream().anyMatch(step -> step.kind().equals(route.specialist())));
        }
    }

    // Appending is a distinct author intent. Preserve original rows by index, including defaults,
    // custom controls and cross-dataset mappings that are never exposed to the model.
    static NativeChange appendFilters(NativeChange change, List<NativeItem> available) {
        return appendFilters(change, available, Map.of(), Set.of());
    }

    static NativeChange appendFilters(NativeChange change, List<NativeItem> available,
                                      Map<String, List<Integer>> pageWide, Set<String> chartIds) {
        String path = NativeChartBindings.CONDITIONS;
        boolean add = NativeChartBindings.ADD_QUERY.equals(change.op());
        if (!"componentData".equals(change.scope()) || change.values() == null
                || !(change.values().get(path) instanceof List<?> proposed)
                || (add ? available.size() != 1 : !"set".equals(change.op()) || change.values().size() != 1))
            throw new InvalidAnswer("向原查询栏追加字段必须明确一个可编辑的查询栏，仅提交 /conditions。");
        var query = available.stream().filter(item -> add || item.id().equals(change.id())).findFirst()
                .orElseThrow(() -> new InvalidAnswer("请选择原有的可编辑查询栏。"));
        if (!(query.values().get(path) instanceof List<?> previous)) throw invalid();
        var rows = new ArrayList<Map<?, ?>>();
        for (int i = 0; i < previous.size(); i++) rows.add(Map.of("index", i));
        var extended = new HashSet<Integer>();
        for (var value : proposed) {
            if (!(value instanceof Map<?, ?> row)) throw invalid();
            if (row.containsKey("index")) {
                if (!rows.contains(row)) throw invalid();
                continue;
            }
            // Appending never replaces an old control. An explicit expansion in the
            // same batch may only extend a previously page-wide, same-field mapping.
            if (row.containsKey("retainIndex")) {
                if (add || !(row.get("retainIndex") instanceof Integer index)
                        || index < 0 || index >= previous.size() || !pageWide.getOrDefault(query.id(), List.of()).contains(index)
                        || !extended.add(index)
                        || !NativeQueryReuse.matches(query.values(), index, row)
                        || !(row.get("targets") instanceof Map<?, ?> targets) || !chartIds.equals(targets.keySet())
                        || !targets.values().stream().allMatch(field -> Objects.equals(field, row.get("fieldId"))))
                    throw new InvalidAnswer("追加条件时只允许将 pageWideBeforeAdd 内的原行扩到所有同源图表，其他已有条件保留原绑定。");
                rows.set(index, row);
                continue;
            }
            boolean existing = false;
            for (int i = 0; i < previous.size(); i++) {
                if (NativeQueryReuse.sameField(query, i, row)) {
                    existing = true;
                    break;
                }
            }
            if (!existing) rows.add(row);
        }
        if (rows.size() == previous.size() && extended.isEmpty()) throw new InvalidAnswer("仅追加作者要求且原查询栏尚未包含的筛选字段。");
        return new NativeChange("set", "componentData", query.id(), Map.of(path, rows), null, null);
    }

    private record Click(String source, String target, String from, String to) {
        Click reverse() {
            return new Click(target, source, to, from);
        }
    }

    // Some models repeat a filter mapping on the receiving chart. Only discard the
    // exact reverse of a validated edge if the receiving chart cannot emit that field.
    // A real two-way binding (both charts have the field) remains intact.
    static List<NativeChange> creationLinks(List<NativeChange> changes, Map<String, Component> charts) {
        var available = new HashMap<String, Set<String>>();
        var clicks = new HashMap<String, Click>();
        for (var change : changes) {
            var chart = charts.get(change.id());
            if (chart == null || chart.axes() == null || chart.axes().isEmpty()) continue;
            var fields = new HashSet<String>();
            chart.axes().values().forEach(axis -> axis.forEach(field -> fields.add(field.fieldId())));
            var values = change.values();
            if (values.get("/drillFields") instanceof List<?> drill)
                for (var field : drill) if (field instanceof String id) fields.add(id);
            if (fields.isEmpty() || Boolean.FALSE.equals(values.get("/linkageActive"))
                    || !(values.get("/linkages") instanceof List<?> rows) || rows.size() != 1
                    || !(rows.getFirst() instanceof Map<?, ?> edge) || !Boolean.TRUE.equals(edge.get("active"))
                    || !(edge.get("targetId") instanceof String target)
                    || !(edge.get("fields") instanceof List<?> pairs) || pairs.size() != 1
                    || !(pairs.getFirst() instanceof Map<?, ?> pair) || !(pair.get("sourceField") instanceof String from)
                    || !(pair.get("targetField") instanceof String to)) continue;
            available.put(chart.id(), fields);
            clicks.put(chart.id(), new Click(chart.id(), target, from, to));
        }
        if (clicks.size() < 2) return changes;
        return changes.stream().filter(change -> {
            var link = clicks.get(change.id());
            return link == null || !NativeJumpRules.LINKS.containsAll(change.values().keySet())
                    || !link.reverse().equals(clicks.get(link.target()))
                    || available.get(link.source()).contains(link.from())
                    || !available.get(link.target()).contains(link.to());
        }).toList();
    }

    static void checkResult(Open open, Plan plan) {
        var route = open.route();
        if (route == null || route.taskPlan() == null || plan.changes() == null || plan.changes().isEmpty()) return;
        var actions = new HashSet<String>();
        for (var change : plan.changes()) {
            switch (route.specialist()) {
                case "compose" -> {
                    String operation = switch (change.op()) {
                        case "delete" -> "remove";
                        case "addComponent" -> "add";
                        case "set", "reorder" -> "edit";
                        default -> throw invalid();
                    };
                    if (change.values() != null && change.values().keySet().stream().anyMatch(path ->
                            NativeJumpRules.INTERACTIONS.contains(path) || NativeOuterParameters.PATH.equals(path)
                                    || NativeChartBindings.CONDITIONS.equals(path)))
                        throw new InvalidAnswer("交互和查询由后续步骤设置，制图步骤仅处理组件和图表本身。");
                    actions.add(operation);
                }
                case "interactions" -> {
                    for (var path : change.values().keySet()) {
                        String operation = INTERACTION_OPERATIONS.get(path);
                        if (operation == null)
                            throw new InvalidAnswer("复合任务仅包含本页联动和下钻，跨页跳转须在已保存的页面单独确认。");
                        actions.add(operation);
                    }
                }
                default -> { return; } // Other specialists already validate their own exclusive scope.
            }
        }
        var required = new LinkedHashSet<>(stepOperations(route));
        if (!actions.equals(required)) {
            var extra = new TreeSet<>(actions);
            extra.removeAll(required);
            required.removeAll(actions);
            throw new InvalidAnswer("保留已完成的本步操作，补齐遗漏 " + required + "，移除多余 " + extra
                    + "。新增用 addComponent，编辑原组件用 set 或 reorder，删除用 delete。查询栏、排版和样式由对应专项处理。");
        }
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("复合任务使用 tasks 字符串数组，每种操作只列一次。整页创建不能覆盖已有画布。");
    }
}
