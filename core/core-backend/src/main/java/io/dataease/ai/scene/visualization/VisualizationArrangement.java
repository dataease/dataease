package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Layout specialist for the existing items in one editor layer. */
final class VisualizationArrangement {
    private static final List<String> GRID = List.of("x", "y", "sizeX", "sizeY");
    private static final List<String> PIXELS = List.of("left", "top", "width", "height");
    private static final Set<String> RULES = Set.of("top", "left", "right", "bottom", "fullWidth", "fullHeight", "preserve");
    private record Constraint(String rule, String id) { }
    private final Open open;
    private final boolean dashboard;
    private final List<String> keys;
    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final Map<String, Double> queryWidths = new HashMap<>();
    private final Map<String, Slot> byId = new HashMap<>();

    record Rect(double x, double y, double width, double height) {
        List<Double> numbers() { return List.of(x, y, width, height); }
        boolean overlaps(Rect other) {
            return x < other.x + other.width && other.x < x + width
                    && y < other.y + other.height && other.y < y + height;
        }
    }
    record Slot(String alias, String id, String title, String kind, String type, boolean movable, boolean timeDimension, boolean addedInBatch, Rect original) { }

    VisualizationArrangement(Open open) {
        this.open = open;
        dashboard = "dashboard".equals(open.canvasType());
        keys = dashboard ? GRID : PIXELS;
        var nativeEdit = open.nativeEdit();
        check(nativeEdit != null && Double.isFinite(nativeEdit.width()) && nativeEdit.width() > 0
                && Double.isFinite(nativeEdit.height()) && nativeEdit.height() > 0);
        var route = open.route();
        if (route != null) {
            VisualizationIntentRouter.hint(open);
            check("arrange".equals(route.action()) && "preview".equals(route.delivery()) && !Boolean.TRUE.equals(open.presetOnly()));
        }
        var moveOnly = route == null || route.moveOnly() == null ? Set.<String>of() : Set.copyOf(route.moveOnly());
        check(open.targetId() == null && open.routeContext() == null
                && open.chartChoice() == null && open.filterChoice() == null && items(open.datasetIds(), 0).isEmpty()
                && items(open.nativeReads(), 0).isEmpty() && items(open.addableComponents(), 0).isEmpty()
                && (nativeEdit.canvas() == null || nativeEdit.canvas().isEmpty())
                && (nativeEdit.resource() == null || nativeEdit.resource().isEmpty()) && dashboard == (open.dashboardGrid() != null));
        check(open.theme() == null || "keep".equals(open.theme()));
        choice(open.layout(), LAYOUTS, "keep");
        check(open.plan() == null || open.dialogue() != null && !open.dialogue().isEmpty());
        if (Boolean.TRUE.equals(open.presetOnly())) {
            check(Set.of("overview", "trend", "comparison").contains(Objects.toString(open.layout(), ""))
                    && open.plan() == null && items(open.dialogue(), 0).isEmpty());
        }
        var components = items(open.components(), 128);
        var natives = items(nativeEdit.items(), 128);
        unique(components, Component::id);
        unique(natives, NativeItem::id);
        check(components.size() == natives.size());
        var nativeById = new HashMap<String, NativeItem>();
        natives.forEach(item -> nativeById.put(item.id(), item));
        var gridItems = new HashMap<String, GridItem>();
        if (dashboard) {
            var grid = open.dashboardGrid();
            check(grid.columns() > 0 && grid.items() != null && grid.items().size() == components.size());
            unique(items(grid.items(), 128), GridItem::id);
            grid.items().forEach(item -> gridItems.put(item.id(), item));
        }
        for (var component : components) {
            var id = key(component.id());
            var item = nativeById.get(id);
            check(item != null && item.values() != null && item.values().size() == 4);
            var values = new ArrayList<Double>();
            for (String field : keys) {
                var n = item.values().get(path(field));
                check(n instanceof Number && Double.isFinite(((Number) n).doubleValue()));
                values.add(((Number) n).doubleValue());
            }
            var rect = rect(values);
            boolean movable = !Boolean.TRUE.equals(component.locked()) && (moveOnly.isEmpty() || moveOnly.contains(id));
            if (dashboard) {
                var g = gridItems.get(id);
                check(g != null && rect.equals(new Rect(g.x(), g.y(), g.sizeX(), g.sizeY())));
                movable &= g.movable();
            }
            String alias = "c" + (slots.size() + 1);
            var slot = new Slot(alias, id, optional(component.title(), 100), optional(item.kind(), 64),
                    optional(item.chartType() == null ? component.type() : item.chartType(), 64), movable,
                    item.view() != null && Boolean.TRUE.equals(item.view().get("timeDimension")),
                    item.view() != null && Boolean.TRUE.equals(item.view().get("addedInBatch")), rect);
            if (!dashboard && "VQuery".equals(slot.kind()) && item.view() != null
                    && item.view().get("queryWidth") instanceof Number width
                    && Double.isFinite(width.doubleValue()) && width.doubleValue() > 0) {
                queryWidths.put(alias, width.doubleValue());
            }
            slots.put(alias, slot);
            byId.put(id, slot);
        }
        check(byId.keySet().containsAll(moveOnly));
    }

    private String path(String key) { return (dashboard ? "/" : "/style/") + key; }

    private static Rect rect(List<Double> n) { return new Rect(n.get(0), n.get(1), n.get(2), n.get(3)); }

    private Map<String, Rect> baseline(Plan previous) {
        var result = new LinkedHashMap<String, Rect>();
        slots.forEach((alias, slot) -> result.put(alias, slot.original()));
        if (previous != null) {
            // The conversation manager supplies the complete, signed result of the pending turn.
            for (var change : previous.changes()) {
                if ("reorder".equals(change.op())) continue;
                var slot = byId.get(change.id());
                var values = new ArrayList<>(slot.original().numbers());
                for (int i = 0; i < keys.size(); i++) {
                    Object n = change.values().get(path(keys.get(i)));
                    if (n instanceof Number value) values.set(i, value.doubleValue());
                }
                result.put(slot.alias(), rect(values));
            }
        }
        return result;
    }

    Map<String, Object> context(Plan previous) {
        var effective = baseline(previous);
        var data = new LinkedHashMap<String, Object>();
        data.put("canvas", open.canvasType());
        data.put("preset", choice(open.layout(), LAYOUTS, "keep"));
        if (dashboard) data.put("columns", open.dashboardGrid().columns());
        else {
            data.put("canvasWidth", open.nativeEdit().width());
            data.put("canvasHeight", open.nativeEdit().height());
        }
        data.put("physicalEdges", dashboard ? Map.of("top", 1, "left", 1, "right", open.dashboardGrid().columns())
                : Map.of("top", 0, "left", 0, "right", open.nativeEdit().width(), "bottom", open.nativeEdit().height()));
        data.put("pendingLayout", previous != null);
        if (batchLayoutAllowed()) {
            if (!dashboard) data.put("autoRowWidthsAllowed", true);
            var candidate = batchCandidate(effective);
            if (candidate != null) data.put("batchCandidate", changedPositions(candidate));
        }
        data.put("components", slots.values().stream().map(slot -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("id", slot.alias());
            if (slot.title() != null) row.put("title", slot.title());
            if (slot.kind() != null) row.put("kind", slot.kind());
            if (slot.type() != null) row.put("type", slot.type());
            row.put("movable", slot.movable());
            if (queryWidths.containsKey(slot.alias())) row.put("queryRowWidth", queryWidths.get(slot.alias()));
            if (!dashboard && NativeScreenLayers.decoration(slot.kind())) row.put("decoration", true);
            if (slot.timeDimension()) row.put("timeDimension", true);
            if (slot.addedInBatch()) row.put("addedInBatch", true);
            var values = effective.get(slot.alias()).numbers();
            for (int i = 0; i < keys.size(); i++) row.put(keys.get(i), number(values.get(i)));
            return row;
        }).toList());
        if (Boolean.TRUE.equals(open.presetOnly())) {
            var candidate = preset(effective);
            data.put("presetCandidate", Map.of("outcome", candidate.outcome(), "reason", candidate.reason(),
                    "focus", candidate.focus(), "placements", changedPositions(candidate.positions())));
        }
        return data;
    }

    private List<Map<String, Object>> changedPositions(Map<String, Rect> positions) {
        var proposed = new ArrayList<Map<String, Object>>();
        for (var slot : slots.values()) {
            var rect = positions.get(slot.alias());
            if (slot.original().equals(rect)) continue;
            var row = new LinkedHashMap<String, Object>();
            row.put("id", slot.alias());
            var values = rect.numbers();
            for (int i = 0; i < keys.size(); i++) row.put(keys.get(i), number(values.get(i)));
            proposed.add(row);
        }
        return proposed;
    }

    private Map<String, Rect> batchCandidate(Map<String, Rect> original) {
        if (!batchLayoutAllowed()) return null;
        return checkedBatchGeometry(original);
    }

    private Map<String, Rect> checkedBatchGeometry(Map<String, Rect> original) {
        var candidate = new NativeLayoutPreset(slots.values(), dashboard,
                dashboard ? open.dashboardGrid().columns() : open.nativeEdit().width(), open.nativeEdit().height())
                .batchCandidate(original, queryWidths);
        if (candidate == null) return null;
        try {
            validate(candidate);
            return candidate;
        } catch (InvalidAnswer invalid) {
            return null;
        }
    }

    private NativeLayoutPreset.Candidate preset(Map<String, Rect> original) {
        var result = new NativeLayoutPreset(slots.values(), dashboard,
                dashboard ? open.dashboardGrid().columns() : open.nativeEdit().width(), open.nativeEdit().height())
                .resolve(open.layout(), original);
        validate(result.positions());
        return result;
    }

    Plan answer(JsonNode node, String name, Plan previous) {
        if (Boolean.TRUE.equals(open.presetOnly())) {
            var candidate = preset(baseline(null));
            require(node.isObject() && only(node, Set.of("preset", "outcome", "summary"))
                            && open.layout().equals(node.path("preset").asText())
                            && candidate.outcome().equals(node.path("outcome").asText()),
                    "For the preset button return exactly preset, outcome and summary. Copy presetCandidate.outcome: " + candidate.outcome());
            var summary = node.path("summary");
            require(summary.isTextual() && !summary.asText().isBlank() && summary.asText().length() <= 1000,
                    "Summarize the verified preset candidate in the author's language.");
            return plan(name, candidate.positions(), List.of(summary.asText().strip()));
        }
        if ("batchCandidate".equals(node.path("status").asText())) {
            var summary = node.path("summary");
            var candidate = batchCandidate(baseline(previous));
            // A screen planner may echo the row-fit hint. It only applies to custom rows,
            // never to an already verified candidate. Reject any actual override.
            require(candidate != null && only(node, Set.of("status", "summary", "placements", "constraints", "autoRowWidths"))
                    && (!node.has("autoRowWidths") || !dashboard && open.route().taskPlan() != null
                        && node.path("autoRowWidths").isBoolean())
                    && absentOrEmptyArray(node, "placements") && absentOrEmptyArray(node, "constraints")
                    && summary.isTextual() && !summary.asText().isBlank() && summary.asText().length() <= 1000,
                    "只能选择本轮提供的整页候选并给出摘要。");
            // The editor can describe the verified changes. A model's prose can
            // describe different rectangles even when it selects the correct candidate.
            return plan(name, candidate, List.of());
        }
        require(node.isObject() && only(node, Set.of("status", "placements", "constraints", "summary", "autoRowWidths", "overlayPairs")),
                "只能返回 status、placements、constraints、summary，以及可选的 autoRowWidths 或 overlayPairs。");
        var layers = NativeScreenLayers.read(node, !dashboard && "propose".equals(node.path("status").asText()),
                id -> slots.containsKey(id) ? id : null);
        require(!node.has("autoRowWidths") || node.path("autoRowWidths").isBoolean(), "autoRowWidths 必须为布尔值。");
        boolean flow = node.path("autoRowWidths").asBoolean(false);
        require(!layers.explicit() || !flow, "指定叠放时请给出实际矩形，不使用自动均分。");
        require(!flow || !dashboard && batchLayoutAllowed(),
                "Only return autoRowWidths=true for an unrestricted automatic screen batch.");
        var placements = node.path("placements");
        String status = node.path("status").asText("");
        boolean unchanged = "unchanged".equals(status);
        require((unchanged || "propose".equals(status)) && placements.isArray() && placements.size() <= slots.size(), "Use propose for changes, or unchanged for a verified current layout.");
        var constraints = constraints(node.path("constraints"));
        boolean automaticTask = batchLayoutAllowed() && open.route().taskPlan() != null;
        var summary = node.path("summary");
        require(summary.isTextual() && !summary.asText().isBlank() && summary.asText().length() <= 1000, "Give a short localized summary.");
        var originalProposal = baseline(previous);
        var effective = new LinkedHashMap<>(originalProposal);
        var seen = new HashSet<String>();
        var fields = new HashSet<>(keys);
        fields.add("id");
        var changedIds = new HashSet<String>();
        for (var row : placements) {
            var alias = row.path("id").asText("");
            var slot = slots.get(alias);
            require(slot != null && seen.add(alias), "Use each known component ID in this layer at most once.");
            require(row.isObject() && only(row, fields), "Rectangles accept only id and " + keys + ".");
            var values = new ArrayList<Double>();
            for (String field : keys) {
                var n = row.path(field);
                require(n.isNumber() && Double.isFinite(n.doubleValue()), "Each rectangle requires four numeric coordinates: " + keys + ".");
                values.add(n.doubleValue());
            }
            var rect = rect(values);
            if (!rect.equals(effective.put(alias, rect))) {
                require(slot.movable(), "Component " + alias + " is locked.");
                changedIds.add(alias);
            }
        }
        require(!unchanged || changedIds.isEmpty(), "An unchanged claim cannot supply different coordinates.");
        var beforeConstraints = new LinkedHashMap<>(effective);
        // Models may echo all original rectangles. Only a genuine move or a preserve
        // constraint anchors a sibling when an edge displaces it.
        if (flow && !unchanged && constraints.isEmpty()) ScreenBatchRowFit.fit(slots.values(), effective, seen);
        constrain(effective, constraints, changedIds);
        for (var c : constraints) {
            if ("preserve".equals(c.rule())) require(originalProposal.get(c.id()).equals(effective.get(c.id())),
                    "A requested preserved component cannot also be moved: " + c.id());
        }
        boolean adjusted = !beforeConstraints.equals(effective);
        // An insertion can already fill the intended space. Providers sometimes mark a
        // confirmation as "propose" and echo all or none of the identical rectangles.
        // Only verify equality here. A specified placement never authorizes a fallback move.
        boolean confirmsCurrent = previous == null && open.route() != null && open.route().taskPlan() != null
                && open.route().moveOnly() == null && !layers.explicit() && !flow && constraints.isEmpty()
                && originalProposal.equals(effective) && originalProposal.equals(checkedBatchGeometry(originalProposal));
        require(!unchanged || !constraints.isEmpty() || !placements.isEmpty() || automaticTask || confirmsCurrent
                        || slots.values().stream().noneMatch(Slot::movable),
                "An unchanged layout needs checkable constraints. Encode requested physical edges or fullWidth/fullHeight; use preserve only for an explicit request to retain the current geometry.");
        require(unchanged || adjusted || !changedIds.isEmpty() || !constraints.isEmpty() || layers.explicit()
                        || confirmsCurrent || !seen.isEmpty() && effective.equals(batchCandidate(originalProposal)),
                "Propose must change geometry or express a checkable constraint.");
        try {
            validate(effective, previous == null ? null : originalProposal, layers);
        } catch (InvalidAnswer invalidGeometry) {
            if (layers.explicit()) throw invalidGeometry;
            // For a delegated unrestricted reflow only, use the same verified alternative shown to this model.
            var fallback = batchCandidate(originalProposal);
            if (fallback == null) throw invalidGeometry;
            return plan(name, fallback, List.of());
        }
        // The model may describe its approximate coordinates; the preview shows the verified final rectangles.
        return plan(name, effective, adjusted || confirmsCurrent || automaticTask && unchanged
                ? List.of() : List.of(summary.asText().strip()), layers, previous);
    }

    private Plan plan(String name, Map<String, Rect> effective, List<String> advice) {
        return plan(name, effective, advice, new NativeScreenLayers(), null);
    }

    private Plan plan(String name, Map<String, Rect> effective, List<String> advice, NativeScreenLayers layers, Plan previous) {
        var changes = new ArrayList<NativeChange>();
        for (var slot : slots.values()) {
            var values = new LinkedHashMap<String, Object>();
            var original = slot.original().numbers();
            var next = effective.get(slot.alias()).numbers();
            for (int i = 0; i < keys.size(); i++) {
                if (!original.get(i).equals(next.get(i))) values.put(path(keys.get(i)), number(next.get(i)));
            }
            if (!values.isEmpty()) changes.add(new NativeChange("set", "componentData", slot.id(), values, null, null));
        }
        if (!dashboard) {
            var order = new ArrayList<>(slots.keySet());
            if (previous != null) for (var change : previous.changes()) {
                if (!"reorder".equals(change.op())) continue;
                var item = byId.get(change.id());
                var anchor = byId.get(change.relativeTo());
                if (!item.movable() || layers.allows(item.alias(), anchor.alias())) continue;
                order.remove(item.alias());
                order.add(order.indexOf(anchor.alias()) + ("after".equals(change.place()) ? 1 : 0), item.alias());
                changes.add(change);
            }
            layers.order(order, effective, alias -> slots.get(alias).movable(), alias -> slots.get(alias).id(), changes);
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), advice,
                null, null, List.copyOf(changes), null);
    }

    private List<Constraint> constraints(JsonNode input) {
        require(input.isArray() && input.size() <= 12, "constraints must be a bounded array of {rule, ids}.");
        var requirements = new LinkedHashSet<Constraint>();
        for (var node : input) {
            String rule = node.path("rule").asText("");
            var ids = node.path("ids");
            require(node.isObject() && only(node, Set.of("rule", "ids")) && RULES.contains(rule)
                            && (!dashboard || !Set.of("bottom", "fullHeight").contains(rule))
                            && ids.isArray() && !ids.isEmpty() && ids.size() <= slots.size(),
                    "Use {rule, ids:[component aliases]}. Dashboard has no fixed bottom edge.");
            for (var id : ids) {
                String alias = id.asText("");
                require(slots.containsKey(alias) && requirements.add(new Constraint(rule, alias)),
                        "Constraint targets must be unique, known component aliases.");
            }
        }
        for (var id : slots.keySet()) {
            if (requirements.contains(new Constraint("left", id)) && requirements.contains(new Constraint("right", id)))
                requirements.add(new Constraint("fullWidth", id));
            if (requirements.contains(new Constraint("top", id)) && requirements.contains(new Constraint("bottom", id)))
                requirements.add(new Constraint("fullHeight", id));
        }
        return List.copyOf(requirements);
    }

    private void constrain(Map<String, Rect> rects, List<Constraint> constraints, Set<String> explicit) {
        if (constraints.isEmpty()) return;
        double origin = dashboard ? 1 : 0;
        double width = dashboard ? open.dashboardGrid().columns() : open.nativeEdit().width();
        double height = open.nativeEdit().height();
        var anchored = new HashSet<>(explicit);
        for (var c : constraints) {
            var r = rects.get(c.id());
            var next = switch (c.rule()) {
                case "top" -> new Rect(r.x(), origin, r.width(), r.height());
                case "left" -> new Rect(origin, r.y(), r.width(), r.height());
                case "right" -> new Rect(origin + width - r.width(), r.y(), r.width(), r.height());
                case "bottom" -> new Rect(r.x(), height - r.height(), r.width(), r.height());
                case "fullWidth" -> new Rect(origin, r.y(), width, r.height());
                case "fullHeight" -> new Rect(r.x(), origin, r.width(), height);
                default -> r;
            };
            require(slots.get(c.id()).movable() || next.equals(r), "The requested edge is blocked by locked component " + c.id() + ".");
            anchored.add(c.id());
            rects.put(c.id(), next);
        }
        if (!dashboard || constraints.stream().allMatch(c -> "preserve".equals(c.rule()))) return;
        var grid = grid(rects);
        try {
            // Only siblings displaced by a required edge move. Explicit coordinates and fixed items stay anchored.
            for (var p : DashboardGridLayout.shiftBlockers(grid, anchored))
                rects.put(p.id(), new Rect(p.x(), p.y(), p.sizeX(), p.sizeY()));
        } catch (DashboardGridLayout.Conflict conflict) {
            throw new InvalidAnswer("The requested physical edges conflict at " + conflict.ids()
                    + ". Include compatible rectangles for the constrained components and their movable neighbours.");
        }
    }

    private DashboardGrid grid(Map<String, Rect> rects) {
        var grid = new ArrayList<GridItem>();
        for (var slot : slots.values()) {
            var r = rects.get(slot.alias());
            require(r.numbers().stream().allMatch(n -> n == Math.rint(n) && n >= 1 && n <= Integer.MAX_VALUE),
                    "Dashboard coordinates and sizes must be positive integers for " + slot.alias() + ".");
            grid.add(new GridItem(slot.alias(), (int) r.x(), (int) r.y(), (int) r.width(), (int) r.height(), slot.movable(), false));
        }
        return new DashboardGrid(open.dashboardGrid().columns(), grid);
    }

    private static Number number(double n) {
        // The browser serializes 32.0 as 32 when returning a signed proposal.
        if (n == Math.rint(n) && n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE) return (int) n;
        if (n == Math.rint(n) && Math.abs(n) <= 9_007_199_254_740_991L) return (long) n;
        return n;
    }

    private void validate(Map<String, Rect> rects) {
        validate(rects, null, new NativeScreenLayers());
    }

    private void validate(Map<String, Rect> rects, Map<String, Rect> pending, NativeScreenLayers layers) {
        if (dashboard) {
            try {
                DashboardGridLayout.resolve(grid(rects), "keep", List.of());
            } catch (DashboardGridLayout.Conflict conflict) {
                throw new InvalidAnswer("Invalid dashboard geometry: " + conflict.reason() + " " + conflict.ids()
                        + ". Keep fixed rectangles and resolve the final positions of all affected siblings in the same proposal.");
            }
            return;
        }
        var checked = new ArrayList<Slot>();
        for (var slot : slots.values()) {
            var r = rects.get(slot.alias());
            if (slot.addedInBatch() || !r.equals(slot.original())) {
                if (batchLayoutAllowed() && !layers.explicit() && queryWidths.containsKey(slot.alias())) {
                    double needed = Math.min(open.nativeEdit().width(), queryWidths.get(slot.alias()));
                    double lines = Math.ceil(needed / r.width());
                    require(r.width() >= needed || r.height() >= lines * 72,
                            "查询栏需容纳全部控件和按钮，请使用 queryRowWidth 或给换行留足高度。");
                }
                require(r.x() >= 0 && r.y() >= 0 && r.width() > 0 && r.height() > 0
                        && r.x() + r.width() <= open.nativeEdit().width() && r.y() + r.height() <= open.nativeEdit().height(),
                        "The rectangle for " + slot.alias() + " exceeds the screen bounds.");
            }
            for (var other : checked) {
                if (NativeScreenLayers.decoration(slot.kind()) || NativeScreenLayers.decoration(other.kind())
                        || layers.allows(slot.alias(), other.alias())) continue;
                var before = pending == null ? (slot.addedInBatch() ? null : slot.original()) : pending.get(slot.alias());
                var otherBefore = pending == null ? (other.addedInBatch() ? null : other.original()) : pending.get(other.alias());
                require(NativeScreenLayers.safe(before, otherBefore, r, rects.get(other.alias())),
                        "大屏组件 " + slot.alias() + " 与 " + other.alias() + " 会产生新的内容遮挡。请分开摆放，只有作者明确要求叠放时才列入 overlayPairs。");
            }
            checked.add(slot);
        }
    }

    private boolean batchLayoutAllowed() {
        var route = open.route();
        return route != null && route.placementIntent() == null && route.moveOnly() == null
                && (route.taskPlan() != null || slots.values().stream().anyMatch(Slot::addedInBatch));
    }

    private static boolean absentOrEmptyArray(JsonNode node, String key) {
        var value = node.get(key);
        return value == null || value.isArray() && value.isEmpty();
    }

    private static boolean only(JsonNode object, Set<String> allowed) {
        for (var it = object.fieldNames(); it.hasNext();) if (!allowed.contains(it.next())) return false;
        return true;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new InvalidAnswer(reason);
    }
}
