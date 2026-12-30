package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPageCheck.*;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Project authorized native geometry and validate proposed changes against the same layer. */
final class VisualizationCheckLayout {
    private record Layer(String alias, CheckLayer geometry, Map<String, CheckRect> items, boolean visible, boolean grid) {
        int origin() { return grid ? 1 : 0; }
    }
    private final Map<String, Layer> owners = new LinkedHashMap<>();
    private final boolean modelFirst;
    private final boolean screen;
    private final Map<String, String> sourceIds = new HashMap<>();
    private final Set<String> writable = new HashSet<>();
    private final Set<String> backdrops = new HashSet<>();
    private final Map<String, LayoutCandidate> allowed = new LinkedHashMap<>();
    private final List<String> verifiedGridCandidates = new ArrayList<>();
    private final List<Map<String, Object>> layers = new ArrayList<>();
    private final List<Map<String, Object>> candidates = new ArrayList<>();

    VisualizationCheckLayout(CheckLayout layout, String canvasType, Map<String, String> aliases, Map<String, Component> directory) {
        boolean grid = "dashboard".equals(canvasType);
        screen = "dataV".equals(canvasType);
        modelFirst = layout != null && Boolean.TRUE.equals(layout.modelFirst());
        if (layout == null) return;
        for (var source : items(layout.layers(), 128)) {
            String unit = source.unit() == null ? (grid ? "grid" : "px") : source.unit();
            boolean gridLayer = "grid".equals(unit);
            check("px".equals(unit) || grid && gridLayer);
            check(length(source.width(), gridLayer) && length(source.height(), gridLayer));
            var rectangles = new LinkedHashMap<String, CheckRect>();
            for (var item : items(source.items(), 128)) {
                check(directory.containsKey(item.id()) && !owners.containsKey(item.id()));
                check(rectangle(item, gridLayer) && rectangles.putIfAbsent(item.id(), item) == null);
            }
            if (rectangles.isEmpty()) continue;
            var layer = new Layer("l" + (layers.size() + 1), source, rectangles, aliases.keySet().containsAll(rectangles.keySet()), gridLayer);
            rectangles.keySet().forEach(id -> owners.put(id, layer));
            // Incomplete layers can falsely turn a component with a denied binding into a gap.
            if (!layer.visible()) continue;
            var metadata = new LinkedHashMap<String, Object>();
            metadata.put("id", layer.alias());
            metadata.put("unit", unit);
            metadata.put("origin", layer.origin());
            metadata.put("width", source.width());
            metadata.put("height", source.height());
            boolean planning = modelFirst && source.writableIds() != null
                    && (gridLayer && source.viewportRows() != null || "dataV".equals(canvasType) && !gridLayer);
            if (planning) {
                if (gridLayer) {
                    check(source.viewportRows() > 0 && source.viewportRows() <= source.width());
                    metadata.put("viewportRows", source.viewportRows());
                }
                var ids = items(source.writableIds(), 128);
                check(rectangles.keySet().containsAll(ids) && new HashSet<>(ids).size() == ids.size());
                ids.stream().filter(id -> !Boolean.TRUE.equals(directory.get(id).locked())).forEach(writable::add);
            }
            var projected = rectangles.values().stream().map(r -> {
                var row = project(r, aliases, layer.origin());
                row.put("locked", Boolean.TRUE.equals(directory.get(r.id()).locked()));
                if (planning) {
                    row.put("writable", writable.contains(r.id()));
                    sourceIds.put(aliases.get(r.id()), r.id());
                }
                if (screen && NativeScreenLayers.decoration(directory.get(r.id()).type())) {
                    backdrops.add(r.id());
                    row.put("decoration", true);
                }
                return row;
            }).toList();
            metadata.put("items", projected);
            if (planning && screen) {
                // The directory is in native layer order. It is not a left-to-right row.
                var overlaps = new ArrayList<Map<String, Object>>();
                var content = rectangles.values().stream().filter(r -> !backdrops.contains(r.id())).toList();
                for (int i = 0; i < content.size() && overlaps.size() < 64; i++) {
                    var a = content.get(i);
                    for (int j = 0; j < i && overlaps.size() < 64; j++) {
                        var b = content.get(j);
                        if (overlapArea(a, b) <= 1e-6) continue;
                        overlaps.add(Map.of("ids", List.of(aliases.get(a.id()), aliases.get(b.id())),
                                "w", Math.min(a.x() + a.w(), b.x() + b.w()) - Math.max(a.x(), b.x()),
                                "h", Math.min(a.y() + a.h(), b.y() + b.h()) - Math.max(a.y(), b.y())));
                    }
                }
                if (!overlaps.isEmpty()) metadata.put("existingOverlaps", overlaps);
            }
            layers.add(metadata);
        }
        var offers = items(layout.candidates(), 48);
        if (modelFirst) {
            check(offers.isEmpty());
            return;
        }
        unique(offers, LayoutCandidate::id);
        for (var candidate : offers) {
            check(candidate.id() != null && candidate.id().matches("g[1-9][0-9]{0,2}"));
            String kind = key(candidate.kind());
            var placements = items(candidate.placements(), 8);
            check(!placements.isEmpty());
            unique(placements, CheckRect::id);
            var layer = owners.get(placements.getFirst().id());
            var refs = items(candidate.references(), 8);
            check(layer != null && new HashSet<>(refs).size() == refs.size() && layer.items().keySet().containsAll(refs));
            var updates = new LinkedHashMap<String, CheckRect>();
            for (var r : placements) {
                check(owners.get(r.id()) == layer && rectangle(r, layer.grid()) && !Boolean.TRUE.equals(directory.get(r.id()).locked()));
                check(r.x() >= 0 && r.y() >= 0 && r.x() + r.w() <= layer.geometry().width() + 1e-6
                        && r.y() + r.h() <= layer.geometry().height() + 1e-6 && !r.equals(layer.items().get(r.id())));
                updates.put(r.id(), r);
            }
            if (!layer.visible() || !compatible(updates)) continue;
            var offer = new LinkedHashMap<String, Object>();
            if ("fillGrid".equals(kind)) {
                if (!layer.grid()) continue;
                CheckRect block = filledGridBlock(layer, updates);
                if (block == null) continue;
                offer.put("filledGridBlock", project(block, aliases, layer.origin()));
                verifiedGridCandidates.add(candidate.id());
            }
            allowed.put(candidate.id(), candidate);
            offer.put("id", candidate.id());
            offer.put("kind", kind);
            offer.put("layer", layer.alias());
            offer.put("references", refs.stream().map(aliases::get).toList());
            offer.put("placements", placements.stream().map(r -> project(r, aliases, layer.origin())).toList());
            candidates.add(offer);
        }
    }

    Map<String, Object> context() {
        return modelFirst ? Map.of("layers", layers) : Map.of("layers", layers, "candidates", candidates);
    }

    List<String> verifiedLayoutComponentIds(String focus) {
        if (!modelFirst || !("all".equals(focus) || "layout".equals(focus))) return null;
        var visible = owners.keySet().stream().filter(this::hasGeometry).toList();
        return visible.isEmpty() ? null : visible;
    }

    List<String> verifiedGridCandidateIds(String focus) {
        if (verifiedGridCandidates.isEmpty() || !("layout".equals(focus) || "all".equals(focus))) return null;
        return verifiedGridCandidates.stream().limit(8).toList();
    }

    boolean hasGeometry(String componentId) {
        var layer = owners.get(componentId);
        return layer != null && layer.visible();
    }

    /** A proposed style cohort must share a verified visual band on one fully visible layer. */
    boolean sameBand(List<String> ids) {
        var layer = owners.get(ids.getFirst());
        if (layer == null || !layer.visible() || ids.stream().anyMatch(id -> owners.get(id) != layer)) return false;
        var rects = ids.stream().map(layer.items()::get).toList();
        double l = rects.stream().mapToDouble(CheckRect::x).max().orElseThrow();
        double r = rects.stream().mapToDouble(rect -> rect.x() + rect.w()).min().orElseThrow();
        double t = rects.stream().mapToDouble(CheckRect::y).max().orElseThrow();
        double b = rects.stream().mapToDouble(rect -> rect.y() + rect.h()).min().orElseThrow();
        return r - l >= rects.stream().mapToDouble(CheckRect::w).min().orElseThrow() / 2
                || b - t >= rects.stream().mapToDouble(CheckRect::h).min().orElseThrow() / 2;
    }

    Set<String> suggestedTargets(List<LayoutSuggestion> suggestions) {
        var ids = new HashSet<String>();
        if (suggestions != null) for (var suggestion : suggestions) {
            var placements = suggestion.placements() != null ? suggestion.placements() : allowed.get(suggestion.candidateId()).placements();
            placements.forEach(r -> ids.add(r.id()));
        }
        return ids;
    }

    List<LayoutSuggestion> suggestions(JsonNode rows, String focus) {
        if (modelFirst && !sourceIds.isEmpty()) return plannedLayouts(rows, focus);
        if (rows.isMissingNode()) {
            require(allowed.isEmpty() || !verifiedGridCandidates.isEmpty() || !("all".equals(focus) || "layout".equals(focus)),
                    "本轮有可评估的布局候选。请返回 layoutSuggestions，核对后无合适选项时填 []。");
            return null;
        }
        require(rows.isArray() && rows.size() <= 8, "layoutSuggestions 需要数组，最多 8 条。");
        if (rows.isEmpty()) return null;
        require("all".equals(focus) || "layout".equals(focus), "只有布局或全页检查可以提出布局建议。");
        var result = new ArrayList<LayoutSuggestion>();
        var seen = new HashSet<String>();
        for (var row : rows) {
            require(row.isObject() && only(row, Set.of("candidateId", "reason", "impact")),
                    "布局建议只能包含 candidateId、原因 reason 和阅读影响 impact。");
            String id = row.path("candidateId").asText("");
            // Each referenced option was verified independently. Alternatives are shown together,
            // then the editor validates the particular combination the author chooses to apply.
            require(allowed.containsKey(id) && seen.add(id), "candidateId 须取自本轮候选，每个候选只能推荐一次。");
            result.add(new LayoutSuggestion(id, prose(row, "reason", 420), prose(row, "impact", 420)));
        }
        return List.copyOf(result);
    }

    private List<LayoutSuggestion> plannedLayouts(JsonNode rows, String focus) {
        if (!rows.isArray() || !("all".equals(focus) || "layout".equals(focus))) return null;
        var result = new ArrayList<LayoutSuggestion>();
        var seen = new HashSet<Set<CheckRect>>();
        for (int i = 0; i < Math.min(rows.size(), 8); i++) {
            try {
                var suggestion = validateSuggestion(rows.get(i), "m" + (i + 1));
                if (seen.add(Set.copyOf(suggestion.placements()))) result.add(suggestion);
            } catch (InvalidAnswer invalid) {
                // Each proposal is atomic. An invalid arrangement cannot suppress another valid
                // layer, title, or the deterministic checks that follow this review.
            }
        }
        return result.isEmpty() ? null : List.copyOf(result);
    }

    private LayoutSuggestion validateSuggestion(JsonNode row, String id) {
        require(row.isObject() && only(row, Set.of("references", "placements", "equalWidthRows", "reason", "impact")), "布局方案格式无效。");
        var updates = new LinkedHashMap<String, CheckRect>();
        var offered = new HashSet<String>();
        Layer layer = null;
        for (var placement : placements(row)) {
            String target = sourceIds.get(placement.id());
            require(writable.contains(target) && offered.add(target), "位置只能引用本层可调整的组件，每个组件只列一次。");
            var owner = owners.get(target);
            if (layer == null) layer = owner;
            require(owner == layer, "同组位置必须属于同一区块。");
            var rect = new CheckRect(target, placement.x(), placement.y(), placement.w(), placement.h());
            require(rect.x() + rect.w() <= layer.geometry().width() + 1e-6, "位置超出区块宽度。");
            if (!layer.items().get(target).equals(rect)) updates.put(target, rect);
        }
        require(layer != null && !updates.isEmpty(), "该组需要有实际的布局修改。");
        var source = layer.geometry();
        // The first viewport is a design reference. Allow additional screens for the changed
        // components while rejecting accidentally enormous coordinates before native rendering.
        double maxHeight = layer.grid() ? Math.min(Integer.MAX_VALUE,
                Math.max(source.height(), source.viewportRows()) + (double) source.viewportRows() * updates.size()) : source.height();
        for (var rect : updates.values()) {
            require(rect.y() + rect.h() <= maxHeight + 1e-6, "位置超出本次调整的可用高度。");
        }
        require(compatible(updates), "组件布局不能新增内容遮挡。");
        var references = row.path("references");
        require(references.isMissingNode() || references.isArray() && references.size() <= 32, "同组参照最多 32 个。");
        var refs = new LinkedHashSet<String>();
        for (var ref : references) {
            var sourceId = ref.isTextual() ? sourceIds.get(ref.textValue()) : null;
            require(layer.items().containsKey(sourceId) && refs.add(sourceId), "参照须来自本轮同一可见区块。");
        }
        return new LayoutSuggestion(id, prose(row, "reason", 420), prose(row, "impact", 420),
                List.copyOf(refs), List.copyOf(updates.values()));
    }

    /** Expand only the equal rows explicitly chosen by the model. Both encodings then pass
     * the same scope, lock, boundary and collision checks before their coordinates are signed. */
    private List<CheckRect> placements(JsonNode suggestion) {
        var result = new ArrayList<CheckRect>();
        var placements = suggestion.path("placements");
        require(placements.isMissingNode() || placements.isArray() && placements.size() <= 32, "每组最多 32 个组件位置。");
        for (var item : placements) {
            require(item.isObject() && only(item, Set.of("id", "x", "y", "w", "h")), "位置需要组件 id 和 x、y、w、h。");
            String id = item.path("id").asText("");
            var owner = owners.get(sourceIds.get(id));
            require(owner != null, "位置必须引用本轮已知组件。");
            if (owner.grid()) {
                result.add(new CheckRect(id, cell(item, "x") - 1, cell(item, "y") - 1, cell(item, "w"), cell(item, "h")));
            } else {
                require(List.of("x", "y", "w", "h").stream().allMatch(k -> item.path(k).isNumber()), "大屏位置需要数值像素。");
                var rect = new CheckRect(id, item.path("x").asDouble(), item.path("y").asDouble(),
                        item.path("w").asDouble(), item.path("h").asDouble());
                require(rectangle(rect, false) && rect.x() >= 0 && rect.y() >= 0, "大屏坐标从 0 开始且尺寸必须为正。");
                result.add(rect);
            }
        }
        var rows = suggestion.path("equalWidthRows");
        require(rows.isMissingNode() || rows.isArray() && rows.size() <= 16, "equalWidthRows 需要等宽行数组。");
        for (var row : rows) {
            require(row.isObject() && only(row, Set.of("ids", "x", "y", "w", "h", "gap")), "等宽行需要 ids、x、y、w、h 和 gap。");
            var ids = row.path("ids");
            require(ids.isArray() && ids.size() >= 2 && ids.size() <= 32 - result.size(), "等宽行至少 2 个组件，每组最多 32 个。");
            var owner = owners.get(sourceIds.get(ids.get(0).asText("")));
            for (var item : ids) {
                require(owner != null && owner == owners.get(sourceIds.get(item.asText(""))), "等宽行必须引用同一区块的组件。");
            }
            if (screen) {
                require(List.of("x", "y", "w", "h", "gap").stream().allMatch(k ->
                        row.path(k).isNumber() && Double.isFinite(row.path(k).asDouble()) && row.path(k).asDouble() >= 0),
                        "大屏的起点、尺寸和间距应为非负像素。");
                double gap = row.path("gap").asDouble();
                double width = (row.path("w").asDouble() - gap * (ids.size() - 1)) / ids.size();
                double height = row.path("h").asDouble();
                require(width >= 1 && height >= 1, "大屏等宽组件的宽高至少为 1 像素。");
                for (int i = 0; i < ids.size(); i++) {
                    result.add(new CheckRect(ids.get(i).asText(""), row.path("x").asDouble() + i * (width + gap),
                            row.path("y").asDouble(), width, height));
                }
                continue;
            }
            require(owner.grid(), "仪表板只允许在网格内引用等宽行。");
            var gap = row.path("gap");
            require(gap.isIntegralNumber() && gap.canConvertToInt() && gap.intValue() >= 0, "gap 需要非负整数列数。");
            long width = cell(row, "w") - (long) gap.intValue() * (ids.size() - 1);
            require(width >= ids.size(), "扣除间距后，每个组件至少需要一列。");
            long x = cell(row, "x") - 1;
            int y = cell(row, "y") - 1;
            int height = cell(row, "h");
            for (int index = 0; index < ids.size(); index++) {
                long columns = width / ids.size() + (index < width % ids.size() ? 1 : 0);
                result.add(new CheckRect(ids.get(index).asText(""), x, y, columns, height));
                x += columns + gap.intValue();
            }
        }
        require(!result.isEmpty(), "该组需要有实际的布局位置或等宽行。");
        return result;
    }

    private static int cell(JsonNode rect, String field) {
        var value = rect.path(field);
        require(value.isIntegralNumber() && value.canConvertToInt() && value.intValue() > 0,
                "仪表板的 x、y、w、h 必须是从 1 开始的正整数。");
        return value.intValue();
    }

    private boolean compatible(Map<String, CheckRect> updates) {
        for (var target : updates.values()) {
            var current = owners.get(target.id()).items();
            for (var other : current.values()) {
                if (target.id().equals(other.id())) continue;
                var original = current.get(target.id());
                var next = updates.getOrDefault(other.id(), other);
                if (backdrops.contains(target.id()) || backdrops.contains(other.id())) continue;
                double permitted = screen ? overlapArea(original, other) : 0;
                if (overlapArea(target, next) > permitted + 1e-6) return false;
            }
        }
        return true;
    }

    /** Compare the union of the changed cards before and after resizing. The old footprint must stay
     * covered, and at least one previously empty block must be occupied. Rectangle edges bound the
     * sweep to at most 32 × 32 intervals even when the editor uses a very large grid. */
    private static CheckRect filledGridBlock(Layer layer, Map<String, CheckRect> updates) {
        var originals = updates.keySet().stream().map(layer.items()::get).toList();
        var x = new TreeSet<Double>();
        var y = new TreeSet<Double>();
        var endpoints = new ArrayList<>(originals);
        endpoints.addAll(updates.values());
        for (var r : endpoints) {
            x.add(r.x());
            x.add(r.x() + r.w());
            y.add(r.y());
            y.add(r.y() + r.h());
        }
        CheckRect largest = null;
        var columns = List.copyOf(x);
        var rows = List.copyOf(y);
        for (int i = 1; i < columns.size(); i++) {
            double left = columns.get(i - 1), width = columns.get(i) - left;
            for (int j = 1; j < rows.size(); j++) {
                double top = rows.get(j - 1), height = rows.get(j) - top;
                var block = new CheckRect(null, left, top, width, height);
                boolean wasCovered = originals.stream().anyMatch(r -> contains(r, block));
                var target = updates.values().stream().filter(r -> contains(r, block)).findFirst();
                if (wasCovered && target.isEmpty()) return null;
                if (wasCovered || target.isEmpty() || largest != null && width * height <= largest.w() * largest.h())
                    continue;
                if (layer.items().values().stream().noneMatch(r -> overlapArea(r, block) > 0))
                    largest = new CheckRect(target.get().id(), left, top, width, height);
            }
        }
        return largest;
    }

    private static boolean contains(CheckRect a, CheckRect b) {
        return a.x() <= b.x() && a.y() <= b.y() && a.x() + a.w() >= b.x() + b.w() && a.y() + a.h() >= b.y() + b.h();
    }

    private static double overlapArea(CheckRect a, CheckRect b) {
        return Math.max(0, Math.min(a.x() + a.w(), b.x() + b.w()) - Math.max(a.x(), b.x()))
                * Math.max(0, Math.min(a.y() + a.h(), b.y() + b.h()) - Math.max(a.y(), b.y()));
    }

    private static boolean number(double n, boolean grid) { return Double.isFinite(n) && (!grid || n == Math.rint(n)); }
    private static boolean length(double n, boolean grid) { return number(n, grid) && n > 0; }
    private static boolean rectangle(CheckRect r, boolean grid) {
        return number(r.x(), grid) && number(r.y(), grid) && length(r.w(), grid) && length(r.h(), grid);
    }

    private static Map<String, Object> project(CheckRect r, Map<String, String> aliases, int origin) {
        var row = new LinkedHashMap<String, Object>();
        row.put("id", aliases.get(r.id()));
        row.put("x", r.x() + origin);
        row.put("y", r.y() + origin);
        row.put("w", r.w());
        row.put("h", r.h());
        return row;
    }
}
