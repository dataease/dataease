package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;

/** Verify literal data-source requirements supplied by the model against the visible catalog and the actual proposal. */
record VisualizationSourceRequirements(List<Map<String, Set<String>>> requirements, String question,
                                       Map<String, VisualizationSourceRequirements> byChart) {

    VisualizationSourceRequirements(List<Map<String, Set<String>>> requirements, String question) {
        this(requirements, question, Map.of());
    }

    // Some providers repeat the named source inside each chart. Keep that stronger
    // scope: a different chart using the named field cannot satisfy this one.
    static VisualizationSourceRequirements extract(ObjectNode answer, List<Dataset> datasets, boolean creating) {
        var page = read(answer.remove("sourceRequirements"), datasets);
        if (!creating || page.question() != null || !answer.path("charts").isArray()) return page;
        var charts = new LinkedHashMap<String, VisualizationSourceRequirements>();
        int count = page.requirements().size();
        for (var node : answer.path("charts")) {
            if (!(node instanceof ObjectNode chart) || !chart.has("sourceRequirements")) continue;
            String key = chart.path("key").textValue();
            if (key == null || key.isBlank() || charts.containsKey(key)) throw invalid();
            var local = read(chart.remove("sourceRequirements"), datasets);
            if (local.question() != null) return local;
            count += local.requirements().size();
            if (count > 32) throw new InvalidAnswer("数据来源要求合计最多 32 条，共用的要求仅在页面顶层写一次。");
            if (!local.requirements().isEmpty()) charts.put(key, local);
        }
        return charts.isEmpty() ? page : new VisualizationSourceRequirements(page.requirements(), null, Map.copyOf(charts));
    }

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
        return new InvalidAnswer("在页面顶层用 sourceRequirements 数组列出点名的数据来源。每项包含准确的 datasetName 或非空的 fieldNames 数组。");
    }

    private static VisualizationSourceRequirements missing(String kind, String label) {
        return new VisualizationSourceRequirements(List.of(), Translator.get("i18n_ai_visualization_missing_" + kind, label));
    }

    private record Binding(String source, Set<String> fields) { }

    Plan verify(Plan plan) {
        return verify(plan, false);
    }

    Plan verify(Plan plan, boolean wholePage) {
        if (requirements.isEmpty() && byChart.isEmpty() || !plan.questions().isEmpty() || plan.contextReads() != null
                || plan.charts().stream().anyMatch(chart -> !chart.questions().isEmpty())) return plan;
        var bindings = new ArrayList<Binding>();
        var remaining = new HashMap<>(byChart);
        for (var chart : plan.charts()) {
            var fields = new HashSet<String>();
            var binding = new Binding(chart.datasetId(), fields);
            bindings.add(binding);
            chart.dimensions().forEach(d -> fields.add(d.fieldId()));
            chart.metrics().forEach(m -> fields.add(m.fieldId()));
            chart.filters().forEach(f -> fields.add(f.fieldId()));
            var local = remaining.remove(chart.key());
            if (local != null) local.checkBindings(List.of(binding));
        }
        if (!remaining.isEmpty()) throw new InvalidAnswer("逐图指定的来源须对应实际图表的 key，不能删去指定的图表。");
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
        checkBindings(bindings);
        return plan;
    }

    private void checkBindings(List<Binding> bindings) {
        for (var requirement : requirements) {
            boolean used = bindings.stream().anyMatch(b -> requirement.containsKey(b.source())
                    && b.fields().containsAll(requirement.get(b.source())));
            if (!used) throw new InvalidAnswer("请用授权目录别名绑定点名的数据集和字段。逐图给出的来源须由该图自身满足，确实缺少信息再询问。");
        }
    }
}
