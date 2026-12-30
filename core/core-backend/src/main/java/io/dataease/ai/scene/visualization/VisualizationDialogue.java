package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.regex.Pattern;

/** Projects completed editor answers into the current canvas namespace. Never serializes a past prompt or canvas. */
final class VisualizationDialogue {
    private static final Pattern REFERENCE = Pattern.compile("(?<![#A-Za-z0-9_])(?:c[1-9][0-9]*|D[1-9][0-9]*(?:F[1-9][0-9]*)?|[0-9]{15,20})(?![A-Za-z0-9_])");

    private static Map<String, Component> visible(Open opening, List<String> unresolved, NativeVisualEdit edit) {
        var result = new LinkedHashMap<String, Component>();
        for (var component : Objects.requireNonNullElse(opening.components(), List.<Component>of())) {
            if (unresolved.contains(component.id()) || edit != null && edit.dialogueId(component.id()) == null) continue;
            // Routing projects every authorized item in its layer directory, including static items
            // and query controls that carry no chart binding. Its denied list comes from that directory.
            if (edit == null && !Set.of("route", "check", "illustrate").contains(opening.action()) && !NativeStructureEdits.canDelete(component) && (component.datasetId() == null || component.datasetId().isBlank()
                    || component.fieldIds() == null || component.fieldIds().isEmpty())) continue;
            result.put(component.id(), component);
        }
        return result;
    }

    static Map<String, Object> summarize(Open previous, List<Dataset> previousDatasets, Map<String, String> aliases,
                                         List<String> oldDenied, NativeVisualEdit oldEdit, Open current,
                                         List<String> denied, NativeVisualEdit edit, String request, Plan answer, DialogueTurn reference) {
        // Only an author-visible routing question is a dialogue turn. The model's internal
        // routing decision has no canvas effect and must never serve as a pending/applied plan.
        if ("route".equals(previous.action())) {
            if (!"previous".equals(reference.state()) || answer.route() != null || answer.questions() == null
                    || answer.questions().isEmpty()) return Map.of();
            var summary = new LinkedHashMap<String, Object>();
            summary.put("action", "route");
            summary.put("state", "clarify");
            summary.put("request", text(request, Map.of(), 768));
            addText(summary, "questions", answer.questions(), Map.of(), 1000);
            return summary;
        }
        if ("illustrate".equals(current.action()) || "illustrate".equals(previous.action()) && "route".equals(current.action())) {
            var art = answer.illustrationFor(reference.illustrationBackdrop());
            if (art == null) return Map.of();
            var visible = visible(current, denied, edit);
            if (art.targetId() != null && (!visible.containsKey(art.targetId())
                    || !visible(previous, oldDenied, oldEdit).containsKey(art.targetId()))) return Map.of();
            var summary = new LinkedHashMap<String, Object>();
            summary.put("action", "illustrate");
            summary.put("scene", art.scene());
            summary.put("dark", art.dark());
            summary.put("state", reference.state());
            if ("illustrate".equals(previous.action())) summary.put("request", text(request, Map.of(), 512));
            if (reference.illustrationChoice() != null && (reference.targetIds() == null || reference.targetIds().isEmpty())) {
                summary.put("selectedImage", reference.illustrationChoice());
                summary.put("choiceCount", art.choices().size());
                summary.put("appliedTo", "canvas");
            } else if (reference.illustrationChoice() != null && reference.targetIds() != null && reference.targetIds().size() == 1) {
                var component = visible.get(reference.targetIds().getFirst());
                if (component == null) return Map.of();
                summary.put("selectedImage", reference.illustrationChoice());
                summary.put("choiceCount", art.choices().size());
                summary.put("appliedTo", text(Objects.toString(component.title(), ""), Map.of(), 100));
            }
            return summary;
        }
        if ("arrange".equals(previous.action()) && "route".equals(current.action())) {
            var visible = visible(current, denied, edit);
            for (var component : VisualizationPlanValidator.items(previous.components(), 128)) {
                var now = visible.get(component.id());
                if (now == null || !Objects.equals(component.title(), now.title())) return Map.of();
            }
            return Map.of("action", "arrange", "state", reference.state(), "request", text(request, Map.of(), 768));
        }
        boolean createdPage = CreationPlanRevision.inEditor(previous);
        if (!createdPage && !Set.of("add", "modify", "layout", "check").contains(previous.action())) return Map.of();
        var oldItems = visible(previous, oldDenied, oldEdit);
        var items = visible(current, denied, edit);
        // A successfully applied chart edit can legitimately replace the type, dataset or bound fields.
        // Both the original dataset snapshot and the current one are reauthorized for every delivery.
        var appliedTargets = new HashSet<String>();
        if ("applied".equals(reference.state())) {
            if ("modify".equals(previous.action()) && previous.targetId() != null) appliedTargets.add(previous.targetId());
            if (answer.changes() != null) answer.changes().stream().map(NativeChange::id)
                    .filter(Objects::nonNull).forEach(appliedTargets::add);
            if ("check".equals(previous.action()) && reference.targetIds() != null) appliedTargets.addAll(reference.targetIds());
        }
        var deleted = new HashSet<String>();
        if ("applied".equals(reference.state()) && answer.changes() != null) {
            for (var change : answer.changes())
                if (NativeStructureEdits.DELETE.equals(change.op()) && !items.containsKey(change.id())
                        && !denied.contains(change.id()) && current.components() != null
                        && current.components().stream().noneMatch(c -> c.id().equals(change.id()))) deleted.add(change.id());
        }
        var names = new HashMap<String, String>();
        for (var component : oldItems.values()) {
            if (deleted.contains(component.id())) continue;
            var now = items.get(component.id());
            // Free text (including clarification options) can name any object present in the original turn.
            // If its visibility or binding changed, omit the whole exchange instead of guessing what it disclosed.
            if (now == null || !appliedTargets.contains(now.id()) && (!Objects.equals(component.datasetId(), now.datasetId())
                    || !Objects.equals(component.type(), now.type())
                    || !new HashSet<>(Objects.requireNonNullElse(now.fieldIds(), List.of()))
                    .containsAll(Objects.requireNonNullElse(component.fieldIds(), List.of())))) return Map.of();
            String label = edit == null ? Objects.toString(now.title(), now.id()) : edit.dialogueId(now.id());
            names.put(component.id(), label);
            if (oldEdit != null) names.put(oldEdit.dialogueId(component.id()), label);
        }
        // Old Dn/Fn tokens can change meaning on a new shortlist. Resolve them to reauthorized names.
        for (var ds : previousDatasets) {
            names.put(ds.id(), ds.name());
            for (var field : ds.fields()) names.put(field.id(), field.name());
        }
        aliases.forEach((alias, id) -> {
            if (names.get(id) != null) names.put(alias, names.get(id));
        });

        var targets = new LinkedHashSet<String>();
        var details = new ArrayList<Map<String, Object>>();
        if (answer.changes() != null) for (var change : answer.changes()) {
            if (change.id() != null && !deleted.contains(change.id())) targets.add(change.id());
            if (change.relativeTo() != null) targets.add(change.relativeTo());
            if (details.size() == 8) continue;
            var detail = new LinkedHashMap<String, Object>();
            detail.put("scope", change.scope());
            if (NativeChartBindings.ADD_QUERY.equals(change.op()) || NativeComponentAdditions.OP.equals(change.op()) || NativeStructureEdits.DELETE.equals(change.op()))
                detail.put("op", change.op());
            if (names.containsKey(change.id())) detail.put("target", names.get(change.id()));
            if (!NativeStructureEdits.DELETE.equals(change.op())) detail.put("paths", change.values() == null ? List.of("reorder") : change.values().keySet().stream().limit(8).toList());
            details.add(detail);
        }
        if (answer.placements() != null) answer.placements().forEach(p -> targets.add(p.id()));
        // Whole-page chart keys are proposal-local. Applied targets use the native IDs allocated by the editor.
        if (!createdPage && answer.charts() != null) answer.charts().stream().map(Chart::key).filter(items::containsKey).forEach(targets::add);
        if ("applied".equals(reference.state()) && reference.targetIds() != null
                && (createdPage || "add".equals(previous.action()) || "check".equals(previous.action()))) targets.addAll(reference.targetIds());
        if ("applied".equals(reference.state()) && reference.targetIds() != null && answer.changes() != null
                && answer.changes().stream().anyMatch(change -> NativeChartBindings.ADD_QUERY.equals(change.op())
                        || NativeComponentAdditions.OP.equals(change.op()))) {
            reference.targetIds().stream().filter(id -> !oldItems.containsKey(id) && items.containsKey(id)).forEach(targets::add);
        }
        targets.removeAll(deleted);
        if (targets.isEmpty() && previous.targetId() != null && !deleted.contains(previous.targetId()) && !previous.targetId().isBlank()) targets.add(previous.targetId());
        if (!items.keySet().containsAll(targets)) return Map.of();

        var out = new LinkedHashMap<String, Object>();
        // After removal, retain structural facts and only current targets. Prior prose may name the removed item.
        if (deleted.isEmpty()) out.put("request", text(request, names, 768));
        out.put("action", previous.action());
        if (answer.checkFocus() != null) out.put("checkFocus", answer.checkFocus());
        if (answer.readingSuggestions() != null && deleted.isEmpty()) {
            var readings = new ArrayList<Map<String, String>>();
            for (var item : answer.readingSuggestions()) {
                if (!names.containsKey(item.componentId())) return Map.of();
                var reading = new LinkedHashMap<>(Map.of("target", names.get(item.componentId()), "reason", text(item.reason(), names, 240),
                        "action", text(item.action(), names, 240)));
                if (item.suggestedTitle() != null) reading.put("suggestedTitle", text(item.suggestedTitle(), names, 100));
                readings.add(reading);
                if (readings.size() == 6) break;
            }
            if (!readings.isEmpty()) out.put("previousReadingSuggestions", readings);
        }
        if (answer.layoutSuggestions() != null && previous.checkLayout() != null && deleted.isEmpty()) {
            var layouts = new ArrayList<Map<String, Object>>();
            for (var suggestion : answer.layoutSuggestions()) {
                var placements = suggestion.placements();
                if (placements == null && previous.checkLayout().candidates() != null) {
                    var candidate = previous.checkLayout().candidates().stream()
                            .filter(c -> c.id().equals(suggestion.candidateId())).findFirst().orElse(null);
                    if (candidate != null) placements = candidate.placements();
                }
                if (placements == null || placements.stream().anyMatch(p -> !names.containsKey(p.id()))
                        || suggestion.references() != null && !names.keySet().containsAll(suggestion.references())) return Map.of();
                layouts.add(Map.of("targets", placements.stream().map(p -> names.get(p.id())).toList(),
                        "reason", text(suggestion.reason(), names, 240), "impact", text(suggestion.impact(), names, 240)));
                if (layouts.size() == 6) break;
            }
            if (!layouts.isEmpty()) out.put("previousLayoutSuggestions", layouts);
        }
        var questions = new ArrayList<String>();
        if (answer.questions() != null) questions.addAll(answer.questions());
        if (answer.charts() != null) for (var chart : answer.charts()) {
            if (chart.questions() != null) questions.addAll(chart.questions());
        }
        out.put("state", !questions.isEmpty() ? "clarify" : answer.changes() != null && answer.changes().isEmpty()
                ? "answered" : reference.state());
        if (deleted.isEmpty()) {
            addText(out, "questions", questions, names, 1000);
            addText(out, "advice", answer.advice(), names, 384);
            if (answer.charts() != null) addText(out, "charts", answer.charts().stream().map(Chart::title).toList(), names, 96);
        }
        if (!details.isEmpty()) out.put("changedFields", details);
        if (!targets.isEmpty()) out.put("targets", targets.stream().limit(12).map(id -> {
            var component = items.get(id);
            var target = new LinkedHashMap<String, String>();
            if (edit != null) target.put("id", edit.dialogueId(id));
            if (component.title() != null) target.put("title", text(component.title(), names, 100));
            return target;
        }).toList());
        return out;
    }

    /** Keep the most recent question and its referents even when an edit touched many fields. */
    static Map<String, Object> essential(Map<String, Object> summary) {
        var compact = new LinkedHashMap<String, Object>();
        for (String key : List.of("action", "state", "request")) if (summary.containsKey(key)) compact.put(key, summary.get(key));
        for (String key : List.of("targets", "questions")) {
            if (summary.get(key) instanceof List<?> entries) compact.put(key, entries.stream().limit(2).toList());
        }
        return compact;
    }

    private static void addText(Map<String, Object> out, String key, List<String> values, Map<String, String> names, int max) {
        if (values == null || values.isEmpty()) return;
        var texts = values.stream().filter(Objects::nonNull).filter(s -> !s.isBlank())
                .limit(4).map(s -> text(s, names, max)).toList();
        if (!texts.isEmpty()) out.put(key, texts);
    }

    private static String text(String value, Map<String, String> names, int max) {
        String clean = Objects.toString(value, "").replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ");
        clean = REFERENCE.matcher(clean).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(names.getOrDefault(m.group(), "…")));
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "…";
    }
}
