package io.dataease.ai.scene.visualization;

import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.NativeChartBindings.ADD_QUERY;
import static io.dataease.ai.scene.visualization.NativeChartBindings.CONDITIONS;

/** Edit only the query control that was materialized from a previously verified application. */
final class AppliedFilterSelection {
    private AppliedFilterSelection() { }

    static Plan resolve(Plan previous, Open before, Open current, NativeFilterSuggestions suggestions) {
        var selection = current.filterChoice();
        var id = selection.componentId();
        require(previous.filterChoices() != null && previous.questions().isEmpty() && previous.changes() != null);
        var additions = previous.changes().stream().filter(c -> ADD_QUERY.equals(c.op())).toList();
        NativeChange filter;
        if (additions.size() == 1) {
            filter = additions.getFirst();
        } else {
            require(additions.isEmpty() && previous.changes().size() == 1);
            filter = previous.changes().getFirst();
            require("set".equals(filter.op()) && "componentData".equals(filter.scope()) && id.equals(filter.id())
                    && filter.values().keySet().equals(Set.of(CONDITIONS)));
        }
        var original = before.components().stream().map(Component::id).collect(Collectors.toSet());
        var remaining = new HashSet<>(original);
        for (var change : previous.changes()) {
            if (NativeStructureEdits.DELETE.equals(change.op())) remaining.remove(change.id());
        }
        var members = current.components();
        var retained = members.stream().map(Component::id).filter(original::contains).collect(Collectors.toSet());
        require(retained.equals(remaining));
        require(members.stream().anyMatch(c -> id.equals(c.id()) && "VQuery".equals(c.type()) && !Boolean.TRUE.equals(c.locked())));
        var added = members.stream().filter(c -> !original.contains(c.id())).toList();
        long expectedAdditions = previous.changes().stream()
                .filter(c -> ADD_QUERY.equals(c.op()) || NativeComponentAdditions.OP.equals(c.op())).count();
        require(added.size() == expectedAdditions);
        if (ADD_QUERY.equals(filter.op())) {
            var queries = added.stream().filter(c -> "VQuery".equals(c.type())).toList();
            require(queries.size() == 1 && id.equals(queries.getFirst().id()));
        }
        // Only automatic, same-dataset bindings may include the charts created alongside this query.
        var extra = Boolean.TRUE.equals(filter.values().get(NativeChartBindings.INCLUDE_NEW))
                ? addedChartTargets(previous.changes(), added, suggestions) : Map.<String, List<String>>of();
        var rows = verifiedRows(filter, extra, selection);
        var choices = new ArrayList<FilterChoice>();
        for (var choice : previous.filterChoices()) {
            var targets = new LinkedHashSet<>(choice.targetIds());
            targets.addAll(extra.getOrDefault(choice.datasetId(), List.of()));
            choices.add(new FilterChoice(choice.label(), choice.datasetId(), choice.fieldId(), List.copyOf(targets)));
        }
        var template = new NativeChange(ADD_QUERY, "componentData", null, Map.of(CONDITIONS, rows), null, null);
        var picked = suggestions.selected(plan(previous.name(), template, choices), selection);
        var patch = new NativeChange("set", "componentData", id, picked.changes().getFirst().values(), null, null);
        return plan(previous.name(), patch, picked.filterChoices());
    }

    private record ChartSource(String type, String dataset) { }

    private static Map<String, List<String>> addedChartTargets(List<NativeChange> changes, List<Component> added,
                                                              NativeFilterSuggestions suggestions) {
        var expected = new ArrayList<ChartSource>();
        for (var change : changes) {
            var values = change.values();
            if (NativeComponentAdditions.OP.equals(change.op()) && "UserView".equals(values.get("/component"))
                    && values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> binding) {
                expected.add(new ChartSource((String) values.get("/innerType"), (String) binding.get("datasetId")));
            }
        }
        var targets = new HashMap<String, List<String>>();
        for (var component : added) {
            if (!suggestions.eligible(component)) continue;
            require(expected.remove(new ChartSource(component.type(), component.datasetId())));
            targets.computeIfAbsent(component.datasetId(), ignored -> new ArrayList<>()).add(component.id());
        }
        require(expected.isEmpty());
        return targets;
    }

    private static List<Map<String, Object>> verifiedRows(NativeChange filter, Map<String, List<String>> addedTargets,
                                                          FilterSelection selection) {
        if (!(filter.values().get(CONDITIONS) instanceof List<?> original)) throw AiErrors.error("scope_changed");
        var rows = new ArrayList<Map<String, Object>>();
        for (var row : original) {
            if (!(row instanceof Map<?, ?> r) || !(r.get("targets") instanceof Map<?, ?> bindings))
                throw AiErrors.error("scope_changed");
            Map<Object, Object> withAdded = new LinkedHashMap<>(bindings);
            for (var chart : addedTargets.getOrDefault(r.get("datasetId"), List.of())) withAdded.put(chart, r.get("fieldId"));
            rows.add(Map.of("name", r.get("name"), "displayType", r.get("displayType"), "datasetId", r.get("datasetId"),
                    "fieldId", r.get("fieldId"), "targets", withAdded));
        }
        require(rows.equals(selection.conditions()));
        return rows;
    }

    private static Plan plan(String name, NativeChange change, List<FilterChoice> choices) {
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(),
                null, null, List.of(change), null, choices);
    }

    static void validate(Plan patch, Open open, List<String> unavailable, List<Dataset> datasets) {
        var change = patch.changes().getFirst();
        require(open.filterChoice().componentId().equals(change.id()) && change.values().keySet().equals(Set.of(CONDITIONS)));
        var targets = open.components().stream().filter(c -> c.datasetId() != null && !unavailable.contains(c.id()))
                .collect(Collectors.toMap(Component::id, Component::datasetId));
        var bindings = new NativeChange(ADD_QUERY, "componentData", null, change.values(), null, null);
        new NativeChartBindings(datasets).validate(List.of(bindings), targets, Map.of(), Map.of(), Map.of());
    }

    private static void require(boolean ok) {
        if (!ok) throw AiErrors.error("scope_changed");
    }
}
