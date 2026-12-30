package io.dataease.ai.scene.visualization;

import io.dataease.ai.scene.visualization.VisualizationArrangement.Rect;
import io.dataease.ai.scene.visualization.VisualizationArrangement.Slot;

import java.util.*;

/** Lay out new data content within the usable part of an existing screen. All sizes are design pixels. */
final class ScreenContentFit {
    private final CreationSurface surface;
    private final double left, width;
    private final int gap;
    private final Map<String, Rect> original;
    private final Map<String, Rect> result;

    ScreenContentFit(double width, double height, double left, Map<String, Rect> original) {
        this.surface = new CreationSurface(false, (int) width, (int) height, 0);
        this.left = Math.floor(left);
        this.width = Math.floor(width - this.left * 2);
        this.gap = surface.gap();
        this.original = original;
        this.result = new LinkedHashMap<>(original);
    }

    Map<String, Rect> fit(List<Slot> layer, List<Slot> metrics, List<Slot> analysis, Map<String, Double> queryWidths,
                          Map<String, Double> queryHeights, Map<String, List<ScreenQueryBand>> queryBreaks) {
        var movable = new LinkedHashSet<>(metrics);
        movable.addAll(analysis);
        var queries = layer.stream().filter(s -> s.movable() && "VQuery".equals(s.kind())).toList();
        movable.addAll(queries);
        var headers = layer.stream().filter(s -> s.movable() && s.addedInBatch() && s.pageHeader()).toList();
        if (headers.size() > 1) return null;
        movable.addAll(headers);
        boolean expanded = queries.stream().anyMatch(s -> queryHeights.getOrDefault(s.alias(), 0d) > s.original().height());
        if (width <= 0 || !expanded && movable.stream().noneMatch(Slot::addedInBatch)
                || layer.stream().anyMatch(s -> s.addedInBatch() && !movable.contains(s))) return null;
        // A pending addition has no established geometry. Keep the original outer gutter
        // and title or footer. Never treat a locked tile as spare space.
        var existing = movable.stream().filter(s -> !s.addedInBatch()).map(s -> original.get(s.alias())).toList();
        // A chart plus its filters can be the first content on an empty screen.
        // With no established rows, reserve the outer margins and avoid guessing around fixed content.
        if (existing.isEmpty() && layer.stream().anyMatch(s -> !movable.contains(s) && !s.decorative())) return null;
        double first = existing.stream().mapToDouble(Rect::y).min().orElse(surface.margin());
        double last = existing.stream().mapToDouble(r -> r.y() + r.height()).max().orElse(surface.height() - surface.margin());
        double y = Math.min(surface.margin(), Math.max(0, first));
        double bottom = surface.height() - Math.clamp(surface.height() - last, 0, surface.margin());
        for (Slot fixed : layer) {
            if (movable.contains(fixed) || fixed.decorative()) continue;
            Rect r = original.get(fixed.alias());
            if (r.y() + r.height() <= first) y = Math.max(y, r.y() + r.height() + gap);
            else if (r.y() >= last) bottom = Math.min(bottom, r.y() - gap);
            else return null;
        }
        y = Math.ceil(y);
        if (!headers.isEmpty()) {
            var header = headers.getFirst();
            var bounds = original.get(header.alias());
            boolean edge = bounds.x() == 0 && bounds.width() == surface.width();
            double top = edge && y <= surface.margin() ? 0 : y;
            result.put(header.alias(), new Rect(edge ? 0 : left, top, edge ? surface.width() : width, bounds.height()));
            y = top + bounds.height() + gap;
        }
        var order = Comparator.comparing(Slot::addedInBatch)
                .thenComparingDouble(s -> original.get(s.alias()).y())
                .thenComparingDouble(s -> original.get(s.alias()).x());
        var cards = metrics.stream().sorted(order).toList();
        int perLine = capacity(surface.indicatorWidth(), 6);
        if (!cards.isEmpty() && perLine == 0) return null;
        if (!cards.isEmpty()) {
            int rows = Math.ceilDiv(cards.size(), perLine);
            for (int row = 0; row < rows; row++) {
                var members = cards.subList(cards.size() * row / rows, cards.size() * (row + 1) / rows);
                row(members, y, surface.indicatorHeight(), false);
                y += surface.indicatorHeight() + gap;
            }
        }
        for (var slot : queries.stream().sorted(order).toList()) {
            double requested = queryWidths.getOrDefault(slot.alias(), width);
            double h = Math.max(80, ScreenQueryBand.minimum(width, requested,
                    queryHeights.getOrDefault(slot.alias(), 0d), queryBreaks.get(slot.alias())));
            if (!Double.isFinite(h)) return null;
            if (!slot.addedInBatch()) h = Math.max(h, original.get(slot.alias()).height());
            result.put(slot.alias(), new Rect(left, y, width, h));
            y += h + gap;
        }
        double available = Math.floor(bottom - y);
        if (analysis.isEmpty()) return available + gap >= 0 ? result : null;
        if (available < surface.chartHeight()) return null;
        // Inserting just filters/cards must not flatten a hero chart with a stack alongside it.
        if (analysis.stream().noneMatch(Slot::addedInBatch) && keepColumns(analysis, y, available)) return result;
        int columns = capacity(surface.chartWidth(), 4);
        int maxRows = (int) ((available + gap) / (surface.chartHeight() + gap));
        if (analysis.size() > columns * maxRows) return null;
        var charts = new ArrayList<>(analysis.stream().sorted(order).toList());
        var hero = charts.stream().filter(s -> !s.addedInBatch()).max(Comparator.comparingDouble(s -> {
            var r = original.get(s.alias());
            return r.width() * r.height();
        })).orElse(charts.getFirst());
        charts.remove(hero);
        charts.addFirst(hero);
        if (charts.size() == 3 && columns >= 2 && maxRows >= 2) {
            double side = Math.max(surface.chartWidth(), Math.floor((width - gap) / 3));
            double split = Math.floor((available - gap) / 2);
            result.put(hero.alias(), new Rect(left, y, width - side - gap, available));
            result.put(charts.get(1).alias(), new Rect(left + width - side, y, side, split));
            result.put(charts.get(2).alias(), new Rect(left + width - side, y + split + gap, side, available - split - gap));
            return result;
        }
        int rows = Math.clamp((int) Math.round(Math.sqrt(charts.size() * available * 1.75 / width)),
                Math.ceilDiv(charts.size(), columns), Math.min(maxRows, charts.size()));
        double usable = available - (rows - 1) * gap;
        for (int row = 0; row < rows; row++) {
            double top = Math.floor(usable * row / rows);
            double end = Math.floor(usable * (row + 1) / rows);
            var members = charts.subList(charts.size() * row / rows, charts.size() * (row + 1) / rows);
            row(members, y + top + gap * row, end - top, row == 0 && members.size() < columns);
        }
        return result;
    }

    private int capacity(int minWidth, int max) {
        return Math.min(max, (int) ((width + gap) / (minWidth + gap)));
    }

    private boolean keepColumns(List<Slot> charts, double top, double available) {
        double first = charts.stream().mapToDouble(s -> original.get(s.alias()).y()).min().orElseThrow();
        double last = charts.stream().map(s -> original.get(s.alias())).mapToDouble(r -> r.y() + r.height()).max().orElseThrow();
        double ratio = (available + gap) / (last - first + gap);
        for (Slot slot : charts) {
            var r = original.get(slot.alias());
            double from = Math.round((r.y() - first) * ratio);
            double to = Math.round((r.y() + r.height() + gap - first) * ratio) - gap;
            if (to - from < surface.chartHeight() || r.width() < surface.chartWidth()) return false;
            result.put(slot.alias(), new Rect(r.x(), top + from, r.width(), to - from));
        }
        return true;
    }

    private void row(List<Slot> row, double y, double h, boolean emphasize) {
        double content = width - (row.size() - 1) * gap;
        int bonus = emphasize ? 1 : 0;
        for (int i = 0; i < row.size(); i++) {
            double from = i == 0 ? 0 : Math.floor(content * (i + bonus) / (row.size() + bonus));
            double to = Math.floor(content * (i + 1 + bonus) / (row.size() + bonus));
            result.put(row.get(i).alias(), new Rect(left + from + gap * i, y, to - from, h));
        }
    }
}
