package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Validates the same 72-column mobile placements used by the native mobile editor. */
final class NativeMobileLayout {
    private static final Set<String> PATHS = Set.of("/inMobile", "/mx", "/my", "/mSizeX", "/mSizeY");
    private record Box(int x, int y, int width, int height, boolean touched) {
        boolean overlaps(Box other) {
            return x < other.x + other.width && other.x < x + width && y < other.y + other.height && other.y < y + height;
        }
    }

    static void validate(Collection<NativeItem> items, List<NativeChange> changes) {
        Map<String, Map<String, Object>> edits = new HashMap<>();
        for (var change : changes) {
            if (!"componentData".equals(change.scope()) || !"set".equals(change.op())) continue;
            change.values().forEach((path, value) -> {
                if (PATHS.contains(path)) edits.computeIfAbsent(change.id(), ignored -> new HashMap<>()).put(path, value);
            });
        }
        if (edits.isEmpty()) return;
        List<Box> occupied = new ArrayList<>();
        int bottom = 1;
        for (boolean automatic : List.of(false, true)) {
            for (var item : items) {
                var previous = item.values();
                if (previous == null || !previous.containsKey("/mx")) continue;
                var patch = edits.getOrDefault(item.id(), Map.of());
                if (previous.containsKey("/inMobile") && !Boolean.TRUE.equals(patch.getOrDefault("/inMobile", previous.get("/inMobile")))) continue;
                boolean adding = Boolean.FALSE.equals(previous.get("/inMobile")) && Boolean.TRUE.equals(patch.get("/inMobile"));
                if (automatic != (adding && !patch.containsKey("/my"))) continue;
                Map<String, Object> initial = adding ? Map.of("/mx",1,"/my",bottom,"/mSizeX",72,"/mSizeY",20) : previous;
                Box box = new Box(position("/mx",patch,initial), position("/my",patch,initial),
                        position("/mSizeX",patch,initial), position("/mSizeY",patch,initial), !patch.isEmpty());
                if (box.x() + box.width() > 73 || occupied.stream().anyMatch(other -> (box.touched() || other.touched()) && box.overlaps(other))) {
                    throw new InvalidAnswer("Mobile components must fit the 72-column grid without overlapping other visible mobile components.");
                }
                occupied.add(box);
                bottom = Math.max(bottom, box.y() + box.height());
            }
        }
    }

    private static int position(String key, Map<String,Object> patch, Map<String,Object> previous) {
        if (!(patch.getOrDefault(key, previous.get(key)) instanceof Number n) || n.doubleValue() != n.intValue() || n.intValue() < 1 || n.intValue() > 100000) {
            throw new InvalidAnswer("Mobile positions and dimensions must be positive grid integers.");
        }
        return n.intValue();
    }
}
