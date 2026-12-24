package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.util.Set;

/** Reconstruct a creation follow-up before normal binding, permission and proposal validation. */
final class CreationPlanRevision {
    private static final Set<String> PRESENTATION = Set.of("name", "layout", "theme", "fontSize", "advice");

    private CreationPlanRevision() { }

    /** Editor turns use typed receipts (an empty list on the first turn). The directory wizard uses session continuation. */
    static boolean inEditor(Open open) {
        return "create".equals(open.action()) && open.dialogue() != null;
    }

    static void requireBlankEditor(Open open) {
        VisualizationPlanValidator.text(open.draftRevision(), 160);
        VisualizationPlanValidator.check(open.components() != null && open.components().isEmpty()
                && open.targetId() == null && open.nativeEdit() == null && open.dashboardGrid() == null
                && open.addableComponents() == null && open.route() == null);
    }

    static Plan read(ObjectMapper mapper, ObjectNode answer, String target, Plan prior) throws JsonProcessingException {
        var requested = answer.remove("reflow");
        var rows = answer.remove("authorRows");
        if (requested != null && !requested.isBoolean()) throw new InvalidAnswer("reflow 必须是布尔值。");
        boolean reflow = requested != null && requested.booleanValue() || rows != null && !rows.isEmpty();

        var reuse = answer.remove("reuseContent");
        if (reuse != null && !reuse.isBoolean()) throw new InvalidAnswer("reuseContent 必须是布尔值。");
        if (reuse != null && reuse.booleanValue()) {
            if (!CreationLayoutAgent.eligible(prior)) throw new InvalidAnswer("当前没有可复用的完整页面，请返回完整方案。");
            answer.fieldNames().forEachRemaining(key -> {
                if (!PRESENTATION.contains(key))
                    throw new InvalidAnswer("复用内容时只返回要修改的页面属性。更换组件或绑定时请返回完整方案。");
            });
            if (!answer.has("name")) answer.put("name", prior.name());
            if (!answer.has("layout")) answer.put("layout", prior.layout());
            if (!answer.has("theme")) answer.put("theme", prior.theme());
            if (!answer.has("fontSize") && prior.fontSize() != null) answer.put("fontSize", prior.fontSize());
            answer.set("charts", mapper.valueToTree(prior.charts()));
            answer.set("queries", mapper.valueToTree(prior.queries()));
        }

        // Only the layout agent can introduce placements. Preserve known ones by key for local edits.
        for (var chart : answer.path("charts")) if (chart instanceof ObjectNode node) node.remove("slot");
        for (var query : answer.path("queries")) if (query instanceof ObjectNode node) node.remove("row");
        var content = mapper.treeToValue(answer, Plan.class);
        return reflow || prior == null ? content : CreationLayoutAgent.reusePositions(target, content, prior);
    }
}
