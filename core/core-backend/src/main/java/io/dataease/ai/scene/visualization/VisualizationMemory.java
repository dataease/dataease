package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/**
 * Scoped to one authorized receipt and one live draft. The model sees remapped field aliases
 * and filter operators. Literal bindings and the aggregate report never enter its memory string.
 */
record VisualizationMemory(Map<String, Binding> bindings, CreationAnalysis report) {
    static final VisualizationMemory EMPTY = new VisualizationMemory(Map.of(), null);

    record Binding(List<Filter> filters, Map<String, String> fields, List<List<String>> metrics,
                   List<List<String>> timeAxes) { }

    static VisualizationMemory from(Open open, VisualizationCatalog.Snapshot current, Map<String, String> aliases,
                                    VisualizationCatalog.Snapshot source, AiVisualizationScene.CompletedTurn turn,
                                    boolean pending) {
        var page = turn.answer();
        if (!Set.of("add", "create").contains(open.action()) || !CreationLayoutAgent.eligible(page)
                || open.chartChoice() != null || open.filterChoice() != null || open.nativeEdit() != null) return EMPTY;
        var reference = turn.reference();
        var targets = items(reference.targetIds(), 128);
        if (!pending && (!turn.applied() || !"applied".equals(reference.state())
                || !Boolean.TRUE.equals(reference.currentSnapshot()) || targets.isEmpty())) return EMPTY;
        var selected = items(open.datasetIds(), 128);
        var result = new LinkedHashMap<String, Binding>();
        for (var item : aliases.entrySet()) {
            String token = item.getKey(), id = item.getValue();
            if (token.contains("F") || !selected.isEmpty() && !selected.contains(id)) continue;
            var charts = page.charts().stream().filter(c -> c.datasetId().equals(id)).toList();
            if (charts.isEmpty() || charts.size() > 64) continue;
            String version = source.revisions().stream().filter(v -> v.startsWith(id + "/")).findFirst().orElse(null);
            if (version == null || !current.revisions().contains(version)) continue;
            var dataset = source.datasets().stream().filter(ds -> ds.id().equals(id)).findFirst().orElse(null);
            if (dataset == null || !current.datasets().contains(dataset)) continue;
            var fields = new HashMap<String, String>();
            aliases.forEach((key, field) -> {
                if (key.startsWith(token + "F")) fields.put(field, key);
            });
            var common = charts.getFirst().filters();
            // An ambiguous page cannot define a default for the next analysis.
            if (common == null || common.size() > 8 || !common.stream().allMatch(f -> fields.containsKey(f.fieldId()))
                    || charts.stream().anyMatch(c -> !common.equals(c.filters()))
                    || items(page.queries(), 32).stream().anyMatch(q -> id.equals(q.datasetId()) && !q.defaults().isEmpty()))
                continue;
            if (!pending && items(open.components(), 128).stream().noneMatch(c -> targets.contains(c.id())
                    && id.equals(c.datasetId()) && Boolean.TRUE.equals(c.hasFixedFilters()) == !common.isEmpty()
                    && charts.stream().anyMatch(chart -> compatible(c, chart)))) continue;
            var metrics = charts.stream().flatMap(c -> c.metrics().stream()).filter(m -> fields.containsKey(m.fieldId()))
                    .map(m -> List.of(fields.get(m.fieldId()), m.aggregation())).distinct().limit(8).toList();
            var axes = charts.stream().flatMap(c -> c.dimensions().stream())
                    .filter(d -> d.dateStyle() != null && fields.containsKey(d.fieldId()))
                    .map(d -> List.of(fields.get(d.fieldId()), d.dateStyle())).distinct().limit(4).toList();
            if (!metrics.isEmpty()) result.put(token, new Binding(List.copyOf(common), Map.copyOf(fields), metrics, axes));
        }
        var snapshot = pending && current.equals(source) && page.charts().stream()
                .allMatch(c -> result.keySet().stream().anyMatch(key -> c.datasetId().equals(aliases.get(key)))) ? turn.report() : null;
        return result.isEmpty() ? EMPTY : new VisualizationMemory(Map.copyOf(result), snapshot);
    }

    static boolean sameScope(Plan a, Plan b) {
        if (a.charts().size() != b.charts().size() || a.queries().size() != b.queries().size()) return false;
        for (var c : a.charts()) {
            if (b.charts().stream().noneMatch(n -> c.key().equals(n.key()) && c.datasetId().equals(n.datasetId())
                    && c.metrics().equals(n.metrics()) && c.dimensions().equals(n.dimensions())
                    && c.filters().equals(n.filters()) && Objects.equals(c.limit(), n.limit()))) return false;
        }
        for (var q : a.queries()) {
            if (b.queries().stream().noneMatch(n -> q.key().equals(n.key()) && q.datasetId().equals(n.datasetId())
                    && q.fieldId().equals(n.fieldId()) && q.targets().equals(n.targets())
                    && q.defaults().equals(n.defaults()))) return false;
        }
        return true;
    }

    private static boolean compatible(Component component, Chart chart) {
        var fields = items(component.fieldIds(), 128);
        return chart.metrics().stream().allMatch(metric -> fields.contains(metric.fieldId()))
                && chart.dimensions().stream().allMatch(dim -> fields.contains(dim.fieldId()));
    }

    Map<String, Object> hints() {
        var data = new TreeMap<String, Object>();
        bindings.forEach((alias, scope) -> data.put(alias, Map.of(
                "metrics", scope.metrics(), "time", scope.timeAxes(),
                "filters", scope.filters().stream().map(f -> List.of(scope.fields().get(f.fieldId()), f.operator())).toList())));
        return data;
    }

    List<Filter> inherited(String token) {
        var scope = bindings.get(token);
        return scope == null ? List.of() : scope.filters();
    }

    void expand(ObjectNode page) {
        var requested = page.remove("inheritScope");
        if (requested == null) return;
        if (!requested.isArray() || requested.size() > bindings.size() || !page.path("charts").isArray()) throw invalid();
        var used = new HashSet<String>();
        for (var item : requested) {
            var token = item.textValue();
            if (token == null || !used.add(token) || inherited(token).isEmpty()) throw invalid();
            var binding = bindings.get(token);
            var keys = binding.filters().stream().map(f -> binding.fields().get(f.fieldId())).toList();
            boolean matched = false;
            for (var row : page.path("charts")) {
                if (!(row instanceof ObjectNode chart) || !token.equals(chart.path("datasetId").textValue())) continue;
                matched = true;
                var local = chart.path("filters");
                if (!local.isMissingNode() && !local.isArray()) throw invalid();
                var filters = chart.putArray("filters");
                for (var filter : binding.filters()) {
                    var next = filters.addObject().put("fieldId", binding.fields().get(filter.fieldId()))
                            .put("operator", filter.operator());
                    var values = next.putArray("values");
                    filter.values().forEach(values::add);
                }
                for (var filter : local) {
                    if (keys.contains(filter.path("fieldId").asText(""))) {
                        boolean identical = false;
                        for (var inherited : filters) if (inherited.equals(filter)) identical = true;
                        if (!identical) throw invalid();
                    } else filters.add(filter);
                }
            }
            if (!matched) throw invalid();
        }
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("只在当前来源有可沿用的共同条件且作者要延续口径时填写 inheritScope。改动或清空条件时省略，直接写新范围。");
    }
}
