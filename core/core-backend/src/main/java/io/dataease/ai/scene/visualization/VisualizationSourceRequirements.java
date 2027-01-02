package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;

/** Verify literal data-source requirements supplied by the model against the visible catalog and the actual proposal. */
record VisualizationSourceRequirements(List<Map<String, Set<String>>> requirements, String question,
                                       Map<String, VisualizationSourceRequirements> byChart) {

    VisualizationSourceRequirements(List<Map<String, Set<String>>> requirements, String question) {
        this(requirements, question, Map.of());
    }

    // A correction can remove an exploratory chart but repeat every column
    // of its catalog entry as mandatory. Reconcile only a complete page-level
    // echo from a uniquely selected source. Individual chart requirements,
    // named fields, dimensions, and every planned measure remain binding.
    static String trimCatalogEcho(String text, Open open, CreationFindings findings) {
        if (open.datasetIds() == null || open.datasetIds().isEmpty() || findings.observations().isEmpty()) return text;
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        var requirements = page.path("sourceRequirements");
        if (!requirements.isArray() || requirements.isEmpty() || requirements.size() > 32) return text;
        var bindings = new HashSet<>(page.findValuesAsText("fieldId"));
        boolean changed = false;
        for (var entry : requirements) {
            if (!(entry.path("fieldNames") instanceof ArrayNode names)
                    || names.size() < 3 || names.size() > 64) continue;
            String name = entry.path("datasetName").textValue();
            var candidates = findings.observations().stream()
                    .filter(o -> o.plan.dataset().name().equals(name)).toList();
            if (candidates.size() != 1 || !CreationFindings.verified(candidates.getFirst())) continue;
            var scope = candidates.getFirst().plan;
            var dataset = scope.dataset();
            if (!open.datasetIds().contains(dataset.id())) continue;
            var fields = dataset.fields().stream().filter(f -> !"-1".equals(f.id())).toList();
            var echoed = new HashSet<String>();
            names.forEach(n -> echoed.add(n.textValue()));
            if (echoed.size() != names.size() || fields.size() != names.size()
                    || fields.stream().map(Field::name).distinct().count() != fields.size()
                    || !fields.stream().allMatch(f -> echoed.contains(f.name()))) continue;
            for (var field : fields) {
                if (!"q".equals(field.groupType()) || mentioned(open, field.name())
                        || !scope.tokens().containsKey(field.id()) || bindings.contains(scope.tokens().get(field.id()))
                        || scope.requiredMetrics().contains(field.id())
                        || scope.metrics().stream().anyMatch(m -> m.fieldId().equals(field.id()))) continue;
                for (int i = 0; i < names.size(); i++) {
                    if (field.name().equals(names.path(i).textValue())) {
                        names.remove(i);
                        changed = true;
                        break;
                    }
                }
            }
        }
        return changed ? AiVisualizationScene.json(page) : text;
    }

    // Some providers repeat the named source inside each chart. Keep that stronger
    // scope: a different chart using the named field cannot satisfy this one.
    static VisualizationSourceRequirements extract(ObjectNode answer, List<Dataset> datasets, Open opening) {
        var initial = CreationBrief.initial(opening) ? opening : null;
        var page = read(answer.remove("sourceRequirements"), datasets, initial);
        if (!"create".equals(opening.action()) || page.question() != null || !answer.path("charts").isArray()) return page;
        var charts = new LinkedHashMap<String, VisualizationSourceRequirements>();
        int count = page.requirements().size();
        for (var node : answer.path("charts")) {
            if (!(node instanceof ObjectNode chart) || !chart.has("sourceRequirements")) continue;
            String key = chart.path("key").textValue();
            if (key == null || key.isBlank() || charts.containsKey(key)) throw invalid();
            var local = read(chart.remove("sourceRequirements"), datasets, initial);
            if (local.question() != null) return local;
            count += local.requirements().size();
            if (count > 32) throw new InvalidAnswer("数据来源要求合计最多 32 条，共用的要求仅在页面顶层写一次。");
            if (!local.requirements().isEmpty()) charts.put(key, local);
        }
        return charts.isEmpty() ? page : new VisualizationSourceRequirements(page.requirements(), null, Map.copyOf(charts));
    }

    private static VisualizationSourceRequirements read(JsonNode node, List<Dataset> datasets, Open initial) {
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
            if (source != null && candidates.isEmpty()) {
                if (initial == null || mentioned(initial, source)) return missing("dataset", source);
                // An abbreviated caption invented by the model is not an author requirement.
                // There must still be exactly one selected, authorized ID and every field
                // must match that same source below. Never search for a substitute dataset.
                if (datasets.size() != 1 || !List.of(datasets.getFirst().id()).equals(initial.datasetIds())
                        || names.isEmpty() || !datasets.getFirst().name().endsWith(source))
                    throw new InvalidAnswer("sourceRequirements.datasetName 并非作者点名的原文，且目录中无该全名。"
                            + "仅按作者实际点名的来源填写，保留已选来源的别名绑定。不要用简称或自拟标题拼出数据集名。");
                candidates = datasets;
            }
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
                var columns = candidates.stream().flatMap(ds -> ds.fields().stream()).toList();
                String absent = names.stream().filter(name -> columns.stream()
                        .noneMatch(f -> name.equalsIgnoreCase(f.name()))).findFirst().orElse(null);
                if (absent != null) {
                    if (initial != null && !mentioned(initial, absent))
                        throw new InvalidAnswer("sourceRequirements.fieldNames 中包含不在目录、也不是作者原话的名称。"
                                + "只保留作者点名的字段原文，标题、聚合结果和换算后的单位不能作为字段名。");
                    return missing("field", absent);
                }
                return new VisualizationSourceRequirements(List.of(), Translator.get("i18n_ai_visualization_source_ambiguous", String.join(" / ", names)));
            }
            requirements.add(allowed);
        }
        return new VisualizationSourceRequirements(requirements, null);
    }

    private static boolean mentioned(Open initial, String label) {
        return Objects.toString(initial.purpose(), "").toLowerCase(Locale.ROOT).contains(label.toLowerCase(Locale.ROOT));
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
