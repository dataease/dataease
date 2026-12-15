package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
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
    private static final Set<String> ACTIONS = Set.of("create", "add", "modify", "layout", "check", "arrange");
    private static final Set<String> DELIVERIES = Set.of("preview", "apply", "chooseFields");
    private static final Map<String, String> SPECIALISTS = Map.of(
            "style", "layout", "filters", "layout", "interactions", "layout",
            "mobile", "layout", "rebind", "layout", "data", "add", "derive", "add");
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
            int ordinal = 0;
            for (var item : items(layer.components(), 128)) {
                ordinal++;
                var c = byId.get(item.id());
                check(c != null && seen.add(item.id()));
                var ids = items(c.fieldIds(), 64);
                var allowed = fields.get(c.datasetId());
                boolean readable = allowed != null && allowed.containsAll(ids)
                        || (c.datasetId() == null || c.datasetId().isBlank()) && ids.isEmpty();
                if (readable) {
                    var entry = new LinkedHashMap<String, Object>();
                    entry.put("ref", "c" + ordinal);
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
            if ("layout".equals(route.preferredAction())) data.put("toolbar", "布局与风格");
            else data.put("preferredAction", route.preferredAction());
        }
        return data;
    }

    static Map<String, Object> hint(Open open) {
        Route r = open.route();
        if (r == null) return Map.of();
        check(valid(r));
        if (r.specialist() != null) {
            check(r.action().equals(open.action()));
            check(!"mobile".equals(r.specialist()) || "dashboard".equals(open.canvasType()));
        }
        // The editor provides the selected display name after resolving the model's layer alias.
        // It is descriptive context only. Access remains scoped to the actual canvas and its bindings.
        String layerName = optional(r.layerName(), 256);
        var hint = new LinkedHashMap<String, Object>();
        hint.put("action", r.action());
        hint.put("delivery", r.delivery());
        if (r.specialist() != null) hint.put("specialist", r.specialist());
        if (layerName != null) hint.put("layerName", layerName);
        if (r.placementIntent() != null) hint.put("placementIntent", r.placementIntent());
        if (Boolean.TRUE.equals(r.rearrange())) hint.put("rearrange", true);
        if (Boolean.TRUE.equals(r.review())) hint.put("review", true);
        return hint;
    }

    static Plan answer(String text, String name, Open open) {
        return answer(text, name, open, List.of());
    }

    static Plan answer(String text, String name, Open open, List<String> unavailable) {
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
                String modelAction = result.path("action").textValue();
                String specialist = result.has("specialist") ? result.path("specialist").asText("") : null;
                if (specialist != null && !SPECIALISTS.containsKey(specialist))
                    throw new InvalidAnswer("只能选择当前任务支持的专项。普通编辑省略 specialist。");
                if ("mobile".equals(specialist) && !"dashboard".equals(open.canvasType()))
                    return new Plan(name, "keep", "keep", List.of(), List.of(),
                            List.of(io.dataease.i18n.Translator.get("i18n_ai_mobile_dashboard_only")), List.of(), null);
                // Keep the native and historical action contract while using distinct names in the router prompt.
                String action = "editProperties".equals(modelAction) ? "layout" : modelAction;
                var layer = open.routeContext().layers().stream()
                        .filter(l -> l.key().equals(result.path("layer").textValue())).findFirst().orElse(null);
                if (layer == null) throw new InvalidAnswer("Choose a layer in the current directory.");
                Boolean rearrange = flag(result, "rearrange");
                // arrange already runs the layout step. A redundant flag must not schedule it twice.
                if ("arrange".equals(action) && "preview".equals(result.path("delivery").textValue())) rearrange = null;
                Boolean review = flag(result, "review");
                var scope = result.get("moveOnly");
                List<String> moveOnly = null;
                if (scope != null) {
                    if (!scope.isArray() || scope.size() > layer.components().size()
                            || ("arrange".equals(action) ? scope.isEmpty() : rearrange == null))
                        throw new InvalidAnswer("moveOnly must list the explicitly permitted component refs of the chosen layer.");
                    var ids = new LinkedHashSet<String>();
                    for (var ref : scope) {
                        var value = ref.asText("");
                        if (!value.matches("c[1-9][0-9]{0,2}")) throw new InvalidAnswer("Use component refs from this layer.");
                        int index = Integer.parseInt(value.substring(1)) - 1;
                        if (index >= layer.components().size() || unavailable.contains(layer.components().get(index).id())
                                || !ids.add(layer.components().get(index).id()))
                            throw new InvalidAnswer("Use distinct component refs from this layer.");
                    }
                    moveOnly = List.copyOf(ids);
                }
                // A composite operation always goes through the preview, even if the primary edit is an addition.
                String delivery = result.path("delivery").textValue();
                if (DELIVERIES.contains(Objects.toString(delivery, "")) &&
                        (specialist != null || rearrange != null || review != null || "arrange".equals(action))) delivery = "preview";
                Route route = new Route(action, layer.key(), delivery, null, positioned ? "specified" : null,
                        rearrange, review, moveOnly, specialist);
                if (result.size() == 3 + (positioned ? 1 : 0) + (result.has("review") ? 1 : 0)
                        + (result.has("rearrange") ? 1 : 0) + (scope == null ? 0 : 1)
                        + (specialist == null ? 0 : 1) && valid(route)) {
                    return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(), null,
                            null, null, null, null, null, route);
                }
            }
        } catch (JsonProcessingException malformed) {
            throw new InvalidAnswer("Return a JSON routing object.");
        }
        throw new InvalidAnswer("Return action, a layer key from the directory and delivery, or a single clarification question.");
    }

    private static Boolean flag(JsonNode result, String name) {
        var value = result.get(name);
        if (value == null) return null;
        if (!value.isBoolean()) throw new InvalidAnswer(name + " must be a boolean.");
        return value.booleanValue() ? true : null;
    }

    private static boolean layerKey(String key) {
        return key != null && key.matches("L(?:0|[1-9][0-9]{0,2})");
    }

    private static boolean valid(Route r) {
        return r.action() != null && ACTIONS.contains(r.action()) && layerKey(r.layer())
                && r.delivery() != null && DELIVERIES.contains(r.delivery())
                && (r.specialist() == null || "preview".equals(r.delivery())
                    && r.action().equals(SPECIALISTS.get(r.specialist())))
                && (!Boolean.TRUE.equals(r.rearrange()) || Set.of("add", "layout", "modify").contains(r.action()))
                && (!Boolean.TRUE.equals(r.review()) || !"check".equals(r.action()))
                && ("preview".equals(r.delivery()) || !Boolean.TRUE.equals(r.rearrange()) && !Boolean.TRUE.equals(r.review()) && !"arrange".equals(r.action()))
                && (r.moveOnly() == null || ("arrange".equals(r.action()) && !r.moveOnly().isEmpty() || Boolean.TRUE.equals(r.rearrange()))
                    && r.moveOnly().size() <= 128 && r.moveOnly().stream().allMatch(id -> id != null && !id.isBlank() && id.length() <= 100)
                    && new HashSet<>(r.moveOnly()).size() == r.moveOnly().size())
                && (r.placementIntent() == null || "specified".equals(r.placementIntent()));
    }
}
