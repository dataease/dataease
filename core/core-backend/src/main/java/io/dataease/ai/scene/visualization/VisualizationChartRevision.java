package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Single-chart editor proposals retain the native chart identity and its original dataset. */
final class VisualizationChartRevision {
    static final String OP = "reviseChart";
    private static final String VIEW = "canvasViewInfo", COMPONENT = "componentData";
    private static final Set<String> SHARED_RULES = Set.of("/jumps", "/jumpActive", "/linkages", "/linkageActive",
            "/tableId", "/outerParams", "/pivotFormulas");

    private VisualizationChartRevision() { }

    static boolean applies(Open open) {
        return "modify".equals(open.action()) && open.nativeEdit() != null;
    }

    static void requireScope(Open open) {
        if (!applies(open)) return;
        var edit = open.nativeEdit();
        check(open.targetId() != null && items(open.components(), 128).size() == 1
                && items(edit.items(), 128).size() == 1 && open.dashboardGrid() == null
                && "keep".equals(Objects.requireNonNullElse(open.layout(), "keep"))
                && "keep".equals(Objects.requireNonNullElse(open.theme(), "keep"))
                && (edit.canvas() == null || edit.canvas().isEmpty()) && (edit.resource() == null || edit.resource().isEmpty())
                && open.route() == null);
        if (lastRevision(open.plan()) != null) {
            check(open.dialogue() != null && open.dialogue().stream().anyMatch(turn -> turn != null && "pending".equals(turn.state())));
        }
        var chart = open.components().getFirst();
        var item = edit.items().getFirst();
        check(open.targetId().equals(chart.id()) && chart.id().equals(item.id()) && !Boolean.TRUE.equals(chart.locked())
                && "UserView".equals(item.kind()) && item.chartType() != null && item.chartType().equals(chart.type())
                && !Set.of("rich-text","picture-group").contains(chart.type())
                && chart.datasetId() != null && List.of(chart.datasetId()).equals(open.datasetIds())
                && (open.chartChoice() == null || chart.datasetId().equals(open.chartChoice().datasetId())));
    }

    static boolean allowedField(String scope, String path, String group) {
        if (VIEW.equals(scope)) return !SHARED_RULES.contains(path);
        return COMPONENT.equals(scope) && ("/name".equals(path)
                || path.startsWith("/commonBackground/") || path.startsWith("/style/") && !"geometry".equals(group));
    }

    static void requireEdit(Open open, NativeChange change, boolean model) {
        if (!applies(open)) {
            if (OP.equals(change.op())) throw invalid();
            return;
        }
        if (!open.targetId().equals(change.id()) || change.relativeTo() != null || change.place() != null
                || !(VIEW.equals(change.scope()) || COMPONENT.equals(change.scope()))) throw invalid();
        if ("set".equals(change.op()) && change.values() != null && !change.values().isEmpty()) return;
        if (model || !OP.equals(change.op()) || !VIEW.equals(change.scope())) throw invalid();
    }

    static NativeChange lastRevision(Plan plan) {
        if (plan == null || plan.changes() == null) return null;
        return plan.changes().stream().filter(c -> OP.equals(c.op())).reduce((a,b) -> b).orElse(null);
    }

    private static String effectiveType(Open open, Plan plan) {
        var type = open.components().getFirst().type();
        for (var c : plan.changes()) {
            if (VIEW.equals(c.scope()) && c.values().get("/type") instanceof String value) type = value;
        }
        return type;
    }

    static boolean requiresReference(Open open, Plan current) {
        String type = open.chartChoice().type();
        check(current != null && current.changes() != null && !current.changes().isEmpty()
                && current.changes().stream().allMatch(change -> change != null && change.values() != null));
        return !VisualizationChartSelection.standardType(type) && !open.components().getFirst().type().equals(type)
                && !type.equals(effectiveType(open, current));
    }

    static Plan adjust(Open open, Plan current, Plan reference, NativeComponentAdditions additions, List<Dataset> datasets) {
        check(current != null && current.changes() != null && !current.changes().isEmpty() && current.route() == null
                && current.contextReads() == null && current.placements() == null && current.fontSize() == null
                && items(current.questions(),32).isEmpty() && items(current.charts(),64).isEmpty() && items(current.queries(),32).isEmpty());
        var choice = open.chartChoice();
        String type = choice.type();
        var target = open.components().getFirst();
        check(target.datasetId().equals(choice.datasetId()) && additions.dataChart(type));
        for (var c : current.changes()) requireEdit(open, c, false);
        if (requiresReference(open, current)) {
            check(reference != null && reference.changes() != null && !reference.changes().isEmpty());
            reference.changes().forEach(c -> requireEdit(open, c, false));
            check(type.equals(effectiveType(open, reference)));
        }
        var binding = new LinkedHashMap<String,Object>();
        binding.put("datasetId", choice.datasetId());
        var axes = new LinkedHashMap<String,Object>();
        var item = open.nativeEdit().items().getFirst();
        if (item.view() != null) for (var axis : NativeChartBindings.axisPaths()) {
            if (!"/sortPriority".equals(axis) && item.view().get(axis) instanceof List<?> rows && !rows.isEmpty()) {
                axes.put(axis, rows);
            }
        }
        String oldType = target.type();
        for (var c : current.changes()) {
            if (!VIEW.equals(c.scope())) continue;
            var values = c.values();
            if (values.get("/type") instanceof String value) oldType = value;
            if (OP.equals(c.op())) {
                var previousBinding = (Map<?,?>) values.get("/bindings");
                axes.clear();
                ((Map<?,?>)previousBinding.get("axes")).forEach((path,fields) -> axes.put((String)path,fields));
            } else {
                for (var axis : NativeChartBindings.axisPaths())
                    if (!"/sortPriority".equals(axis) && values.get(axis) instanceof List<?> fields) axes.put(axis,fields);
            }
        }
        // Use the same supported axis assignment and field validation as a single-chart addition.
        // The existing native view owns filters, styles and per-field formats. They never come from the picker.
        binding.put("axes", axes);
        var selected = VisualizationChartSelection.bind(choice, oldType, binding, current.name(),
                new VisualizationPlanValidator(datasets, open));
        var change = new NativeChange(OP, VIEW, target.id(),
                Map.of("/type", selected.type(), "/bindings", selected.values()), null, null);
        validate(change, open, additions);
        var changes = new ArrayList<>(current.changes());
        // Only adjacent picker changes supersede each other. A subsequent model set may address a
        // particular slot in the revised chart and must stay after the revision that created it.
        if (OP.equals(changes.getLast().op())) changes.removeLast();
        changes.add(change);
        return plan(current, changes);
    }

    static void validate(NativeChange change, Open open, NativeComponentAdditions additions) {
        var values = change.values();
        if (values == null || !values.keySet().equals(Set.of("/type","/bindings"))
                || !(values.get("/type") instanceof String type) || !additions.dataChart(type)
                || !(values.get("/bindings") instanceof Map<?,?> binding)
                || !open.components().getFirst().datasetId().equals(binding.get("datasetId"))
                || binding.containsKey("filters") || !(binding.get("axes") instanceof Map<?,?>)) throw invalid();
        var nativeValues = new LinkedHashMap<String,Object>();
        nativeValues.put("/component","UserView");
        nativeValues.put("/innerType",type);
        nativeValues.put("/bindings",binding);
        additions.validateReceipt(new NativeChange("addComponent",COMPONENT,null,nativeValues,null,null));
    }

    static Plan plan(Plan original, List<NativeChange> changes) {
        return new Plan(original.name(), "keep", "keep", List.of(), List.of(), List.of(), List.of(), null, null, changes, null);
    }

    static InvalidAnswer invalid() {
        return new InvalidAnswer("Modify only the selected chart using native set operations. Preserve its dataset, canvas, component identity, and other charts.");
    }
}
