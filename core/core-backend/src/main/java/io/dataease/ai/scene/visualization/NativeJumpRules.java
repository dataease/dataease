package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;

import java.util.*;

final class NativeJumpRules {
    static final String RULES = "/jumps";
    static final String ACTIVE = "/jumpActive";
    private static final Set<String> KEYS = Set.of("source", "enabled", "type", "open", "size", "url", "targetCanvas", "targetSpreadsheet", "mappings");
    static boolean contains(List<NativeChange> changes) {
        return changes != null && changes.stream().anyMatch(c -> c.values() != null && c.values().keySet().stream().anyMatch(p -> RULES.equals(p) || ACTIVE.equals(p)));
    }
    static void separate(List<NativeChange> changes) {
        if (contains(changes) && changes.stream().anyMatch(c -> !"set".equals(c.op()) || !"canvasViewInfo".equals(c.scope())
                || c.values() == null || !Set.of(RULES, ACTIVE).containsAll(c.values().keySet()))) throw invalid();
    }
    static List<Map<String,Object>> convert(Object value, NativeCanvasTargets targets, boolean encode) {
        if (!(value instanceof List<?> rows) || rows.size() > 64) throw invalid();
        List<Map<String,Object>> result = new ArrayList<>();
        Set<String> touched = new HashSet<>();
        for (Object raw : rows) {
            if (!(raw instanceof Map<?,?> row) || !KEYS.containsAll(row.keySet()) || row.size() < 2
                    || !(row.get("source") instanceof String source) || !text(source) || !touched.add(source)) throw invalid();
            Map<String,Object> next = new LinkedHashMap<>();
            for (var entry : row.entrySet()) {
                String key = (String) entry.getKey();
                Object v = entry.getValue();
                if (v == null) throw invalid();
                boolean valid = switch (key) {
                    case "source","targetSpreadsheet" -> text(v);
                    case "enabled" -> v instanceof Boolean;
                    case "type" -> Set.of("inner","outer","spreadsheet").contains(v);
                    case "open" -> Set.of("_self","_blank","newPop").contains(v);
                    case "size" -> Set.of("small","middle","large").contains(v);
                    case "url" -> v instanceof String url && url.length() <= 2048;
                    case "targetCanvas" -> text(v);
                    case "mappings" -> v instanceof List<?> list && list.size() <= 64 && list.stream().allMatch(m ->
                            m instanceof Map<?,?> p && Set.of("source","sourceFilter","target","field").containsAll(p.keySet())
                            && p.containsKey("target") && p.containsKey("source") != p.containsKey("sourceFilter") && p.values().stream().allMatch(NativeJumpRules::text));
                    default -> false;
                };
                if (!valid) throw invalid();
                next.put(key, "targetCanvas".equals(key) ? targets.convert(v, encode) : v);
            }
            result.add(next);
        }
        return result;
    }
    private static boolean text(Object v) {
        return v instanceof String s && !s.isBlank() && s.length() <= 256 && s.chars().noneMatch(Character::isISOControl);
    }
    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Use a separate chart jump proposal. Use one partial rule per exact clicked field name and only the documented jump properties.");
    }
}
