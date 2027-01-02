package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AnnualSnapshot;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.check;

/** Compile short, request-local aliases to the same typed bindings accepted by the editor. */
record CreationAnalysisPlan(Dataset dataset, String alias, Map<String, String> tokens, List<Metric> metrics,
                            Dimension time, List<String> groups, List<Filter> filters, String comparison,
                            List<String> periods, String split, List<String> alternatives, List<String> requiredMetrics,
                            CreationYear.Request annual, boolean requiredTime, List<String> requestedGroups,
                            StageMeasure stages, List<Series> series) {
    // Only explicit requests to cross time and category on the same
    // measure belong here. A separate trend and ranking remain independent.
    record Series(String group, Metric metric) { }

    CreationAnalysisPlan(Dataset dataset, String alias, Map<String, String> tokens, List<Metric> metrics,
                         Dimension time, List<String> groups, List<Filter> filters, String comparison,
                         List<String> periods, String split, List<String> alternatives, List<String> requiredMetrics,
                         CreationYear.Request annual) {
        this(dataset, alias, tokens, metrics, time, groups, filters, comparison, periods, split,
                alternatives, requiredMetrics, annual, false, List.of(), null, List.of());
    }

    CreationAnalysisPlan(Dataset dataset, String alias, Map<String, String> tokens, List<Metric> metrics,
                         Dimension time, List<String> groups, List<Filter> filters, String comparison,
                         List<String> periods, String split, List<String> alternatives, List<String> requiredMetrics) {
        this(dataset, alias, tokens, metrics, time, groups, filters, comparison, periods, split,
                alternatives, requiredMetrics, null);
    }

    CreationAnalysisPlan scoped(List<Filter> scope) {
        return new CreationAnalysisPlan(dataset, alias, tokens, metrics, time, groups, scope, comparison,
                periods, split, alternatives, requiredMetrics, annual, requiredTime, requestedGroups, stages, series);
    }
    static final int MAX_SOURCES = 128;

    record Scope(String dataset, Set<Filter> filters, Dimension grain, List<String> groups, String comparison,
                 List<String> periods, String split, CreationYear.Request annual) { }

    Scope scope() {
        return scope(annual);
    }

    private Scope scope(CreationYear.Request period) {
        return new Scope(dataset.id(), normalized(filters), time, groups, time == null ? "none" : comparison,
                periods, split, period);
    }
    private static final Set<String> KEYS = Set.of("dataset", "time", "timeQuote", "groups", "metrics", "filters", "compare", "periods", "split",
            "explore", "required", "inheritScope", "annual", "groupQuotes", "stages", "stageColumns");
    private static final Set<String> GRAINS = Set.of("y", "y_Q", "y_M", "y_W", "y_M_d", "y_M_d_H");

    static Field reviewField(Dataset dataset, String key, JsonNode node, Map<String, String> aliases) {
        if (!node.isTextual() || !node.textValue().startsWith(key + "F")) return null;
        String id = aliases.get(node.textValue());
        return dataset.fields().stream().filter(f -> f.id().equals(id) && f.name() != null
                && !f.agg() && !f.parameterized()).findFirst().orElse(null);
    }

    static List<CreationAnalysisPlan> read(JsonNode answer, Open open, List<Dataset> sources, Map<String, String> aliases,
                                           String request) {
        return read(answer, open, sources, aliases, request, VisualizationMemory.EMPTY);
    }

    static List<CreationAnalysisPlan> read(JsonNode answer, Open open, List<Dataset> sources, Map<String, String> aliases,
                                           String request, VisualizationMemory memory) {
        var items = answer.path("sources");
        if (!items.isArray() || items.size() > MAX_SOURCES * 2) return List.of();
        if (answer.size() != 1) {
            if (answer.size() != 2 || !answer.has("required")) return List.of();
            items = assignRequired(items, answer.get("required"), request);
        }
        var selected = VisualizationPlanValidator.items(open.datasetIds(), 128);
        var validator = new VisualizationPlanValidator(sources, open);
        var result = new LinkedHashMap<String, Map<Scope, CreationAnalysisPlan>>();
        for (var node : items) {
            String alias = node.path("dataset").asText("");
            String id = aliases.get(alias);
            if (id == null || alias.contains("F") || !selected.isEmpty() && !selected.contains(id)) continue;
            var dataset = sources.stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
            if (dataset == null) continue;
            try {
                for (var probe : CreationYear.probes(node)) {
                    var plan = source(probe, dataset, alias, aliases, validator, request, memory, CreationBrief.placed(open));
                    result.computeIfAbsent(id, ignored -> new LinkedHashMap<>())
                            .merge(plan.scope(), plan, CreationAnalysisPlan::combine);
                }
            } catch (AiErrors.Failure invalid) {
                // Discard the entire source rather than reading it without a rejected predicate.
                if (!"invalid".equals(invalid.safeCode())) throw invalid;
            }
        }
        if (selected.isEmpty()) return result.values().stream().limit(1)
                .flatMap(CreationAnalysisPlan::ordered).limit(1).toList();
        // Round robin, in the author's selection order. A source with several scopes cannot starve later sources.
        var queues = selected.stream().distinct().map(result::get).filter(Objects::nonNull)
                .map(scopes -> ordered(scopes).iterator()).toList();
        var plans = new ArrayList<CreationAnalysisPlan>();
        while (queues.stream().anyMatch(Iterator::hasNext))
            for (var queue : queues) if (queue.hasNext()) plans.add(queue.next());
        return List.copyOf(plans);
    }

    // Some analyzers lift a source's required metrics to the envelope. Move them
    // only when the complete set belongs to one unambiguous scope. The regular
    // validator still checks the fields, evidence and permitted aggregation.
    private static JsonNode assignRequired(JsonNode sources, JsonNode required, String request) {
        if (!required.isArray() || required.size() > 4) return MissingNode.getInstance();
        if (required.isEmpty()) return sources;
        var wanted = new HashSet<String>();
        for (var entry : required) {
            if (!entry.isArray() || entry.size() != 2 || !entry.get(0).isTextual()
                    || !wanted.add(entry.get(0).textValue()) || !VisualizationIntentRouter.quoted(entry.get(1), request))
                return MissingNode.getInstance();
        }
        int match = -1;
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            var metrics = source.path("metrics");
            if (!metrics.isArray()) continue;
            var missing = new HashSet<>(wanted);
            metrics.forEach(metric -> missing.remove(metric.path(0).textValue()));
            if (!missing.isEmpty()) continue;
            if (match >= 0 || source.has("required") && !required.equals(source.get("required")))
                return MissingNode.getInstance();
            match = i;
        }
        if (match < 0) return MissingNode.getInstance();
        JsonNode copy = sources.deepCopy();
        ((ObjectNode) copy.get(match)).set("required", required);
        return copy;
    }

    // Read the common annual scope before optional breakdowns for that same source.
    // This also applies when automatic matching permits just one probe.
    private static java.util.stream.Stream<CreationAnalysisPlan> ordered(Map<Scope, CreationAnalysisPlan> scopes) {
        return scopes.values().stream().filter(plan -> !plan.coveredSnapshot(scopes.values()))
                .sorted(Comparator.comparing(plan -> plan.annual == null || !plan.annual.dynamic()));
    }

    // A planner can request both "latest complete" cards and a year-grouped
    // trend marked "snapshot". The latter produces a second scalar probe that
    // would require the whole dataset to contain only one year. Keep its trend,
    // and drop only a redundant scalar fully covered by the dynamic request.
    private boolean coveredSnapshot(Collection<CreationAnalysisPlan> plans) {
        if (annual == null || !"snapshot".equals(annual.mode()) || annual.filterSeries()
                || stages != null || !alternatives.isEmpty() || !series.isEmpty()) return false;
        return plans.stream().anyMatch(other -> other.annual != null && other.annual.dynamic()
                && annual.field().equals(other.annual.field()) && alias.equals(other.alias)
                && scope(other.annual).equals(other.scope()) && other.metrics.containsAll(metrics)
                && other.requiredMetrics.containsAll(requiredMetrics));
    }

    // Keep IDs only for explicit selections whose exploratory fragment was rejected
    // before any native read. Never retry a failed query, opt-out or omitted source.
    static Set<String> pendingSources(JsonNode answer, Open open, Map<String, String> aliases,
                                      List<CreationAnalysisPlan> plans) {
        var selected = VisualizationPlanValidator.items(open.datasetIds(), 128);
        if (plans.isEmpty() || selected.size() > MAX_SOURCES) return Set.of();
        var candidates = new LinkedHashSet<String>();
        for (var node : answer.path("sources")) {
            var alias = node.path("dataset").asText("");
            var id = aliases.get(alias);
            if (id != null && alias.matches("D[0-9]+") && selected.contains(id)) candidates.add(id);
        }
        plans.forEach(plan -> candidates.remove(plan.dataset().id()));
        return Set.copyOf(candidates);
    }

    static boolean sameFilters(List<Filter> a, List<Filter> b) {
        return normalized(a).equals(normalized(b));
    }

    private static Set<Filter> normalized(List<Filter> filters) {
        var keys = new HashSet<Filter>();
        for (var filter : filters) {
            if ("latest".equals(filter.operator())) {
                keys.add(new Filter(filter.fieldId(), "latest", List.of("day")));
                continue;
            }
            boolean many = Set.of("in", "not_in").contains(filter.operator());
            String op = many && filter.values().size() == 1
                    ? ("in".equals(filter.operator()) ? "eq" : "not_eq") : filter.operator();
            keys.add(new Filter(filter.fieldId(), op, many ? filter.values().stream().sorted().toList() : filter.values(),
                    filter.latestCompleteYear()));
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
                main.alternatives.stream().filter(id -> !metrics.containsKey(id)).toList(), List.copyOf(required), main.annual,
                main.requiredTime || other.requiredTime && Objects.equals(main.time, other.time),
                java.util.stream.Stream.concat(main.requestedGroups.stream(), other.requestedGroups.stream())
                        .distinct().toList(), StageMeasure.merge(main.stages, other.stages, metrics.keySet()),
                java.util.stream.Stream.concat(main.series.stream(), other.series.stream()
                                .filter(item -> Objects.equals(main.time, other.time)))
                        .filter(item -> main.groups.contains(item.group) && metrics.containsValue(item.metric))
                        .distinct().toList());
    }

    private int priority() {
        if (time != null && !"none".equals(comparison)) return split != null ? 4 : groups.isEmpty() ? 2 : 3;
        return time != null || !groups.isEmpty() ? 1 : 0;
    }

    // A dashboard topic can suggest a trend and a breakdown without the author
    // asking for attribution. Require separate evidence before locking both slots.
    private static boolean requestedComparison(JsonNode split) {
        if (!split.isArray() || split.size() != 4 || !split.get(0).isTextual() || !split.get(1).isTextual()) return false;
        String quote = split.get(1).textValue();
        String change = split.get(2).asText("").strip();
        String attribution = split.get(3).asText("").strip();
        if (!split.get(2).isTextual() || !split.get(3).isTextual() || change.isBlank() || attribution.isBlank()
                || change.contains(attribution) || attribution.contains(change)) return false;
        int a = quote.indexOf(change), b = quote.indexOf(attribution);
        return a >= 0 && b >= 0 && (a + change.length() <= quote.lastIndexOf(attribution)
                || b + attribution.length() <= quote.lastIndexOf(change));
    }

    private static CreationAnalysisPlan source(JsonNode node, Dataset dataset, String alias, Map<String, String> aliases,
                                               VisualizationPlanValidator validator, String request, VisualizationMemory memory,
                                               boolean referenceLayout) {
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
            if ("latest".equals(operator)) {
                // As with a relative period, some providers also cite the
                // original request. Preserve the whole probe only for an exact citation.
                check((raw.size() == 3 || raw.size() == 4 && VisualizationIntentRouter.quoted(raw.get(3), request))
                        && raw.get(2).size() == 1 && "day".equals(raw.get(2).get(0).textValue())
                        && field.deType() == 1 && !field.agg() && !field.parameterized());
                filters.add(new Filter(field.id(), operator, List.of("day")));
                continue;
            }
            if ("period".equals(operator)) {
                String quote = raw.path(3).asText("");
                check(raw.size() == 4 && raw.get(2).size() == 1 && raw.get(3).isTextual()
                        && !quote.isBlank() && quote.length() <= 128 && request.contains(quote));
                var relative = new Filter(field.id(), operator, List.of(raw.path(2).path(0).asText("")));
                filters.add(CreationContentReview.calendarFilter(relative, quote, request));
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
            boolean date = field.deType() == 1;
            if (date && !inherited)
                filter = CreationContentReview.calendarFilter(filter, null, request);
            var checkedValues = filter.values();
            check(inherited || checkedValues.stream().allMatch(v -> CreationContentReview.cited(request, v, date)));
            // A field name alone also appears in requests for an interactive control.
            // Reject the entire ambiguous scope before querying. The existing page
            // planning pass can supply a corrected analysis without dropping a predicate.
            boolean needsEvidence = !inherited && values.stream().anyMatch(v -> v.strip().equalsIgnoreCase(field.name().strip()));
            // A redundant citation is valid only when it is verbatim and
            // covers every value. It never substitutes for checking the values.
            if (needsEvidence || raw.size() == 4) {
                var evidence = raw.path(3);
                check(raw.size() == 4 && VisualizationIntentRouter.quoted(evidence, request));
                String quote = evidence.textValue().strip();
                check(checkedValues.stream().allMatch(v -> CreationContentReview.cited(quote, v, date)));
                check(!needsEvidence || quote.length() > field.name().strip().length());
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
        boolean timeline = node.hasNonNull("time");
        boolean requiredTime = VisualizationIntentRouter.quoted(node.get("timeQuote"), request);
        if (node.path("time").isArray() && node.path("time").isEmpty()) {
            // A totals-only brief sometimes spells out the absent axis as [].
            // Never erase a requested period, comparison or breakdown.
            check(node.path("periods").isEmpty() && "none".equals(node.path("compare").asText("none"))
                    && !node.hasNonNull("split"));
            timeline = false;
        }
        if (timeline) {
            var raw = node.path("time");
            boolean quotedTime = raw.size() == 3 && VisualizationIntentRouter.quoted(raw.get(2), request);
            check(raw.isArray() && (raw.size() == 2 || quotedTime));
            requiredTime |= quotedTime;
            var date = field(fields, raw.get(0));
            String grain = raw.get(1).asText("");
            check(GRAINS.contains(grain));
            // A categorical year is not a timestamp. Only an optional axis in a
            // totals-only proposal can be omitted. Never drop a scope or comparison.
            if (date.deType() != 1) {
                check("y".equals(grain) && "d".equals(date.groupType()) && !date.agg() && !date.parameterized()
                        && Set.of(0, 2).contains(date.deType())
                        && (!node.has("compare") || "none".equals(node.path("compare").textValue()))
                        && filters.isEmpty() && node.path("periods").isEmpty() && node.path("groups").isEmpty()
                        && !node.has("split") && !node.has("explore") && !node.has("inheritScope"));
                timeline = false;
            } else dimensions.add(new Dimension(date.id(), grain));
        }
        var groups = new ArrayList<String>();
        boolean scalarYear = CreationYear.misplacedMeasures(node, fields);
        for (var token : array(node, "groups", 2)) {
            var group = field(fields, token);
            if (scalarYear) continue;
            // Repeating the time axis as a breakdown does not define a
            // second dimension. Preserve its grain and obtain the row profile.
            if (timeline && group.id().equals(dimensions.getFirst().fieldId())) continue;
            // A latest-day predicate already fixes this date. An extra
            // optional group on the same field must not discard the probe.
            if (!timeline && !requiredTime && node.path("groupQuotes").isEmpty()
                    && filters.stream().anyMatch(f -> "latest".equals(f.operator()) && group.id().equals(f.fieldId())))
                continue;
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
        // A snapshot brief can enumerate its entire measure directory. Validate
        // every field, including those past the four that can actually be queried.
        int candidates = dimensions.isEmpty() ? CreationBrief.MAX_REPORT_MEASURES : 12;
        for (var raw : array(node, "metrics", candidates)) {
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
                if (!goal.isArray() || goal.size() != 2 || field == null || !seen.contains(field.id())
                        || !VisualizationIntentRouter.quoted(goal.path(1), request)) continue;
                var metric = metrics.stream().filter(m -> field.id().equals(m.fieldId())).findFirst().orElseThrow();
                if (!Set.of("avg", "sum").contains(metric.aggregation()) || !percentage(field, metric)
                        || rateQuote(field, goal.path(1), request)) required.add(field.id());
            }
        }
        var checked = validator.checkedChart(new Chart("probe", "probe", dimensions.isEmpty() ? "indicator" : "table",
                dataset.id(), dimensions, dimensions.isEmpty() ? List.of(metrics.getFirst()) : metrics, filters, null, List.of()));
        if (dimensions.isEmpty()) {
            for (var metric : metrics.subList(1, metrics.size()))
                validator.checkedChart(new Chart("probe", "probe", "indicator", dataset.id(), List.of(),
                        List.of(metric), filters, null, List.of()));
        }
        // Validate storage against the complete authorized set even when
        // the profile only samples its first four metrics.
        var stages = referenceLayout ? null : StageMeasure.resolve(node, fields, groups, metrics, request);
        // A broad single-period report can mention more KPIs than the probe can
        // carry. Validate every binding first. Keep the primary and the author's
        // required measures without increasing the query or the four-metric budget.
        if (metrics.size() > 4) {
            var keep = new LinkedHashSet<String>();
            keep.add(metrics.getFirst().fieldId());
            keep.addAll(required);
            check(keep.size() <= 4);
            for (var metric : metrics) {
                if (keep.size() == 4) break;
                keep.add(metric.fieldId());
            }
            metrics.removeIf(m -> !keep.contains(m.fieldId()));
        }
        String comparison = node.path("compare").asText("previous");
        check(Set.of("previous", "yearAgo", "none").contains(comparison));
        var periods = new ArrayList<String>();
        for (var period : array(node, "periods", 2)) {
            check(period.isTextual() && period.textValue().length() <= 13 && timeline);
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
        if (requestedComparison(visual)) {
            String group = aliases.get(visual.get(0).textValue());
            String quote = visual.get(1).textValue();
            if (group != null && groups.contains(group) && tokens.get(group).equals(visual.get(0).textValue())
                    && !quote.isBlank() && quote.length() <= 128 && request.contains(quote)) split = group;
        }
        var requestedGroups = new LinkedHashSet<String>();
        var series = new LinkedHashSet<Series>();
        var groupQuotes = node.path("groupQuotes");
        // A stage comparison may cite the same dimension once for the total
        // and again for its time series. Keep both verified requirements.
        int quoteLimit = stages != null ? 2 * groups.size() : 2;
        if (!referenceLayout && groupQuotes.isArray() && groupQuotes.size() <= quoteLimit) {
            for (var pair : groupQuotes) {
                if (!pair.isArray() || pair.size() < 2 || pair.size() > 3 || !pair.get(0).isTextual()
                        || !VisualizationIntentRouter.quoted(pair.get(1), request)) continue;
                var group = fields.get(pair.get(0).textValue());
                String quote = pair.get(1).textValue();
                if (group == null || !groups.contains(group.id()) || !quote.contains(group.name())) continue;
                requestedGroups.add(group.id());
                if (!timeline || !requiredTime || !periods.isEmpty() || !pair.path(2).isArray()
                        || pair.path(2).size() > metrics.size()) continue;
                String grain = node.path("timeQuote").asText(node.path("time").path(2).asText(""));
                if (grain.isBlank() || !quote.contains(grain)) continue;
                for (var value : pair.path(2)) {
                    var measure = fields.get(value.asText(""));
                    if (measure == null || !quote.contains(measure.name())) continue;
                    metrics.stream().filter(m -> m.fieldId().equals(measure.id())).findFirst()
                            .ifPresent(m -> series.add(new Series(group.id(), m)));
                }
            }
        }
        return new CreationAnalysisPlan(dataset, alias, Map.copyOf(tokens), List.copyOf(metrics),
                timeline ? checked.dimensions().getFirst() : null, List.copyOf(groups),
                checked.filters(), comparison, List.copyOf(periods), split, List.copyOf(alternatives), List.copyOf(required),
                CreationYear.request(node.path("annual"), fields, request, !timeline && checked.filters().isEmpty()
                        && groups.isEmpty() && periods.isEmpty()), timeline && requiredTime && !referenceLayout,
                List.copyOf(requestedGroups), stages, List.copyOf(series));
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

    // A rejected exploration fragment can still yield a validated report. One
    // aggregate read covers its scalar slots without disclosing any row values
    // to the model. Never merge filters, aggregations or a grouped series.
    CreationAnalysisPlan reportScalars(Plan page, List<Chart> bound) {
        if (!groups.isEmpty() || time != null) return this;
        var fields = new LinkedHashMap<String, Metric>();
        fields.put(primary().fieldId(), primary());
        for (var chart : bound) {
            if (!Set.of("brief", "indicator").contains(chart.type()) || !chart.dimensions().isEmpty()
                    || chart.limit() != null || !dataset.id().equals(chart.datasetId())
                    || !sameFilters(filters, chart.filters())
                    || page.queries().stream().anyMatch(q -> q.targets().contains(chart.key()) && !q.defaults().isEmpty()))
                continue;
            for (var metric : chart.metrics()) {
                if (fields.size() >= AnnualSnapshot.MAX_FIELDS) break;
                if (tokens.containsKey(metric.fieldId())) fields.putIfAbsent(metric.fieldId(), metric);
            }
        }
        return new CreationAnalysisPlan(dataset, alias, tokens, List.copyOf(fields.values()), time, groups, filters,
                comparison, periods, split, alternatives, requiredMetrics, annual, requiredTime, requestedGroups, stages, series);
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

    static boolean rateQuote(Field field, JsonNode excerpt, String request) {
        return CreationBrief.measureScope(excerpt, request) && !field.name().contains(excerpt.textValue().strip());
    }

    boolean percentage(Metric metric) {
        return percentage(field(metric.fieldId()), metric);
    }

    static boolean percentage(Field source, Metric metric) {
        // The two known rate scales are fractions (false) and percentage
        // points (true). A probe can omit the requested display unit.
        return "%".equals(metric.unit()) || source.percentPoints() != null
                || AuthoringDisplayUnit.alreadyIn(AuthoringDisplayUnit.annotated(source.name(), source.description()),
                        "%", metric.aggregation());
    }

    boolean additive() {
        return "count".equals(primary().aggregation()) || "sum".equals(primary().aggregation())
                && field(primary().fieldId()).percentPoints() == null && !percentage(primary());
    }
}
