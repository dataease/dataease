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
    private final ScreenPanelLayout panels = new ScreenPanelLayout();
    private final Open open;
    private final boolean dashboard;
    private final List<String> keys;
    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final Map<String, Double> queryWidths = new HashMap<>();
    private final Map<String, List<ScreenQueryBand>> queryBreaks = new HashMap<>();
    private final Map<String, Double> queryHeights = new HashMap<>();
    private final Map<String, Slot> byId = new HashMap<>();

    record Rect(double x, double y, double width, double height) {
        List<Double> numbers() { return List.of(x, y, width, height); }
        boolean overlaps(Rect other) {
            return x < other.x + other.width && other.x < x + width
                    && y < other.y + other.height && other.y < y + height;
        }
    }
    record Slot(String alias, String id, String title, String kind, String type, boolean movable, boolean timeDimension, boolean addedInBatch, Rect original) {
        boolean decorative() { return NativeScreenLayers.decoration(kind, type); }
        boolean pageHeader() { return "DeDecoration".equals(kind) && "DePageHeader".equals(type); }
    }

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
            if (movable && "VQuery".equals(slot.kind()) && item.view() != null
                    && item.view().get("queryMinHeight") instanceof Number minimum
                    && Double.isFinite(minimum.doubleValue()) && minimum.doubleValue() > 0
                    && minimum.doubleValue() <= (dashboard ? 2048 : nativeEdit.height()))
                queryHeights.put(alias, Math.ceil(minimum.doubleValue()));
            if (!dashboard && "VQuery".equals(slot.kind()) && item.view() != null
                    && item.view().get("queryWidth") instanceof Number width
                    && Double.isFinite(width.doubleValue()) && width.doubleValue() > 0) {
                queryWidths.put(alias, width.doubleValue());
                queryBreaks.put(alias, ScreenQueryBand.read(item.view().get("queryBreaks")));
            }
            if (!dashboard && item.view() != null) panels.register(slot, item.view().get("reportRole"));
            slots.put(alias, slot);
            byId.put(id, slot);
        }
        panels.connect(slots.values());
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
        if (dashboard) {
            data.put("columns", open.dashboardGrid().columns());
            data.put("firstScreenRows", Math.floorDiv(open.dashboardGrid().columns(), 2));
        } else {
            data.put("canvasWidth", open.nativeEdit().width());
            data.put("canvasHeight", open.nativeEdit().height());
            if (slots.values().stream().anyMatch(Slot::addedInBatch)) {
                var surface = screen();
                data.put("readableChartPx", Map.of("width", surface.chartWidth(), "height", surface.chartHeight()));
            }
        }
        data.put("physicalEdges", dashboard ? Map.of("top", 1, "left", 1, "right", open.dashboardGrid().columns())
                : Map.of("top", 0, "left", 0, "right", open.nativeEdit().width(), "bottom", open.nativeEdit().height()));
        data.put("pendingLayout", previous != null);
        if (previous == null) {
            var footer = noteFooter(effective);
            if (footer != null) data.put("noteFooter", changedPositions(footer));
        }
        if (canFillRows(previous)) data.put("fillAnalysisRowsAllowed", true);
        if (batchLayoutAllowed()) {
            if (!dashboard) data.put("autoRowWidthsAllowed", true);
            var candidate = batchCandidate(effective);
            if (candidate != null) data.put("batchCandidate", changedPositions(candidate));
        } else if (previous == null && open.route() != null && open.route().taskPlan() != null
                && "specified".equals(open.route().placementIntent()) && open.route().moveOnly() == null
                && hasPendingContent()) {
            // A reference gives the planner a feasible starting point for a constrained
            // layout. It never authorizes the candidate shortcut or an automatic fallback.
            var reference = checkedBatchGeometry(effective);
            if (reference != null) data.put("referencePlacements", changedPositions(reference));
        }
        data.put("components", slots.values().stream().map(slot -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("id", slot.alias());
            if (slot.title() != null) row.put("title", slot.title());
            if (slot.kind() != null) row.put("kind", slot.kind());
            if (slot.type() != null) row.put("type", slot.type());
            row.put("movable", slot.movable());
            panels.describe(slot, row);
            if (queryWidths.containsKey(slot.alias())) row.put("queryRowWidth", queryWidths.get(slot.alias()));
            if (queryHeights.containsKey(slot.alias())) row.put("queryMinHeight", queryHeights.get(slot.alias()));
            if (!dashboard && slot.decorative()) row.put("decoration", true);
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

    private CreationSurface screen() {
        return new CreationSurface(false, (int) open.nativeEdit().width(), (int) open.nativeEdit().height(), 0);
    }

    private boolean undersizedAnalysis(Map<String, Rect> layout) {
        var surface = screen();
        for (var slot : slots.values()) {
            if (!slot.movable() || !"UserView".equals(slot.kind()) || slot.type() == null
                    || Set.of("indicator", "gauge", "liquid", "rich-text", "picture-group").contains(slot.type())) continue;
            var bounds = layout.get(slot.alias());
            // Existing inset plots can be slightly shorter than a full card.
            // Do not reject a better insertion just because it keeps them intact.
            double width = slot.addedInBatch() ? surface.chartWidth() : Math.min(surface.chartWidth(), slot.original().width());
            double height = slot.addedInBatch() ? surface.chartHeight() : Math.min(surface.chartHeight(), slot.original().height());
            if (bounds.width() < width || bounds.height() < height) return true;
        }
        return false;
    }

    Optional<Plan> recoveryPlan(String name) {
        if (!batchLayoutAllowed() || Boolean.TRUE.equals(open.presetOnly()) || open.plan() != null
                || !"keep".equals(Objects.toString(open.layout(), "keep"))
                || !hasPendingContent()) return Optional.empty();
        return Optional.ofNullable(batchCandidate(baseline(null))).map(candidate -> plan(name, candidate, List.of()));
    }

    private Map<String, Rect> batchCandidate(Map<String, Rect> original) {
        if (!batchLayoutAllowed()) return null;
        return checkedBatchGeometry(original);
    }

    // Give a single new footer its own row. Keep the original columns,
    // gutters, controls and header. Only rows with spare plot height may shrink.
    private Map<String, Rect> noteFooter(Map<String, Rect> original) {
        if (dashboard || open.route() == null || open.route().moveOnly() != null) return null;
        var added = slots.values().stream().filter(Slot::addedInBatch).toList();
        if (added.size() != 1 || !added.getFirst().movable() || !"rich-text".equals(added.getFirst().type())) return null;
        var surface = screen();
        var body = slots.values().stream().filter(s -> !s.addedInBatch() && (!s.decorative() || s.pageHeader()))
                .sorted(Comparator.comparingDouble(s -> s.original().y())).toList();
        if (body.isEmpty()) return null;
        var edges = new TreeSet<Double>();
        double left = surface.width(), right = 0, lockedBottom = 0;
        for (var slot : body) {
            Rect box = original.get(slot.alias());
            edges.add(box.y());
            edges.add(box.y() + box.height());
            if (!slot.movable()) lockedBottom = Math.max(lockedBottom, box.y() + box.height());
            left = Math.min(left, box.x());
            right = Math.max(right, box.x() + box.width());
        }
        if (right - left < surface.width() * .65) return null;
        int height = Math.max(44, surface.gap() * 3);
        double remaining = Math.ceil(edges.last() + surface.gap() + height + surface.margin() - surface.height());
        var placed = new LinkedHashMap<>(original);
        // Sweep shared edges from the bottom. A large plot can span two
        // neighbours. Every plot crossing a cut gives up the same height,
        // preserving shared edges and keeping the query band and KPIs intact.
        while (remaining > 0 && edges.size() > 1) {
            double end = edges.pollLast();
            double start = edges.last();
            if (start < lockedBottom) break;
            double cut = Math.min(remaining, end - start - surface.gap());
            boolean occupied = false;
            for (var slot : body) {
                var r = placed.get(slot.alias());
                if (r.y() >= end || r.y() + r.height() <= start) continue;
                occupied = true;
                if (!"UserView".equals(slot.kind()) || slot.type() == null
                        || Set.of("indicator", "gauge", "liquid", "rich-text", "picture-group").contains(slot.type())) {
                    cut = 0;
                    break;
                }
                cut = Math.min(cut, r.height() - surface.chartHeight());
            }
            if (!occupied || cut < 1) continue;
            cut = Math.floor(cut);
            for (var slot : body) {
                var r = placed.get(slot.alias());
                if (r.y() >= end)
                    placed.put(slot.alias(), new Rect(r.x(), r.y() - cut, r.width(), r.height()));
                else if (r.y() + r.height() > start)
                    placed.put(slot.alias(), new Rect(r.x(), r.y(), r.width(), r.height() - cut));
            }
            remaining -= cut;
        }
        if (remaining > 0) return null;
        placed.put(added.getFirst().alias(), new Rect(left, surface.height() - surface.margin() - height, right - left, height));
        try {
            validate(placed);
            return placed;
        } catch (InvalidAnswer invalid) {
            return null;
        }
    }

    private boolean canFillRows(Plan previous) {
        return previous == null && open.route() != null && open.route().taskPlan() != null
                && open.route().moveOnly() == null && slots.values().stream().anyMatch(Slot::addedInBatch);
    }

    // A quoted request can constrain one row or the entire layout. Have the planner
    // resolve that distinction once. Do not silently change a requested width or gap.
    void reviewSpacing(JsonNode answer, Plan plan) {
        if (!canFillRows(null) || !"propose".equals(answer.path("status").asText())
                || !answer.path("overlayPairs").isEmpty() || plan.changes() == null) return;
        if (!answer.path("constraints").isEmpty()) {
            reviewPhysicalEdges(answer, plan);
            return;
        }
        if (!"specified".equals(open.route().placementIntent()) || answer.has("fillAnalysisRows")) return;
        var proposed = new LinkedHashSet<String>();
        for (var row : answer.path("placements")) proposed.add(row.path("id").asText(""));
        var current = baseline(plan);
        var filled = new LinkedHashMap<>(current);
        layoutEngine().fillAnalysisRows(filled, proposed);
        if (filled.equals(current)) return;
        try {
            validate(filled);
        } catch (InvalidAnswer cannotFit) {
            return;
        }
        var suggested = proposed.stream().filter(id -> !Objects.equals(filled.get(id), current.get(id)))
                .limit(6).map(id -> id + "=" + filled.get(id).numbers().stream().map(VisualizationArrangement::number).toList()).toList();
        throw new InvalidAnswer("分析图旁留有可补齐的空位。可按 " + keys + " 调整 " + suggested
                + "。保留作者明确指定的位置和所有其他操作。若只是指定查询栏位置，允许调整图宽，用 fillAnalysisRows=true。"
                + "若作者要求固定宽度、列位置或留白，保留原要求并用 fillAnalysisRows=false。");
    }

    // Physical constraints override coordinates. If a new batch gave two different
    // answers for the same component, ask once before discarding its content margins.
    // An edge-only request and movement of neighbouring components are unambiguous.
    private void reviewPhysicalEdges(JsonNode answer, Plan plan) {
        if (answer.path("placements").isEmpty()) return;
        var targets = new HashSet<String>();
        for (var constraint : constraints(answer.get("constraints")))
            if (!"preserve".equals(constraint.rule())) targets.add(constraint.id());
        if (targets.isEmpty()) return;
        var effective = baseline(plan);
        for (var row : answer.get("placements")) {
            String id = row.path("id").asText();
            if (!targets.contains(id)) continue;
            var actual = effective.get(id).numbers();
            for (int i = 0; i < keys.size(); i++) {
                if (Math.abs(row.path(keys.get(i)).asDouble() - actual.get(i)) < 0.001) continue;
                throw new InvalidAnswer(id + " 的 placements 和物理边缘 constraints 不一致。后者会将 " + keys
                        + " 改为 " + actual.stream().map(VisualizationArrangement::number).toList()
                        + "。请核对本轮原话。如果仅要求相对位置或对齐内容区，保留页边距并去掉对应的物理约束。"
                        + "如果明确要求贴边或占满画布，保留约束，使矩形与之相符。其他操作和约束不变。");
            }
        }
    }

    private NativeLayoutPreset layoutEngine() {
        return new NativeLayoutPreset(slots.values(), dashboard,
                dashboard ? open.dashboardGrid().columns() : open.nativeEdit().width(), open.nativeEdit().height(), queryHeights);
    }

    private Map<String, Rect> checkedBatchGeometry(Map<String, Rect> original) {
        var candidate = dashboard ? null : panels.reserve(slots.values(), original, screen(), queryWidths, queryHeights, queryBreaks);
        if (candidate == null) candidate = layoutEngine().batchCandidate(original, queryWidths, queryBreaks);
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
        return answer(node, name, previous, false);
    }

    Plan answer(JsonNode node, String name, Plan previous, boolean discardSummary) {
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
        if ("noteFooter".equals(node.path("status").asText())) {
            var footer = previous == null ? noteFooter(baseline(null)) : null;
            require(footer != null && only(node, Set.of("status", "summary"))
                            && VisualizationRepair.validSummary(node.path("summary")),
                    "只有上下文提供 noteFooter 且作者要在底部新增单行说明时，才可以只返回 noteFooter 和摘要。");
            return plan(name, footer, List.of());
        }
        if ("batchCandidate".equals(node.path("status").asText())) {
            var summary = node.path("summary");
            var candidate = batchCandidate(baseline(previous));
            // A screen planner may echo the row-fit hint. It only applies to custom rows,
            // never to an already verified candidate. Reject any actual override.
            require(candidate != null && only(node, Set.of("status", "summary", "placements", "constraints", "autoRowWidths", "fillAnalysisRows"))
                    && (!node.has("fillAnalysisRows") || canFillRows(previous) && node.path("fillAnalysisRows").isBoolean())
                    && (!node.has("autoRowWidths") || !dashboard && open.route().taskPlan() != null
                        && node.path("autoRowWidths").isBoolean())
                    && absentOrEmptyArray(node, "placements") && absentOrEmptyArray(node, "constraints")
                    && summary.isTextual() && !summary.asText().isBlank() && summary.asText().length() <= 1000,
                    "只能选择本轮提供的整页候选并给出摘要。");
            // The editor can describe the verified changes. A model's prose can
            // describe different rectangles even when it selects the correct candidate.
            return plan(name, candidate, List.of());
        }
        require(node.isObject() && only(node, Set.of("status", "placements", "constraints", "summary",
                        "autoRowWidths", "overlayPairs", "overlayQuote", "fillAnalysisRows")),
                "只能返回 status、placements、constraints、summary，以及可选的 autoRowWidths、overlayPairs、overlayQuote 或 fillAnalysisRows。");
        var layers = NativeScreenLayers.read(node, !dashboard && "propose".equals(node.path("status").asText()),
                id -> slots.containsKey(id) ? id : null);
        if (node.has("overlayQuote") || layers.explicit() && slots.values().stream().anyMatch(Slot::addedInBatch))
            require(layers.explicit() && VisualizationIntentRouter.quoted(node.get("overlayQuote"), open.purpose()),
                    "新增内容和图表默认分开摆放。仅在作者明确要求叠放时使用 overlayPairs，"
                            + "同时用 overlayQuote 逐字摘录叠放要求。不能靠声明叠放消除位置冲突。");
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
        require(!node.has("fillAnalysisRows") || node.get("fillAnalysisRows").isBoolean(), "fillAnalysisRows 必须为布尔值。");
        boolean fillRows = node.path("fillAnalysisRows").asBoolean(false);
        require(!fillRows || canFillRows(previous) && !unchanged && !layers.explicit() && constraints.isEmpty(),
                "仅在新增后的自由排版中使用 fillAnalysisRows，保留指定尺寸、物理约束与叠放时省略此项。");
        boolean automaticTask = batchLayoutAllowed() && open.route().taskPlan() != null;
        var summary = node.path("summary");
        require(VisualizationRepair.validSummary(summary), "Give a short localized summary.");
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
        if (fillRows || automaticTask && canFillRows(previous) && !node.has("fillAnalysisRows")
                && !unchanged && !layers.explicit() && constraints.isEmpty()) {
            layoutEngine().fillAnalysisRows(effective, seen);
        }
        if (dashboard && !unchanged && previous == null && constraints.isEmpty() && batchLayoutAllowed()
                && !queryHeights.isEmpty()) layoutEngine().fitExpandedQuery(effective);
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
                "已满足相对布局时，unchanged 的 placements 必须原样列出已对齐目标的现有矩形，不能空数组。物理边缘或通栏要求必须使用对应 constraints。");
        // An exact echo of the entire verified layer is also a valid
        // unchanged receipt. A partial or empty proposal still needs proof.
        boolean exactEcho = previous == null && !hasPendingContent() && !seen.isEmpty()
                && seen.size() == slots.size() && effective.equals(originalProposal);
        require(unchanged || exactEcho || adjusted || !changedIds.isEmpty() || !constraints.isEmpty() || layers.explicit()
                        || confirmsCurrent || !seen.isEmpty() && effective.equals(batchCandidate(originalProposal)),
                "propose 要给出变化项或真实边缘约束。现状已经满足时用 unchanged，在 placements 中原样给出已对齐组件的当前矩形。");
        try {
            validate(effective, previous == null ? null : originalProposal, layers);
        } catch (InvalidAnswer invalidGeometry) {
            if (layers.explicit()) throw invalidGeometry;
            // For a delegated unrestricted reflow only, use the same verified alternative shown to this model.
            var fallback = batchCandidate(originalProposal);
            if (fallback == null) throw invalidGeometry;
            return plan(name, fallback, List.of());
        }
        // Prefer a fully readable candidate over a valid but squeezed grid, only on
        // unconstrained automatic placement. Never override a selected position or overlay.
        if (!dashboard && previous == null && batchLayoutAllowed() && !layers.explicit() && constraints.isEmpty()
                && slots.values().stream().anyMatch(Slot::addedInBatch) && undersizedAnalysis(effective)) {
            var candidate = batchCandidate(originalProposal);
            if (candidate != null && !undersizedAnalysis(candidate)) return plan(name, candidate, List.of());
        }
        // The model may describe its approximate coordinates; the preview shows the verified final rectangles.
        return plan(name, effective, discardSummary || adjusted || confirmsCurrent || automaticTask && unchanged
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
        if (!layers.explicit()) {
            queryHeights.forEach((id, height) -> {
                var rect = rects.get(id);
                require(rect.height() >= height, "查询栏 " + id + " 至少需要 "
                        + number(height) + (dashboard ? " 格" : " 像素") + "，请给全部控件和按钮留足高度。");
            });
        }
        if (dashboard) {
            try {
                DashboardGridLayout.resolve(grid(rects), "keep", List.of());
            } catch (DashboardGridLayout.Conflict conflict) {
                throw new InvalidAnswer("Invalid dashboard geometry: " + conflict.reason() + " " + conflict.ids()
                        + ". Keep fixed rectangles and resolve the final positions of all affected siblings in the same proposal.");
            }
            return;
        }
        if (!layers.explicit() && !panels.intact(rects, slots.values(), !hasPendingContent()))
            throw new InvalidAnswer("重排时保留已有图文分区。insideFrame 指定原分区，内部图表或插图跟随外框移动，"
                    + "不得脱离外框或侵入顶部标题区。有 batchCandidate 时可直接采用。");
        var checked = new ArrayList<Slot>();
        var collisions = new ArrayList<String>();
        for (var slot : slots.values()) {
            var r = rects.get(slot.alias());
            boolean changed = slot.addedInBatch() || !r.equals(slot.original());
            double minimum = queryHeights.getOrDefault(slot.alias(), 0d);
            if (slot.movable() && queryWidths.containsKey(slot.alias()) && (changed || minimum > r.height())) {
                var bands = queryBreaks.get(slot.alias());
                double required = ScreenQueryBand.minimum(r.width(), queryWidths.get(slot.alias()), minimum, bands);
                if (!Double.isFinite(required)) {
                    int minWidth = bands == null || bands.isEmpty() ? 1 : bands.getLast().width();
                    throw new InvalidAnswer("查询栏 " + slot.alias() + " 至少需要 " + minWidth + " 像素宽，请重新排布。");
                }
                require(r.height() >= required, "查询栏 " + slot.alias() + " 在当前宽度下至少需要 "
                        + (int) required + " 像素高，请为控件和按钮留足空间。");
            }
            if (changed) {
                require(r.x() >= 0 && r.y() >= 0 && r.width() > 0 && r.height() > 0
                        && r.x() + r.width() <= open.nativeEdit().width() && r.y() + r.height() <= open.nativeEdit().height(),
                        "The rectangle for " + slot.alias() + " exceeds the screen bounds.");
            }
            for (var other : checked) {
                if (slot.decorative() || other.decorative()
                        || layers.allows(slot.alias(), other.alias())) continue;
                if (!layers.explicit() && panels.paired(slot, other)) continue;
                var before = pending == null ? (slot.addedInBatch() ? null : slot.original()) : pending.get(slot.alias());
                var otherBefore = pending == null ? (other.addedInBatch() ? null : other.original()) : pending.get(other.alias());
                if (collisions.size() < 8 && !NativeScreenLayers.safe(before, otherBefore, r, rects.get(other.alias())))
                    collisions.add(slot.alias() + " 与 " + other.alias());
            }
            checked.add(slot);
        }
        if (!collisions.isEmpty())
            throw new InvalidAnswer("大屏组件 " + String.join("、", collisions) + " 会产生新的内容遮挡。"
                    + "核对所有矩形的左右和上下边界，分开摆放受影响的组件。若有 referencePlacements，"
                    + "优先从该数组出发，只按作者明确的几何要求调整，禁止自行添加叠放。");
    }

    private boolean batchLayoutAllowed() {
        var route = open.route();
        return route != null && route.placementIntent() == null && route.moveOnly() == null
                && (route.taskPlan() != null || hasPendingContent());
    }

    private boolean hasPendingContent() {
        return slots.values().stream().anyMatch(slot -> slot.addedInBatch()
                || queryHeights.getOrDefault(slot.alias(), 0d) > slot.original().height());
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
