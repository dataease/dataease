package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Component;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;

import java.util.*;
import java.util.function.Predicate;

/** Validate a structural batch against one editor layer, regardless of the order in which the model listed it. */
final class NativeStructureEdits {
    static final String DELETE = "delete";
    static final String PLACEMENT = "/placement";

    private static final int MAX_CHILDREN = 512;
    private static final int MAX_REFERENCES = 768;

    static void validateLocalMembers(Component component) {
        if (component.removalIds() == null) return;
        var ids = VisualizationPlanValidator.items(component.removalIds(),MAX_CHILDREN);
        VisualizationPlanValidator.check(canDelete(component) && new HashSet<>(ids).size() == ids.size());
        ids.forEach(VisualizationPlanValidator::key);
    }

    static Set<String> localMembers(Set<String> roots, List<Component> components) {
        var result = new HashSet<>(roots);
        for (var c : components) {
            if (roots.contains(c.id()) && c.removalIds() != null) result.addAll(c.removalIds());
        }
        bounded(result);
        return result;
    }

    /** Scan only native child collections. A root may be on any tab, including a hidden one. */
    static Set<String> savedMembers(JsonNode canvas, Set<String> roots, Set<String> local) {
        if (canvas == null || !canvas.isArray()) throw new InvalidAnswer("The saved editor component structure could not be verified.");
        record Children(JsonNode array, boolean removed) {}
        var queue = new ArrayDeque<Children>();
        queue.add(new Children(canvas,false));
        var result = new HashSet<>(local);
        int inspected = 0;
        while (!queue.isEmpty()) {
            var parent = queue.remove();
            for (var item : parent.array()) {
                if (++inspected > 32768) throw new InvalidAnswer("The saved canvas is too large to verify this removal.");
                String id = item.path("id").asText("");
                boolean removed = parent.removed() || roots.contains(id);
                if (removed && !id.isEmpty()) result.add(id);
                var values = item.path("propValue");
                if (values.isArray()) {
                    switch (item.path("component").asText()) {
                        case "Group" -> queue.add(new Children(values,removed));
                        case "DeTabs", "DeScreen" -> {
                            for (var tab : values) if (tab.path("componentData").isArray())
                                queue.add(new Children(tab.get("componentData"),removed));
                        }
                        case "VQuery" -> {
                            if (removed) for (var condition : values) {
                                String conditionId = condition.path("id").asText("");
                                if (!conditionId.isEmpty()) result.add(conditionId);
                                bounded(result);
                            }
                        }
                    }
                }
                bounded(result);
            }
        }
        return result;
    }

    private static void bounded(Set<String> ids) {
        if (ids.size() > MAX_REFERENCES)
            throw new InvalidAnswer("This removal contains too many nested components or filter conditions. Remove smaller groups separately.");
    }

    static boolean canDelete(Component item) {
        return item != null && Boolean.TRUE.equals(item.deletable()) && !Boolean.TRUE.equals(item.locked());
    }

    static void placement(Map<String,Object> values) {
        if (!values.containsKey(PLACEMENT)) return;
        if (values.get(PLACEMENT) instanceof Map<?, ?> bounds) DashboardAdditionGrid.requireRectangle(bounds);
        else if (!(values.get(PLACEMENT) instanceof String position && Set.of("top", "auto").contains(position)))
            throw new InvalidAnswer("Use /placement top, auto or an exact dashboardGrid rectangle with x, y, sizeX and sizeY.");
    }

    static Set<String> check(List<NativeChange> changes, int existing, Predicate<String> deletable) {
        var removed = new HashSet<String>();
        int additions = 0;
        for (var change : changes) {
            if (change == null || change.op() == null) throw new InvalidAnswer("Specify a valid operation.");
            if (DELETE.equals(change.op())) {
                if (!"componentData".equals(change.scope()) || change.id() == null || change.values() != null
                        || change.relativeTo() != null || change.place() != null || !deletable.test(change.id())
                        || !removed.add(change.id()))
                    throw new InvalidAnswer("Delete one distinct current component using only op, scope and id. Choose an item marked deletable.");
            } else if (addition(change)) {
                additions++;
            }
        }
        if (existing + additions - removed.size() > 128)
            throw new InvalidAnswer("The resulting layer exceeds the 128-component editor limit.");
        if (removed.isEmpty()) return removed;
        for (var change : changes) {
            if (DELETE.equals(change.op())) continue;
            if (removed.contains(change.id()) || removed.contains(change.relativeTo()))
                throw new InvalidAnswer("A component being deleted cannot also be edited, reordered or used as a layer anchor.");
            if (addition(change) && (change.values() == null || !change.values().containsKey(PLACEMENT)))
                throw new InvalidAnswer("Keep both requested edits. When deleting and adding in the same proposal, put /placement in every new component's values. Use top for the first row or auto if no position was requested.");
            if (change.values() != null && change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> rows) {
                for (var row : rows) {
                    if (row instanceof Map<?,?> condition && condition.get("targets") instanceof Map<?,?> targets
                            && !Collections.disjoint(removed, targets.keySet()))
                        throw new InvalidAnswer("Do not bind a new query condition to a component being deleted.");
                }
            }
        }
        return removed;
    }

    private static boolean addition(NativeChange change) {
        return NativeChartBindings.ADD_QUERY.equals(change.op()) || NativeComponentAdditions.OP.equals(change.op());
    }
}
