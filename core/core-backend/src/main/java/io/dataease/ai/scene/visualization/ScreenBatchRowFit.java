package io.dataease.ai.scene.visualization;

import io.dataease.ai.scene.visualization.VisualizationArrangement.Rect;
import io.dataease.ai.scene.visualization.VisualizationArrangement.Slot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Fit peers inside the proposed row envelope when an automatic screen reflow reused a column. */
final class ScreenBatchRowFit {
    private record Band(double top, double height) { }

    static void fit(Collection<Slot> directory, Map<String, Rect> positions, Set<String> proposed) {
        var bands = new LinkedHashMap<Band, List<Slot>>();
        for (var slot : directory) {
            var r = positions.get(slot.alias());
            if ("UserView".equals(slot.kind())) {
                bands.computeIfAbsent(new Band(r.y(), r.height()), unused -> new ArrayList<>()).add(slot);
            }
        }
        for (var row : bands.values()) fitRow(row, positions, proposed);
    }

    private static void fitRow(List<Slot> row, Map<String, Rect> positions, Set<String> proposed) {
        if (row.size() < 2 || row.stream().noneMatch(Slot::addedInBatch)) return;
        var first = row.getFirst();
        var width = positions.get(first.alias()).width();
        if (row.stream().anyMatch(s -> !s.movable() || !proposed.contains(s.alias())
                || !Objects.equals(s.type(), first.type()) || Math.abs(positions.get(s.alias()).width() - width) > 1)) return;

        // Keep the model's spatial order. A proposed duplicate follows the existing occupant of its column.
        row.sort(Comparator.comparingDouble((Slot s) -> positions.get(s.alias()).x()).thenComparing(Slot::addedInBatch));
        double left = positions.get(row.getFirst().alias()).x(), right = left, gap = Double.POSITIVE_INFINITY;
        boolean duplicate = false;
        Rect previous = null;
        for (var slot : row) {
            var r = positions.get(slot.alias());
            if (previous != null) {
                if (r.x() == previous.x()) {
                    if (!slot.addedInBatch()) return;
                    duplicate = true;
                }
                else if (r.x() >= right) gap = Math.min(gap, r.x() - right);
                else return;
            }
            right = Math.max(right, r.x() + r.width());
            previous = r;
        }
        if (!duplicate || !Double.isFinite(gap)) return;
        double available = right - left - gap * (row.size() - 1);
        double minimumWidth = "indicator".equals(first.type()) ? CreationLayoutAgent.INDICATOR_WIDTH : CreationLayoutAgent.CHART_WIDTH;
        if (available < row.size() * minimumWidth) return;
        for (int i = 0; i < row.size(); i++) {
            var slot = row.get(i);
            var r = positions.get(slot.alias());
            double start = Math.floor(available * i / row.size());
            double end = i + 1 == row.size() ? available : Math.floor(available * (i + 1) / row.size());
            positions.put(slot.alias(), new Rect(left + start + gap * i, r.y(), end - start, r.height()));
        }
    }

    private ScreenBatchRowFit() { }
}
