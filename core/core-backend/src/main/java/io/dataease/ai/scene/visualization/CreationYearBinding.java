package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AnnualSnapshot;

import java.util.*;

/**
 * Verify a fixed annual literal against the native dimension, not the wording
 * of the question. Do not change the requested year or widen a saved filter.
 */
record CreationYearBinding(String datasetId, List<Filter> scope, Filter filter, List<String> forms) {
    private static final List<String> SUFFIXES = List.of("年度", "年", "");

    static Map<String, CreationYearBinding> requested(Plan page, List<Dataset> datasets) {
        var requests = new LinkedHashMap<String, CreationYearBinding>();
        var years = new HashMap<String, Set<String>>();
        for (var dataset : datasets) {
            var columns = new HashSet<String>();
            for (var field : dataset.fields()) {
                if (field.deType() == 0 && CreationYear.yearColumn(field)) columns.add(field.id());
            }
            if (!columns.isEmpty()) years.put(dataset.id(), columns);
        }
        for (var chart : page.charts()) {
            var columns = years.get(chart.datasetId());
            if (columns == null || chart.filters() == null) continue;
            for (var filter : chart.filters()) {
                if (!columns.contains(filter.fieldId()) || !Set.of("eq", "in").contains(filter.operator())
                        || filter.values().size() != 1 || filter.latestCompleteYear() != null && !filter.latestCompleteYear().isEmpty())
                    continue;
                String raw = filter.values().getFirst();
                String suffix = SUFFIXES.stream().filter(raw::endsWith).findFirst().orElse("");
                String year = raw.substring(0, raw.length() - suffix.length()).strip();
                if (!AnnualSnapshot.valid(year)) continue;
                var forms = new LinkedHashSet<String>();
                forms.add(raw);
                SUFFIXES.forEach(s -> forms.add(year + s));
                requests.put(chart.key(), new CreationYearBinding(chart.datasetId(), chart.filters(), filter, List.copyOf(forms)));
                break;
            }
        }
        return requests;
    }

    CreationAnalysisPlan probe(List<Dataset> datasets, Map<String, String> aliases) {
        var dataset = datasets.stream().filter(d -> d.id().equals(datasetId)).findFirst().orElse(null);
        String alias = aliases.entrySet().stream().filter(e -> datasetId.equals(e.getValue()) && !e.getKey().contains("F"))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (dataset == null || alias == null) return null;
        var tokens = new HashMap<String, String>();
        aliases.forEach((key, value) -> {
            if (key.startsWith(alias + "F")) tokens.put(value, key);
        });
        if (!tokens.containsKey("-1") || scope.stream().anyMatch(f -> !tokens.containsKey(f.fieldId()))) return null;
        var restricted = scope.stream().map(f -> f.equals(filter) ? new Filter(f.fieldId(), "in", forms) : f).toList();
        return new CreationAnalysisPlan(dataset, alias, tokens, List.of(new Metric("-1", "count", null)),
                null, List.of(filter.fieldId()), restricted, "none", List.of(), null, List.of(), List.of());
    }

    String resolve(Set<String> observed) {
        String raw = filter.values().getFirst();
        if (observed.contains(raw)) return raw;
        if (observed.size() == 1 && forms.containsAll(observed)) return observed.iterator().next();
        throw new InvalidAnswer("指定年度在当前筛选下未命中唯一可用的年份值。请核实年度字段与口径，保留作者指定的年度和其他筛选。"
                + "不得改用其他年份、去掉筛选或虚构数据。若该年度没有数据，说明缺失并请作者选择。");
    }

    static Plan apply(Plan page, Map<String, CreationYearBinding> requests, Map<CreationYearBinding, String> matches) {
        if (matches.isEmpty()) return page;
        var charts = new ArrayList<Chart>();
        for (var chart : page.charts()) {
            var request = requests.get(chart.key());
            if (request == null || !matches.containsKey(request)) {
                charts.add(chart);
                continue;
            }
            var value = matches.get(request);
            var filters = chart.filters().stream().map(f -> request.filter.equals(f)
                    ? new Filter(f.fieldId(), f.operator(), List.of(value)) : f).toList();
            charts.add(new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), chart.dimensions(),
                    chart.metrics(), filters, chart.basis(), chart.questions(), chart.slot(), chart.limit()));
        }
        return page.withContent(List.copyOf(charts), page.queries());
    }
}
