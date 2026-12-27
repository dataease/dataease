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
        if (!tasks.isArray() || tasks.isEmpty() || tasks.size() > OPERATIONS.size()) throw invalid();
        var operations = new LinkedHashSet<String>();
        for (var task : tasks) {
            if (!task.isTextual()) throw invalid();
            // The single-operation routing protocol names these operations differently.
            String operation = switch (task.textValue()) {
                case "modify", "editProperties" -> "edit";
                case "delete" -> "remove";
                case "chartClick" -> "link";
                default -> task.textValue();
            };
            if (!OPERATIONS.contains(operation)) throw invalid();
            operations.add(operation);
        }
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
        if ("style".equals(route.specialist())) return operations.stream().filter("style"::equals).toList();
        if ("interactions".equals(route.specialist()))
            return operations.stream().filter(INTERACTION_OPERATIONS::containsValue).toList();
        return operations;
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
        for (var value : proposed) {
            if (!(value instanceof Map<?, ?> row)) throw invalid();
            if (row.containsKey("index")) {
                if (!rows.contains(row)) throw invalid();
                continue;
            }
            boolean existing = false;
            for (int i = 0; i < previous.size(); i++) {
                String prefix = "/propValue/" + i + "/";
                if (row.get("fieldId") != null && row.get("fieldId").equals(query.values().get(prefix + "field/id"))
                        && Objects.equals(row.get("datasetId"), query.values().get(prefix + "dataset/id"))) {
                    existing = true;
                    break;
                }
            }
            if (!existing) rows.add(row);
        }
        if (rows.size() == previous.size()) throw new InvalidAnswer("仅追加作者要求且原查询栏尚未包含的筛选字段。");
        return new NativeChange("set", "componentData", query.id(), Map.of(path, rows), null, null);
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
        if (!actions.equals(required))
            throw new InvalidAnswer("请完整执行当前步骤 " + required + "，不要遗漏或增加其他操作。");
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("复合任务使用 tasks 字符串数组，每种操作只列一次。整页创建不能覆盖已有画布。");
    }
}
