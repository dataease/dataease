package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;

/** Verify literal data-source requirements supplied by the model against the visible catalog and the actual proposal. */
record VisualizationSourceRequirements(List<Map<String, Set<String>>> requirements, String question) {

    static VisualizationSourceRequirements read(JsonNode node, List<Dataset> datasets) {
        if (node == null) return new VisualizationSourceRequirements(List.of(), null);
        if (!node.isArray() || node.size() > 32) throw invalid();
        var requirements = new ArrayList<Map<String, Set<String>>>();
        for (var entry : node) {
            if (!entry.isObject() || entry.isEmpty() || entry.size() > 2) throw invalid();
            var keys = new HashSet<String>();
            entry.fieldNames().forEachRemaining(keys::add);
            if (!Set.of("datasetName", "fieldNames").containsAll(keys)) throw invalid();
            String source = entry.has("datasetName") ? label(entry.get("datasetName")) : null;
            var names = new ArrayList<String>();
            if (entry.has("fieldNames")) {
                var fields = entry.get("fieldNames");
                // A named dataset alone is a complete requirement. Some models also emit [] for its optional fields.
                if (!fields.isArray() || source == null && fields.isEmpty() || fields.size() > 64) throw invalid();
                for (var field : fields) {
                    String name = label(field);
                    if (names.stream().anyMatch(name::equalsIgnoreCase)) throw invalid();
                    names.add(name);
                }
            }
            var candidates = datasets.stream().filter(ds -> source == null || source.equalsIgnoreCase(ds.name())).toList();
            if (source != null && candidates.isEmpty()) return missing("dataset", source);
            var allowed = new LinkedHashMap<String, Set<String>>();
            for (var ds : candidates) {
                var ids = new LinkedHashSet<String>();
                for (String name : names) {
                    var matches = ds.fields().stream().filter(f -> name.equalsIgnoreCase(f.name())).toList();
                    if (matches.size() != 1) break;
                    ids.add(matches.getFirst().id());
                }
                if (ids.size() == names.size()) allowed.put(ds.id(), ids);
            }
            if (allowed.isEmpty()) {
                String absent = names.stream().filter(name -> candidates.stream().flatMap(ds -> ds.fields().stream())
                        .noneMatch(f -> name.equalsIgnoreCase(f.name()))).findFirst().orElse(null);
                if (absent != null) return missing("field", absent);
                return new VisualizationSourceRequirements(List.of(), Translator.get("i18n_ai_visualization_source_ambiguous", String.join(" / ", names)));
            }
            requirements.add(allowed);
        }
        return new VisualizationSourceRequirements(requirements, null);
    }

    private static String label(JsonNode value) {
        if (!value.isTextual() || value.textValue().isBlank() || value.textValue().length() > 128) throw invalid();
        return value.textValue().strip();
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("sourceRequirements must contain exact datasetName and/or a nonempty fieldNames array.");
    }

    private static VisualizationSourceRequirements missing(String kind, String label) {
        return new VisualizationSourceRequirements(List.of(), Translator.get("i18n_ai_visualization_missing_" + kind, label));
    }

    private record Binding(String source, Set<String> fields) { }

    Plan verify(Plan plan) {
        return verify(plan, false);
    }

    Plan verify(Plan plan, boolean wholePage) {
        if (requirements.isEmpty() || !plan.questions().isEmpty() || plan.contextReads() != null
                || plan.charts().stream().anyMatch(chart -> !chart.questions().isEmpty())) return plan;
        var bindings = new ArrayList<Binding>();
        for (var chart : plan.charts()) {
            var fields = new HashSet<String>();
            bindings.add(new Binding(chart.datasetId(), fields));
            chart.dimensions().forEach(d -> fields.add(d.fieldId()));
            chart.metrics().forEach(m -> fields.add(m.fieldId()));
            chart.filters().forEach(f -> fields.add(f.fieldId()));
        }
        for (var query : plan.queries()) {
            bindings.add(new Binding(query.datasetId(), Set.of(query.fieldId())));
        }
        for (var change : Objects.requireNonNullElse(plan.changes(), List.<NativeChange>of())) {
            var values = change.values();
            if (values == null) continue;
            if (NativeComponentAdditions.OP.equals(change.op())
                    && values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> data
                    && data.get("datasetId") instanceof String source) {
                var fields = new HashSet<String>();
                bindings.add(new Binding(source, fields));
                if (data.get("axes") instanceof Map<?, ?> axes) {
                    for (var axis : axes.values()) {
                        if (axis instanceof List<?> ids) for (var id : ids) if (id instanceof String field) fields.add(field);
                    }
                }
                if (data.get("filters") instanceof List<?> filters) {
                    for (var filter : filters) if (filter instanceof Map<?, ?> f && f.get("fieldId") instanceof String field) fields.add(field);
                }
            } else if (NativeChartBindings.ADD_QUERY.equals(change.op())
                    && values.get(NativeChartBindings.CONDITIONS) instanceof List<?> rows) {
                var query = new HashMap<String, Set<String>>();
                for (var row : rows) {
                    if (row instanceof Map<?, ?> q && q.get("datasetId") instanceof String source && q.get("fieldId") instanceof String field) {
                        query.computeIfAbsent(source, ignored -> new HashSet<>()).add(field);
                    }
                }
                query.forEach((source, fields) -> bindings.add(new Binding(source, fields)));
            }
        }
        if (wholePage) {
            var pageFields = new HashMap<String, Set<String>>();
            for (var binding : bindings) {
                pageFields.computeIfAbsent(binding.source(), source -> new HashSet<>()).addAll(binding.fields());
            }
            bindings.clear();
            pageFields.forEach((source, fields) -> bindings.add(new Binding(source, fields)));
        }
        for (var requirement : requirements) {
            boolean used = bindings.stream().anyMatch(b -> requirement.containsKey(b.source())
                    && b.fields().containsAll(requirement.get(b.source())));
            if (!used) throw new InvalidAnswer("Bind the explicitly named dataset and fields using their authorized catalog aliases, or ask for clarification.");
        }
        return plan;
    }
}
