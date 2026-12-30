package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiConversationDtos.Result;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Route;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * A specialist can produce a valid proposal while silently dropping another part of
 * the question. The reviewer can request a new routing decision, never edit a plan.
 */
final class VisualizationIntentReview {
    private static final String INSTRUCTION = AiPromptResources.section("visualization-intent-review.md", "评审指令");
    private static final Map<String, String> CORRECTIONS = Map.of(
            "fixedFilter", "遗漏了已有图表的固定统计条件。统计口径与指标单位可在同一个 editProperties 中完成，"
                    + "省略 specialist、tasks。要修改交互查询栏或重排时才分步骤，在 tasks 中列 edit 和其他所需操作。",
            "edit", "遗漏了已有组件的内容修改。使用普通 editProperties 或在复合任务中保留 edit。",
            "filters", "遗漏了交互查询栏。保留其他任务，向原栏追加字段用 appendFilters，新建或重新配置用 filters。",
            "style", "遗漏了整体样式调整。保留其他任务，在复合任务中列 style。",
            "arrange", "遗漏了布局调整。保留其他任务，并列出 arrange。",
            "check", "遗漏了修改完成后的页面检查。保留其他任务，并列出 check。");

    private VisualizationIntentReview() { }

    static AiVisualizationScene.DataReview prepare(String question, Result original) {
        var plan = original.visualization();
        var route = plan == null ? null : plan.route();
        if (route == null || route.taskPlan() != null || !"preview".equals(route.delivery())) return null;
        var operations = operations(route);
        if (operations.isEmpty()) return null;
        // No chart data, names, prompt history or private IDs are needed to check coverage.
        String input = AiVisualizationScene.json(Map.of("request", question, "planned", operations));
        return new AiVisualizationScene.DataReview(INSTRUCTION, input, answer -> {
            verify(answer, question, operations);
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

    static void verify(String answer, String question, Set<String> planned) {
        ObjectNode verdict;
        try {
            verdict = AiVisualizationScene.answerObject(answer);
        } catch (AiErrors.Failure malformed) {
            // This review is advisory. Only a well-formed verdict with an exact
            // quotation can invalidate a verified proposal.
            if (!"response_invalid".equals(malformed.safeCode())) throw malformed;
            return;
        }
        if (verdict.size() == 1 && verdict.path("complete").isBoolean() && verdict.path("complete").booleanValue()) return;
        String missing = verdict.path("missing").asText("");
        if (verdict.size() != 2 || !CORRECTIONS.containsKey(missing) || planned.contains(missing)
                || !VisualizationIntentRouter.quoted(verdict.get("quote"), question)) return;
        // Do not echo user or model data into the correction instruction.
        throw new InvalidAnswer(CORRECTIONS.get(missing) + "请重新核对整条原话，保留否定条件和预览要求。");
    }
}
