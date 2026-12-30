package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.math.BigDecimal;
import java.util.*;

import static io.dataease.ai.scene.visualization.AnalysisEngine.*;
import static io.dataease.ai.scene.visualization.CreationComparison.*;

/** One source and one fixed scope. Retain only aggregates needed to verify the proposed page. */
final class CreationObservations {
    private static final int MAX_PERIODS = 128;
    private static final int MAX_MEMBERS = 32;
    final CreationAnalysisPlan plan;
    final Map<String, BigDecimal> values = new LinkedHashMap<>();
    final Map<String, Long> missing = new LinkedHashMap<>();
    final Map<String, Long> distinct = new LinkedHashMap<>();
    final Set<String> limitations = new LinkedHashSet<>();
    final Map<String, List<Contributor>> contributors = new LinkedHashMap<>();
    record Leader(String label, BigDecimal value, String share, boolean tied) { }
    // The three members of a candidate composition are used only to verify
    // a local legend. No raw distribution is sent to the model.
    final Map<String, Map<String, BigDecimal>> compositions = new HashMap<>();
    final Map<String, Leader> leaders = new LinkedHashMap<>();
    final Map<String, Leader> overall = new LinkedHashMap<>();
    CreationYear year;
    Long rows;
    String first, last;
    int buckets;
    CreationComparison comparison;
    boolean confirmed;
    // Local to this observed source, filter scope and turn. Never persisted as a preference.
    final Set<Metric> reviewedRateTotals = new HashSet<>();
    List<Metric> additionalMetrics = List.of();

    CreationObservations(CreationAnalysisPlan plan) {
        this.plan = plan;
    }

    private String additionalGroup;

    void collect(CreationQueries.Reader reader, AiVisualizationScene.ExplorationProgress progress) throws Exception {
        profile(reader);
        if (Long.valueOf(0).equals(rows)) {
            limitations.add("empty");
            return;
        }
        totals(reader);
        var series = new TreeMap<String, BigDecimal>();
        if (plan.time() != null) timeline(reader, series);
        if (plan.groups().isEmpty()) return;
        boolean distribution = plan.time() == null || "none".equals(plan.comparison());
        if (!distribution && comparison == null) return;
        if (!distribution && !plan.additive()) {
            limitations.add("nonAdditive");
            return;
        }
        // Profile the requested grouping first. Only an explicitly authorized
        // exploration can supply a different comparison when it has no variation.
        var ordered = new LinkedHashSet<String>();
        if (plan.split() != null) ordered.add(plan.split());
        ordered.addAll(plan.groups());
        boolean started = false;
        for (var id : ordered) {
            if (!usable(id, distribution)) continue;
            if (!started && !distribution) {
                progress.drill();
                started = true;
            }
            observe(reader, id, distribution, series);
        }
        if (plan.alternatives().isEmpty() || explained(distribution)) return;
        var candidates = plan.alternatives().stream().filter(id -> {
            Long n = distinct.get(id);
            return n != null && n > 1 && n <= MAX_MEMBERS && missing.getOrDefault(id, 0L) == 0;
        }).toList();
        if (candidates.isEmpty()) return;
        progress.replan();
        for (String id : candidates) {
            observe(reader, id, distribution, series);
            if (explained(distribution)) {
                additionalGroup = id;
                break;
            }
        }
    }

    // Recheck the original totals in the same native read as the final KPIs. Do not
    // join two different observations when data changed during content generation.
    void confirm(CreationQueries.Reader reader, List<Metric> extra) throws Exception {
        confirmed = true;
        var all = new ArrayList<>(plan.metrics());
        all.addAll(extra);
        var result = reader.aggregate(List.of(), all, 1);
        if (result.size() != 1) {
            limitations.add("unavailable");
            return;
        }
        var point = result.getFirst();
        for (var metric : plan.metrics()) {
            var prior = values.get(metric.fieldId());
            var now = decimal(point.get(metric.fieldId()));
            if (prior == null ? now != null : now == null || prior.compareTo(now) != 0) {
                limitations.add("changed");
                return;
            }
        }
        additionalMetrics = extra;
        for (var metric : extra) {
            var value = decimal(point.get(metric.fieldId()));
            if (value != null) values.put(metric.fieldId(), value);
            else limitations.add("nullMetric");
        }
    }

    private boolean usable(String id, boolean distribution) {
        if (id.equals(plan.primary().fieldId())) return false;
        Long count = distinct.get(id);
        if (count != null && count > MAX_MEMBERS) {
            limitations.add("many");
            return false;
        }
        // A constant grouping (for example a field fixed by a filter) cannot
        // distinguish contributors. Its cardinality remains in the profile.
        return count == null ? !distribution : count > 1;
    }

    private boolean explained(boolean distribution) {
        if (distribution) return leaders.values().stream().anyMatch(leader -> !leader.tied());
        return contributors.entrySet().stream().anyMatch(e -> !e.getValue().isEmpty()
                && distinct.getOrDefault(e.getKey(), 0L) > 1);
    }

    private void observe(CreationQueries.Reader reader, String id, boolean distribution,
                         Map<String, BigDecimal> series) throws Exception {
        if (distribution) {
            distribution(reader, id, distinct.get(id));
        } else {
            var checked = breakdown(reader, id, series);
            if (checked == null) limitations.add("mismatch");
            else contributors.put(id, checked);
        }
    }

    private void profile(CreationQueries.Reader reader) throws Exception {
        if (!plan.tokens().containsKey("-1")) return;
        var fields = new LinkedHashSet<String>();
        fields.add("-1");
        if (plan.time() != null) fields.add(plan.time().fieldId());
        fields.addAll(plan.candidateGroups());
        for (var m : plan.metrics()) if (!plan.field(m.fieldId()).agg()) fields.add(m.fieldId());
        var checks = fields.stream().map(id -> new Metric(id, "count", null)).toList();
        var result = reader.aggregate(List.of(), checks, 1);
        if (result.size() != 1) return;
        var point = result.getFirst();
        rows = count(point.get("-1"));
        if (rows == null) return;
        for (String id : fields) {
            if ("-1".equals(id)) continue;
            Long n = count(point.get(id));
            if (n != null && n <= rows) missing.put(id, rows - n);
        }
    }

    boolean singleRowPerGroup(String id) {
        return rows != null && rows > 1 && leaders.containsKey(id)
                && rows.equals(distinct.get(id)) && Long.valueOf(0).equals(missing.get(id))
                && !limitations.contains("changed") && !limitations.contains("unavailable");
    }

    // Independent category percentages have no common denominator. A
    // single-row grouping can show the raw rate, not an inferred grand total.
    boolean unsupportedRateTotal(Metric metric) {
        return unsupportedRateTotal(metric, false);
    }

    boolean unsupportedRateTotal(Metric metric, boolean grouped) {
        if (rows == null || rows <= 1 || !Set.of("avg", "sum").contains(metric.aggregation())
                || !plan.tokens().containsKey(metric.fieldId()) || !plan.percentage(metric)) return false;
        if (grouped) return true;
        if (reviewedRateTotals.contains(metric)) return false;
        return !plan.requiredMetrics().contains(metric.fieldId()) || plan.metrics().stream()
                .noneMatch(m -> m.fieldId().equals(metric.fieldId()) && m.aggregation().equals(metric.aggregation()));
    }

    boolean hasDuplicates(String id) {
        Long unique = distinct.get(id);
        Long absent = missing.get(id);
        return unique != null && absent != null && rows != null && unique < rows - absent
                && !limitations.contains("changed") && !limitations.contains("unavailable");
    }

    private void totals(CreationQueries.Reader reader) throws Exception {
        var fields = new ArrayList<>(plan.metrics());
        for (var group : plan.candidateGroups()) {
            if (fields.stream().noneMatch(m -> group.equals(m.fieldId())))
                fields.add(new Metric(group, "count_distinct", null));
        }
        var result = reader.aggregate(List.of(), fields, 1);
        if (result.size() != 1) {
            limitations.add("unavailable");
            return;
        }
        var point = result.getFirst();
        for (var m : fields) {
            var raw = point.get(m.fieldId());
            if (plan.metrics().contains(m) && decimal(raw) != null) values.put(m.fieldId(), decimal(raw));
            if ("count_distinct".equals(m.aggregation()) && count(raw) != null)
                distinct.put(m.fieldId(), count(raw));
        }
        if (values.size() < plan.metrics().size()) limitations.add("nullMetric");
    }

    private void timeline(CreationQueries.Reader reader, NavigableMap<String, BigDecimal> series) throws Exception {
        String date = plan.time().fieldId();
        if (date.equals(plan.primary().fieldId())) {
            limitations.add("unavailable");
            return;
        }
        var points = reader.aggregate(List.of(plan.time()), List.of(plan.primary()), MAX_PERIODS);
        if (points.size() > MAX_PERIODS) {
            limitations.add("truncated");
            return;
        }
        for (var point : points) {
            String period = period(point.get(date), plan.time().dateStyle());
            BigDecimal value = decimal(point.get(plan.primary().fieldId()));
            if (period.length() > 10 || previous(period, plan.time().dateStyle(), false) == null
                    || value == null || series.put(period, value) != null) {
                limitations.add("incomplete");
                return;
            }
        }
        if (!series.isEmpty()) {
            first = series.firstKey();
            last = series.lastKey();
            buckets = series.size();
        }
        if ("none".equals(plan.comparison())) return;
        if (plan.additive() && (values.get(plan.primary().fieldId()) == null
                || series.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(values.get(plan.primary().fieldId())) != 0)) {
            limitations.add("mismatch");
            return;
        }
        comparison = select(plan, series);
        if (comparison == null) limitations.add("noPair");
        else if (comparison.before().signum() <= 0) limitations.add("base");
    }

    /** Describe a complete categorical distribution. It is never used to explain a period change. */
    private void distribution(CreationQueries.Reader reader, String id, long count) throws Exception {
        var points = reader.aggregate(List.of(new Dimension(id, null)), List.of(plan.primary()), MAX_MEMBERS);
        if (points.size() > MAX_MEMBERS) {
            limitations.add("truncated");
            return;
        }
        var members = new TreeMap<String, BigDecimal>();
        for (var point : points) {
            if (!addMember(members, id, point)) {
                limitations.add("incompleteGroup");
                return;
            }
        }
        var total = values.get(plan.primary().fieldId());
        if (members.size() != count || plan.additive() && (total == null || !matches(members, total))) {
            limitations.add("mismatch");
            return;
        }
        if (members.size() == 3 && members.values().stream().noneMatch(v -> v.signum() < 0))
            compositions.put(id, Map.copyOf(members));
        leaders.put(id, leader(members, total));
    }

    private Leader leader(Map<String, BigDecimal> members, BigDecimal total) {
        var top = Collections.max(members.values());
        var best = members.entrySet().stream().filter(e -> top.compareTo(e.getValue()) == 0).toList();
        boolean shares = plan.additive() && total.signum() > 0 && members.values().stream().noneMatch(v -> v.signum() < 0);
        return new Leader(best.getFirst().getKey(), top, shares ? percentage(top, total) : null, best.size() > 1);
    }

    private boolean addMember(Map<String, BigDecimal> members, String id, Map<String, Object> point) {
        String label = Objects.toString(point.get(id), "");
        BigDecimal value = decimal(point.get(plan.primary().fieldId()));
        return !label.isBlank() && label.length() <= 100 && label.chars().noneMatch(Character::isISOControl)
                && value != null && members.put(label, value) == null && members.size() <= MAX_MEMBERS;
    }

    private List<Contributor> breakdown(CreationQueries.Reader reader, String id,
                                        Map<String, BigDecimal> series) throws Exception {
        int cap = Math.min(256, MAX_MEMBERS * buckets);
        var points = reader.aggregate(List.of(plan.time(), new Dimension(id, null)), List.of(plan.primary()), cap);
        if (points.size() > cap) {
            limitations.add("truncated");
            return null;
        }
        var byPeriod = new HashMap<String, Map<String, BigDecimal>>();
        for (var point : points) {
            String date = period(point.get(plan.time().fieldId()), plan.time().dateStyle());
            if (!series.containsKey(date) || !addMember(byPeriod.computeIfAbsent(date, k -> new HashMap<>()), id, point))
                return null;
        }
        var changes = AnalysisEngine.changes(comparison.before(), comparison.after(),
                byPeriod.getOrDefault(comparison.from(), Map.of()), byPeriod.getOrDefault(comparison.to(), Map.of()));
        if (changes.isEmpty()) return null;
        // Reuse the same result for an explicitly requested overall comparison. The full-period
        // leader need not explain any growth. Require coverage and agreement for every bucket.
        if (byPeriod.size() == series.size()
                && byPeriod.entrySet().stream().allMatch(e -> matches(e.getValue(), series.get(e.getKey())))) {
            var totals = new TreeMap<String, BigDecimal>();
            byPeriod.values().forEach(group -> group.forEach((member, n) -> totals.merge(member, n, BigDecimal::add)));
            if (totals.size() > 1 && Objects.equals(distinct.get(id), (long) totals.size()))
                overall.put(id, leader(totals, values.get(plan.primary().fieldId())));
        }
        return changes.get();
    }

    private static Long count(Object raw) {
        var n = decimal(raw);
        if (n == null || n.signum() < 0 || n.stripTrailingZeros().scale() > 0
                || n.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0) return null;
        return n.longValueExact();
    }

    String comparisonGroup() {
        if (plan.split() == null) return null;
        if (additionalGroup != null && contributors.containsKey(additionalGroup)) return additionalGroup;
        return contributors.containsKey(plan.split()) ? plan.split() : null;
    }

    boolean requestedSplit() {
        return comparisonGroup() != null;
    }

    boolean singleRow() {
        return Long.valueOf(1).equals(rows) && plan.filters().isEmpty() && plan.periods().isEmpty();
    }

    // Shape and binding hints only. Keep amounts, member names and filter values out of all model calls.
    Map<String, Object> hints() {
        var hints = new LinkedHashMap<String, Object>();
        hints.put("dataset", plan.alias());
        if (rows != null) hints.put("empty", rows == 0);
        if (singleRow()) hints.put("singleRow", true);
        if (year != null) hints.put("annualScope", Map.of("field", plan.tokens().get(year.field()),
                "mode", year.mode(), "filterSeries", plan.annual().filterSeries()));
        var metrics = plan.metrics().stream().filter(m -> values.containsKey(m.fieldId()))
                .map(m -> List.of(plan.tokens().get(m.fieldId()), m.aggregation())).toList();
        if (!metrics.isEmpty()) hints.put("metrics", metrics);
        var repeating = plan.metrics().stream().filter(m -> "count_distinct".equals(m.aggregation())
                        && hasDuplicates(m.fieldId())).map(m -> plan.tokens().get(m.fieldId())).toList();
        if (!repeating.isEmpty()) hints.put("repeatedIdentifiers", repeating);
        var groups = new LinkedHashMap<String, String>();
        for (String id : plan.candidateGroups()) {
            Long n = distinct.get(id);
            if (n != null) groups.put(plan.tokens().get(id),
                    n < 2 ? "constant" : n <= 6 ? "few" : n <= MAX_MEMBERS ? "several" : "many");
        }
        if (!groups.isEmpty()) hints.put("groups", groups);
        var unique = plan.groups().stream().filter(this::singleRowPerGroup).map(plan.tokens()::get).toList();
        if (!unique.isEmpty()) hints.put("singleRowPerGroup", unique);
        var missingKeys = missing.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> plan.tokens().get(e.getKey())).toList();
        if (!missingKeys.isEmpty()) hints.put("hasNulls", missingKeys);
        if (buckets > 0) {
            hints.put("time", List.of(plan.tokens().get(plan.time().fieldId()), plan.time().dateStyle(), buckets));
            if (comparison != null) {
                hints.put("comparable", true);
                if (plan.periods().isEmpty() && plan.filters().stream().noneMatch(f -> f.fieldId().equals(plan.time().fieldId())))
                    hints.put("observedPair", true);
            }
        }
        if (!contributors.isEmpty()) hints.put("verifiedSplits", contributors.keySet().stream().map(plan.tokens()::get).toList());
        if (additionalGroup != null) hints.put("additionalGroup", plan.tokens().get(additionalGroup));
        if (comparison != null && contributors.values().stream().anyMatch(rows -> !rows.isEmpty())) {
            if (comparison.difference().signum() == 0) hints.put("balancedChanges", true);
            else if (contributors.values().stream().flatMap(Collection::stream)
                    .anyMatch(c -> c.difference().signum() != comparison.difference().signum())) hints.put("offsets", true);
        }
        if (!plan.requiredMetrics().isEmpty())
            hints.put("requiredMetrics", plan.requiredMetrics().stream().map(plan.tokens()::get).toList());
        if (requestedSplit()) {
            // The review requires both the total change and its breakdown. Supply
            // both shapes up front with exactly the same grain and measure.
            var time = Map.of("fieldId", plan.tokens().get(plan.time().fieldId()), "dateStyle", plan.time().dateStyle());
            var category = Map.of("fieldId", plan.tokens().get(comparisonGroup()));
            var measure = List.of(Map.of("fieldId", plan.tokens().get(plan.primary().fieldId()),
                    "aggregation", plan.primary().aggregation()));
            hints.put("totalTrendView", Map.of("type", "line", "dimensions", List.of(time), "metrics", measure));
            hints.put("comparisonView", Map.of("type", "bar", "dimensions", List.of(time, category), "metrics", measure));
        }
        if (!leaders.isEmpty()) hints.put("verifiedGroups", leaders.keySet().stream().map(plan.tokens()::get).toList());
        if (!limitations.isEmpty()) hints.put("limitations", limitations);
        return hints;
    }
}
