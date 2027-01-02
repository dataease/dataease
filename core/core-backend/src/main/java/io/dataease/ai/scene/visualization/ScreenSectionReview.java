package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;

import java.util.*;

import static io.dataease.ai.scene.visualization.AiVisualizationScene.answerObject;
import static io.dataease.ai.scene.visualization.AiVisualizationScene.json;

/**
 * Reorder whole items in a single-record report. A separate optional assignment
 * pairs unallocated changes with incomplete composition slices. Neither path
 * accepts values, native keys, expressions or field IDs from the model.
 */
public final class ScreenSectionReview {
    private static final Set<String> SECTIONS = Set.of("feature", "ledger", "matrix");
    private static final Set<String> PROPERTIES = Set.of("items", "title", "tag", "note");

    private record Scope(String dataset, String aggregation) { }
    private record Update(ObjectNode target, ObjectNode replacement) {
        void apply() { target.removeAll().setAll(replacement); }
    }
    private record Item(JsonNode original, Set<String> fields, JsonNode signature) { }
    private record Occurrence(String id, List<String> section) { }
    private record Section(ObjectNode original, String kind, List<String> items) { }

    private final String original;
    private final ObjectNode page;
    private final Map<String, Section> sections = new LinkedHashMap<>();
    private final Map<String, Item> items = new LinkedHashMap<>();
    private final Map<JsonNode, Occurrence> seen = new HashMap<>();
    private final String request;
    private final Map<String, List<String>> names = new LinkedHashMap<>();
    private final Map<String, ScreenReportCompiler.Slice> slots = new LinkedHashMap<>();
    private final Map<String, List<String>> subjects = new LinkedHashMap<>();
    private final Map<String, String> rateFields = new LinkedHashMap<>();
    private final Map<String, String> rateNames = new LinkedHashMap<>();

    private ScreenSectionReview(String original, ObjectNode page, String request) {
        this.original = original;
        this.page = page;
        this.request = request;
    }

    static ScreenSectionReview prepare(String answer, String request, Map<String, String> fields) {
        return prepare(answer, request, fields, Set.of());
    }

    static ScreenSectionReview prepare(String answer, String request, Map<String, String> fields,
                                       Set<String> required) {
        if (fields.isEmpty()) return null;
        try {
            var page = answerObject(answer);
            var screen = page.path("screen");
            var bands = screen.path("rows");
            if (!bands.isArray() || bands.size() > 4 || !page.path("queries").isEmpty()
                    || !page.path("questions").isEmpty() || page.hasNonNull("repeatQuote")
                    || screen.hasNonNull("repeatQuote") || !page.path("authorRows").isEmpty()) return null;
            var candidates = new LinkedHashMap<Scope, List<ObjectNode>>();
            var headlines = new HashMap<Scope, Set<JsonNode>>();
            for (var band : bands) for (var raw : band) {
                if (!(raw instanceof ObjectNode panel) || !panel.path("items").isArray() || panel.path("items").isEmpty()
                        || !panel.path("filters").isEmpty() || panel.hasNonNull("extra")) continue;
                var scope = new Scope(panel.path("datasetId").asText(screen.path("datasetId").asText()),
                        panel.path("aggregation").asText(screen.path("aggregation").asText()));
                String kind = panel.path("kind").asText();
                if ("card".equals(kind) && panel.path("items").size() == 1) {
                    var value = ScreenReportCompiler.expandValue(panel.path("items").get(0), panel);
                    headlines.computeIfAbsent(scope, ignored -> new HashSet<>()).add(signature(value, scope.dataset()));
                } else if (SECTIONS.contains(kind)) {
                    candidates.computeIfAbsent(scope, ignored -> new ArrayList<>()).add(panel);
                }
            }
            // Never move data between sources, filtered ranges, or default
            // aggregations. Bound this optional pass to one group per turn.
            for (var group : candidates.entrySet()) {
                var panels = group.getValue();
                if (panels.size() < 2 || panels.size() > 8) continue;
                var review = new ScreenSectionReview(answer, page, request == null ? "" : request);
                var pinned = headlines.getOrDefault(group.getKey(), Set.of());
                for (var panel : panels) review.offer(panel, group.getKey().dataset(), fields, pinned);
                int capacity = review.sections.values().stream()
                        .mapToInt(section -> ScreenReportCompiler.capacity(section.kind)).sum();
                if (review.sections.size() >= 2 && review.items.size() >= 8
                        && review.items.size() <= Math.min(48, capacity)) {
                    if (required.contains(group.getKey().dataset()) && "max".equals(group.getKey().aggregation()))
                        review.offerChanges(screen, group.getKey().dataset(), fields);
                    return review;
                }
            }
        } catch (InvalidAnswer invalid) {
            // The normal report compiler will return the specific binding error.
        } catch (AiErrors.Failure failure) {
            if (!"response_invalid".equals(failure.safeCode())) throw failure;
        }
        return null;
    }

    // Compare the same source's relative and fully qualified bindings.
    // Only the short decorative code may differ. Keep precision, labels,
    // roles, units and per-cell aggregation in the identity.
    private static ObjectNode signature(JsonNode value, String source) {
        ObjectNode signature = value.deepCopy();
        signature.remove("code");
        for (var role : List.of("v", "delta", "detail")) {
            if (value.path(role).isTextual())
                signature.put(role, ScreenReportCompiler.alias(source, value.path(role).textValue()));
        }
        return signature;
    }

    private void offer(ObjectNode panel, String source, Map<String, String> fields, Set<JsonNode> pinned) {
        String kind = panel.path("kind").asText();
        // A local overflow is itself a reason to redistribute. The final result
        // must fit every panel, and the complete scope must fit the page.
        if (panel.path("items").size() > 16) return;
        var members = new ArrayList<Item>();
        for (var cell : panel.path("items")) {
            var value = ScreenReportCompiler.expandValue(cell, panel);
            if (!value.path("v").isTextual()) return;
            var ids = new LinkedHashSet<String>();
            for (var role : List.of("v", "delta", "detail")) {
                if (!value.hasNonNull(role)) continue;
                String id = ScreenReportCompiler.alias(source, value.path(role).asText());
                if (!id.startsWith(source + "F") || !fields.containsKey(id) || !ids.add(id)) return;
            }
            var signature = signature(value, source);
            // Keep headline cards fixed. An emptied section is a destination
            // to refill, never a reason to render an empty block. A failed
            // reassignment leaves the complete original proposal untouched.
            if (!pinned.contains(signature)) members.add(new Item(cell, ids, signature));
        }
        var ids = new ArrayList<String>();
        for (var member : members) {
            var existing = seen.get(member.signature);
            if (existing != null) {
                // Keep a repeated group with the shorter section until review.
                // The original JSON remains untouched unless the assignment is valid.
                if (existing.section.size() > members.size()) {
                    existing.section.remove(existing.id);
                    ids.add(existing.id);
                    seen.put(member.signature, new Occurrence(existing.id, ids));
                }
                continue;
            }
            String id = "m" + (items.size() + 1);
            seen.put(member.signature, new Occurrence(id, ids));
            items.put(id, member);
            ids.add(id);
            names.put(id, member.fields.stream().map(fields::get).toList());
        }
        sections.put("p" + (sections.size() + 1), new Section(panel, kind, ids));
    }

    // Only an explicit, verified full-directory request can offer previously
    // unbound fields. The reviewer sees the original names, never field IDs.
    private void offerChanges(JsonNode screen, String source, Map<String, String> fields) {
        var coverage = ScreenReportCompiler.coverage(screen, source);
        if (coverage == null || coverage.slices().isEmpty() || coverage.slices().size() > 12) return;
        var rates = fields.entrySet().stream().filter(f -> f.getKey().startsWith(source + "F")
                && !coverage.bound().contains(f.getKey()) && CreationBrief.percentage(f.getValue())).toList();
        if (rates.isEmpty() || rates.size() > 12) return;
        for (var slice : coverage.slices()) {
            var share = fields.get(slice.share());
            var amount = fields.get(slice.amount());
            if (amount == null || !CreationBrief.percentage(share)
                    || CreationBrief.percentage(amount)) continue;
            String key = "s" + (slots.size() + 1);
            slots.put(key, slice);
            subjects.put(key, List.of(share, amount));
        }
        if (slots.isEmpty()) return;
        for (var rate : rates) {
            String key = "r" + (rateFields.size() + 1);
            rateFields.put(key, rate.getKey());
            rateNames.put(key, rate.getValue());
        }
    }

    private boolean assignChanges(JsonNode changes) {
        if (changes.isMissingNode()) return true;
        if (!changes.isObject() || changes.size() > slots.size()) return false;
        var used = new HashSet<String>();
        for (var entry : changes.properties()) {
            var slot = slots.get(entry.getKey());
            var field = rateFields.get(entry.getValue().textValue());
            if (slot == null || field == null || !used.add(field)) return false;
        }
        changes.properties().forEach(e -> slots.get(e.getKey()).addChange(rateFields.get(e.getValue().textValue())));
        return true;
    }

    public AiVisualizationScene.Exploration prompt() {
        var panels = new LinkedHashMap<String, Object>();
        sections.forEach((key, section) -> panels.put(key, Map.of(
                "title", section.original.path("title").asText(), "kind", section.kind,
                "capacity", ScreenReportCompiler.capacity(section.kind), "items", section.items)));
        var input = new LinkedHashMap<String, Object>();
        input.put("request", request);
        input.put("panels", panels);
        input.put("items", names);
        if (!slots.isEmpty()) {
            input.put("slices", subjects);
            input.put("rates", rateNames);
        }
        return new AiVisualizationScene.Exploration(CreationBrief.section("分区归属"), json(input), 4);
    }

    // A reviewed assignment can still leave a section one cell over capacity.
    // Use a free slot in an equivalent headline row, only for an existing
    // labelled value and change. Do not invent a metric, truncate the tail,
    // split a pair or promote anything across a filter/aggregation boundary.
    private boolean fitOverflow(List<Update> updates, JsonNode changes) {
        var screen = page.path("screen");
        ArrayNode cards = null;
        for (var update : updates) {
            var panel = update.replacement;
            var values = (ArrayNode) panel.path("items");
            int capacity = ScreenReportCompiler.capacity(panel.path("kind").asText());
            if (values.size() <= capacity) continue;
            if (values.size() != capacity + 1 || update.target.path("items").size() <= capacity
                    || !(screen.path("rows").path(0) instanceof ArrayNode first)
                    || !Set.of("ledger", "matrix").contains(panel.path("kind").asText())) return false;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText());
            String aggregation = panel.path("aggregation").asText(screen.path("aggregation").asText());
            if (source.isBlank() || !"max".equals(aggregation)) return false;
            if (cards == null) cards = first.deepCopy();
            if (!ScreenReportCompiler.canExtendHeadline(screen, cards, source, 1)) return false;
            for (int i = values.size() - 1; i >= 0; i--) {
                var cell = ScreenReportCompiler.expandValue(values.get(i), panel);
                if (!cell.hasNonNull("delta") || cell.hasNonNull("detail") || cell.hasNonNull("aggregation")) continue;
                String title = ScreenReportCompiler.text(cell, "label", 64);
                if (title == null || title.isBlank()) continue;
                cards.addObject().put("kind", "card").put("datasetId", source).put("aggregation", aggregation)
                        .put("title", title).putArray("items").add(values.remove(i));
                break;
            }
            if (values.size() > capacity) return false;
        }
        if (!assignChanges(changes)) return false;
        if (cards != null) ((ArrayNode) screen.path("rows")).set(0, cards);
        return true;
    }

    public String revise(String proposal) {
        if (proposal == null || proposal.isBlank()) return original;
        try {
            var response = answerObject(proposal);
            var replacement = response.path("panels");
            if (!replacement.isObject() || response.size() != (response.has("changes") ? 2 : 1)) return original;
            if (replacement.isEmpty()) {
                return response.has("changes") && !response.path("changes").isEmpty()
                        && assignChanges(response.path("changes")) ? json(page) : original;
            }
            if (replacement.size() != sections.size()) return original;
            var revised = new ArrayList<Update>();
            var used = new HashSet<String>();
            for (var pair : sections.entrySet()) {
                var target = pair.getValue();
                var change = replacement.path(pair.getKey());
                var ids = change.path("items");
                if (!ids.isArray() || ids.isEmpty() || ids.size() > ScreenReportCompiler.capacity(target.kind) + 1
                        || change.properties().stream().anyMatch(entry -> !PROPERTIES.contains(entry.getKey()))) return original;
                var section = target.original.deepCopy();
                var members = section.putArray("items");
                var axes = new HashSet<String>();
                for (var id : ids) {
                    var item = items.get(id.textValue());
                    if (item == null || !used.add(id.textValue()) || !Collections.disjoint(axes, item.fields))
                        return original;
                    axes.addAll(item.fields);
                    members.add(item.original);
                }
                String title = ScreenReportCompiler.text(change, "title", 32);
                String previous = target.original.path("title").asText();
                if (title != null && !title.equals(previous) && !request.contains(previous)) {
                    section.put("title", title);
                    section.remove(List.of("tag", "note"));
                    String tag = ScreenReportCompiler.text(change, "tag", 38);
                    String note = ScreenReportCompiler.text(change, "note", 26);
                    if (tag != null) section.put("tag", tag);
                    if (note != null) section.put("note", note);
                }
                revised.add(new Update(target.original, section));
            }
            if (used.size() != items.size() || !fitOverflow(revised, response.path("changes")))
                return original;
            revised.forEach(Update::apply);
            return json(page);
        } catch (InvalidAnswer invalid) {
            return original;
        } catch (AiErrors.Failure failure) {
            if (!"response_invalid".equals(failure.safeCode())) throw failure;
            return original;
        }
    }
}
