package io.dataease.ai.scene.visualization;

import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Resolves the model's layout intent against the editor's unsaved grid before publishing a proposal. */
final class DashboardLayoutSuggestion {
    private DashboardLayoutSuggestion() { }

    // These explicit commands also work with a provider that returns only the required intent fields.
    private static final Pattern FIRST_CHART_ROW = Pattern.compile(
            "(?iu)(?:^|[，,；;。.!！\\n])\\s*(?:(?:请|請)?(?:把|将|將)?(?:所有|全部)?指[标標](?:卡)?(?:都)?(?:放在|放到|排在|排到|置[于於])(?:首行|第一[行排])"
                    + "|put (?:the )?(?:metrics|indicators|indicator cards) first)\\s*(?=$|[，,；;。.!！\\n]|and\\b)");

    static boolean applies(Open opening) {
        return "dashboard".equals(opening.canvasType()) && "layout".equals(opening.action());
    }

    static void addGrid(Open opening, Map<String, Object> data, List<String> unavailable) {
        DashboardGrid grid = opening.dashboardGrid();
        if (grid == null) throw AiErrors.error("scope_changed");
        check(grid.columns() > 0 && grid.items() != null);
        var entries = items(grid.items(), 128);
        unique(entries, GridItem::id);
        var components = items(opening.components(), 128).stream()
                .collect(Collectors.toMap(Component::id, Function.identity()));
        check(entries.size() == components.size());
        for (var item : entries) {
            var component = components.get(item.id());
            check(component != null && !(item.movable() && Boolean.TRUE.equals(component.locked())));
        }
        // The model only needs occupancy for components whose data bindings cannot be disclosed.
        var promptItems = entries.stream().map(item -> unavailable.contains(item.id())
                ? Map.of("id", item.id(), "x", item.x(), "y", item.y(), "sizeX", item.sizeX(), "sizeY", item.sizeY(), "movable", item.movable())
                : item).toList();
        data.put("dashboardGrid", Map.of("columns", grid.columns(), "items", promptItems));
    }

    static void addContext(Open opening, Map<String, Object> data, List<String> unavailable) {
        addGrid(opening, data, unavailable);
        if (opening.plan() != null) {
            var prior = opening.plan();
            var settings = new LinkedHashMap<String, Object>();
            settings.put("layout", choice(prior.layout(), LAYOUTS, "keep"));
            settings.put("theme", choice(prior.theme(), THEMES, "keep"));
            if (prior.fontSize() != null) {
                check(prior.fontSize() >= 10 && prior.fontSize() <= 72);
                settings.put("fontSize", prior.fontSize());
            }
            data.put("previousPlan", settings);
        }
    }

    static Plan resolve(Open opening, Plan intent, String row, String name) {
        if (!intent.questions().isEmpty()) {
            return new Plan(name, intent.layout(), intent.theme(), List.of(), List.of(), intent.questions(), List.of(), intent.fontSize());
        }
        var grid = opening.dashboardGrid();
        if (row == null && FIRST_CHART_ROW.matcher(Objects.toString(opening.purpose(), "")).find()) row = "firstChartRow";
        if (row != null) check(Set.of("firstChartRow", "firstGridRow").contains(row));
        String layout = row == null ? intent.layout() : "overview";
        var trendIds = items(opening.components(), 128).stream()
                .filter(component -> Objects.toString(component.type(), "").contains("line")).map(Component::id).toList();
        List<DashboardPlacement> placements;
        try {
            placements = DashboardGridLayout.resolve(grid, "firstGridRow".equals(row) ? row : layout, trendIds);
        } catch (DashboardGridLayout.Conflict conflict) {
            var ids = new HashSet<>(conflict.ids());
            String names = opening.components().stream().filter(c -> ids.contains(c.id()))
                    .map(c -> c.title() == null || c.title().isBlank() ? c.id() : c.title()).collect(Collectors.joining(", "));
            return blocked(name, Translator.get("i18n_ai_grid_" + conflict.reason(), names));
        }
        var byId = placements.stream().collect(Collectors.toMap(DashboardPlacement::id, Function.identity()));
        var indicators = grid.items().stream().filter(GridItem::indicator).map(item -> byId.get(item.id())).toList();
        if (row != null) {
            if (indicators.isEmpty()) return blocked(name, Translator.get("i18n_ai_grid_no_indicators"));
            if (indicators.stream().map(DashboardPlacement::y).distinct().count() > 1
                    || ("firstGridRow".equals(row) && indicators.getFirst().y() != 1)
                    || grid.items().stream().anyMatch(item -> item.movable() && byId.get(item.id()).y() < indicators.getFirst().y())) {
                return blocked(name, Translator.get("i18n_ai_grid_indicator_row"));
            }
        }
        long moved = grid.items().stream().filter(item -> {
            var next = byId.get(item.id());
            return next.x() != item.x() || next.y() != item.y();
        }).count();
        long resized = grid.items().stream().filter(item -> {
            var next = byId.get(item.id());
            return next.sizeX() != item.sizeX() || next.sizeY() != item.sizeY();
        }).count();
        var advice = new ArrayList<String>();
        if (row != null) advice.add(Translator.get("i18n_ai_grid_indicator_position", indicators.size(), indicators.getFirst().y()));
        advice.add(Translator.get("i18n_ai_grid_validated", placements.size(), moved));
        if (resized > 0) advice.add(Translator.get("i18n_ai_grid_resized", resized));
        if (!"keep".equals(intent.theme())) advice.add(Translator.get("i18n_ai_grid_theme_" + intent.theme()));
        if (intent.fontSize() != null) advice.add(Translator.get("i18n_ai_grid_font", intent.fontSize()));
        return new Plan(name, layout, intent.theme(), List.of(), List.of(), List.of(), advice, intent.fontSize(), placements);
    }

    private static Plan blocked(String name, String description) {
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(description), List.of(), null);
    }
}
