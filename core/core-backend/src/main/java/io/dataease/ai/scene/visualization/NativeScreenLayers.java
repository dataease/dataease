package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.scene.visualization.VisualizationArrangement.Rect;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/** A screen may have intentional layers. The native dashboard grid never accepts this extension. */
final class NativeScreenLayers {
    private static final Set<String> DECORATIONS = Set.of("Picture", "GroupArea", "CanvasBoard", "CanvasIcon",
            "RectShape", "CircleShape", "SvgTriangle", "DynamicBackground", "DeDecoration");
    private record Pair(String front, String back) { }
    private final Set<Pair> pairs = new LinkedHashSet<>();

    // The page header is an editable title. Only its illustration is decorative.
    static boolean decoration(String kind, String type) {
        return !"DePageHeader".equals(type) && decoration(kind);
    }

    static boolean decoration(String kind) {
        return kind != null && DECORATIONS.contains(kind);
    }

    static NativeScreenLayers read(JsonNode node, boolean screen, Function<String,String> resolve) {
        var result = new NativeScreenLayers();
        var rows = node.get("overlayPairs");
        if (rows == null) return result;
        if (!screen || !rows.isArray() || rows.isEmpty() || rows.size() > 128)
            throw new InvalidAnswer("仅大屏明确要求叠放时可提供 overlayPairs。仪表板网格不能重叠。");
        for (var row : rows) {
            if (!row.isArray() || row.size() != 2 || !row.get(0).isTextual() || !row.get(1).isTextual())
                throw new InvalidAnswer("每对叠放项按 [前景组件别名, 后景组件别名] 给出。");
            String front = resolve.apply(row.get(0).textValue());
            String back = resolve.apply(row.get(1).textValue());
            if (front == null || back == null || front.equals(back) || result.allows(front, back))
                throw new InvalidAnswer("叠放需要同一层两个不同的可见组件。同一对只列一次。");
            result.pairs.add(new Pair(front, back));
        }
        return result;
    }

    boolean explicit() {
        return !pairs.isEmpty();
    }

    boolean allows(String a, String b) {
        return pairs.contains(new Pair(a, b)) || pairs.contains(new Pair(b, a));
    }

    static double area(Rect a, Rect b) {
        if (a == null || b == null) return 0;
        return Math.max(0, Math.min(a.x() + a.width(), b.x() + b.width()) - Math.max(a.x(), b.x()))
                * Math.max(0, Math.min(a.y() + a.height(), b.y() + b.height()) - Math.max(a.y(), b.y()));
    }

    static boolean safe(Rect before, Rect otherBefore, Rect after, Rect otherAfter) {
        return area(after, otherAfter) <= area(before, otherBefore) + 1e-6;
    }

    // The native layer store paints the last sibling on top. Move only a permitted member of each pair.
    void order(List<String> order, Map<String,Rect> positions, Predicate<String> movable,
               Function<String,String> nativeId, List<NativeChange> changes) {
        if (pairs.isEmpty()) return;
        for (var pair : pairs) {
            if (area(positions.get(pair.front()), positions.get(pair.back())) <= 1e-6)
                throw new InvalidAnswer("overlayPairs 指定的两个组件在最终矩形中必须实际相交。");
            if (!movable.test(pair.front()) && !movable.test(pair.back()))
                throw new InvalidAnswer("不能调整两个固定图层的叠放顺序。");
        }
        for (int pass = 0; pass <= pairs.size(); pass++) {
            boolean changed = false;
            for (var pair : pairs) {
                if (order.indexOf(pair.front()) > order.indexOf(pair.back())) continue;
                boolean lift = movable.test(pair.front());
                String item = lift ? pair.front() : pair.back();
                String anchor = lift ? pair.back() : pair.front();
                order.remove(item);
                order.add(order.indexOf(anchor) + (lift ? 1 : 0), item);
                changes.add(new NativeChange("reorder", "componentData", nativeId.apply(item), null,
                        nativeId.apply(anchor), lift ? "after" : "before"));
                if (changes.size() > 384) throw new InvalidAnswer("请简化本次叠放关系。");
                changed = true;
            }
            if (!changed) return;
        }
        throw new InvalidAnswer("叠放前后顺序互相冲突，请消除循环关系。");
    }
}
