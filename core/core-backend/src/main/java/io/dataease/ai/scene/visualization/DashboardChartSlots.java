package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.Component;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DashboardPlacement;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Vacant dashboard rectangles that line up with an existing data chart and share its size. */
final class DashboardChartSlots {
    private static final Set<String> NON_ANALYSIS_CHARTS = Set.of("indicator", "rich-text", "picture-group", "VQuery");

    private DashboardChartSlots() { }

    static List<Map<String, Integer>> slots(Open open, List<String> unavailable) {
        var grid = open.dashboardGrid();
        if (!"dashboard".equals(open.canvasType()) || grid == null || open.components() == null) return List.of();

        List<DashboardPlacement> occupied;
        try {
            occupied = DashboardGridLayout.resolve(grid, "keep", List.of());
        } catch (DashboardGridLayout.Conflict invalidGrid) {
            // A draft with conflicting geometry has no verified slots until the proposed layout resolves it.
            return List.of();
        }
        Set<String> chartIds = open.components().stream()
                .filter(c -> c.datasetId() != null && !c.datasetId().isBlank() && !unavailable.contains(c.id()))
                .filter(c -> !Boolean.FALSE.equals(c.filterTarget()) && c.type() != null && !NON_ANALYSIS_CHARTS.contains(c.type()))
                .map(Component::id).collect(Collectors.toSet());
        var charts = occupied.stream().filter(rect -> chartIds.contains(rect.id())).toList();
        if (charts.isEmpty()) return List.of();
        int firstRow = charts.stream().mapToInt(DashboardPlacement::y).min().orElseThrow();
        long bottom = charts.stream().mapToLong(rect -> (long) rect.y() + rect.sizeY()).max().orElseThrow();
        var holes = new HashSet<DashboardPlacement>();
        for (var chart : charts) {
            int x = chart.x(), y = chart.y(), w = chart.sizeX(), h = chart.sizeY();
            for (var offset : new long[][]{{-w, 0}, {w, 0}, {0, -h}, {0, h}}) {
                long left = x + offset[0];
                long top = y + offset[1];
                if (left < 1 || left + w - 1 > grid.columns() || top < firstRow || top + h > bottom) continue;
                var candidate = new DashboardPlacement("", (int) left, (int) top, w, h);
                if (occupied.stream().noneMatch(other -> DashboardGridLayout.overlaps(candidate, other))) {
                    holes.add(candidate);
                }
            }
        }
        return holes.stream().sorted(Comparator.comparingInt(DashboardPlacement::y)
                        .thenComparingInt(DashboardPlacement::x).thenComparingInt(DashboardPlacement::sizeX)
                        .thenComparingInt(DashboardPlacement::sizeY))
                .limit(8)
                .map(rect -> Map.of("x", rect.x(), "y", rect.y(), "sizeX", rect.sizeX(), "sizeY", rect.sizeY()))
                .toList();
    }

    static List<NativeChange> resolveAuto(Open open, List<NativeChange> changes, List<String> unavailable) {
        if (changes.size() != 1) return changes;
        var add = changes.getFirst();
        var values = add.values();
        if (!NativeComponentAdditions.OP.equals(add.op()) || values == null
                || !"UserView".equals(values.get("/component")) || "indicator".equals(values.get("/innerType"))
                || !(values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?>)
                || !"auto".equals(values.get(NativeStructureEdits.PLACEMENT))) return changes;
        var slots = slots(open, unavailable);
        if (slots.size() != 1) return changes;
        var placed = new LinkedHashMap<>(values);
        placed.put(NativeStructureEdits.PLACEMENT, slots.getFirst());
        return List.of(new NativeChange(add.op(), add.scope(), add.id(), placed, add.relativeTo(), add.place()));
    }
}
