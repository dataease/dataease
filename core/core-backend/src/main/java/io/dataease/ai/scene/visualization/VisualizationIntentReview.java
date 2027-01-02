package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiConversationDtos.Result;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Component;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Route;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A specialist can produce a valid proposal while silently dropping another part of
 * the question. A reviewer may correct routing, never change the canvas or grant permission.
 */
final class VisualizationIntentReview {
    private static final String INSTRUCTION = AiPromptResources.section("visualization-intent-review.md", "评审指令");
    private static final String SCOPE = AiPromptResources.section("visualization-intent-review.md", "空白画布交付范围");
    private static final String CHART = AiPromptResources.section("visualization-intent-review.md", "新增与原位修改");
    private static final Map<String, String> CORRECTIONS = Map.of(
            "fixedFilter", "遗漏了已有图表的固定统计条件。统计口径与指标单位可在同一个 editProperties 中完成，"
                    + "省略 specialist、tasks。要修改交互查询栏或重排时才分步骤，在 tasks 中列 edit 和其他所需操作。",
            "edit", "遗漏了已有组件的内容修改。使用普通 editProperties 或在复合任务中保留 edit。",
            "filters", "遗漏了交互查询栏。保留其他任务，向原栏追加字段用 appendFilters，新建或重新配置用 filters。",
            "style", "遗漏了外观修改。保留其他任务，已有组件的换色、字号和标签开关用 style 并逐字摘录 styleQuote。"
                    + "只有另有内容、绑定或图型修改才保留 edit 和 editQuote。",
            "arrange", "遗漏了布局调整。保留其他任务，并列出 arrange。",
            "check", "遗漏了修改完成后的页面检查。保留其他任务，并列出 check。");

    private VisualizationIntentReview() { }

    static AiVisualizationScene.DataReview prepare(String question, Result original, boolean emptyCanvas) {
        var plan = original.visualization();
        var route = plan == null ? null : plan.route();
        if (route == null) return null;
        Set<String> operations;
        if (route.taskPlan() != null) {
            if (emptyCanvas) return reviewScope(question, original, route);
            var steps = route.taskPlan().operations();
            if (!steps.contains("edit") || !steps.contains("add") || steps.contains("style")) return null;
            operations = new LinkedHashSet<>(steps);
        } else {
            if (!"preview".equals(route.delivery())) return null;
            operations = operations(route);
        }
        if (operations.isEmpty()) return null;
        // No chart data, names, prompt history or private IDs are needed to check coverage.
        String input = AiVisualizationScene.json(Map.of("request", question, "planned", operations));
        return new AiVisualizationScene.DataReview(INSTRUCTION, input, answer -> {
            verify(answer, question, operations);
            return original;
        });
    }

    // A specialist can successfully create the requested chart and still
    // leave the old one underneath it. Resolve the operation before binding.
    static AiVisualizationScene.DataReview checkAddition(String question, Result original, Open open,
                                                         List<String> unavailable) {
        var route = original.visualization().route();
        if (route == null || !"add".equals(route.action()) || route.taskPlan() != null
                || open.routeContext() == null) return null;
        boolean single = "chart".equals(route.specialist());
        // A bare add can also be a misrouted analysis. Keep explicit placement,
        // follow-up edits, data preparation and other specialists on their own paths.
        if (!single && (route.specialist() != null || route.placementIntent() != null
                || Boolean.TRUE.equals(route.rearrange()) || Boolean.TRUE.equals(route.review()))) return null;
        var layer = open.routeContext().layers().stream().filter(l -> l.key().equals(route.layer())).findFirst();
        if (layer.isEmpty() || layer.get().components() == null || open.components() == null) return null;
        if (open.components().isEmpty() && layer.get().components().isEmpty() && open.routeContext().layers().size() == 1
                && (open.dialogue() == null || open.dialogue().isEmpty()) && open.plan() == null)
            return additionOrPage(question, original, open, unavailable, route.layer(), single);
        if (!single) return null;
        var allowed = new LinkedHashMap<String, Component>();
        for (var c : open.components()) {
            if (VisualizationIntentRouter.dataChart(c) && !Boolean.TRUE.equals(c.locked())
                    && !unavailable.contains(c.id())) allowed.put(c.id(), c);
        }
        // Keep ordinals stable when unavailable, locked or decorative items
        // precede the referenced chart. Never send their names or actual IDs.
        var charts = new LinkedHashMap<String, Object>();
        int ordinal = 0;
        for (var item : layer.get().components()) {
            String ref = "c" + ++ordinal;
            var c = allowed.get(item.id());
            if (c != null) charts.put(ref, Map.of("title", Objects.toString(c.title(), ""),
                    "type", Objects.toString(c.type(), ""), "selected", Boolean.TRUE.equals(item.selected())));
        }
        if (charts.isEmpty()) return null;
        String input = AiVisualizationScene.json(Map.of("request", question, "charts", charts));
        return new AiVisualizationScene.DataReview(CHART, input, answer -> {
            var decision = verdict(answer);
            if (decision == null || decision.size() != 2 || !decision.path("modify").isTextual()
                    || !charts.containsKey(decision.get("modify").textValue())
                    || !VisualizationIntentRouter.quoted(decision.get("quote"), question)) return original;
            String correction = AiVisualizationScene.json(Map.of("action", "modify", "layer", route.layer(),
                    "target", decision.get("modify").textValue(), "delivery", "preview"));
            var checked = VisualizationIntentRouter.answer(correction, original.visualization().name(), open, unavailable);
            return original.withAnalysis(checked, original.analysis());
        });
    }

    private static AiVisualizationScene.DataReview additionOrPage(String question, Result original, Open open,
                                                                 List<String> unavailable, String layer, boolean single) {
        String intent = single ? "singleChart" : "components";
        String input = AiVisualizationScene.json(Map.of("request", question, "planned", List.of(intent)));
        return new AiVisualizationScene.DataReview(SCOPE, input, answer -> {
            var verdict = verdict(answer);
            if (verdict == null || verdict.size() != 3 || !"create".equals(verdict.path("missing").textValue())
                    || !VisualizationIntentRouter.quoted(verdict.get("quote"), question)
                    || !Set.of("apply", "preview").contains(verdict.path("delivery").asText())) return original;
            String corrected = AiVisualizationScene.json(Map.of("action", "create", "layer", layer,
                    "delivery", verdict.get("delivery").textValue()));
            var checked = VisualizationIntentRouter.answer(corrected, original.visualization().name(), open, unavailable);
            return original.withAnalysis(checked, original.analysis());
        });
    }

    // Query changes can look like chart clicks, and a detailed page brief
    // can look like a list of standalone additions. Only ask about the one
    // ambiguity actually present in the plan. Keep the original on uncertainty.
    private static AiVisualizationScene.DataReview reviewScope(String question, Result original, Route route) {
        var steps = route.taskPlan().operations();
        boolean additions = steps.contains("add") && steps.contains("filters");
        boolean click = steps.contains("create") && steps.contains("link") && !steps.contains("filters");
        if (!additions && !click) return null;
        String missing = additions ? "create" : "queryOnly";
        String input = AiVisualizationScene.json(Map.of("request", question, "planned", steps));
        return new AiVisualizationScene.DataReview(SCOPE, input, answer -> {
            var verdict = verdict(answer);
            if (verdict != null && verdict.size() == 2 && missing.equals(verdict.path("missing").asText())
                    && VisualizationIntentRouter.quoted(verdict.get("quote"), question))
                throw new InvalidAnswer(additions
                        ? "复核发现作者要求制作整页。请用 create 一次规划页面、图表和查询栏。保留明确要求的图间点击联动、下钻和交付方式。"
                        : "作者仅要求查询组件筛选图表。保留 create、查询组件和其他要求，去掉 chartClick。没有额外任务时省略 tasks。");
            return original;
        });
    }

    private static Set<String> operations(Route route) {
        var operations = new LinkedHashSet<String>();
        if ("style".equals(route.specialist())) operations.add("style");
        else if ("filters".equals(route.specialist())) operations.add("filters");
        else if (!"arrange".equals(route.action())) return Set.of();
        if ("arrange".equals(route.action()) || Boolean.TRUE.equals(route.rearrange())) operations.add("arrange");
        if (Boolean.TRUE.equals(route.review())) operations.add("check");
        return operations;
    }

    static ObjectNode verdict(String answer) {
        try {
            return AiVisualizationScene.answerObject(answer);
        } catch (AiErrors.Failure malformed) {
            // This review is advisory. Only a well-formed verdict with an exact
            // quotation can invalidate a verified proposal.
            if (!"response_invalid".equals(malformed.safeCode())) throw malformed;
            return null;
        }
    }

    static void verify(String answer, String question, Set<String> planned) {
        var verdict = verdict(answer);
        if (verdict == null) return;
        if (verdict.size() == 1 && verdict.path("complete").isBoolean() && verdict.path("complete").booleanValue()) return;
        String missing = verdict.path("missing").asText("");
        if (verdict.size() != 2 || !CORRECTIONS.containsKey(missing) || planned.contains(missing)
                || !VisualizationIntentRouter.quoted(verdict.get("quote"), question)) return;
        // Do not echo user or model data into the correction instruction.
        throw new InvalidAnswer(CORRECTIONS.get(missing) + "请重新核对整条原话，保留否定条件和预览要求。");
    }
}
