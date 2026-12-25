package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Read-only selection among measured display adjustments. No arbitrary style paths or data changes. */
final class VisualizationRenderReview {
    private static final Set<String> METRICS = Set.of("titlePx", "titleOverflow", "numberPx", "numberWidth",
            "numberHeight", "numberOverflow", "labelPx", "plotWidth", "plotHeight", "tickCollisions",
            "labelCollisions", "legendWidth", "legendHeight", "clipped", "controlHeight", "controlOverflow", "controlOffset", "empty");
    private static final Set<String> ACTIONS = Set.of("readableText", "fitTitle", "fitNumber", "emphasizeNumber",
            "rotateTicks", "dockLegend", "balanceRow", "splitSide", "fitControls");
    private final Map<String, Object> context;
    private final Set<String> choices = new LinkedHashSet<>();

    VisualizationRenderReview(Open open, Map<String, String> aliases, Map<String, Component> components) {
        CheckLayout layout = open.checkLayout();
        check(Boolean.TRUE.equals(layout.modelFirst()) && items(layout.layers(), 0).isEmpty()
                && items(layout.candidates(), 0).isEmpty() && open.plan() == null && open.dialogue() == null);
        check(components.size() == open.components().size());
        var review = layout.render();
        var boxes = new ArrayList<Map<String, Object>>();
        var seen = new HashSet<String>();
        for (var box : items(review.boxes(), 65)) {
            String alias = aliases.get(box.id());
            check(alias != null && seen.add(box.id()));
            check(box.x() >= 0 && box.y() >= 0 && box.width() > 0 && box.height() > 0
                    && box.x() + (long) box.width() <= 1_000_000 && box.y() + (long) box.height() <= 1_000_000);
            var metrics = box.metrics();
            check(metrics != null && metrics.size() <= METRICS.size());
            metrics.forEach((key, value) -> check(METRICS.contains(key) && value != null && value >= 0 && value <= 1_000_000));
            check(!metrics.containsKey("empty") || metrics.get("empty") == 1);
            var readings = new TreeMap<String, Integer>();
            metrics.forEach((key, value) -> {
                if (value > 0) readings.put(key, value);
            });
            String kind = components.get(alias).type();
            check(kind != null && kind.matches("[a-zA-Z0-9_-]{1,64}"));
            boxes.add(Map.of("id", alias, "type", kind, "rect", List.of(box.x(), box.y(), box.width(), box.height()),
                    "measure", readings));
        }
        check(!boxes.isEmpty() && seen.size() == components.size());
        var options = new ArrayList<Map<String, Object>>();
        for (var option : items(review.options(), 64)) {
            check(option.action() != null && ACTIONS.contains(option.action()));
            var targets = items(option.targets(), 16);
            check(!targets.isEmpty() && seen.containsAll(targets) && new HashSet<>(targets).size() == targets.size());
            check(!"splitSide".equals(option.action()) || targets.size() == 3);
            check(!"balanceRow".equals(option.action()) || targets.size() == 2);
            var refs = targets.stream().map(aliases::get).toList();
            for (String ref : refs) check(!Boolean.TRUE.equals(components.get(ref).locked()));
            String key = "v" + (options.size() + 1);
            choices.add(key);
            var suggestion = new LinkedHashMap<String, Object>();
            suggestion.put("id", key);
            suggestion.put("action", option.action());
            suggestion.put("targets", refs);
            if ("splitSide".equals(option.action()) || "balanceRow".equals(option.action())) {
                var sizes = items(option.after(), targets.size());
                check(sizes.size() == targets.size());
                for (var size : sizes) {
                    check(size.width() > 0 && size.height() > 0 && size.width() <= 1_000_000 && size.height() <= 1_000_000);
                }
                suggestion.put("after", sizes.stream().map(size -> List.of(size.width(), size.height())).toList());
            } else check(option.after() == null);
            options.add(suggestion);
        }
        check(!options.isEmpty());
        context = Map.of("canvasType", open.canvasType(), "boxes", boxes, "options", options);
    }

    Map<String, Object> context() { return context; }

    Plan answer(JsonNode model, String name) {
        var selected = model.path("adopt");
        boolean all = selected.isTextual() && "all".equals(selected.textValue());
        if (!model.isObject() || model.size() != 1 || (!all && (!selected.isArray() || selected.size() > choices.size())))
            throw new InvalidAnswer("仅返回 adopt，值为 all 或选项编号数组。");
        var accepted = new LinkedHashSet<String>();
        if (all) accepted.addAll(choices);
        for (var entry : selected) {
            if (!entry.isTextual() || !choices.contains(entry.textValue()) || !accepted.add(entry.textValue()))
                throw new InvalidAnswer("adopt 中每个选项必须来自本次 options，且不得重复。");
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                null, null, null, null, null, null, null, "layout", null, null, null, null, null, List.copyOf(accepted));
    }
}
