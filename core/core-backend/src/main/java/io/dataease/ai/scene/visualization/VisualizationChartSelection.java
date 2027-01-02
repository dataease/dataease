package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;
import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** Accept only user-picked chart type and source bindings. All other edits come from the delivered receipt. */
final class VisualizationChartSelection {
    private static final ObjectMapper JSON = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private static final Map<String, String> STANDARD = Map.of("bar","bar", "bar-group","bar", "line","line", "pie","pie", "funnel","funnel",
            "table-normal","table", "table-info","detail", "indicator","indicator", "chart-mix-group","dual", "chart-mix-dual-line","dual");

    private VisualizationChartSelection() { }

    static Plan adjust(Open open, Plan original, Plan typeReference, NativeComponentAdditions additions, List<Dataset> catalog) {
        var choice = open.chartChoice();
        check(original != null && original.route() == null && original.contextReads() == null && original.placements() == null
                && items(original.questions(),32).isEmpty() && items(original.queries(),32).isEmpty());
        var validator = new VisualizationPlanValidator(catalog, open);
        String standard = STANDARD.get(choice.type());
        var legacy = items(original.charts(), 64);
        if (typeReference != null) {
            check(standard == null && choice.type().equals(nativeType(typeReference)));
        }
        if (legacy.size() == 1 && original.changes() == null) {
            var chart = legacy.getFirst();
            check("add".equals(open.action()) && items(chart.questions(), 12).isEmpty() && standard != null);
            boolean same = choice.datasetId().equals(chart.datasetId());
            Integer limit = same && !"indicator".equals(standard) ? chart.limit() : null;
            var next = new Chart(chart.key(), chart.title(), standard, choice.datasetId(), choice.dimensions(),
                    metricFormats(choice.metrics(), same ? chart.metrics() : List.of()),
                    same ? chart.filters() : List.of(), null, List.of(), null, limit);
            Plan checked = validator.validate(new Plan(original.name(), original.layout(), original.theme(), List.of(next),
                    List.of(), List.of(), List.of(), null), true);
            check(original.fontSize() == null || original.fontSize() >= 10 && original.fontSize() <= 72);
            return new Plan(checked.name(), checked.layout(), checked.theme(), checked.charts(), List.of(),
                    List.of(), List.of(), original.fontSize()).withDesign(original.design());
        }
        check(legacy.isEmpty() && original.fontSize() == null && original.changes() != null && original.changes().size() == 1);
        var op = original.changes().getFirst();
        var values = op.values();
        check(NativeComponentAdditions.OP.equals(op.op()) && values != null && "UserView".equals(values.get("/component"))
                && values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> && additions.dataChart(choice.type()));
        var prior = (Map<?, ?>) values.get(NativeComponentAdditions.BINDINGS);
        String oldType = (String) values.get("/innerType");
        check(standard != null || choice.type().equals(oldType) || typeReference != null);
        var binding = bind(choice, oldType, prior, Objects.toString(values.get("/name"), original.name()), validator);
        var next = new LinkedHashMap<>(values);
        next.put("/innerType", binding.type());
        next.put(NativeComponentAdditions.BINDINGS, binding.values());
        // The previous proposal and the picker both use native IDs. Revalidate
        // the complete receipt, including opaque filter sources and materials.
        var change = new NativeChange(op.op(), op.scope(), op.id(), next, op.relativeTo(), op.place());
        additions.validateReceipt(change);
        return new Plan(original.name(), original.layout(), original.theme(), List.of(), List.of(), List.of(),
                List.of(), null, null, List.of(change), null);
    }

    record Binding(String type, Map<String, Object> values) { }

    /** Resolve author-picked fields to the actual axes of the selected native chart. */
    static Binding bind(ChartSelection choice, String oldType, Map<?, ?> prior, String title,
                        VisualizationPlanValidator validator) {
        String standard = STANDARD.get(choice.type());
        boolean sameSource = choice.datasetId().equals(prior.get("datasetId"));
        List<Metric> previousMetrics = sameSource && prior.get("metrics") instanceof List<?> options
                ? options.stream().map(row -> JSON.convertValue(row, Metric.class)).toList() : List.of();
        var spec = new Chart("selectedChart", title,
                standard == null ? choice.type() : standard, choice.datasetId(), choice.dimensions(), metricFormats(choice.metrics(), previousMetrics),
                List.of(), null, List.of());
        // The legacy shape rules are also exact for these six native chart families.
        spec = standard == null ? validator.nativeFields(spec) : validator.checkedChart(spec);
        var axes = new LinkedHashMap<String, Object>();
        var oldAxes = prior.get("axes") instanceof Map<?, ?> map ? map : Map.of();
        var retained = new HashSet<String>();
        for (var axis : oldAxes.entrySet()) {
            String key = (String) axis.getKey();
            if (editableAxis(key, oldType)) continue;
            if (axis.getValue() instanceof List<?> ids && !ids.isEmpty()) {
                if (!sameSource) {
                    // A new dataset cannot retain source-specific extra fields. Arbitrary custom charts
                    // may require those slots; switch to a simple type with known requirements first.
                    check(standard != null);
                    continue;
                }
                axes.put(key, ids);
                ids.forEach(id -> retained.add((String) id));
            }
        }
        List<String> dims = spec.dimensions().stream().map(Dimension::fieldId).toList();
        List<String> metrics = spec.metrics().stream().map(Metric::fieldId).toList();
        String actual = "bar".equals(standard) && dims.size() == 2 ? "bar-group" : choice.type();
        if ("bar-group".equals(actual)) check(dims.size() == 2);
        boolean grouped = dims.size() == 2 && Set.of("line", "bar-group", "chart-mix-group", "chart-mix-dual-line").contains(actual);
        boolean mixed = "dual".equals(standard);
        if (!dims.isEmpty()) axes.put("/xAxis", grouped ? dims.subList(0,1) : dims);
        if (grouped) axes.put("/xAxisExt", dims.subList(1,2));
        if (mixed && grouped) axes.put("/extBubble", dims.subList(1,2));
        if (!metrics.isEmpty()) axes.put("/yAxis", mixed ? metrics.subList(0,1) : metrics);
        if (mixed) axes.put("/yAxisExt", metrics.subList(1,2));
        var binding = new LinkedHashMap<String, Object>();
        binding.put("datasetId", choice.datasetId());
        binding.put("axes", axes);
        binding.put("dimensions", options(spec.dimensions(), prior.get("dimensions"), retained));
        binding.put("metrics", options(spec.metrics(), prior.get("metrics"), retained));
        if (sameSource && prior.containsKey("filters")) binding.put("filters", prior.get("filters"));
        if (sameSource && prior.containsKey("filterSource")) binding.put("filterSource", prior.get("filterSource"));
        if (sameSource && actual.equals(oldType) && prior.containsKey("range")
                && Objects.equals(axes.get("/yAxis"), oldAxes.get("/yAxis")))
            binding.put("range", prior.get("range"));
        if ("multi-scatter".equals(actual) && actual.equals(oldType) && prior.containsKey("pointMode"))
            binding.put("pointMode", prior.get("pointMode"));
        if (sameSource && prior.containsKey("limit") && !"indicator".equals(actual)
                && (!"metric-board".equals(actual) || !dims.isEmpty())) binding.put("limit", prior.get("limit"));
        return new Binding(actual, binding);
    }

    static boolean standardType(String type) { return STANDARD.containsKey(type); }

    static boolean requiresTypeReference(String type, Plan current) {
        if (STANDARD.containsKey(type) || current.changes() == null || current.changes().size() != 1) return false;
        var change = current.changes().getFirst();
        return NativeComponentAdditions.OP.equals(change.op()) && change.values() != null
                && !type.equals(change.values().get("/innerType"));
    }

    /** The original receipt contributes only its native type, never its axes, options, or filters. */
    private static String nativeType(Plan reference) {
        check(reference.route() == null && reference.contextReads() == null && reference.placements() == null
                && reference.fontSize() == null && items(reference.questions(), 32).isEmpty()
                && items(reference.queries(), 32).isEmpty() && items(reference.charts(), 64).isEmpty()
                && reference.changes() != null && reference.changes().size() == 1);
        var change = reference.changes().getFirst();
        var values = change.values();
        check(NativeComponentAdditions.OP.equals(change.op()) && "componentData".equals(change.scope())
                && values != null && "UserView".equals(values.get("/component"))
                && values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?>);
        return Objects.toString(values.get("/innerType"), "");
    }

    /** The picker changes aggregation, not units. Only reuse a format supplied for this same source field and measure. */
    private static List<Metric> metricFormats(List<Metric> requested, List<Metric> previous) {
        var result = new ArrayList<Metric>();
        for (var metric : requested) {
            var prior = previous.stream().filter(m -> m.fieldId().equals(metric.fieldId())
                    && m.aggregation().equals(metric.aggregation())).findFirst().orElse(null);
            result.add(new Metric(metric.fieldId(), metric.aggregation(), prior == null ? null : prior.unit(),
                    prior == null ? null : prior.percentPoints(), prior == null ? null : prior.sort()));
        }
        return result;
    }

    private static boolean editableAxis(String path, String type) {
        if ("/xAxis".equals(path) || "/yAxis".equals(path)) return true;
        if ("/xAxisExt".equals(path)) return Set.of("line","bar-group","chart-mix-group","chart-mix-dual-line").contains(type);
        return Set.of("chart-mix-group","chart-mix-dual-line").contains(type)
                && ("/yAxisExt".equals(path) || "/extBubble".equals(path));
    }

    private static List<?> options(List<?> current, Object previous, Set<String> retained) {
        var rows = new ArrayList<Object>();
        var included = new HashSet<String>();
        for (var option : current) {
            Map<?, ?> mapped = JSON.convertValue(option, Map.class);
            included.add((String)mapped.get("fieldId"));
            rows.add(mapped);
        }
        if (previous instanceof List<?> options) {
            for (var option : options) {
                if (option instanceof Map<?, ?> obj && obj.get("fieldId") instanceof String id
                        && retained.contains(id) && included.add(id)) rows.add(obj);
            }
        }
        return rows;
    }
}
