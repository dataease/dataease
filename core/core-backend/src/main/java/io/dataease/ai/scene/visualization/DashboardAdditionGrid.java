package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Verify both sides of a dashboard insertion against the unsaved editor layer before delivery. */
final class DashboardAdditionGrid {
    private static final Set<String> COORDINATES = Set.of("x", "y", "sizeX", "sizeY");
    private static final Set<String> PATHS = Set.of("/x", "/y", "/sizeX", "/sizeY");
    private static final Pattern POSITION_REQUEST = Pattern.compile(
            "(?iu)(?:坐标|坐標|位置|置顶|置頂|固定|首行|末行|尾行|首排|顶[部端行]|頂[部端行]|底[部端行]|"
                    + "[上下左右][方侧側边邊角面]|[上下]移|居中|对齐|對齊|第\\s*[\\p{N}零〇一二三四五六七八九十百千万兩两]+\\s*[行排列格]|"
                    + "[\\p{N}零〇一二三四五六七八九十百千万兩两]+\\s*[行排]|"
                    + "(?:^|[^a-z])(?:x|y|top|row)\\s*[\"']?\\s*[:=：]|[（(]\\s*\\d+\\s*[,，]\\s*\\d+\\s*[)）]|"
                    + "\\b(?:rows?|coordinates?|position|top|bottom|above|below|center|centre|align|pin)\\b)");
    private static final String FILTER = "(?:过滤|過濾|筛选|篩選|查询|查詢)(?:组件|組件|控件|器|条|條)?";
    private static final String CHART = "(?:图表?|圖表?)";
    private static final String TOP = "(?:最)?(?:顶[部端]|頂[部端]|上[方面]|首行)";
    private static final String BELOW = "下[方边邊面]";
    private static final String PUT = "(?:放置|放|摆|擺|排|设置|設置|添加|新增|加)(?:在|于|於|到)?";
    private static final String COUNT = "(?:一?[张張个個条條])?";
    private static final Pattern NATIVE_ORDER = Pattern.compile(
            FILTER + "(?:" + PUT + "|在)" + TOP + "|" + TOP + PUT + COUNT + FILTER + "|"
                    + CHART + "(?:" + PUT + "|在)(?:" + FILTER + "的?)?" + BELOW + "|"
                    + BELOW + PUT + COUNT + CHART + "|"
                    + "(?i:\\b(?:the )?filter (?:at|on) (?:the )?top\\b|"
                    + "\\b(?:the )?chart (?:below|under)(?: (?:the filter|it))?\\b)");
    private static final Pattern NEGATED_ORDER = Pattern.compile("(?iu)(?:不|别|別|避免|禁止|\\b(?:not|never|don't)\\b).{0,12}$");

    private DashboardAdditionGrid() { }

    static boolean exact(NativeChange change) {
        return change.values() != null && change.values().get(NativeStructureEdits.PLACEMENT) instanceof Map<?, ?>;
    }

    private static int coordinate(Object value) {
        if (!(value instanceof Number n) || n.intValue() < 1 || n.intValue() != n.doubleValue())
            throw invalid("Grid coordinates and sizes must be positive integers.");
        return n.intValue();
    }

    static void requireRectangle(Map<?, ?> values) {
        if (!values.keySet().equals(COORDINATES)) throw invalid("For /placement provide x, y, sizeX and sizeY.");
        values.values().forEach(DashboardAdditionGrid::coordinate);
    }

    /** Give top filter bars their native size before checking a batch that also pins dashboard rectangles. */
    static List<NativeChange> resolveTop(Open open, List<NativeChange> changes) {
        var grid = open.dashboardGrid();
        if (grid == null || !"dashboard".equals(open.canvasType()) || changes == null
                || changes.stream().noneMatch(c -> exact(c) || "set".equals(c.op()) && c.values() != null
                        && "componentData".equals(c.scope()) && !Collections.disjoint(PATHS, c.values().keySet()))) {
            return changes;
        }
        var removed = changes.stream().filter(c -> NativeStructureEdits.DELETE.equals(c.op()))
                .map(NativeChange::id).collect(Collectors.toSet());
        var result = new ArrayList<>(changes);
        int row = 1;
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!NativeChartBindings.ADD_QUERY.equals(change.op()) || change.values() == null
                    || !"top".equals(change.values().get(NativeStructureEdits.PLACEMENT))
                    || !(change.values().get(NativeChartBindings.CONDITIONS) instanceof List<?> conditions)) continue;

            // The native template is four rows tall. A replaced full-width strip can be reused down to
            // three rows per group of four conditions, exactly as in the editor's top insertion.
            int minimum = Math.max(3, Math.ceilDiv(conditions.size(), 4) * 3);
            int height = Math.max(4, minimum);
            for (var old : grid.items()) {
                if (removed.contains(old.id()) && old.x() == 1 && old.y() == row && old.sizeX() == grid.columns()
                        && old.sizeY() >= minimum && old.sizeY() < height) height = old.sizeY();
            }
            var values = new LinkedHashMap<>(change.values());
            values.put(NativeStructureEdits.PLACEMENT, Map.of("x", 1, "y", row, "sizeX", grid.columns(), "sizeY", height));
            result.set(i, new NativeChange(change.op(), change.scope(), change.id(), values, change.relativeTo(), change.place()));
            row += height;
        }
        // On a fresh layer, the editor owns the rows of an unpositioned chart/filter pair.
        // The model may have estimated the top bar as a single row. Keep its chart data, column
        // and dimensions and sign the first free row below the actual native bar.
        if (row > 1 && changes.size() == 2 && grid.items().isEmpty()
                && (open.components() == null || open.components().isEmpty())
                && open.plan() == null && (open.dialogue() == null || open.dialogue().isEmpty())
                && !pinsChart(open.purpose())
                && !NativeChartBindings.soleChartBinding(changes).isEmpty()) {
            for (int i = 0; i < changes.size(); i++) {
                var chart = changes.get(i);
                if (!NativeComponentAdditions.OP.equals(chart.op()) || !exact(chart)) continue;
                var placement = (Map<?, ?>) chart.values().get(NativeStructureEdits.PLACEMENT);
                requireRectangle(placement);
                if (coordinate(placement.get("y")) >= row) continue;
                var values = new LinkedHashMap<>(chart.values());
                values.put(NativeStructureEdits.PLACEMENT, Map.of("x", placement.get("x"), "y", row,
                        "sizeX", placement.get("sizeX"), "sizeY", placement.get("sizeY")));
                result.set(i, new NativeChange(chart.op(), chart.scope(), chart.id(), values, chart.relativeTo(), chart.place()));
            }
        }
        return result;
    }

    private static boolean pinsChart(String purpose) {
        String request = Objects.toString(purpose, "");
        if (!POSITION_REQUEST.matcher(request).find()) return false;
        var compatible = NATIVE_ORDER.matcher(request);
        while (compatible.find()) {
            if (NEGATED_ORDER.matcher(request.substring(Math.max(0, compatible.start() - 20), compatible.start())).find()) {
                return true;
            }
        }
        // A top filter and a chart below it describe ordering. A row/coordinate or a contrary
        // placement elsewhere in the request must still be respected.
        return POSITION_REQUEST.matcher(compatible.replaceAll(" ")).find();
    }

    static void validate(Open open, List<String> unavailable, List<NativeChange> changes, Set<String> removed) {
        boolean moved = changes.stream().anyMatch(c -> "set".equals(c.op()));
        if (!moved && changes.stream().noneMatch(DashboardAdditionGrid::exact)) return;
        var grid = open.dashboardGrid();
        if (!"dashboard".equals(open.canvasType()) || grid == null)
            throw invalid("An exact placement requires the current dashboardGrid.");
        if (moved && changes.stream().noneMatch(c -> NativeComponentAdditions.OP.equals(c.op()) || NativeChartBindings.ADD_QUERY.equals(c.op())))
            throw invalid("For an add-and-arrange request retain the new component in the same changes array.");
        var existing = new LinkedHashMap<String, GridItem>();
        grid.items().stream().filter(i -> !removed.contains(i.id())).forEach(i -> existing.put(i.id(), i));
        var written = new HashMap<String, Set<String>>();
        for (var change : changes) {
            if (!"set".equals(change.op())) continue;
            var item = existing.get(change.id());
            var values = change.values();
            if (!"componentData".equals(change.scope()) || item == null || !item.movable() || unavailable.contains(item.id())
                    || change.relativeTo() != null || change.place() != null || values == null
                    || values.isEmpty() || !PATHS.containsAll(values.keySet()))
                throw invalid("Use set only for x, y, sizeX and sizeY of a movable existing dashboard item.");
            var paths = written.computeIfAbsent(item.id(), ignored -> new HashSet<>());
            if (!Collections.disjoint(paths, values.keySet())) throw invalid("Write each existing grid coordinate once.");
            paths.addAll(values.keySet());
            existing.put(item.id(), new GridItem(item.id(), coordinate(values.getOrDefault("/x", item.x())),
                    coordinate(values.getOrDefault("/y", item.y())), coordinate(values.getOrDefault("/sizeX", item.sizeX())),
                    coordinate(values.getOrDefault("/sizeY", item.sizeY())), item.movable(), item.indicator()));
        }
        verifyRectangles(grid.columns(), existing.values(), changes, Function.identity());
    }

    static void verifyRectangles(int columns, Collection<GridItem> existing, List<NativeChange> changes,
                                 Function<String, String> label) {
        if (changes.stream().anyMatch(c -> c.values() != null && "top".equals(c.values().get(NativeStructureEdits.PLACEMENT))))
            throw invalid("For a batch with exact coordinates, give the top insertion its exact rectangle and any necessary moves as well.");
        var items = new ArrayList<>(existing);
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!exact(change)) continue;
            var bounds = (Map<?, ?>)change.values().get(NativeStructureEdits.PLACEMENT);
            requireRectangle(bounds);
            // This identifier is local to the occupancy check and cannot collide with an editor ID.
            items.add(new GridItem("add:" + (i + 1), coordinate(bounds.get("x")), coordinate(bounds.get("y")),
                    coordinate(bounds.get("sizeX")), coordinate(bounds.get("sizeY")), false, false));
        }
        try {
            DashboardGridLayout.resolve(new DashboardGrid(columns, items), "keep", List.of());
        } catch (DashboardGridLayout.Conflict conflict) {
            String targets = conflict.ids().stream().map(id -> items.stream().filter(i -> i.id().equals(id))
                    .findFirst().map(i -> label.apply(id) + " (columns " + i.x() + "–" + ((long) i.x() + i.sizeX() - 1)
                            + ", rows " + i.y() + "–" + ((long) i.y() + i.sizeY() - 1) + ")")
                    .orElseGet(() -> label.apply(id))).collect(Collectors.joining(", "));
            throw invalid("Grid " + conflict.reason() + " " + targets
                    + ". Return the complete batch with non-overlapping rectangles within the dashboard columns.");
        }
    }

    private static InvalidAnswer invalid(String message) { return new InvalidAnswer(message); }
}
