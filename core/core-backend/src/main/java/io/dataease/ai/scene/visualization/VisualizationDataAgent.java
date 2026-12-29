package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** A read-only audit of the actual, permission-checked bindings. No model IDs are accepted on handback. */
final class VisualizationDataAgent {
    private static final String PREPARATION = AiPromptResources.read("visualization-data-preparation.md");
    static final String REVIEW = AiPromptResources.read("visualization-source-review.md");

    private VisualizationDataAgent() { }

    /** Order the authorized projection only. Audit snapshots and their revisions
     * retain catalog order, while the model sees the same ordinals as the picker. */
    static List<Dataset> modelOrder(List<Dataset> available, List<String> selected) {
        if (selected.isEmpty() || available.size() < 2) return available;
        var positions = new HashMap<String, Integer>();
        for (int i = 0; i < selected.size(); i++) positions.putIfAbsent(selected.get(i), i);
        return available.stream().sorted(Comparator.comparingInt(ds ->
                positions.getOrDefault(ds.id(), selected.size()))).toList();
    }

    static String instruction(Open request) {
        if (!Set.of("create", "add").contains(request.action()) || request.filterChoice() != null
                || request.chartChoice() != null || request.nativeEdit() != null) return "";
        String specialist = request.route() == null ? null : request.route().specialist();
        String focus = "derive".equals(specialist) ? "本轮先核实能否直接绑定已有指标，再决定是否需要准备。"
                : "data".equals(specialist) ? "本轮重点逐图匹配并区分数据来源、时间及指标口径。" : "";
        return "\n" + PREPARATION + focus;
    }

    static Plan preparation(ObjectNode response, String name, Open request, Map<String,String> aliases, List<Dataset> datasets) {
        var task = response.get("dataPreparation");
        if (instruction(request).isEmpty() || response.size() != 1 || !task.isObject())
            throw new InvalidAnswer("Return only one standalone dataPreparation task.");
        String kind = task.path("kind").asText("");
        String purpose = text(task.path("purpose"), 1000);
        String dataset = null;
        if ("calculation".equals(kind) && task.size() == 3) {
            String alias = text(task.path("datasetId"), 32);
            String id = aliases.get(alias);
            if (id == null || !alias.matches("D[1-9][0-9]*")
                    || datasets.stream().noneMatch(ds -> id.equals(ds.id()) && !ds.fields().isEmpty()))
                throw new InvalidAnswer("Use an authorized dataset alias for calculation.");
            dataset = id;
        } else if (!"sql".equals(kind) || task.size() != 2) {
            throw new InvalidAnswer("Use kind calculation with datasetId or sql without datasetId.");
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(purpose), List.of(), null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                new DataPreparation(kind, dataset, purpose));
    }

    static List<Map<String,Object>> bindings(Open request, Plan plan, List<Dataset> datasets, CreationFindings findings) {
        if (instruction(request).isEmpty() || plan == null || !plan.questions().isEmpty() || plan.contextReads() != null)
            return List.of();
        var sources = new HashMap<String,Dataset>();
        for (var dataset : datasets) sources.put(dataset.id(), dataset);
        var result = new ArrayList<Map<String,Object>>();
        var used = new HashSet<String>();
        var selection = items(request.datasetIds(), 128).stream().distinct().toList();
        for (var chart : items(plan.charts(), 64)) {
            if (chart.questions() != null && !chart.questions().isEmpty()) return List.of();
            var binding = new LinkedHashMap<String,Object>();
            int index = 0;
            for (var dimension : chart.dimensions())
                binding.put("dimension" + ++index, Map.of("fieldId", dimension.fieldId(), "dateStyle", Objects.toString(dimension.dateStyle(), "")));
            index = 0;
            for (var metric : chart.metrics())
                binding.put("metric" + ++index, Map.of("fieldId", metric.fieldId(), "aggregation", Objects.toString(metric.aggregation(), ""),
                        "unit", Objects.toString(metric.unit(), "")));
            if (findings != null && findings.singleRowPerGroup(plan, chart)) binding.put("singleRowPerGroup", true);
            add(result, used, selection, sources.get(chart.datasetId()), chart.title(), binding);
        }
        for (var change : items(plan.changes(), 384)) {
            if (!NativeComponentAdditions.OP.equals(change.op()) || change.values() == null
                    || !(change.values().get(NativeComponentAdditions.BINDINGS) instanceof Map<?,?> binding)) continue;
            var selected = new LinkedHashMap<String,Object>();
            for (var key : List.of("axes","dimensions","metrics"))
                if (binding.containsKey(key)) selected.put(key, binding.get(key));
            add(result, used, selection, sources.get(binding.get("datasetId")), change.values().get("/name"), selected);
        }
        if (used.size() < 2 && (request.route() == null || !"data".equals(request.route().specialist()))
                && (plan.design() == null || plan.design().report() == null)) return List.of();
        return result;
    }

    private static void add(List<Map<String,Object>> result, Set<String> used, List<String> selection,
                            Dataset ds, Object name, Map<?,?> binding) {
        if (ds == null) throw new InvalidAnswer("Unknown dataset.");
        used.add(ds.id());
        var fields = new HashMap<String,Field>();
        for (var field : ds.fields()) fields.put(field.id(), field);
        var row = new LinkedHashMap<String, Object>();
        row.put("ref", "b" + (result.size() + 1));
        row.put("title", Objects.toString(name, ""));
        row.put("dataset", ds.name());
        int index = selection.indexOf(ds.id());
        if (selection.size() > 1 && index >= 0) row.put("selectionIndex", index + 1);
        row.put("fields", describe(fields, binding));
        result.add(row);
    }

    private static Object describe(Map<String,Field> fields, Object value) {
        if (value instanceof Map<?,?> map) {
            var clean = new LinkedHashMap<String,Object>();
            map.forEach((key,item) -> clean.put(key.toString(), describe(fields, item)));
            return clean;
        }
        if (value instanceof List<?> list) return list.stream().map(item -> describe(fields, item)).toList();
        if (value instanceof String id && fields.containsKey(id)) {
            var field = fields.get(id);
            return Map.of("name",field.name(), "confirmedMeaning",Objects.toString(field.semantic(), ""), "aggregated",field.agg());
        }
        return value;
    }

    static Plan merge(Plan plan, ObjectNode response, int count) {
        if (response.size() != 1) throw new InvalidAnswer("Return reviews or a question.");
        if (response.has("question"))
            return new Plan(plan.name(), "keep", "keep", List.of(), List.of(), List.of(text(response.path("question"), 500)), List.of(), null);
        var reviews = response.path("reviews");
        if (!reviews.isArray() || reviews.size() != count) throw new InvalidAnswer("Review every binding.");
        var evidence = new HashMap<String,String>();
        for (var item : reviews) {
            if (!item.isObject() || item.size() != 2) throw new InvalidAnswer("Return ref and basis only.");
            evidence.put(text(item.path("ref"), 16), text(item.path("basis"), 400));
        }
        var charts = new ArrayList<Chart>();
        var advice = new ArrayList<>(plan.advice());
        for (int i = 0; i < count; i++) {
            var basis = evidence.get("b" + (i + 1));
            if (basis == null) throw new InvalidAnswer("Missing binding reference.");
            if (i >= plan.charts().size()) {
                advice.add(basis);
                continue;
            }
            var c = plan.charts().get(i);
            charts.add(new Chart(c.key(), c.title(), c.type(), c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), basis, c.questions(), c.slot(), c.limit()));
        }
        return new Plan(plan.name(), plan.layout(), plan.theme(), List.copyOf(charts), plan.queries(), plan.questions(),
                List.copyOf(advice), plan.fontSize(), plan.placements(), plan.changes(), plan.contextReads(), plan.filterChoices(),
                plan.deletionMovableIds(), plan.route(), plan.readingSuggestions(), plan.checkFocus(), plan.layoutSuggestions(),
                plan.verifiedGridCandidateIds(), plan.verifiedLayoutComponentIds(), plan.stylePeerGroups(), plan.dataPreparation(),
                plan.visualRepairs(), plan.imageFindings(), plan.design(), plan.illustration());
    }

    private static String text(JsonNode value, int limit) {
        if (!value.isTextual() || value.asText().isBlank() || value.asText().length() > limit)
            throw new InvalidAnswer("Expected a non-empty short text.");
        return value.asText().strip();
    }
}
