package io.dataease.ai.scene.visualization;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationArrangement.Rect;
import static io.dataease.ai.scene.visualization.VisualizationArrangement.Slot;

/** Keep native charts inside their existing report frames when making room for new content. */
final class ScreenPanelLayout {
    private static final Set<String> ROLES = Set.of("head", "foot", "card", "plot", "mix", "matrix", "ledger", "feature");
    private final Map<String, String> roles = new HashMap<>();
    private final Map<String, Slot> parents = new HashMap<>();

    void register(Slot slot, Object value) {
        if (!slot.addedInBatch() && "rich-text".equals(slot.type()) && value instanceof String name && ROLES.contains(name))
            roles.put(slot.alias(), name);
    }

    void connect(Collection<Slot> layer) {
        if (roles.isEmpty()) return;
        var ambiguous = new HashSet<String>();
        for (var frame : layer) {
            String role = roles.getOrDefault(frame.alias(), "");
            if (!Set.of("plot", "mix", "feature").contains(role)) continue;
            var children = layer.stream().filter(child -> !child.addedInBatch() && !child.equals(frame)
                    && ("feature".equals(role) ? "Picture".equals(child.kind())
                            : "UserView".equals(child.kind()) && !"rich-text".equals(child.type()))
                    && inside(frame.original(), child.original())).toList();
            if (children.size() == 1) {
                String child = children.getFirst().alias();
                if (parents.putIfAbsent(child, frame) != null) ambiguous.add(child);
            }
        }
        ambiguous.forEach(parents::remove);
    }

    private static boolean inside(Rect box, Rect child) {
        return child.x() >= box.x() && child.x() + child.width() <= box.x() + box.width()
                && child.y() > box.y() && child.y() + child.height() <= box.y() + box.height();
    }

    void describe(Slot slot, Map<String, Object> row) {
        if (roles.containsKey(slot.alias())) row.put("reportRole", roles.get(slot.alias()));
        var parent = parents.get(slot.alias());
        if (parent != null) row.put("insideFrame", parent.alias());
    }

    // Containment is verified against the starting layer. A model cannot opt a new
    // chart into a frame or use it to conceal a new overlap with another component.
    boolean intact(Map<String, Rect> layout, Collection<Slot> layer) {
        return intact(layout, layer, false);
    }

    boolean intact(Map<String, Rect> layout, Collection<Slot> layer, boolean allowDetach) {
        for (var slot : layer) {
            var frame = parents.get(slot.alias());
            if (frame == null || preservesHeader(slot, frame, layout)) continue;
            if (!allowDetach || layout.get(frame.alias()).overlaps(layout.get(slot.alias()))) return false;
        }
        return true;
    }

    private static boolean preservesHeader(Slot child, Slot frame, Map<String, Rect> layout) {
        var outer = layout.get(frame.alias());
        var inner = layout.get(child.alias());
        return inside(outer, inner) && inner.y() - outer.y() >= child.original().y() - frame.original().y();
    }

    // A wider plot necessarily intersects more of its own background. Validate
    // that original parent/child pair by containment, not by intersection area.
    boolean paired(Slot a, Slot b) {
        return b.equals(parents.get(a.alias())) || a.equals(parents.get(b.alias()));
    }

    // A prior edit can leave a free-standing wide chart below framed plots.
    // Split its row before shrinking a panel or displacing the query controls.
    // Recover unused space at the foot, never consume an occupied band.
    private Map<String, Rect> splitRow(Collection<Slot> layer, Map<String, Rect> original,
                                       CreationSurface screen, Slot extra) {
        if (!analysis(extra)) return null;
        double gap = screen.gap();
        for (var plot : layer) {
            if (plot.addedInBatch() || !plot.movable() || !analysis(plot) || parents.containsKey(plot.alias())) continue;
            var box = original.get(plot.alias());
            double half = Math.floor((box.width() - gap) / 2);
            if (half < screen.chartWidth()) continue;
            boolean last = layer.stream().filter(other -> !other.addedInBatch() && !other.decorative() && !plot.equals(other))
                    .map(other -> original.get(other.alias())).allMatch(r -> r.y() + r.height() <= box.y());
            if (!last) continue;
            double height = Math.max(box.height(), screen.height() - screen.margin() - box.y());
            if (height < screen.chartHeight()) continue;
            var candidate = new LinkedHashMap<>(original);
            candidate.put(plot.alias(), new Rect(box.x(), box.y(), half, height));
            candidate.put(extra.alias(), new Rect(box.x() + half + gap, box.y(), box.width() - half - gap, height));
            return candidate;
        }
        return null;
    }

    private static boolean analysis(Slot slot) {
        return "UserView".equals(slot.kind()) && slot.type() != null
                && !Set.of("indicator", "liquid", "gauge", "rich-text", "picture-group").contains(slot.type());
    }

    // Split one sufficiently tall panel. Transfer the original header, side and
    // bottom insets to the resized child. A feature illustration can give up
    // space before a data plot, and no unrelated card needs to move.
    private Map<String, Rect> splitPanel(Collection<Slot> layer, Map<String, Rect> original,
                                         CreationSurface screen, Slot extra) {
        if (!"UserView".equals(extra.kind()) || extra.type() == null) return null;
        boolean metric = Set.of("indicator", "gauge", "liquid").contains(extra.type());
        double minimum = metric ? screen.indicatorHeight() : screen.chartHeight();
        double gap = screen.gap();
        double best = -1;
        Map<String, Rect> result = null;
        for (var child : layer) {
            var frame = parents.get(child.alias());
            if (frame == null || !child.movable() || !frame.movable()) continue;
            String role = roles.get(frame.alias());
            if (!"feature".equals(role) && !"plot".equals(role)) continue;
            var box = original.get(frame.alias());
            var inner = original.get(child.alias());
            if (box.width() < screen.chartWidth() || !inside(box, inner)) continue;
            // Split across a wide panel or below a tall one. Both halves
            // must retain a readable native plot area on the split axis.
            double halfWidth = Math.floor((inner.width() - gap) / 2);
            double halfHeight = Math.floor((inner.height() - gap) / 2);
            boolean across = halfWidth >= screen.chartWidth() && box.height() >= minimum
                    && (halfHeight < minimum || inner.width() / screen.chartWidth() > inner.height() / screen.chartHeight());
            double width = across ? halfWidth : box.width();
            double height = across ? box.height() : metric ? minimum : halfHeight;
            if (!across && (height < minimum || inner.height() - height - gap < screen.chartHeight())) continue;
            double rank = width * height * ("feature".equals(role) ? 2 : 1);
            if (rank <= best) continue;
            double dx = across ? width + gap : 0;
            double dy = across ? 0 : height + gap;
            var candidate = new LinkedHashMap<>(original);
            candidate.put(frame.alias(), trim(box, dx, dy));
            candidate.put(child.alias(), trim(inner, dx, dy));
            candidate.put(extra.alias(), new Rect(box.x() + box.width() - width,
                    box.y() + box.height() - height, width, height));
            best = rank;
            result = candidate;
        }
        return result;
    }

    private static Rect trim(Rect box, double dx, double dy) {
        return new Rect(box.x(), box.y(), box.width() - dx, box.height() - dy);
    }

    private record Band(double bottom, double spare) { }

    Map<String, Rect> reserve(Collection<Slot> layer, Map<String, Rect> original, CreationSurface screen,
                              Map<String, Double> widths, Map<String, Double> heights,
                              Map<String, List<ScreenQueryBand>> breaks) {
        if (parents.isEmpty()) return null;
        var added = layer.stream().filter(Slot::addedInBatch).toList();
        if (added.size() != 1 || !added.getFirst().movable()) return null;
        var extra = added.getFirst();
        boolean query = "VQuery".equals(extra.kind());
        if (!query && !"rich-text".equals(extra.type())) {
            var split = splitRow(layer, original, screen, extra);
            return split != null ? split : splitPanel(layer, original, screen, extra);
        }
        var outer = layer.stream().filter(s -> !s.addedInBatch() && !parents.containsKey(s.alias())
                && (!s.decorative() || s.pageHeader())).toList();
        double left = screen.width(), right = 0, bottom = 0, after = 0;
        var rows = new TreeMap<Double, List<Slot>>();
        for (var tile : outer) {
            Rect r = original.get(tile.alias());
            left = Math.min(left, r.x());
            right = Math.max(right, r.x() + r.width());
            bottom = Math.max(bottom, r.y() + r.height());
            String role = roles.getOrDefault(tile.alias(), "");
            if (Set.of("head", "card").contains(role) || tile.pageHeader()) after = Math.max(after, r.y() + r.height());
            rows.computeIfAbsent(r.y(), unused -> new ArrayList<>()).add(tile);
        }
        double width = right - left;
        if (width < screen.width() * .65 || rows.isEmpty()) return null;
        int gap = screen.gap();
        double height = query ? Math.ceil(ScreenQueryBand.minimum(width, widths.getOrDefault(extra.alias(), width),
                heights.getOrDefault(extra.alias(), 80d), breaks.get(extra.alias()))) : Math.max(44, gap * 3);
        if (!Double.isFinite(height) || height <= 0) return null;
        var start = rows.higherKey(after);
        if (query && start == null) return null;
        double insert = query ? start : bottom + gap;
        double needed = Math.max(0, Math.ceil(bottom + height + gap + screen.margin() - screen.height()));
        var bands = compressibleBands(outer, layer, original, screen, query ? insert : 0);
        double total = bands.stream().mapToDouble(Band::spare).sum();
        if (needed > total) return null;
        double saved = 0;
        var cuts = new TreeMap<Double, Double>();
        cuts.put(0d, 0d);
        for (var band : bands) {
            double cut = Math.round(needed * band.spare() / total);
            saved += cut;
            cuts.put(band.bottom(), saved);
            needed -= cut;
            total -= band.spare();
        }
        var placed = new LinkedHashMap<>(original);
        for (var tile : layer) {
            var base = parents.getOrDefault(tile.alias(), tile);
            if (!outer.contains(base)) continue;
            var frame = original.get(base.alias());
            double top = frame.y(), end = top + frame.height();
            if (query && top < insert && end > insert) return null;
            double before = cuts.floorEntry(top).getValue();
            double shift = (query && top >= insert ? height + gap : 0) - before;
            double cut = cuts.floorEntry(end).getValue() - before;
            if (!tile.movable() && (shift != 0 || cut != 0)) return null;
            var box = original.get(tile.alias());
            placed.put(tile.alias(), new Rect(box.x(), box.y() + shift, box.width(), box.height() - cut));
        }
        placed.put(extra.alias(), new Rect(left, query ? insert : insert - saved, width, height));
        return placed;
    }

    // An illustration may span two stacked plots. A horizontal slice can
    // shrink only by the spare height shared by every panel crossing it.
    // Charge the spanning panel once and keep each original inset intact.
    private List<Band> compressibleBands(List<Slot> outer, Collection<Slot> layer, Map<String, Rect> original,
                                         CreationSurface screen, double start) {
        var edges = new TreeSet<Double>();
        var spare = new HashMap<Slot, Double>();
        for (var tile : outer) {
            var box = original.get(tile.alias());
            edges.add(box.y());
            edges.add(box.y() + box.height());
            String role = roles.getOrDefault(tile.alias(), "");
            boolean flexible = !role.isEmpty() ? Set.of("feature", "plot").contains(role)
                    : "UserView".equals(tile.kind()) && !Set.of("rich-text", "indicator", "gauge", "liquid",
                    "picture-group").contains(Objects.toString(tile.type(), ""));
            spare.put(tile, tile.movable() && flexible ? box.height() - screen.chartHeight() : 0d);
        }
        for (var child : layer) {
            var frame = parents.get(child.alias());
            if (frame == null || !spare.containsKey(frame)) continue;
            double available = original.get(child.alias()).height() - Math.ceil(screen.chartHeight() * .8);
            spare.merge(frame, child.movable() ? available : 0, Math::min);
        }
        var bands = new ArrayList<Band>();
        for (var top : edges) {
            var end = edges.higher(top);
            if (end == null || top < start) continue;
            var crossing = outer.stream().filter(tile -> {
                var r = original.get(tile.alias());
                return r.y() <= top && r.y() + r.height() >= end;
            }).toList();
            double available = crossing.stream().mapToDouble(spare::get).min().orElse(0);
            double cut = Math.floor(Math.min(end - top, available));
            if (cut <= 0) continue;
            bands.add(new Band(end, cut));
            for (var tile : crossing) spare.put(tile, spare.get(tile) - cut);
        }
        return bands;
    }
}
