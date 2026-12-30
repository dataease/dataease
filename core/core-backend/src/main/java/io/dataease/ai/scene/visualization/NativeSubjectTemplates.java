package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeRead;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.i18n.Translator;
import io.dataease.visualization.dao.auto.entity.VisualizationSubject;
import org.apache.commons.codec.digest.DigestUtils;

import java.util.*;

/** The menu selects a subject row. The themeId inside its details is a different identifier. */
final class NativeSubjectTemplates {
    static final String PATH = "/subjectTemplate";
    static final NativeRead READ = new NativeRead("canvasStyleData", null, "themes");
    record Subject(String id, String name, String revision) { }

    private final Map<String, Subject> byId = new LinkedHashMap<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final Map<String, String> ids = new HashMap<>();

    NativeSubjectTemplates(List<Subject> selectable) {
        for (var item : selectable) {
            if (byId.putIfAbsent(item.id(), item) != null) continue;
            String alias = "t" + byId.size();
            aliases.put(item.id(), alias);
            ids.put(alias, item.id());
        }
    }

    static boolean requested(Open open) {
        return "dashboard".equals(open.canvasType()) && open.nativeEdit() != null && open.nativeEdit().canvas() != null
                && open.nativeEdit().canvas().containsKey(PATH) && (open.nativeReads() != null && open.nativeReads().contains(READ)
                || open.plan() != null && selected(open.plan().changes()) != null);
    }

    static String selected(List<NativeChange> changes) {
        if (changes == null) return null;
        for (var change : changes) {
            if (READ.scope().equals(change.scope()) && change.values() != null && change.values().get(PATH) instanceof String id) return id;
        }
        return null;
    }

    static Subject describe(VisualizationSubject subject) {
        String name = subject.getName();
        if ("chart.light_theme".equals(name) || "chart.dark_theme".equals(name)) name = Translator.get(name);
        return new Subject(subject.getId(), Objects.toString(name, ""), DigestUtils.sha256Hex(Objects.toString(subject.getDetails(), "")));
    }

    Object convert(Object value, boolean encode) {
        if (!(value instanceof String id)) throw invalid();
        String translated = (encode ? aliases : ids).get(id);
        if (translated == null) throw invalid();
        return translated;
    }

    boolean matches(String id, Subject latest) {
        return latest != null && latest.equals(byId.get(id));
    }

    List<Map<String,String>> directory() {
        return byId.values().stream().map(item -> Map.of("id", aliases.get(item.id()), "name", item.name())).toList();
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Read themes and select an exact subjectTemplates identifier for this dashboard.");
    }
}
