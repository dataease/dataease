package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.DashboardGrid;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DashboardPlacement;
import io.dataease.api.ai.conversation.AiVisualizationDtos.GridItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Native dashboard grid, in the coordinate system of one editor container. */
final class DashboardGridLayout {
    private DashboardGridLayout() { }

    static final class Conflict extends RuntimeException {
        private final String reason;
        private final List<String> ids;

        private Conflict(String reason, String... ids) {
            super(reason);
            this.reason = reason;
            this.ids = List.of(ids);
        }

        String reason() { return reason; }
        List<String> ids() { return ids; }
    }

    static List<DashboardPlacement> resolve(DashboardGrid grid, String layout, List<String> trendIds) {
        if (grid == null || grid.columns() < 1 || grid.items() == null || grid.items().size() > 128
                || layout == null || !Set.of("keep", "overview", "trend", "comparison", "firstGridRow").contains(layout)) {
            throw new Conflict("invalid_grid");
        }
        var ids = new HashSet<String>();
        for (var item : grid.items()) {
            if (item == null || item.id() == null || item.id().isBlank() || !ids.add(item.id())) {
                throw new Conflict("invalid_grid");
            }
            requireInBounds(original(item), grid.columns());
        }
        var original = grid.items().stream().map(DashboardGridLayout::original).toList();
        if ("keep".equals(layout)) {
            requireDisjoint(original);
            return original;
        }

        var fixed = grid.items().stream().filter(item -> !item.movable()).map(DashboardGridLayout::original).toList();
        requireDisjoint(fixed);
        var movable = grid.items().stream().filter(GridItem::movable)
                .sorted(Comparator.comparingInt(GridItem::y).thenComparingInt(GridItem::x)).toList();
        List<DashboardPlacement> arranged;
        if ("comparison".equals(layout)) {
            arranged = new ArrayList<>(fixed);
            for (var item : movable) {
                int width = Math.min(item.sizeX(), Math.max(1, grid.columns() / 2));
                arranged.add(firstFit(item, width, grid.columns(), arranged, List.of(), 1, false));
            }
        } else {
            boolean physicalFirstRow = "firstGridRow".equals(layout);
            if (physicalFirstRow) {
                for (var item : grid.items()) {
                    if (item.indicator() && !item.movable() && item.y() != 1) {
                        throw new Conflict("first_grid_row", item.id());
                    }
                }
            }
            var trends = trendIds == null ? Set.<String>of() : new HashSet<>(trendIds);
            var priority = movable.stream().filter(item -> "trend".equals(layout)
                    ? trends.contains(item.id()) : item.indicator()).toList();
            if (priority.isEmpty() && firstCollision(original) == null) return original;
            arranged = prioritize(grid.columns(), movable, priority, fixed, physicalFirstRow);
        }

        arranged.forEach(rect -> requireInBounds(rect, grid.columns()));
        requireDisjoint(arranged);
        var byId = new HashMap<String, DashboardPlacement>();
        arranged.forEach(rect -> byId.put(rect.id(), rect));
        return grid.items().stream().map(item -> byId.get(item.id())).toList();
    }

    /** Diagnose a rejected proposal. Keep its explicit rectangles and move only obstructing siblings down. */
    static List<DashboardPlacement> shiftBlockers(DashboardGrid proposal, Set<String> explicit) {
        var occupied = new ArrayList<DashboardPlacement>();
        var movable = new ArrayList<DashboardPlacement>();
        for (GridItem item : proposal.items()) {
            var rect = original(item);
            requireInBounds(rect, proposal.columns());
            if (!item.movable() || explicit.contains(item.id())) occupied.add(rect);
            else movable.add(rect);
        }
        requireDisjoint(occupied);
        var blocked = new ArrayList<DashboardPlacement>();
        for (var rect : movable) {
            if (occupied.stream().anyMatch(other -> overlaps(rect, other))) blocked.add(rect);
            else occupied.add(rect);
        }
        var shifted = new ArrayList<DashboardPlacement>();
        for (var rect : blocked) {
            long lastRow = (long) Integer.MAX_VALUE - rect.sizeY() + 1;
            DashboardPlacement free = null;
            for (long y : availableRows(occupied, (long) rect.y() + 1, lastRow)) {
                if (y > lastRow) break;
                var candidate = new DashboardPlacement(rect.id(), rect.x(), (int) y, rect.sizeX(), rect.sizeY());
                if (occupied.stream().noneMatch(other -> overlaps(candidate, other))) {
                    free = candidate;
                    break;
                }
            }
            if (free == null) throw new Conflict("no_space", rect.id());
            occupied.add(free);
            shifted.add(free);
        }
        return List.copyOf(shifted);
    }

    private static List<DashboardPlacement> prioritize(int columns, List<GridItem> movable, List<GridItem> priority,
                                                       List<DashboardPlacement> fixed, boolean physicalFirstRow) {
        var used = new ArrayList<>(fixed);
        var priorityIds = new HashSet<String>();
        priority.forEach(item -> priorityIds.add(item.id()));
        var otherPositions = movable.stream().filter(item -> !priorityIds.contains(item.id()))
                .map(DashboardGridLayout::original).toList();
        long firstRow = 1;
        if (!priority.isEmpty()) {
            var chosen = firstContentRow(priority, columns, fixed, otherPositions, physicalFirstRow);
            if (chosen.isEmpty()) {
                if (physicalFirstRow) {
                    var blocked = new ArrayList<>(priority.stream().map(GridItem::id).toList());
                    fixed.stream().filter(rect -> rect.y() == 1).map(DashboardPlacement::id).forEach(blocked::add);
                    throw new Conflict("first_grid_row", blocked.toArray(String[]::new));
                }
                // A template can continue onto subsequent rows when the original card widths exceed one row.
                var compact = new ArrayList<>(fixed);
                var aligned = new ArrayList<>(fixed);
                for (var item : priority) {
                    aligned.add(firstFit(item, item.sizeX(), columns, aligned, otherPositions, 1, true));
                    compact.add(firstFit(item, item.sizeX(), columns, compact, List.of(), 1, false));
                }
                var preferred = aligned.subList(fixed.size(), aligned.size());
                var packed = compact.subList(fixed.size(), compact.size());
                chosen = firstRowCount(packed) > firstRowCount(preferred) ? packed : preferred;
            }
            used.addAll(chosen);
            firstRow = chosen.stream().mapToInt(DashboardPlacement::y).min().orElseThrow();
        }

        // Reserve every unaffected original position before relocating any displaced analysis chart.
        var displaced = new ArrayList<GridItem>();
        for (var item : movable) {
            if (priorityIds.contains(item.id())) continue;
            var rect = original(item);
            if (rect.y() >= firstRow && used.stream().noneMatch(other -> overlaps(rect, other))) {
                used.add(rect);
            } else {
                displaced.add(item);
            }
        }
        for (var item : displaced) {
            used.add(firstFit(item, item.sizeX(), columns, used, List.of(), firstRow, true));
        }
        return used;
    }

    private static List<DashboardPlacement> firstContentRow(List<GridItem> priority, int columns,
                                                             List<DashboardPlacement> fixed,
                                                             List<DashboardPlacement> otherPositions,
                                                             boolean physicalFirstRow) {
        if (priority.stream().mapToLong(GridItem::sizeX).sum() > columns) return List.of();
        var rows = availableRows(fixed, 1, physicalFirstRow ? 1 : Integer.MAX_VALUE);
        for (long y : rows) {
            // Keep natural gaps and untouched neighbours when possible; close gaps before wrapping to another row.
            for (boolean align : List.of(true, false)) {
                var placed = new ArrayList<>(fixed);
                for (var item : priority) {
                    var rect = findPosition(item, item.sizeX(), columns, placed, align ? otherPositions : List.of(), y, y, align);
                    if (rect == null) break;
                    placed.add(rect);
                }
                if (placed.size() - fixed.size() == priority.size()) return placed.subList(fixed.size(), placed.size());
            }
        }
        return List.of();
    }

    private static long firstRowCount(List<DashboardPlacement> group) {
        int firstRow = group.stream().mapToInt(DashboardPlacement::y).min().orElseThrow();
        return group.stream().filter(rect -> rect.y() == firstRow).count();
    }

    private static DashboardPlacement original(GridItem item) {
        return new DashboardPlacement(item.id(), item.x(), item.y(), item.sizeX(), item.sizeY());
    }

    private static DashboardPlacement firstFit(GridItem item, int width, int columns, List<DashboardPlacement> used,
                                                List<DashboardPlacement> otherPositions, long minY,
                                                boolean preferOriginalColumn) {
        var rect = findPosition(item, width, columns, used, otherPositions, minY, Integer.MAX_VALUE, preferOriginalColumn);
        if (rect == null) throw new Conflict("no_space", item.id());
        return rect;
    }

    // Available space can first appear only at minY or just below an occupied rectangle.
    // Search obstacle edges instead of iterating the unbounded number of dashboard rows.
    private static TreeSet<Long> availableRows(List<DashboardPlacement> used, long minY, long maxY) {
        var rows = new TreeSet<Long>();
        rows.add(minY);
        for (var rect : used) {
            long below = (long) rect.y() + rect.sizeY();
            if (below > minY && below <= maxY) rows.add(below);
        }
        return rows;
    }

    private static DashboardPlacement findPosition(GridItem item, int width, int columns, List<DashboardPlacement> used,
                                                    List<DashboardPlacement> otherPositions, long minY, long maxY,
                                                    boolean preferOriginalColumn) {
        var byColumn = used.stream().sorted(Comparator.comparingInt(DashboardPlacement::x)).toList();
        var allPositions = new ArrayList<>(used);
        allPositions.addAll(otherPositions);
        allPositions.sort(Comparator.comparingInt(DashboardPlacement::x));
        for (long y : availableRows(used, minY, maxY)) {
            if (y + item.sizeY() - 1 > Integer.MAX_VALUE) break;
            var candidate = new DashboardPlacement(item.id(), item.x(), (int) y, width, item.sizeY());
            // On the first available row prefer a slot which leaves the other charts in place.
            for (var obstacles : otherPositions.isEmpty() ? List.of(byColumn) : List.of(allPositions, byColumn)) {
                if (preferOriginalColumn && obstacles.stream().noneMatch(other -> overlaps(candidate, other))) return candidate;
                long x = 1;
                for (var rect : obstacles) {
                    if ((long) rect.y() + rect.sizeY() <= y || rect.y() >= y + item.sizeY()) continue;
                    if (x + width <= rect.x()) break;
                    x = Math.max(x, (long) rect.x() + rect.sizeX());
                }
                if (x + width - 1 <= columns) {
                    return new DashboardPlacement(item.id(), (int) x, (int) y, width, item.sizeY());
                }
            }
        }
        return null;
    }

    private static void requireInBounds(DashboardPlacement rect, int columns) {
        if (rect.x() < 1 || rect.y() < 1 || rect.sizeX() < 1 || rect.sizeY() < 1
                || (long) rect.x() + rect.sizeX() - 1 > columns
                || (long) rect.y() + rect.sizeY() - 1 > Integer.MAX_VALUE) {
            throw new Conflict("out_of_bounds", rect.id());
        }
    }

    private static boolean overlaps(DashboardPlacement a, DashboardPlacement b) {
        return (long) a.x() < (long) b.x() + b.sizeX() && (long) b.x() < (long) a.x() + a.sizeX()
                && (long) a.y() < (long) b.y() + b.sizeY() && (long) b.y() < (long) a.y() + a.sizeY();
    }

    private static Conflict firstCollision(List<DashboardPlacement> items) {
        for (int i = 0; i < items.size(); i++) {
            var a = items.get(i);
            for (int j = i + 1; j < items.size(); j++) {
                var b = items.get(j);
                if (overlaps(a, b)) return new Conflict("overlap", a.id(), b.id());
            }
        }
        return null;
    }

    private static void requireDisjoint(List<DashboardPlacement> items) {
        var collision = firstCollision(items);
        if (collision != null) throw collision;
    }
}
