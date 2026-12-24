package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;

/** Field semantics shared by a native creation operation and a chart-shaped add proposal. */
final class NativeChartSpec {
    private static final ObjectMapper JSON = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private static final Map<String,Set<String>> OPTIONS = Map.of(
            "dimensions", Set.of("fieldId","dateStyle"),
            "metrics", Set.of("fieldId","aggregation","unit","percentPoints"),
            "filters", Set.of("fieldId","operator","values"));
    private static final Set<String> SUMMARIES = Set.of("sum","avg","min","max","count","count_distinct","none");
    private static final Set<String> PERIODS = Set.of("y","y_Q","y_M","y_W","y_M_d","H_m_s","y_M_d_H","y_M_d_H_m","y_M_d_H_m_s");

    static Map<String,Object> sourceAxes(Component c, Dataset ds, Function<String,String> alias) {
        var result = new LinkedHashMap<String,Object>();
        if (c.axes() == null || c.axes().size() > 16) return result;
        var fields = new HashMap<String,Field>();
        ds.fields().forEach(f -> fields.put(f.id(), f));
        for (var axis : c.axes().entrySet()) {
            if (!NativeChartBindings.axisPaths().contains(axis.getKey()) || "/sortPriority".equals(axis.getKey())) continue;
            var slots = new ArrayList<Map<String,String>>();
            for (var slot : VisualizationPlanValidator.items(axis.getValue(), 64)) {
                var field = fields.get(slot.fieldId());
                if (field == null) continue;
                String id = alias.apply(field.id());
                if (id == null) continue;
                var summary = new LinkedHashMap<String,String>();
                summary.put("fieldId",id);
                summary.put("name",field.name());
                if (slot.aggregation() != null && SUMMARIES.contains(slot.aggregation())) summary.put("aggregation",slot.aggregation());
                if (field.deType() == 1 && slot.dateStyle() != null && PERIODS.contains(slot.dateStyle())) summary.put("dateStyle",slot.dateStyle());
                slots.add(summary);
            }
            if (!slots.isEmpty()) result.put(axis.getKey(),slots);
        }
        return result;
    }

    static NativeChange fromChart(Chart chart) {
        Map<String,Object> binding = new LinkedHashMap<>();
        binding.put("datasetId",chart.datasetId());
        binding.put("axes",Map.of("/xAxis",List.of(chart.dimensions().getFirst().fieldId()),
                "/yAxis",List.of(chart.metrics().getFirst().fieldId())));
        binding.put("dimensions",maps(chart.dimensions()));
        binding.put("metrics",maps(chart.metrics()));
        if (!chart.filters().isEmpty()) binding.put("filters",maps(chart.filters()));
        return new NativeChange(NativeComponentAdditions.OP,"componentData",null,
                Map.of("/component","UserView","/innerType",chart.type(),"/name",chart.title(),NativeComponentAdditions.BINDINGS,binding),null,null);
    }

    private static List<?> maps(List<?> values) {
        return JSON.convertValue(values,List.class);
    }

    /** Existing chart axes in the model context carry field objects. Normalize the same notation in a reply. */
    static String inlineAxisField(String axis, Map<?,?> row, Map<Object,Object> options) {
        if (!(row.get("fieldId") instanceof String id)) throw invalid();
        if (row.size() == 1) return id;
        String key = switch (axis) {
            case "/xAxis", "/xAxisExt" -> "dimensions";
            case "/yAxis", "/yAxisExt" -> "metrics";
            default -> throw invalid();
        };
        if (!(options.getOrDefault(key, List.of()) instanceof List<?> existing)) throw invalid();
        for (var entry : existing) {
            if (entry instanceof Map<?,?> prior && id.equals(prior.get("fieldId"))) {
                if (!prior.equals(row)) throw invalid();
                return id;
            }
        }
        var merged = new ArrayList<Object>(existing);
        merged.add(row);
        options.put(key, merged);
        return id;
    }

    static void options(Map<?,?> input, Map<String,Object> binding, Function<String,String> field, String type,
                        VisualizationPlanValidator validator, boolean modelResponse) {
        if (OPTIONS.keySet().stream().noneMatch(input::containsKey)) return;
        var axisIds = new HashSet<>();
        if (binding.get("axes") instanceof Map<?,?> axes)
            axes.values().forEach(ids -> axisIds.addAll((List<?>) ids));
        for (var setting : OPTIONS.entrySet()) {
            String key = setting.getKey();
            if (!input.containsKey(key)) continue;
            if (!(input.get(key) instanceof List<?> rows) || rows.size() > ("filters".equals(key) ? 32 : 16)) throw invalid();
            var converted = new ArrayList<Map<String,Object>>();
            var seen = new HashSet<String>();
            for (var row : rows) {
                if (!(row instanceof Map<?,?> entry) || !(entry.get("fieldId") instanceof String ref)) throw invalid();
                String id = field.apply(ref);
                if (id == null || !"filters".equals(key) && (!axisIds.contains(id) || !seen.add(id))) throw invalid();
                var keys = new HashSet<>(entry.keySet());
                // Source axis descriptions include a display name. A model may echo that label next
                // to its authorized field alias; the receipt stores the field identity alone.
                if (modelResponse && !"filters".equals(key) && keys.remove("name")) {
                    var authorized = validator.field((String)binding.get("datasetId"), id);
                    if (!(entry.get("name") instanceof String name) || !name.equals(authorized.name())) {
                        throw new InvalidAnswer("The display name does not match the authorized fieldId. Use only the field alias.");
                    }
                }
                if (!setting.getValue().containsAll(keys)) {
                    throw new InvalidAnswer("Use only " + new TreeSet<>(setting.getValue()) + " in /bindings." + key + " rows.");
                }
                var mapped = new LinkedHashMap<String,Object>();
                mapped.put("fieldId",id);
                for (String property : setting.getValue()) {
                    if ("fieldId".equals(property) || !entry.containsKey(property)) continue;
                    Object val = entry.get(property);
                    boolean valid = switch (property) {
                        case "percentPoints" -> val instanceof Boolean;
                        case "values" -> val instanceof List<?> values && values.size() <= 100 && values.stream().allMatch(String.class::isInstance);
                        default -> val instanceof String;
                    };
                    if (!valid) throw invalid();
                    mapped.put(property,val);
                }
                converted.add(mapped);
            }
            binding.put(key,converted);
        }
        if (validator == null) return; // Re-encoding a receipt already validated in its native field namespace.
        try {
            var checked = validator.nativeFields(new Chart("native","native",type,(String)binding.get("datasetId"),
                    rows(binding,"dimensions",Dimension.class), rows(binding,"metrics",Metric.class),
                    rows(binding,"filters",Filter.class), null,List.of()), modelResponse);
            if (binding.containsKey("dimensions")) binding.put("dimensions",maps(checked.dimensions()));
            if (binding.containsKey("metrics")) binding.put("metrics",maps(checked.metrics()));
            if (binding.containsKey("filters")) binding.put("filters",maps(checked.filters()));
        } catch (AiErrors.Failure | IllegalArgumentException invalidSpec) { throw invalid(); }
    }

    private static <T> List<T> rows(Map<String,Object> binding, String key, Class<T> type) {
        return JSON.convertValue(binding.getOrDefault(key,List.of()),JSON.getTypeFactory().constructCollectionType(List.class,type));
    }

    static InvalidAnswer invalid() {
        return new InvalidAnswer("Use addComponent with the selected native chart's explicit /bindings.axes. Keep dimension dateStyle, metric aggregation/unit/percentPoints and fixed filters in dimensions, metrics and filters. Use only authorized field aliases.");
    }
}
