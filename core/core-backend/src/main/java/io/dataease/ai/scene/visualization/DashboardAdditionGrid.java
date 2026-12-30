package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Verify both sides of a dashboard insertion against the unsaved editor layer before delivery. */
final class DashboardAdditionGrid {
    private static final Set<String> COORDINATES = Set.of("x", "y", "sizeX", "sizeY");
    private static final Set<String> PATHS = Set.of("/x", "/y", "/sizeX", "/sizeY");
    private DashboardAdditionGrid() { }

    static boolean exact(NativeChange change) {
        return change.values() != null && change.values().get(NativeStructureEdits.PLACEMENT) instanceof Map<?, ?>;
    }

    private static int coordinate(Object value) {
        if (!(value instanceof Number n) || n.intValue() < 1 || n.intValue() != n.doubleValue())
            throw invalid("Grid coordinates and sizes must be positive integers.");
        return n.intValue();
    }

    static void requireRectangle(Map<?, ?> values) {
        if (!values.keySet().equals(COORDINATES)) throw invalid("For /placement provide x, y, sizeX and sizeY.");
        values.values().forEach(DashboardAdditionGrid::coordinate);
    }

    /** Give top filter bars their native size before checking a batch that also pins dashboard rectangles. */
    static List<NativeChange> resolveTop(Open open, List<NativeChange> changes) {
        var grid = open.dashboardGrid();
        if (grid == null || !"dashboard".equals(open.canvasType()) || changes == null
                || changes.stream().noneMatch(c -> exact(c) || "set".equals(c.op()) && c.values() != null
                        && "componentData".equals(c.scope()) && !Collections.disjoint(PATHS, c.values().keySet()))) {
            return changes;
        }
        var removed = changes.stream().filter(c -> NativeStructureEdits.DELETE.equals(c.op()))
                .map(NativeChange::id).collect(Collectors.toSet());
        var result = new ArrayList<>(changes);
        int row = 1;
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!NativeChartBindings.ADD_QUERY.equals(change.op()) || change.values() == null
                    || !"top".equals(change.values().get(NativeStructureEdits.PLACEMENT))
                    || !(change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> conditions)) continue;

            // The native template is four rows tall. A replaced full-width strip can be reused down to
            // three rows per group of four conditions, exactly as in the editor's top insertion.
            int minimum = Math.max(3, Math.ceilDiv(conditions.size(), 4) * 3);
            int height = Math.max(4, minimum);
            for (var old : grid.items()) {
                if (removed.contains(old.id()) && old.x() == 1 && old.y() == row && old.sizeX() == grid.columns()
                        && old.sizeY() >= minimum && old.sizeY() < height) height = old.sizeY();
            }
            var values = new LinkedHashMap<>(change.values());
            values.put(NativeStructureEdits.PLACEMENT, Map.of("x", 1, "y", row, "sizeX", grid.columns(), "sizeY", height));
            result.set(i, new NativeChange(change.op(), change.scope(), change.id(), values, change.relativeTo(), change.place()));
            row += height;
        }
        return result;
    }

    static void validate(Open open, List<String> unavailable, List<NativeChange> changes, Set<String> removed) {
        boolean moved = changes.stream().anyMatch(c -> "set".equals(c.op()));
        var grid = open.dashboardGrid();
        if (!moved && changes.stream().noneMatch(DashboardAdditionGrid::exact)) {
            // Automatic insertions are positioned against the surviving layer by the
            // editor. Reject an invalid base here so it can be corrected before delivery.
            if (grid != null && "dashboard".equals(open.canvasType())) {
                var survivors = grid.items().stream().filter(item -> !removed.contains(item.id())).toList();
                verifyRectangles(grid.columns(), survivors, List.of(), Function.identity());
            }
            return;
        }
        if (!"dashboard".equals(open.canvasType()) || grid == null)
            throw invalid("An exact placement requires the current dashboardGrid.");
        if (moved && changes.stream().noneMatch(c -> NativeComponentAdditions.OP.equals(c.op()) || NativeChartBindings.ADD_QUERY.equals(c.op())))
            throw invalid("For an add-and-arrange request retain the new component in the same changes array.");
        var existing = new LinkedHashMap<String, GridItem>();
        grid.items().stream().filter(i -> !removed.contains(i.id())).forEach(i -> existing.put(i.id(), i));
        var written = new HashMap<String, Set<String>>();
        for (var change : changes) {
            if (!"set".equals(change.op())) continue;
            var item = existing.get(change.id());
            var values = change.values();
            if (!"componentData".equals(change.scope()) || item == null || !item.movable() || unavailable.contains(item.id())
                    || change.relativeTo() != null || change.place() != null || values == null
                    || values.isEmpty() || !PATHS.containsAll(values.keySet()))
                throw invalid("Use set only for x, y, sizeX and sizeY of a movable existing dashboard item.");
            var paths = written.computeIfAbsent(item.id(), ignored -> new HashSet<>());
            if (!Collections.disjoint(paths, values.keySet())) throw invalid("Write each existing grid coordinate once.");
            paths.addAll(values.keySet());
            existing.put(item.id(), new GridItem(item.id(), coordinate(values.getOrDefault("/x", item.x())),
                    coordinate(values.getOrDefault("/y", item.y())), coordinate(values.getOrDefault("/sizeX", item.sizeX())),
                    coordinate(values.getOrDefault("/sizeY", item.sizeY())), item.movable(), item.indicator()));
        }
        verifyRectangles(grid.columns(), existing.values(), changes, Function.identity());
    }

    static void verifyRectangles(int columns, Collection<GridItem> existing, List<NativeChange> changes,
                                 Function<String, String> label) {
        if (changes.stream().anyMatch(c -> c.values() != null && "top".equals(c.values().get(NativeStructureEdits.PLACEMENT))))
            throw invalid("For a batch with exact coordinates, give the top insertion its exact rectangle and any necessary moves as well.");
        var items = new ArrayList<>(existing);
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!exact(change)) continue;
            var bounds = (Map<?, ?>)change.values().get(NativeStructureEdits.PLACEMENT);
            requireRectangle(bounds);
            // This identifier is local to the occupancy check and cannot collide with an editor ID.
            items.add(new GridItem("add:" + (i + 1), coordinate(bounds.get("x")), coordinate(bounds.get("y")),
                    coordinate(bounds.get("sizeX")), coordinate(bounds.get("sizeY")), false, false));
        }
        try {
            DashboardGridLayout.resolve(new DashboardGrid(columns, items), "keep", List.of());
        } catch (DashboardGridLayout.Conflict conflict) {
            String targets = conflict.ids().stream().map(id -> items.stream().filter(i -> i.id().equals(id))
                    .findFirst().map(i -> label.apply(id) + " (columns " + i.x() + "–" + ((long) i.x() + i.sizeX() - 1)
                            + ", rows " + i.y() + "–" + ((long) i.y() + i.sizeY() - 1) + ")")
                    .orElseGet(() -> label.apply(id))).collect(Collectors.joining(", "));
            throw invalid("Grid " + conflict.reason() + " " + targets
                    + ". Return the complete batch with non-overlapping rectangles within the dashboard columns.");
        }
    }

    private static InvalidAnswer invalid(String message) { return new InvalidAnswer(message); }
}
