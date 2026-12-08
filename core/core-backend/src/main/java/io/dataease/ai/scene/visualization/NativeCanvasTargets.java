package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.model.BusiNodeVO;
import io.dataease.constant.CommonConstants;

import java.util.*;

/** Published leaves from the editor's permission-filtered resource picker. IDs stay server-side. */
final class NativeCanvasTargets {
    static final String GROUP = "canvasTargets";
    record Entry(String id, String type, String name, String path) { }

    private final Map<String,Entry> entries = new LinkedHashMap<>();
    private final Map<String,String> aliases = new HashMap<>();
    private final Map<String,String> ids = new HashMap<>();

    NativeCanvasTargets(List<Entry> candidates) {
        candidates.stream().sorted(Comparator.comparing(Entry::id)).forEach(entry -> {
            if (entries.putIfAbsent(entry.id(), entry) != null) return;
            String alias = "r" + entries.size();
            aliases.put(entry.id(), alias);
            ids.put(alias, entry.id());
        });
    }

    static void collect(List<BusiNodeVO> tree, String type, String parent, List<Entry> output) {
        if (tree == null) return;
        for (var node : tree) {
            if (node == null || node.getId() == null || node.getName() == null) continue;
            String path = node.getId() == 0 ? parent : parent.isEmpty() ? node.getName() : parent + "/" + node.getName();
            boolean published = node.getExtraFlag1() == CommonConstants.DV_STATUS.PUBLISHED
                    || node.getExtraFlag1() == CommonConstants.DV_STATUS.SAVED_UNPUBLISHED;
            if (Boolean.TRUE.equals(node.getLeaf()) && published && node.getId() > 0
                    && (node.getWeight() == null || node.getWeight() > 0)) {
                output.add(new Entry(node.getId().toString(), type, node.getName(), path));
            } else collect(node.getChildren(), type, path, output);
        }
    }

    static boolean screenPath(String path) {
        return path != null && path.matches("/propValue/(?:0|[1-9][0-9]{0,3})/screenId");
    }

    static boolean requested(Open open) {
        return open.nativeEdit() != null && (open.nativeReads() != null && open.nativeReads().stream()
                .anyMatch(read -> GROUP.equals(read.section())) || open.plan() != null && open.plan().changes() != null
                && open.plan().changes().stream().anyMatch(c -> c.values() != null && c.values().keySet().stream()
                        .anyMatch(path -> screenPath(path) || path.equals("/jumps"))));
    }

    Entry target(String id) {
        return entries.get(id);
    }

    String convert(Object value, boolean encode) {
        String result = value instanceof String s ? (encode ? aliases : ids).get(s) : null;
        if (result == null) throw new InvalidAnswer("Read canvasTargets and use an exact accessible resource alias.");
        return result;
    }

    List<Map<String,String>> directory(String purpose) {
        String text = Objects.toString(purpose, "");
        // Prefer fully qualified paths when different published canvases have the same name.
        return entries.values().stream().sorted(Comparator.comparing((Entry e) -> !VisualizationCandidates.mentions(text, e.path()))
                        .thenComparing(e -> !VisualizationCandidates.mentions(text, e.name())))
                .limit(72).map(e -> Map.of("id", aliases.get(e.id()), "type", e.type(), "name", e.name(), "path", e.path())).toList();
    }

    static Set<String> embedded(List<NativeChange> changes) {
        var result = new LinkedHashSet<String>();
        if (changes != null) for (var change : changes) {
            if (!"componentData".equals(change.scope()) || change.values() == null) continue;
            change.values().forEach((path,value) -> {
                if (screenPath(path) && value instanceof String id && !id.isEmpty()) result.add(id);
            });
        }
        return result;
    }
}
