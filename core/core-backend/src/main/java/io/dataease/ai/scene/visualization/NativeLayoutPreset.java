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
    private final double width;
    private final double height;
    private final List<Slot> layer;
    private final List<Slot> charts;
    private final List<Slot> metrics;
    private final List<Slot> analysis;
    private final double left;
    private final double availableWidth;
    private final Map<String, Double> queryHeights;

    NativeLayoutPreset(Collection<Slot> slots, boolean dashboard, double width, double height) {
        this(slots, dashboard, width, height, Map.of());
    }

    NativeLayoutPreset(Collection<Slot> slots, boolean dashboard, double width, double height,
                       Map<String, Double> queryHeights) {
        this.queryHeights = queryHeights;
        this.dashboard = dashboard;
        this.width = width;
        this.height = height;
        layer = List.copyOf(slots);
        charts = layer.stream().filter(s -> s.movable() && "UserView".equals(s.kind())
                        && s.type() != null && !DECORATIVE_VIEWS.contains(s.type()))
                .sorted(Comparator.comparingDouble((Slot s) -> s.original().y())
                        .thenComparingDouble(s -> s.original().x())).toList();
        metrics = charts.stream().filter(s -> METRICS.contains(s.type())).toList();
        analysis = charts.stream().filter(s -> !METRICS.contains(s.type())).toList();
        // Screens keep their existing outer gutter; dashboards use the native column span.
        left = dashboard ? 1 : Math.max(0, Math.min(width / 8, charts.stream().filter(s -> !s.addedInBatch())
                .mapToDouble(s -> s.original().x()).min().orElseGet(() ->
                        new CreationSurface(false, (int) width, (int) height, 0).margin())));
        availableWidth = dashboard ? width : width - left * 2;
    }

    // Only fill a full peer cell next to a submitted analysis chart. A diagonal
    // neighbour supplies both the grid edge and the gutter, even beside a tall hero.
    void fillAnalysisRows(Map<String, Rect> positions, Set<String> proposed) {
        double gutter = dashboard ? 0 : new CreationSurface(false, (int) width, (int) height, 0).gap() * 2;
        fitPeerBands(positions, proposed, gutter);
        for (var chart : analysis) {
            if (!proposed.contains(chart.alias())) continue;
            var current = positions.get(chart.alias());
            for (var other : analysis) {
                var peer = positions.get(other.alias());
                double vertical = Math.max(peer.y() - current.y() - current.height(), current.y() - peer.y() - peer.height());
                double horizontal = Math.max(peer.x() - current.x() - current.width(), current.x() - peer.x() - peer.width());
                if (vertical < 0 || vertical > gutter || horizontal < 0 || horizontal > gutter) continue;
                var extended = new Rect(Math.min(current.x(), peer.x()), current.y(),
                        current.width() + horizontal + peer.width(), current.height());
                if (layer.stream().anyMatch(s -> s != chart && extended.overlaps(positions.get(s.alias())))) continue;
                positions.put(chart.alias(), extended);
                current = extended;
            }
        }
    }

    // A short, equally divided band should stay equally divided after filling the
    // missing column. Only use real edges of an adjacent band, never the outer canvas.
    private void fitPeerBands(Map<String, Rect> positions, Set<String> proposed, double gutter) {
        record Band(double top, double height) { }
        var bands = new LinkedHashMap<Band, List<Slot>>();
        for (var chart : analysis) {
            var r = positions.get(chart.alias());
            bands.computeIfAbsent(new Band(r.y(), r.height()), unused -> new ArrayList<>()).add(chart);
        }
        for (var row : bands.values()) {
            if (row.size() < 2 || row.stream().anyMatch(s -> !proposed.contains(s.alias()))) continue;
            row.sort(Comparator.comparingDouble(s -> positions.get(s.alias()).x()));
            var first = positions.get(row.getFirst().alias());
            var last = positions.get(row.getLast().alias());
            double gap = positions.get(row.get(1).alias()).x() - first.x() - first.width();
            if (gap < 0 || gap > gutter || first.width() <= 0) continue;
            var peers = row.stream().map(s -> positions.get(s.alias())).toList();
            boolean regular = true;
            for (int i = 1; i < peers.size(); i++) {
                var before = peers.get(i - 1);
                var current = peers.get(i);
                if (Math.abs(current.width() - first.width()) > 1
                        || current.x() - before.x() - before.width() != gap) regular = false;
            }
            if (!regular) continue;
            double start = first.x(), end = last.x() + last.width();
            for (var slot : analysis) {
                var other = positions.get(slot.alias());
                double distance = Math.max(first.y() - other.y() - other.height(), other.y() - first.y() - first.height());
                if (distance < 0 || distance > gutter) continue;
                start = Math.min(start, other.x());
                end = Math.max(end, other.x() + other.width());
            }
            if (end - start - (last.x() + last.width() - first.x()) < first.width() / 2) continue;
            var expanded = new Rect(start, first.y(), end - start, first.height());
            if (layer.stream().anyMatch(s -> !row.contains(s) && expanded.overlaps(positions.get(s.alias())))) continue;
            double usable = expanded.width() - gap * (row.size() - 1);
            for (int i = 0; i < row.size(); i++) {
                double from = Math.round(usable * i / row.size());
                double to = i + 1 == row.size() ? usable : Math.round(usable * (i + 1) / row.size());
                positions.put(row.get(i).alias(), new Rect(start + from + gap * i, first.y(), to - from, first.height()));
            }
        }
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
            if (item.addedInBatch() || item.decorative()) continue;
            bands.computeIfAbsent(original.get(item.alias()).y(), ignored -> new ArrayList<>()).add(item);
        }
        var peers = metric ? metrics : analysis;
        // A generated indicator band may be shorter than the generic editor preset.
        // Admit a new peer using the same resolution-dependent limits as page creation.
        var surface = new CreationSurface(false, (int) Math.round(width), (int) Math.round(height), 0);
        int minimumWidth = metric ? surface.indicatorWidth() : CreationLayoutAgent.CHART_WIDTH;
        int minimumHeight = metric ? surface.indicatorHeight() : CreationLayoutAgent.CHART_HEIGHT;
        for (var row : bands.values()) {
            if (!row.stream().allMatch(peers::contains) || row.stream().anyMatch(s -> s.type().startsWith("table"))
                    || !metric && row.stream().noneMatch(s -> s.type().equals(next.type()))) continue;
            row.sort(Comparator.comparingDouble(s -> original.get(s.alias()).x()));
            var first = original.get(row.getFirst().alias());
            var last = original.get(row.getLast().alias());
            if (first.height() < minimumHeight || row.stream().anyMatch(s -> original.get(s.alias()).height() != first.height())) continue;
            double right = last.x() + last.width();
            double gap = metric ? surface.gap() : 16;
            double content = right - first.x() - gap * row.size();
            if (content < (row.size() + 1) * minimumWidth) continue;
            var band = new Rect(first.x(), first.y(), right - first.x(), first.height());
            if (layer.stream().anyMatch(s -> !s.addedInBatch() && !row.contains(s)
                    && !s.decorative() && original.get(s.alias()).overlaps(band))) continue;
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
                if (item.addedInBatch() || item.decorative() || !column.overlaps(r)) continue;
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
        return batchCandidate(original, queryWidths, Map.of());
    }

    Map<String, Rect> batchCandidate(Map<String, Rect> original, Map<String, Double> queryWidths,
                                     Map<String, List<ScreenQueryBand>> queryBreaks) {
        if (dashboard && layer.stream().noneMatch(Slot::addedInBatch)
                && queryHeights.entrySet().stream().anyMatch(e -> e.getValue() > original.get(e.getKey()).height()))
            return expandQueryRows(original);
        var rows = existingRows(original, queryWidths);
        if (rows != null && queryHeights.entrySet().stream().allMatch(e -> {
            var bounds = rows.get(e.getKey());
            return bounds.height() >= (dashboard ? e.getValue() : ScreenQueryBand.minimum(bounds.width(),
                    queryWidths.getOrDefault(e.getKey(), 0d), e.getValue(), queryBreaks.get(e.getKey())));
        })) return rows;
        if (!dashboard)
            return new ScreenContentFit(width, height, left, original)
                    .fit(layer, metrics, analysis, queryWidths, queryHeights, queryBreaks);
        // Irregular dashboards can extend downwards. Retain headers, non-chart components and
        // locked rectangles as obstacles. Equalize cards and distribute the last row without holes.
        var added = layer.stream().filter(Slot::addedInBatch).toList();
        if (added.isEmpty() || added.stream().anyMatch(s -> !s.movable() || !query(s) && !charts.contains(s) && !s.pageHeader()))
            return null;
        var headers = added.stream().filter(Slot::pageHeader).toList();
        if (headers.size() > 1) return null;
        var next = new ArrayList<List<Slot>>();
        if (!headers.isEmpty()) next.add(headers);
        appendBalanced(next, metrics, 6);
        for (var item : layer) if (query(item) && item.movable()) next.add(List.of(item));
        var groups = new ArrayList<Slot>();
        for (var item : analysis) {
            if (item.type().startsWith("table") || (trend(item) && item.original().width() >= width * .75)) {
                appendBalanced(next, groups, 3);
                groups = new ArrayList<>();
                next.add(List.of(item));
            } else groups.add(item);
        }
        appendBalanced(next, groups, 3);
        return next.isEmpty() ? null : fitDashboardBatch(next, original);
    }

    private double minimumAnalysisHeight(Slot item) {
        return Math.ceil(width * (item.type().startsWith("table") ? 9 : 8) / 72);
    }

    // Preserve a one-screen dashboard when a new row would otherwise push just
    // the bottoms of the analysis charts below the fold. Only compact a candidate
    // generated here, never a preset, a user-specified rectangle or a long page.
    private Map<String, Rect> fitDashboardBatch(List<List<Slot>> rows, Map<String, Rect> original) {
        var positions = fit(rows, original, 1);
        double end = 1 + Math.floor(width / 2);
        if (positions == null || layer.stream().noneMatch(Slot::addedInBatch)
                || layer.stream().filter(s -> !s.addedInBatch()).map(s -> original.get(s.alias()))
                        .anyMatch(r -> r.y() + r.height() > end)) return positions;
        double excess = positions.values().stream().mapToDouble(r -> r.y() + r.height()).max().orElse(0) - end;
        if (excess <= 0) return positions;

        // A fixed component can split the grid. Leave all rows above the last
        // obstacle alone, so no upward displacement can cross a locked rectangle.
        var participants = rows.stream().flatMap(List::stream).collect(java.util.stream.Collectors.toSet());
        double boundary = layer.stream().filter(s -> !participants.contains(s)).map(s -> positions.get(s.alias()))
                .mapToDouble(r -> r.y() + r.height()).max().orElse(1);
        var capacity = new double[rows.size()];
        double available = 0;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var rect = positions.get(row.getFirst().alias());
            if (rect.y() < boundary || !analysis.containsAll(row)) continue;
            double minimum = row.stream().mapToDouble(this::minimumAnalysisHeight).max().orElseThrow();
            capacity[i] = Math.max(0, rect.height() - minimum);
            available += capacity[i];
        }
        if (available < excess) return positions;

        // Round cumulative shares, keeping peers aligned and the total exact.
        double moved = 0, used = 0;
        for (int i = 0; i < rows.size(); i++) {
            used += capacity[i];
            double shift = Math.round(excess * used / available);
            for (var slot : rows.get(i)) {
                var r = positions.get(slot.alias());
                positions.put(slot.alias(), new Rect(r.x(), r.y() - moved, r.width(), r.height() - (shift - moved)));
            }
            moved = shift;
        }
        return positions;
    }

    private static void appendBalanced(List<List<Slot>> rows, List<Slot> group, int columns) {
        int count = group.size();
        int n = Math.ceilDiv(count, columns);
        for (int i = 0; i < n; i++) rows.add(group.subList(count * i / n, count * (i + 1) / n));
    }

    // Adding controls alone should not repartition the charts. Grow the query and
    // displace only the movable rectangles it reaches, with locked items as obstacles.
    private Map<String, Rect> expandQueryRows(Map<String, Rect> original) {
        var result = new LinkedHashMap<>(original);
        var occupied = new ArrayList<Rect>();
        var order = Comparator.comparingDouble((Slot s) -> original.get(s.alias()).y())
                .thenComparingDouble(s -> original.get(s.alias()).x());
        for (var slot : layer) if (!slot.movable()) occupied.add(original.get(slot.alias()));
        for (var slot : layer.stream().filter(Slot::movable).sorted(order).toList()) {
            var r = original.get(slot.alias());
            var next = new Rect(r.x(), r.y(), r.width(), Math.max(r.height(), queryHeights.getOrDefault(slot.alias(), 0d)));
            while (true) {
                var y = next.y();
                for (var obstacle : occupied) if (next.overlaps(obstacle))
                    y = Math.max(y, obstacle.y() + obstacle.height());
                if (y == next.y()) break;
                if (y + next.height() - 1 > Integer.MAX_VALUE) return null;
                next = new Rect(r.x(), y, r.width(), next.height());
            }
            occupied.add(next);
            result.put(slot.alias(), next);
        }
        fitExpandedQuery(result);
        return result;
    }

    // A one-screen dashboard uses half as many rows as columns. Do not push the
    // action buttons below it just because one more line of controls is needed.
    // Borrow only the excess, from the immediately adjoining, aligned chart band.
    void fitExpandedQuery(Map<String, Rect> positions) {
        if (!dashboard || queryHeights.isEmpty() || layer.stream().anyMatch(Slot::addedInBatch)) return;
        double end = 1 + Math.floor(width / 2);
        for (var slot : layer) {
            var before = slot.original();
            if (!slot.movable() || !query(slot) || before.width() != width || before.y() + before.height() > end
                    || queryHeights.getOrDefault(slot.alias(), 0d) <= before.height()) continue;
            var row = positions.get(slot.alias());
            double excess = row.y() + row.height() - end;
            if (row.width() != width || row.y() != before.y() || row.y() - excess < 1 || excess <= 0) continue;
            var strip = new Rect(row.x(), row.y() - excess, width, excess);
            var above = layer.stream().filter(other -> strip.overlaps(positions.get(other.alias()))).toList();
            for (var neighbor : above) {
                var bounds = positions.get(neighbor.alias());
                if (!analysis.contains(neighbor) || bounds.y() + bounds.height() != row.y()) return;
                if (bounds.height() - excess < minimumAnalysisHeight(neighbor)) return;
            }
            for (var neighbor : above) {
                var bounds = positions.get(neighbor.alias());
                positions.put(neighbor.alias(), new Rect(bounds.x(), bounds.y(), bounds.width(), bounds.height() - excess));
            }
            positions.put(slot.alias(), new Rect(row.x(), strip.y(), row.width(), row.height()));
        }
    }

    private Map<String, Rect> existingRows(Map<String, Rect> original, Map<String, Double> queryWidths) {
        if (!dashboard) {
            var shared = shareQueryRow(original, queryWidths);
            if (shared == null) shared = shareSideColumn(original);
            if (shared == null) shared = shareChartRow(original);
            if (shared != null) return shared;
        }
        var content = layer.stream().filter(s -> dashboard || !s.decorative())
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
        return dashboard ? fitDashboardBatch(rows, original)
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
        var heights = rows.stream().map(row -> row.stream().mapToDouble(s ->
                Math.max(s.original().height(), queryHeights.getOrDefault(s.alias(), 0d))).max().orElseThrow()).toList();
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
                        if (!dashboard && obstacle.decorative()) continue;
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
