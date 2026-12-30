package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** Compile short, request-local aliases to the same typed bindings accepted by the editor. */
record CreationAnalysisPlan(Dataset dataset, String alias, Map<String, String> tokens, List<Metric> metrics,
                            Dimension time, List<String> groups, List<Filter> filters, String comparison,
                            List<String> periods, String split, List<String> alternatives, List<String> requiredMetrics) {
    static final int MAX_SOURCES = 4;
    private static final Set<String> KEYS = Set.of("dataset", "time", "groups", "metrics", "filters", "compare", "periods", "split",
            "explore", "required", "inheritScope");
    private static final Set<String> GRAINS = Set.of("y", "y_Q", "y_M", "y_M_d");

    static List<CreationAnalysisPlan> read(JsonNode answer, Open open, List<Dataset> sources, Map<String, String> aliases,
                                           String request) {
        return read(answer, open, sources, aliases, request, VisualizationMemory.EMPTY);
    }

    static List<CreationAnalysisPlan> read(JsonNode answer, Open open, List<Dataset> sources, Map<String, String> aliases,
                                           String request, VisualizationMemory memory) {
        var items = answer.path("sources");
        // Allow a bounded number of fragments, without increasing the number
        // of distinct datasets eligible for a native query.
        if (answer.size() != 1 || !items.isArray() || items.size() > MAX_SOURCES * 2) return List.of();
        var selected = VisualizationPlanValidator.items(open.datasetIds(), 128);
        var validator = new VisualizationPlanValidator(sources, open);
        var result = new LinkedHashMap<String, CreationAnalysisPlan>();
        for (var node : items) {
            String alias = node.path("dataset").asText("");
            String id = aliases.get(alias);
            if (id == null || alias.contains("F") || !selected.isEmpty() && !selected.contains(id)) continue;
            var dataset = sources.stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
            if (dataset == null) continue;
            try {
                var plan = source(node, dataset, alias, aliases, validator, request, memory);
                result.merge(id, plan, CreationAnalysisPlan::combine);
                if (result.size() > MAX_SOURCES) return List.of();
            } catch (AiErrors.Failure invalid) {
                // Discard the entire source rather than reading it without a rejected predicate.
                if (!"invalid".equals(invalid.safeCode())) throw invalid;
            }
        }
        if (selected.isEmpty()) return result.values().stream().limit(1).toList();
        return selected.stream().distinct().map(result::get).filter(Objects::nonNull).toList();
    }

    static boolean sameFilters(List<Filter> a, List<Filter> b) {
        return normalized(a).equals(normalized(b));
    }

    private static Set<Filter> normalized(List<Filter> filters) {
        var keys = new HashSet<Filter>();
        for (var filter : filters) {
            boolean many = Set.of("in", "not_in").contains(filter.operator());
            String op = many && filter.values().size() == 1
                    ? ("in".equals(filter.operator()) ? "eq" : "not_eq") : filter.operator();
            keys.add(new Filter(filter.fieldId(), op, many ? filter.values().stream().sorted().toList() : filter.values()));
        }
        return keys;
    }

    // Providers sometimes return one source entry per question (KPI, trend,
    // breakdown). Keep the most specific comparison and add compatible totals.
    // Never move a grouping or an aggregation to a different scope.
    private static CreationAnalysisPlan combine(CreationAnalysisPlan first, CreationAnalysisPlan next) {
        if (!first.alias.equals(next.alias) || !sameFilters(first.filters, next.filters)) return first;
        var main = next.priority() > first.priority() ? next : first;
        var other = main == first ? next : first;
        var metrics = new LinkedHashMap<String, Metric>();
        var required = new LinkedHashSet<>(main.requiredMetrics);
        main.metrics.forEach(m -> metrics.put(m.fieldId(), m));
        for (var m : other.metrics) {
            if (metrics.size() < 4) metrics.putIfAbsent(m.fieldId(), m);
            if (m.equals(metrics.get(m.fieldId())) && other.requiredMetrics.contains(m.fieldId()))
                required.add(m.fieldId());
        }
        return new CreationAnalysisPlan(main.dataset, main.alias, main.tokens, List.copyOf(metrics.values()),
                main.time, main.groups, main.filters, main.comparison, main.periods, main.split,
                main.alternatives.stream().filter(id -> !metrics.containsKey(id)).toList(), List.copyOf(required));
    }

    private int priority() {
        if (time != null && !"none".equals(comparison)) return split != null ? 4 : groups.isEmpty() ? 2 : 3;
        return time != null || !groups.isEmpty() ? 1 : 0;
    }

    private static CreationAnalysisPlan source(JsonNode node, Dataset dataset, String alias, Map<String, String> aliases,
                                               VisualizationPlanValidator validator, String request, VisualizationMemory memory) {
        check(node.isObject() && node.properties().stream().allMatch(e -> KEYS.contains(e.getKey())));
        var tokens = new LinkedHashMap<String, String>();
        aliases.forEach((key, id) -> {
            if (key.startsWith(alias + "F")) tokens.put(id, key);
        });
        var fields = new HashMap<String, Field>();
        for (Field field : dataset.fields()) {
            if (tokens.containsKey(field.id())) fields.put(tokens.get(field.id()), field);
        }
        var filters = new ArrayList<Filter>();
        for (var raw : array(node, "filters", 8)) {
            check(raw.isArray() && raw.size() >= 3 && raw.get(2).isArray() && raw.get(2).size() <= 32);
            var field = field(fields, raw.get(0));
            String operator = raw.path(1).asText("");
            if ("period".equals(operator)) {
                String quote = raw.path(3).asText("");
                check(raw.size() == 4 && raw.get(2).size() == 1 && raw.get(3).isTextual()
                        && !quote.isBlank() && quote.length() <= 128 && request.contains(quote));
                filters.add(new Filter(field.id(), operator, List.of(raw.path(2).path(0).asText(""))));
                continue;
            }
            check(Set.of("eq", "not_eq", "in", "not_in", "between").contains(operator));
            var values = new ArrayList<String>();
            for (var value : raw.get(2)) {
                check(value.isTextual() && !value.textValue().isBlank());
                values.add(value.textValue());
            }
            var filter = new Filter(field.id(), operator, List.copyOf(values));
            boolean inherited = memory.inherited(alias).contains(filter);
            check(inherited || values.stream().allMatch(request::contains));
            // A field name alone also appears in requests for an interactive control.
            // Reject the entire ambiguous scope before querying. The existing page
            // planning pass can supply a corrected analysis without dropping a predicate.
            boolean needsEvidence = !inherited && values.stream().anyMatch(v -> v.strip().equalsIgnoreCase(field.name().strip()));
            if (needsEvidence) {
                var evidence = raw.path(3);
                check(raw.size() == 4 && VisualizationIntentRouter.quoted(evidence, request));
                String quote = evidence.textValue().strip();
                check(values.stream().allMatch(quote::contains) && quote.length() > field.name().strip().length());
            } else {
                check(raw.size() == 3);
            }
            filters.add(filter);
        }
        if (node.has("inheritScope")) {
            check(node.path("inheritScope").isBoolean());
            if (node.get("inheritScope").booleanValue()) {
                var inherited = memory.inherited(alias);
                check(!inherited.isEmpty());
                for (var item : inherited) {
                    if (filters.contains(item)) continue;
                    check(filters.stream().noneMatch(f -> f.fieldId().equals(item.fieldId())));
                    filters.add(item);
                }
            }
        }
        check(!CreationContentReview.conflictingPeriods(filters));
        var dimensions = new ArrayList<Dimension>();
        if (node.hasNonNull("time")) {
            var raw = node.path("time");
            check(raw.isArray() && raw.size() == 2);
            var date = field(fields, raw.get(0));
            String grain = raw.get(1).asText("");
            check(date.deType() == 1 && GRAINS.contains(grain));
            dimensions.add(new Dimension(date.id(), grain));
        }
        var groups = new ArrayList<String>();
        for (var token : array(node, "groups", 2)) {
            var group = field(fields, token);
            check(group.deType() != 1 && group.deType() != 7 && "d".equals(group.groupType())
                    && !group.agg() && !groups.contains(group.id()));
            dimensions.add(new Dimension(group.id(), null));
            groups.add(group.id());
        }
        // A proactive pivot needs both a phrase from this turn and a bounded list of
        // candidates from this source. Never search the catalog for additional data.
        var alternatives = new ArrayList<String>();
        var explore = node.path("explore");
        if (explore.isObject() && explore.size() == 2 && !groups.isEmpty()
                && VisualizationIntentRouter.quoted(explore.path("quote"), request)
                && explore.path("candidates").isArray() && explore.path("candidates").size() <= 2) {
            for (var token : explore.path("candidates")) {
                Field field = fields.get(token.textValue());
                if (field == null || field.parameterized() || field.agg() || !"d".equals(field.groupType())
                        || field.deType() == 1 || field.deType() == 7
                        || groups.contains(field.id()) || alternatives.contains(field.id())) continue;
                alternatives.add(field.id());
            }
        }
        var metrics = new ArrayList<Metric>();
        var seen = new HashSet<String>();
        for (var raw : array(node, "metrics", 4)) {
            // Some providers echo a display label between the ID and the operation.
            // It is never used to select a field or to infer an aggregation.
            check(raw.isArray() && (raw.size() == 2 || raw.size() == 3 && raw.get(1).isTextual()
                    && raw.get(1).textValue().length() <= 100 && !Set.of("sum", "avg", "min", "max",
                    "count", "count_distinct", "none").contains(raw.get(1).textValue().toLowerCase(Locale.ROOT))));
            var field = field(fields, raw.get(0));
            var operation = raw.get(raw.size() - 1);
            check(seen.add(field.id()) && operation.isTextual() && !operation.textValue().isBlank());
            metrics.add(new Metric(field.id(), field.agg() ? "none" : operation.textValue().toLowerCase(Locale.ROOT), null));
        }
        check(!metrics.isEmpty());
        alternatives.removeIf(seen::contains);
        var required = new LinkedHashSet<String>();
        var goals = node.path("required");
        if (goals.isArray() && goals.size() <= 4) {
            for (var goal : goals) {
                var field = fields.get(goal.path(0).textValue());
                if (goal.isArray() && goal.size() == 2 && field != null && seen.contains(field.id())
                        && VisualizationIntentRouter.quoted(goal.path(1), request)) required.add(field.id());
            }
        }
        var checked = validator.checkedChart(new Chart("probe", "probe", dimensions.isEmpty() ? "indicator" : "table",
                dataset.id(), dimensions, dimensions.isEmpty() ? List.of(metrics.getFirst()) : metrics, filters, null, List.of()));
        if (dimensions.isEmpty()) {
            for (var metric : metrics.subList(1, metrics.size()))
                validator.checkedChart(new Chart("probe", "probe", "indicator", dataset.id(), List.of(),
                        List.of(metric), filters, null, List.of()));
        }
        String comparison = node.path("compare").asText("previous");
        check(Set.of("previous", "yearAgo", "none").contains(comparison));
        var periods = new ArrayList<String>();
        for (var period : array(node, "periods", 2)) {
            check(period.isTextual() && period.textValue().length() <= 10 && node.hasNonNull("time"));
            String grain = checked.dimensions().getFirst().dateStyle();
            String normalized = CreationComparison.period(period.textValue(), grain);
            check(CreationComparison.previous(normalized, grain, false) != null);
            periods.add(normalized);
        }
        check(periods.isEmpty() || periods.size() == 2 && !"none".equals(comparison));
        // A model may explicitly request a comparison visual, grounded in the author's instruction.
        // Never turn an exploratory drill-down alone into a hard chart requirement.
        String split = null;
        var visual = node.path("split");
        if (visual.isArray() && visual.size() == 2 && visual.get(0).isTextual() && visual.get(1).isTextual()) {
            String group = aliases.get(visual.get(0).textValue());
            String quote = visual.get(1).textValue();
            if (group != null && groups.contains(group) && tokens.get(group).equals(visual.get(0).textValue())
                    && !quote.isBlank() && quote.length() <= 128 && request.contains(quote)) split = group;
        }
        return new CreationAnalysisPlan(dataset, alias, Map.copyOf(tokens), List.copyOf(metrics),
                node.hasNonNull("time") ? checked.dimensions().getFirst() : null, List.copyOf(groups),
                checked.filters(), comparison, List.copyOf(periods), split, List.copyOf(alternatives), List.copyOf(required));
    }

    // The single-chart path already has an authorized, canonical native binding. Derive
    // the request from that binding so there is no second interpretation of its scope.
    static CreationAnalysisPlan forChart(Chart chart, List<Dataset> sources, Map<String, String> aliases) {
        if (chart.limit() != null || chart.metrics().size() != 1 || chart.dimensions().size() > 2
                || chart.filters().stream().anyMatch(f -> !Set.of("period", "eq", "not_eq", "in", "not_in", "between")
                        .contains(f.operator()))) return null;
        var dataset = sources.stream().filter(s -> s.id().equals(chart.datasetId())).findFirst().orElse(null);
        String alias = aliases.entrySet().stream().filter(e -> chart.datasetId().equals(e.getValue())
                && !e.getKey().contains("F")).map(Map.Entry::getKey).findFirst().orElse(null);
        if (dataset == null || alias == null) return null;
        var tokens = new HashMap<String, String>();
        aliases.forEach((key, id) -> {
            if (key.startsWith(alias + "F")) tokens.put(id, key);
        });
        var primary = chart.metrics().getFirst();
        if (!tokens.containsKey(primary.fieldId())) return null;
        Dimension time = null;
        var groups = new ArrayList<String>();
        for (var dim : chart.dimensions()) {
            var field = dataset.fields().stream().filter(f -> f.id().equals(dim.fieldId())).findFirst().orElse(null);
            if (field == null || dim.fieldId().equals(primary.fieldId()) || !tokens.containsKey(dim.fieldId())) return null;
            if (field.deType() == 1) {
                if (time != null || dim.dateStyle() == null || !GRAINS.contains(dim.dateStyle())) return null;
                time = new Dimension(dim.fieldId(), dim.dateStyle());
            } else if ("d".equals(field.groupType()) && field.deType() != 7 && groups.isEmpty()) {
                groups.add(dim.fieldId());
            } else return null;
        }
        return new CreationAnalysisPlan(dataset, alias, Map.copyOf(tokens), chart.metrics(), time, List.copyOf(groups),
                chart.filters(), time == null ? "none" : "previous", List.of(), null, List.of(), List.of());
    }

    private static Field field(Map<String, Field> fields, JsonNode token) {
        check(token.isTextual());
        var field = fields.get(token.textValue());
        check(field != null && !field.parameterized());
        return field;
    }

    private static JsonNode array(JsonNode node, String key, int size) {
        var value = node.path(key);
        check(value.isMissingNode() || value.isArray() && value.size() <= size);
        return value;
    }

    List<String> candidateGroups() {
        if (alternatives.isEmpty()) return groups;
        var all = new ArrayList<>(groups);
        all.addAll(alternatives);
        return all;
    }

    Metric primary() { return metrics.getFirst(); }

    Field field(String id) {
        return dataset.fields().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow();
    }

    boolean additive() {
        return "count".equals(primary().aggregation()) || "sum".equals(primary().aggregation())
                && field(primary().fieldId()).percentPoints() == null;
    }
}
