package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** One design proposal or one blind-to-the-proposal verdict. Neither can change chart bindings. */
final class VisualizationDesigner {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, NativeVisualEdit.FieldDef> FIELDS = loadFields();
    private static final Set<String> CHOICES = Set.of("before", "after");
    private static final Set<String> PROPOSAL = Set.of("satisfied", "focus", "edits", "adopt", "canvas", "findings");
    private static final Set<String> FOCUS = Set.of("layout", "hierarchy", "color", "typography", "artwork", "readability", "balance");
    private static final Set<String> FEEDBACK = Set.of("bounds", "overlap", "gap", "small", "clipped", "contrast",
            "labels", "points", "repeat", "invalid", "unmeasured", "fixed", "unsupported", "value", "target", "option",
            "syntax", "structure", "observation", "isolate");
    private static final Set<String> DEFECTS = Set.of("pointOverlap", "missingCategories", "brokenLabels", "labelCollisions", "tickCollisions",
            "reportOverflow", "reportCollisions",
            "headingOverflow", "titleOverflow", "numberOverflow", "clipped", "controlOverflow", "controlOffset", "imageLoss");
    private final DesignReview review;
    private final Map<String, DesignItem> targets = new LinkedHashMap<>();
    private final Map<String, Object> context = new LinkedHashMap<>();
    private final Map<String, Object> controls = new TreeMap<>();
    private record RetryField(String target, String control) { }
    private final Map<String, RetryField> retryFields = new HashMap<>();

    private static Map<String, NativeVisualEdit.FieldDef> loadFields() {
        var resource = new ClassPathResource("ai/visualization-design-fields.json");
        try (var in = resource.getInputStream()) {
            return JSON.readValue(in, new TypeReference<>() {});
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read visual design fields", failure);
        }
    }

    VisualizationDesigner(RenderReview render, Map<String, String> aliases, Map<String, Component> components) {
        review = render.designer();
        check(render.previewId() != null && review.round() > 0 && review.round() <= 12);
        check(review.width() > 0 && review.width() <= 100_000 && review.height() > 0 && review.height() <= 100_000);
        context.put("round", review.round());
        context.put("size", List.of(review.width(), review.height()));
        if (comparison()) {
            check(review.beforeId().matches("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}")
                    && !review.beforeId().equals(render.previewId()) && items(render.options(), 0).isEmpty()
                    && items(review.items(), 0).isEmpty() && review.canvas() != null && review.canvas().isEmpty()
                    && review.priorChoice() == null && review.feedback() == null && review.control() == null
                    && items(review.affected(), 0).isEmpty() && review.attempted() == null);
            describeDifferences(render.boxes(), aliases, List.of());
            return;
        }
        checkStyles(review.canvas(), true);
        context.put("canvas", review.canvas());
        var directory = new ArrayList<Map<String, Object>>();
        var owners = new HashSet<String>();
        var attached = new HashSet<String>();
        for (var item : items(review.items(), 66)) {
            String ref = aliases.get(item.id());
            check(ref != null && targets.putIfAbsent(ref, item) == null && inside(item.rect()));
            checkStyles(item.style(), false);
            // Report controls are typed-only macros. They can never act as native paths.
            if (item.style().keySet().stream().anyMatch(k -> "report".equals(FIELDS.get(k).scope())))
                check((item.fixed() || item.members() != null) && "rich-text".equals(components.get(ref).type())
                        && item.style().keySet().stream().allMatch(k -> "report".equals(FIELDS.get(k).scope())));
            if (Boolean.TRUE.equals(components.get(ref).locked())) check(item.fixed() && item.style().isEmpty());
            var target = new LinkedHashMap<String, Object>();
            target.put("id", ref);
            target.put("rect", item.rect());
            target.put("fixed", item.fixed());
            target.put("style", item.style());
            // Only aliases of existing, unlocked items may be grouped. Links
            // describe the editor's geometry and never grant style controls.
            if (item.members() != null) {
                check(!item.fixed() && item.anchor() == null && owners.add(ref));
                var members = new ArrayList<String>();
                for (var id : items(item.members(), 65)) {
                    String member = aliases.get(id);
                    check(member != null && !member.equals(ref) && attached.add(member)
                            && !Boolean.TRUE.equals(components.get(member).locked()));
                    members.add(member);
                }
                check(!members.isEmpty() || "rich-text".equals(components.get(ref).type()));
                target.put("members", members);
            }
            if (item.anchor() != null) {
                check(!item.fixed() && Set.of("left", "right", "center").contains(item.anchor()));
                target.put("anchor", item.anchor());
            }
            directory.add(target);
        }
        check(targets.size() == aliases.size() && Collections.disjoint(owners, attached));
        context.put("items", directory);
        context.put("movable", targets.entrySet().stream()
                .filter(entry -> !entry.getValue().fixed()).map(Map.Entry::getKey).toList());
        context.put("controls", controls);
        if (render.referenceId() != null) {
            // A repeated panel may contain cards, real charts and artwork.
            // Group by the *active* native controls, not just chart type.
            var groups = new LinkedHashMap<Set<String>, List<String>>();
            targets.forEach((ref, item) -> {
                if (!item.style().isEmpty()) {
                    groups.computeIfAbsent(new TreeSet<>(item.style().keySet()), k -> new ArrayList<>()).add(ref);
                }
            });
            context.put("styleGroups", groups.entrySet().stream()
                    .map(group -> Map.of("ids", group.getValue(), "keys", group.getKey())).toList());
        }
        if (review.priorChoice() != null) {
            boolean refocus = "before".equals(review.priorChoice()) && "isolate".equals(review.feedback());
            check(refocus || CHOICES.contains(review.priorChoice()) && review.feedback() != null && FOCUS.contains(review.feedback()));
            context.put("priorChoice", review.priorChoice());
        }
        if (review.feedback() != null) {
            check(FEEDBACK.contains(review.feedback()) || FOCUS.contains(review.feedback()));
            context.put("feedback", review.feedback());
        }
        if (review.control() != null) {
            check(FIELDS.containsKey(review.control()) && ("value".equals(review.feedback()) || "unsupported".equals(review.feedback())));
            context.put("control", review.control());
            if ("unsupported".equals(review.feedback())) {
                context.put("controlTargets", targets.entrySet().stream()
                        .filter(entry -> entry.getValue().style().containsKey(review.control()))
                        .map(Map.Entry::getKey).toList());
            }
        }
        var affected = items(review.affected(), 66);
        check(aliases.keySet().containsAll(affected));
        if (!affected.isEmpty()) context.put("affected", affected.stream().map(aliases::get).toList());
        if (render.referenceId() != null && review.round() > 1 && affected.size() == 1
                && ("unsupported".equals(review.feedback()) || "value".equals(review.feedback())))
            describeRetry(aliases.get(affected.getFirst()));
        if (review.attempted() != null) describeAttempt(aliases, review.attempted());
        describeDifferences(render.boxes(), aliases, affected);
    }

    // Rebuild the menu from the current target, never from an invalid proposal.
    // A field offered on a neighbouring chart need not be available here.
    private void describeRetry(String target) {
        var item = targets.get(target);
        if (item.style().isEmpty()) return;
        var fields = new LinkedHashMap<String, Object>();
        for (var key : new TreeSet<>(item.style().keySet())) {
            String ref = "s" + (fields.size() + 1);
            retryFields.put(ref, new RetryField(target, key));
            fields.put(ref, Map.of("key", key, "current", item.style().get(key), "allowed", controls.get(key)));
        }
        context.put("retryStyle", Map.of("target", target, "fields", fields));
    }

    // Comparisons see the candidate, retries see the restored original. Verify
    // that the corresponding end of each measurement matches the live page.
    private void describeDifferences(List<RenderBox> boxes, Map<String, String> aliases, List<String> affected) {
        var differences = items(review.differences(), 66);
        if (differences.isEmpty()) return;
        boolean compare = comparison();
        if (!compare) {
            check(review.round() > 1 && review.priorChoice() == null && review.feedback() != null
                    && Set.of("clipped", "labels", "points").contains(review.feedback()));
        }
        var current = new HashMap<String, Map<String, Integer>>();
        for (var box : boxes) current.put(box.id(), box.metrics());
        var changes = new LinkedHashMap<String, Map<String, List<Integer>>>();
        for (var delta : differences) {
            String ref = aliases.get(delta.id());
            check(ref != null && current.containsKey(delta.id()) && delta.metric() != null && DEFECTS.contains(delta.metric()));
            check(delta.before() != null && delta.after() != null);
            int baseline = compare ? delta.after() : delta.before();
            int larger = compare ? delta.before() : delta.after();
            check((compare || affected.contains(delta.id())) && larger > baseline && larger <= 1_000_000
                    && Objects.equals(current.get(delta.id()).get(delta.metric()), baseline));
            var target = changes.computeIfAbsent(ref, ignored -> new TreeMap<>());
            check(target.putIfAbsent(delta.metric(), List.of(delta.before(), delta.after())) == null);
        }
        context.put(compare ? "gains" : "regressions", changes);
    }

    // The previous rejected delta is a hint for the next proposal. It can never
    // identify a resource, add a control or enter the independent comparison.
    private void describeAttempt(Map<String, String> aliases, DesignAttempt attempted) {
        check(review.round() > 1 && review.feedback() != null && !"after".equals(review.priorChoice()));
        checkStyles(attempted.canvas(), true);
        check(review.canvas().keySet().containsAll(attempted.canvas().keySet()));
        var edits = new ArrayList<DesignEdit>();
        var seen = new HashSet<String>();
        for (var edit : items(attempted.edits(), targets.size())) {
            String ref = aliases.get(edit.id());
            DesignItem item = targets.get(ref);
            check(item != null && seen.add(ref));
            check(edit.rect() == null || !item.fixed() && inside(edit.rect()));
            checkStyles(edit.style(), false);
            check(item.style().keySet().containsAll(edit.style().keySet()));
            edits.add(new DesignEdit(ref, edit.rect(), edit.style()));
        }
        context.put("attempted", new DesignAttempt(edits, attempted.canvas()));
    }

    Map<String, Object> context() { return context; }
    boolean comparison() { return review.beforeId() != null; }

    private void checkStyles(Map<String, Object> style, boolean canvas) {
        check(style != null && style.size() <= FIELDS.size());
        style.forEach((key, value) -> {
            var field = FIELDS.get(key);
            check(field != null && canvas == "canvasStyleData".equals(field.scope()) && valid(field, value));
            controls.put(key, switch (field.kind()) {
                case "integer" -> List.of(field.min().intValue(), field.max().intValue());
                case "enum" -> field.options();
                default -> field.kind();
            });
        });
    }

    private static boolean valid(NativeVisualEdit.FieldDef field, Object value) {
        if (!field.accepts(value)) return false;
        if (!"report".equals(field.scope()) && !NativeVisualEdit.acceptsPresentation(field, value)) return false;
        return switch (field.kind()) {
            case "color" -> opaque(value);
            case "colors" -> value instanceof List<?> list && list.size() <= 16 && list.stream().allMatch(VisualizationDesigner::opaque);
            case "integer", "enum", "boolean" -> true;
            default -> false;
        };
    }

    private static boolean opaque(Object value) {
        return value instanceof String color && color.matches("#[0-9a-fA-F]{6}");
    }

    private boolean inside(List<Integer> rect) {
        return rect != null && rect.size() == 4 && rect.stream().noneMatch(Objects::isNull)
                && rect.get(0) >= 0 && rect.get(1) >= 0 && rect.get(2) > 0 && rect.get(3) > 0
                && rect.get(0) + (long) rect.get(2) <= review.width() && rect.get(1) + (long) rect.get(3) <= review.height();
    }

    // Accept only a single JSON object (optionally in a plain/JSON code fence).
    // Never extract operations from prose, or apply general chart-edit recovery here.
    static JsonNode decode(ObjectMapper mapper, String text) {
        String content = text.strip();
        int firstLine = content.indexOf('\n');
        if (firstLine > 0 && content.endsWith("\n```")) {
            String fence = content.substring(0, firstLine).strip();
            if (fence.equals("```") || fence.equalsIgnoreCase("```json")) {
                content = content.substring(firstLine + 1, content.length() - 3).strip();
            }
        }
        try {
            JsonNode node = mapper.readTree(content);
            if (node != null && node.isObject()) return node;
        } catch (JsonProcessingException ignored) {
            // The parser's diagnostic can contain business data. Return only a reason code.
        }
        return MissingNode.getInstance();
    }

    DesignDecision decision(JsonNode model, List<String> adopted) {
        String focus = model.path("focus").asText("");
        require(model.path("satisfied").isBoolean() && FOCUS.contains(focus));
        boolean satisfied = model.path("satisfied").booleanValue();
        if (comparison()) {
            String choice = model.path("choice").asText("");
            require(model.size() == 3 && CHOICES.contains(choice));
            return new DesignDecision(choice, satisfied, focus, List.of(), Map.of());
        }
        try {
            return proposal(model, adopted, focus, satisfied);
        } catch (Revise issue) {
            // No unverified patch, free text, property path or model-supplied id is echoed.
            return new DesignDecision("revise", false, focus, List.of(), Map.of(), issue.revision);
        }
    }

    // A short-form retry is still an entirely new proposal. Expand it before
    // the ordinary field, range, change and target checks. It cannot pick a
    // winner or be combined with any part of the rejected batch.
    private JsonNode retryProposal(JsonNode model) {
        require(!retryFields.isEmpty() && model.size() == 4 && model.hasNonNull("value")
                && model.path("adjust").isTextual() && !model.path("satisfied").booleanValue());
        var field = retryFields.get(model.path("adjust").textValue());
        require(field != null);
        var normalized = JSON.createObjectNode();
        normalized.putArray("edits").addObject().put("target", field.target())
                .putObject("style").set(field.control(), model.get("value"));
        return normalized;
    }

    private DesignDecision proposal(JsonNode model, List<String> adopted, String focus, boolean satisfied) {
        if (model.has("adjust")) model = retryProposal(model);
        // Some models omit empty collections. Normalize only omissions, never unknown fields.
        model.fieldNames().forEachRemaining(key -> require(PROPOSAL.contains(key)));
        require(!model.has("edits") || model.path("edits").isArray() && model.path("edits").size() <= targets.size());
        Map<String, Object> canvas = model.hasNonNull("canvas") ? style(model.path("canvas"), review.canvas(), null) : Map.of();
        var edits = new ArrayList<DesignEdit>();
        var seen = new HashSet<String>();
        for (var patch : model.path("edits")) {
            String target = patch.path(patch.has("target") ? "target" : "id").asText("");
            DesignItem item = targets.get(target);
            if (item == null || !seen.add(target)) throw new Revise("target", item, null);
            require(patch.size() == 1 + (patch.has("rect") ? 1 : 0) + (patch.has("style") ? 1 : 0));
            var rect = patch.hasNonNull("rect") ? rect(patch.path("rect"), item) : null;
            Map<String, Object> values = patch.hasNonNull("style") ? style(patch.path("style"), item.style(), item) : Map.of();
            if (rect != null || !values.isEmpty()) edits.add(new DesignEdit(item.id(), rect, values));
        }
        // A proposal cannot approve itself. Only the independent comparison of its render can.
        boolean unchanged = adopted.isEmpty() && edits.isEmpty() && canvas.isEmpty();
        if (unchanged && !satisfied) throw new Revise("repeat", null, null);
        return new DesignDecision("current", unchanged, focus, List.copyOf(edits), canvas);
    }

    private List<Integer> rect(JsonNode value, DesignItem item) {
        if (!value.isArray() || value.size() != 4) throw new Revise("bounds", item, null);
        var next = new ArrayList<Integer>(4);
        for (var n : value) {
            if (!n.isNumber() || !n.canConvertToExactIntegral() || !n.canConvertToInt())
                throw new Revise("bounds", item, null);
            next.add(n.intValue());
        }
        if (next.equals(item.rect())) return null;
        if (item.fixed()) throw new Revise("fixed", item, null);
        if (!inside(next)) throw new Revise("bounds", item, null);
        return List.copyOf(next);
    }

    private static Map<String, Object> style(JsonNode node, Map<String, Object> offered, DesignItem item) {
        require(node.isObject() && node.size() <= FIELDS.size());
        var result = new TreeMap<String, Object>();
        node.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            var field = FIELDS.get(key);
            // Well-known controls may be absent on this chart. The next turn gets the
            // server-owned field name, never an unrecognized key or a rejected value.
            if (field == null) throw new Revise("unsupported", item, null);
            if (!offered.containsKey(key)) throw new Revise("unsupported", item, key);
            var value = JSON.convertValue(entry.getValue(), Object.class);
            if (!valid(field, value)) throw new Revise("value", item, key);
            if (!Objects.equals(offered.get(key), value)) result.put(key, value);
        });
        return Map.copyOf(result);
    }

    private static final class Revise extends RuntimeException {
        private final DesignRevision revision;

        private Revise(String reason, DesignItem target, String control) {
            super(null, null, false, false);
            revision = new DesignRevision(reason, target == null ? null : target.id(), control);
        }
    }

    private static void require(boolean ok) {
        if (!ok) throw new InvalidAnswer("按本轮设计协议返回有效选项、整数坐标和已开放的样式。比较时只提交选择、满意度和评审重点。");
    }
}
