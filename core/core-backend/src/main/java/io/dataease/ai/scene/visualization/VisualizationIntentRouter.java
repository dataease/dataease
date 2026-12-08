package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** The model chooses the workflow. This read-only step never produces an applicable canvas edit. */
final class VisualizationIntentRouter {
    static final String INSTRUCTION = AiPromptResources.read("visualization-route.md");
    private static final Set<String> ACTIONS = Set.of("create", "add", "modify", "layout", "check");
    private static final Set<String> DELIVERIES = Set.of("preview", "apply", "chooseFields");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private VisualizationIntentRouter() { }

    static Map<String, Object> context(Open open, List<Dataset> sources) {
        return context(open, sources, new ArrayList<>());
    }

    static Map<String, Object> context(Open open, List<Dataset> sources, List<String> unavailable) {
        var route = open.routeContext();
        check(route != null && open.route() == null && open.nativeEdit() == null && open.plan() == null);
        var layers = items(route.layers(), 128);
        var components = items(open.components(), 128);
        unique(components, Component::id);
        var byId = components.stream().collect(Collectors.toMap(Component::id, Function.identity()));
        var fields = sources.stream().collect(Collectors.toMap(Dataset::id,
                d -> d.fields().stream().map(Field::id).collect(Collectors.toSet())));
        var keys = new HashSet<String>();
        var seen = new HashSet<String>();
        var directory = new ArrayList<Map<String, Object>>();
        for (var layer : layers) {
            check(layerKey(layer.key()) && keys.add(layer.key()));
            var entries = new ArrayList<Map<String, Object>>();
            for (var item : items(layer.components(), 128)) {
                var c = byId.get(item.id());
                check(c != null && seen.add(item.id()));
                var ids = items(c.fieldIds(), 64);
                var allowed = fields.get(c.datasetId());
                boolean readable = allowed != null && allowed.containsAll(ids)
                        || (c.datasetId() == null || c.datasetId().isBlank()) && ids.isEmpty();
                if (readable) {
                    var entry = new LinkedHashMap<String, Object>();
                    entry.put("name", optional(c.title(), 100));
                    entry.put("type", optional(c.type(), 64));
                    if (Boolean.TRUE.equals(item.selected())) entry.put("selected", true);
                    entries.add(entry);
                } else {
                    unavailable.add(c.id());
                }
            }
            directory.add(Map.of("key", layer.key(), "name", Objects.toString(optional(layer.name(), 256), ""),
                    "components", entries));
        }
        for (var component : components) if (!seen.contains(component.id())) unavailable.add(component.id());
        check(keys.contains(route.activeLayer()) && (route.previousLayer() == null || keys.contains(route.previousLayer())));
        var data = new LinkedHashMap<String, Object>();
        data.put("canvasType", open.canvasType());
        data.put("layers", directory);
        data.put("activeLayer", route.activeLayer());
        if (route.previousLayer() != null) data.put("previousLayer", route.previousLayer());
        if (route.preferredAction() != null) {
            check(ACTIONS.contains(route.preferredAction()));
            data.put("preferredAction", route.preferredAction());
        }
        return data;
    }

    static Map<String, String> hint(Open open) {
        Route r = open.route();
        if (r == null) return Map.of();
        check(valid(r));
        // The editor provides the selected display name after resolving the model's layer alias.
        // It is descriptive context only. Access remains scoped to the actual canvas and its bindings.
        String layerName = optional(r.layerName(), 256);
        var hint = new LinkedHashMap<String, String>();
        hint.put("action", r.action());
        hint.put("delivery", r.delivery());
        if (layerName != null) hint.put("layerName", layerName);
        if (r.placementIntent() != null) hint.put("placementIntent", r.placementIntent());
        return hint;
    }

    static Plan answer(String text, String name, Open open) {
        var content = text.strip();
        if (content.startsWith("```json\n") && content.endsWith("\n```"))
            content = content.substring(8, content.length() - 4);
        try {
            var result = JSON.readTree(content);
            if (result != null && result.isObject()) {
                if (result.size() == 1 && result.path("question").isTextual()) {
                    var question = result.get("question").textValue().strip();
                    if (!question.isEmpty() && question.length() <= 1000)
                        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(question), List.of(), null);
                }
                boolean positioned = result.has("placementIntent");
                if (positioned && !"specified".equals(result.path("placementIntent").textValue()))
                    throw new InvalidAnswer("Use placementIntent=specified only for an explicit positioning request; otherwise omit it.");
                Route route = new Route(result.path("action").textValue(), result.path("layer").textValue(),
                        result.path("delivery").textValue(), null, positioned ? "specified" : null);
                if (result.size() == (positioned ? 4 : 3) && valid(route)
                        && open.routeContext().layers().stream().anyMatch(l -> l.key().equals(route.layer()))) {
                    return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                            null, null, null, null, null, route);
                }
            }
        } catch (JsonProcessingException malformed) {
            throw new InvalidAnswer("Return a JSON routing object.");
        }
        throw new InvalidAnswer("Return action, a layer key from the directory and delivery, or a single clarification question.");
    }

    private static boolean layerKey(String key) {
        return key != null && key.matches("L(?:0|[1-9][0-9]{0,2})");
    }

    private static boolean valid(Route r) {
        return r.action() != null && ACTIONS.contains(r.action()) && layerKey(r.layer())
                && r.delivery() != null && DELIVERIES.contains(r.delivery())
                && (r.placementIntent() == null || "specified".equals(r.placementIntent()));
    }
}
