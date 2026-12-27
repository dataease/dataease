package io.dataease.ai.scene.visualization;

import io.dataease.ai.scene.visualization.VisualizationArrangement.Rect;
import io.dataease.ai.scene.visualization.VisualizationArrangement.Slot;

import java.util.*;

/** Layout choices offered by the editor's preset button, using only the current layer's native geometry. */
final class NativeLayoutPreset {
    private static final Set<String> METRICS = Set.of("indicator", "gauge", "liquid");
    private static final Set<String> TRENDS = Set.of("line", "area", "area-stack");
    private static final Set<String> DECORATIVE_VIEWS = Set.of("rich-text", "picture-group");
    record Candidate(String outcome, String reason, List<String> focus, Map<String, Rect> positions) { }

    private final boolean dashboard;
    private final double height;
    private final List<Slot> layer;
    private final List<Slot> charts;
    private final List<Slot> metrics;
    private final List<Slot> analysis;
    private final double left;
    private final double availableWidth;

    NativeLayoutPreset(Collection<Slot> slots, boolean dashboard, double width, double height) {
        this.dashboard = dashboard;
        this.height = height;
        layer = List.copyOf(slots);
        charts = layer.stream().filter(s -> s.movable() && "UserView".equals(s.kind())
                        && s.type() != null && !DECORATIVE_VIEWS.contains(s.type()))
                .sorted(Comparator.comparingDouble((Slot s) -> s.original().y())
                        .thenComparingDouble(s -> s.original().x())).toList();
        metrics = charts.stream().filter(s -> METRICS.contains(s.type())).toList();
        analysis = charts.stream().filter(s -> !METRICS.contains(s.type())).toList();
        // Screens keep their existing outer gutter; dashboards use the native column span.
        left = dashboard ? 1 : Math.max(0, Math.min(width / 8, charts.stream()
                .mapToDouble(s -> s.original().x()).min().orElse(0)));
        availableWidth = dashboard ? width : width - left * 2;
    }

    Candidate resolve(String preset, Map<String, Rect> original) {
        var rows = new ArrayList<List<Slot>>();
        List<Slot> focus;
        String requirement;
        switch (preset) {
            case "overview" -> {
                focus = metrics;
                requirement = "先放置指标卡，再排列分析图表。";
                append(rows, metrics, 4);
                append(rows, analysis, 2);
            }
            case "trend" -> {
                focus = analysis.stream().filter(s -> s.timeDimension() || TRENDS.contains(s.type()))
                        .min(Comparator.comparingInt(s -> TRENDS.contains(s.type()) ? (s.timeDimension() ? 0 : 1) : 2))
                        .stream().toList();
                requirement = "将时间或趋势图放在最前，宽度至少为可用宽度的四分之三。";
                append(rows, focus, 1);
                append(rows, analysis.stream().filter(s -> !focus.contains(s)).toList(), 2);
                append(rows, metrics, 4);
            }
            case "comparison" -> {
                var peers = analysis.size() >= 2 ? analysis : metrics;
                focus = comparisonPair(peers);
                requirement = "将两张可对比的同类图表放在最前，并排排列，宽高相同。";
                append(rows, focus, 2);
                append(rows, analysis.stream().filter(s -> !focus.contains(s)).toList(), 2);
                append(rows, metrics.stream().filter(s -> !focus.contains(s)).toList(), 4);
            }
            default -> throw new IllegalArgumentException("Unsupported native layout preset");
        }
        var ids = focus.stream().map(Slot::alias).toList();
        if (focus.isEmpty()) return new Candidate("notApplicable", switch (preset) {
            case "overview" -> "当前没有可移动的指标卡。";
            case "trend" -> "当前没有可移动的原生趋势图或带时间维度的图表。";
            default -> "当前没有可移动的两张分析图表或两张指标卡可供对比。";
        }, ids, original);
        if (matches(preset, focus, original)) return new Candidate("matched", requirement, ids, original);
        double top = charts.stream().mapToDouble(s -> s.original().y()).min().orElseThrow();
        var fitted = fit(rows, original, top);
        // A layer can have a large unused top margin from earlier editing.
        if (fitted == null && !dashboard && top > 0) fitted = fit(rows, original, 0);
        if (fitted == null || !matches(preset, focus, fitted))
            return new Candidate("blocked", "受可用空间及固定组件限制，按此布局排列后无法维持可读的尺寸。", ids, original);
        return new Candidate("arranged", requirement, ids, fitted);
    }

    private static boolean query(Slot slot) {
        return "VQuery".equals(slot.kind());
    }

    // Preserve every other rectangle when an existing query row can host both sets of controls.
    private Map<String, Rect> shareQueryRow(Map<String, Rect> original, Map<String, Double> widths) {
        var added = layer.stream().filter(Slot::addedInBatch).toList();
        if (added.size() != 1 || !query(added.getFirst()) || !added.getFirst().movable()) return null;
        var next = added.getFirst();
        for (var slot : layer) {
            if (!query(slot) || !slot.movable() || slot.addedInBatch()) continue;
            var row = original.get(slot.alias());
            // The generated screen's one-line filter band is 80px. Prefer equal widths,
            // but allow a range picker to use spare room in the neighbouring band.
            double available = row.width() - 16;
            double minimum = Math.ceil(widths.getOrDefault(slot.alias(), row.width()));
            double nextMinimum = Math.ceil(widths.getOrDefault(next.alias(), row.width()));
            if (row.height() < 80 || minimum + nextMinimum > available) continue;
            double leftWidth = Math.clamp(Math.floor(available / 2), minimum, available - nextMinimum);
            var result = new LinkedHashMap<>(original);
            result.put(slot.alias(), new Rect(row.x(), row.y(), leftWidth, row.height()));
            result.put(next.alias(), new Rect(row.x() + leftWidth + 16, row.y(), available - leftWidth, row.height()));
            return result;
        }
        return null;
    }

    // On a full screen prefer resizing a single compatible row over shortening every chart.
    // A mixed row (for example bar + pie) can also take a sibling of either chart.
    private Map<String, Rect> shareChartRow(Map<String, Rect> original) {
        var added = layer.stream().filter(Slot::addedInBatch).toList();
        if (added.size() != 1 || !charts.contains(added.getFirst())) return null;
        var next = added.getFirst();
        var metric = metrics.contains(next);
        if (next.type().startsWith("table")) return null;
        var bands = new TreeMap<Double, List<Slot>>();
        for (var item : layer) {
            if (item.addedInBatch() || NativeScreenLayers.decoration(item.kind())) continue;
            bands.computeIfAbsent(original.get(item.alias()).y(), ignored -> new ArrayList<>()).add(item);
        }
        var peers = metric ? metrics : analysis;
        int minimumWidth = metric ? CreationLayoutAgent.INDICATOR_WIDTH : CreationLayoutAgent.CHART_WIDTH;
        int minimumHeight = metric ? CreationLayoutAgent.INDICATOR_HEIGHT : CreationLayoutAgent.CHART_HEIGHT;
        for (var row : bands.values()) {
            if (!row.stream().allMatch(peers::contains) || row.stream().anyMatch(s -> s.type().startsWith("table"))
                    || !metric && row.stream().noneMatch(s -> s.type().equals(next.type()))) continue;
            row.sort(Comparator.comparingDouble(s -> original.get(s.alias()).x()));
            var first = original.get(row.getFirst().alias());
            var last = original.get(row.getLast().alias());
            if (first.height() < minimumHeight || row.stream().anyMatch(s -> original.get(s.alias()).height() != first.height())) continue;
            double right = last.x() + last.width();
            double gap = 16;
            double content = right - first.x() - gap * row.size();
            if (content < (row.size() + 1) * minimumWidth) continue;
            var band = new Rect(first.x(), first.y(), right - first.x(), first.height());
            if (layer.stream().anyMatch(s -> !s.addedInBatch() && !row.contains(s)
                    && !NativeScreenLayers.decoration(s.kind()) && original.get(s.alias()).overlaps(band))) continue;
            var result = new LinkedHashMap<>(original);
            row.add(next);
            for (int i = 0; i < row.size(); i++) {
                double start = Math.floor(content * i / row.size());
                double end = Math.floor(content * (i + 1) / row.size());
                result.put(row.get(i).alias(), new Rect(first.x() + start + gap * i, first.y(), end - start, first.height()));
            }
            return result;
        }
        return null;
    }

    // Whole-page creation may place a tall main chart beside a stack of smaller charts.
    // Rebalance just that stack, including any vacancy left by a removal. A row-based fit
    // would mistake the main chart for an obstruction across every row of the stack.
    private Map<String, Rect> shareSideColumn(Map<String, Rect> original) {
        var added = layer.stream().filter(Slot::addedInBatch).toList();
        if (added.isEmpty() || added.stream().anyMatch(s -> !analysis.contains(s) || s.type().startsWith("table")))
            return null;
        var existing = analysis.stream().filter(slot -> !slot.addedInBatch()).toList();
        var main = existing.stream().map(s -> original.get(s.alias()))
                .max(Comparator.comparingDouble(r -> r.width() * r.height())).orElse(null);
        if (main == null) return null;
        for (var side : existing) {
            var first = original.get(side.alias());
            if (first.width() >= main.width() || first.width() < CreationLayoutAgent.CHART_WIDTH
                    || main.overlaps(first) || first.y() < main.y() || first.y() >= main.y() + main.height()) continue;
            var column = new Rect(first.x(), main.y(), first.width(), main.height());
            var stack = new ArrayList<Slot>();
            boolean available = true;
            for (var item : layer) {
                var r = original.get(item.alias());
                if (item.addedInBatch() || NativeScreenLayers.decoration(item.kind()) || !column.overlaps(r)) continue;
                if (!existing.contains(item) || item.type().startsWith("table") || r.x() != column.x()
                        || r.width() != column.width() || r.y() < column.y() || r.y() + r.height() > column.y() + column.height()) {
                    available = false;
                    break;
                }
                stack.add(item);
            }
            if (!available || stack.isEmpty()) continue;
            stack.sort(Comparator.comparingDouble(s -> original.get(s.alias()).y()));
            stack.addAll(added);
            int n = stack.size();
            double gap = Math.min(16, Math.floor((column.height() - n * CreationLayoutAgent.CHART_HEIGHT) / (n - 1)));
            if (gap < 4) continue;
            double content = column.height() - (n - 1) * gap;
            var result = new LinkedHashMap<>(original);
            for (int i = 0; i < n; i++) {
                double start = Math.floor(content * i / n);
                double end = Math.floor(content * (i + 1) / n);
                result.put(stack.get(i).alias(), new Rect(column.x(), column.y() + start + i * gap, column.width(), end - start));
            }
            return result;
        }
        return null;
    }

    Map<String, Rect> batchCandidate(Map<String, Rect> original) {
        return batchCandidate(original, Map.of());
    }

    /** Keep the existing rows, giving filters a compact band and delegating surplus height to charts. */
    Map<String, Rect> batchCandidate(Map<String, Rect> original, Map<String, Double> queryWidths) {
        if (!dashboard) {
            var shared = shareQueryRow(original, queryWidths);
            if (shared == null) shared = shareSideColumn(original);
            if (shared == null) shared = shareChartRow(original);
            if (shared != null) return shared;
        }
        var content = layer.stream().filter(s -> dashboard || !NativeScreenLayers.decoration(s.kind()))
                .sorted(Comparator.comparingDouble((Slot s) -> original.get(s.alias()).y())
                        .thenComparingDouble(s -> original.get(s.alias()).x())).toList();
        if (content.stream().anyMatch(s -> !charts.contains(s) && !(query(s) && s.movable()))) return null;
        var existing = content.stream().filter(s -> !s.addedInBatch()).toList();
        var additions = content.stream().filter(Slot::addedInBatch).toList();
        if (existing.isEmpty() || !dashboard && additions.isEmpty()) return null;
        var rows = new ArrayList<List<Slot>>();
        for (var slot : existing) {
            var r = original.get(slot.alias());
            if (rows.isEmpty() || r.y() != original.get(rows.getLast().getFirst().alias()).y()) {
                if (!rows.isEmpty() && rows.getLast().stream().map(s -> original.get(s.alias()))
                        .anyMatch(previous -> previous.y() + previous.height() > r.y())) return null;
                rows.add(new ArrayList<>());
            }
            var row = rows.getLast();
            if (row.stream().map(s -> original.get(s.alias())).anyMatch(r::overlaps)) return null;
            row.add(slot);
        }
        for (var slot : additions) {
            if (query(slot)) {
                int at = 0;
                for (int i = 0; i < rows.size(); i++)
                    if (rows.get(i).stream().allMatch(NativeLayoutPreset::query)) at = i + 1;
                rows.add(at, new ArrayList<>(List.of(slot)));
                continue;
            }
            var peers = rows.stream().filter(row -> dashboard ? compatibleGridRow(row, slot)
                            : row.stream().allMatch(s -> Objects.equals(s.type(), slot.type())))
                    .filter(row -> readable(row, row.size() + 1))
                    .min(Comparator.comparing((List<Slot> row) -> mixesTrendAndComparison(row, slot))
                            .thenComparingInt(List::size));
            if (peers.isPresent()) peers.get().add(slot);
            else rows.add(new ArrayList<>(List.of(slot)));
        }
        if (rows.stream().anyMatch(row -> !readable(row, row.size()))) return null;
        return dashboard ? fit(rows, original, 1)
                : fit(rows, original, Math.max(0, original.get(existing.getFirst().alias()).y()), true);
    }

    // A monthly bar still serves the trend role after a chart type switch. When
    // either row fits, keep it separate from categorical comparisons.
    private boolean mixesTrendAndComparison(List<Slot> row, Slot next) {
        return dashboard && analysis.contains(next)
                && row.stream().anyMatch(NativeLayoutPreset::trend) != trend(next);
    }

    private static boolean trend(Slot slot) {
        return slot.timeDimension() || TRENDS.contains(slot.type());
    }

    private boolean compatibleGridRow(List<Slot> row, Slot next) {
        if (metrics.contains(next)) return row.stream().allMatch(metrics::contains);
        if (next.type().startsWith("table") || row.stream().anyMatch(item -> !analysis.contains(item)
                || item.type().startsWith("table"))) return false;
        // Give a full-width trend room to stay the focus. A mixed comparison row can
        // accommodate another comparison without pushing it below the fold.
        if (row.stream().anyMatch(item -> Objects.equals(item.type(), next.type()))) return true;
        return row.stream().noneMatch(NativeLayoutPreset::trend);
    }

    private boolean readable(List<Slot> row, int count) {
        if (dashboard) {
            if (row.stream().allMatch(NativeLayoutPreset::query)) return count == 1;
            double maxColumns = row.stream().allMatch(metrics::contains) ? 6 : 3;
            return count <= maxColumns && availableWidth >= count;
        }
        double gap = Math.min(16, availableWidth / 40);
        int minimum = row.stream().allMatch(metrics::contains)
                ? CreationLayoutAgent.INDICATOR_WIDTH : CreationLayoutAgent.CHART_WIDTH;
        return availableWidth - gap * (count - 1) >= count * minimum;
    }

    private static List<Slot> comparisonPair(List<Slot> peers) {
        if (peers.size() < 2) return List.of();
        var types = new LinkedHashMap<String, List<Slot>>();
        for (var slot : peers) types.computeIfAbsent(slot.type(), ignored -> new ArrayList<>()).add(slot);
        return types.values().stream().filter(group -> group.size() >= 2).findFirst()
                .orElse(peers).subList(0, 2);
    }

    private boolean matches(String preset, List<Slot> focus, Map<String, Rect> positions) {
        var front = focus.stream().map(s -> positions.get(s.alias())).toList();
        double bottom = front.stream().mapToDouble(r -> r.y() + r.height()).max().orElseThrow();
        boolean first = charts.stream().filter(s -> !focus.contains(s)).allMatch(s -> positions.get(s.alias()).y() >= bottom);
        if (!first) return false;
        var lead = front.getFirst();
        if ("trend".equals(preset)) return lead.width() >= availableWidth * 0.75;
        if ("comparison".equals(preset)) {
            var second = front.get(1);
            return lead.y() == second.y() && Math.abs(lead.width() - second.width()) <= 1
                    && lead.height() == second.height() && !lead.overlaps(second);
        }
        // A compact KPI band can occupy multiple rows for a larger collection of indicators.
        return front.stream().map(Rect::y).distinct().count() <= (front.size() + 3) / 4
                && front.stream().allMatch(a -> front.stream().noneMatch(b -> a != b && a.overlaps(b)));
    }

    private static void append(List<List<Slot>> rows, List<Slot> group, int columns) {
        for (int i = 0; i < group.size(); i += columns) rows.add(group.subList(i, Math.min(i + columns, group.size())));
    }

    private Map<String, Rect> fit(List<List<Slot>> rows, Map<String, Rect> original, double startY) {
        return fit(rows, original, startY, false);
    }

    private Map<String, Rect> fit(List<List<Slot>> rows, Map<String, Rect> original, double startY, boolean fillScreen) {
        double gap = dashboard ? 0 : Math.min(fillScreen ? 16 : 12, availableWidth / 40);
        double y = Math.max(dashboard ? 1 : 0, startY);
        var heights = rows.stream().map(row -> row.stream().mapToDouble(s -> s.original().height()).max().orElseThrow()).toList();
        // Prefer original heights. Move the batch around fixed items; shrink only when a bounded screen needs it.
        double ratio = dashboard ? 1 : Math.min(1, (height - y - gap * (rows.size() - 1))
                / heights.stream().mapToDouble(Double::doubleValue).sum());
        double extra = fillScreen ? height - y - gap * rows.size() - heights.stream().mapToDouble(Double::doubleValue).sum() : 0;
        long analysisRows = rows.stream().filter(row -> row.stream().anyMatch(analysis::contains)).count();
        var participants = rows.stream().flatMap(List::stream).collect(java.util.stream.Collectors.toSet());
        var fixed = layer.stream().filter(s -> !participants.contains(s)).toList();
        var result = new LinkedHashMap<>(original);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            double h = Math.floor(heights.get(i) * ratio);
            if (fillScreen) {
                boolean flexible = row.stream().anyMatch(analysis::contains);
                h = Math.floor(heights.get(i) + (flexible ? extra / analysisRows : 0));
                double minimum = flexible ? CreationLayoutAgent.CHART_HEIGHT
                        : row.stream().allMatch(NativeLayoutPreset::query) ? 96 : CreationLayoutAgent.INDICATOR_HEIGHT;
                if (h < minimum) return null;
            }
            if (h < 1 || !dashboard && h < Math.min(heights.get(i), 48)) return null;
            double content = availableWidth - gap * (row.size() - 1);
            if (content < row.size()) return null;
            // Obstacles may split the vertical space. Advancing to a blocking rectangle's bottom always makes progress.
            while (true) {
                if (dashboard ? y + h - 1 > Integer.MAX_VALUE : y + h > height) return null;
                double nextY = y;
                for (int col = 0; col < row.size(); col++) {
                    double start = Math.floor(content * col / row.size());
                    double end = Math.floor(content * (col + 1) / row.size());
                    var item = row.get(col);
                    var r = new Rect(left + start + gap * col, y, end - start, h);
                    for (var obstacle : fixed) {
                        if (!dashboard && NativeScreenLayers.decoration(obstacle.kind())) continue;
                        if (r.overlaps(obstacle.original()) && (dashboard || item.addedInBatch() || obstacle.addedInBatch()
                                || !NativeScreenLayers.safe(item.original(), obstacle.original(), r, obstacle.original())))
                            nextY = Math.max(nextY, obstacle.original().y() + obstacle.original().height() + gap);
                    }
                    result.put(item.alias(), r);
                }
                if (nextY == y) break;
                y = nextY;
            }
            y += h + gap;
        }
        return result;
    }
}
