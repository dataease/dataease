package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/** A journey counts entries at each stage. Its stages can contain the same people. */
record StageMeasure(String group, String metric, boolean funnel, List<String> columns) {
    StageMeasure(String group, String metric, boolean funnel) {
        this(group, metric, funnel, List.of());
    }

    boolean wide() {
        return !columns.isEmpty();
    }

    // Only a wide table can represent the individual steps as independent
    // measures. A second opinion can remove a conflicting stage constraint,
    // never add a field, filter, query, or aggregation.
    record Candidate(ObjectNode proposal, int index, String dimension, String metric,
                     Map<String, String> measures) {
        String confirm(JsonNode verdict) {
            if (!"columns".equals(verdict.path("storage").textValue())) return null;
            var columns = verdict.path("columns");
            if (!columns.isArray() || columns.size() < 2 || columns.size() > measures.size()) return null;
            var selected = new LinkedHashSet<String>();
            for (var key : columns) {
                if (!key.isTextual()) return null;
                String field = key.textValue();
                // A provider can echo display names. Require exactly one
                // pre-authorized match, including collisions with aliases.
                var matched = measures.entrySet().stream()
                        .filter(e -> e.getKey().equals(field) || e.getValue().equals(field))
                        .map(Map.Entry::getKey).toList();
                if (matched.size() != 1 || !selected.add(matched.getFirst())) return null;
            }
            if (!selected.contains(metric)) return null;
            ObjectNode copy = proposal.deepCopy();
            var source = (ObjectNode) copy.path("sources").path(index);
            String group = source.path("stages").path(0).textValue();
            var ordered = source.putArray("stages").add(group).add(metric).add("columns").addArray();
            selected.forEach(ordered::add);
            return copy.toString();
        }
    }

    static Candidate candidate(ObjectNode proposal, List<Dataset> datasets, Map<String, String> aliases, String request) {
        var sources = proposal.path("sources");
        if (!sources.isArray() || sources.size() > CreationAnalysisPlan.MAX_SOURCES * 2) return null;
        for (int i = 0; i < sources.size(); i++) {
            var node = sources.get(i);
            var stages = node.path("stages");
            var metrics = node.path("metrics");
            // A paraphrase cannot authorize a new grouping. It can still
            // prompt a check for an incorrectly classified dimension.
            if (!stages.isArray() || stages.size() != 4 || request == null || request.isBlank()
                    || !Set.of("compare", "funnel").contains(stages.path(2).asText(""))
                    || !metrics.isArray() || metrics.size() < 2 || metrics.size() > 12) continue;
            var source = node.path("dataset").asText("");
            if (!source.matches("D[0-9]+")) continue;
            var ds = datasets.stream().filter(d -> d.id().equals(aliases.get(source))).findFirst().orElse(null);
            if (ds == null) continue;
            var fields = new HashMap<String, String>();
            for (var field : ds.fields()) fields.put(field.id(), field.name());
            String group = stages.path(0).asText("");
            if (!group.startsWith(source + "F")) continue;
            String name = fields.get(aliases.get(group));
            if (name == null) continue;
            var quantities = new LinkedHashMap<String, String>();
            for (var pair : metrics) {
                var key = pair.path(0).asText("");
                if (!key.startsWith(source + "F") || !"sum".equals(pair.path(1).asText())) continue;
                String label = fields.get(aliases.get(key));
                if (label != null) quantities.put(key, label);
            }
            String metric = stages.path(1).asText("");
            if (quantities.size() >= 2 && quantities.containsKey(metric))
                return new Candidate(proposal, i, name, metric, Map.copyOf(quantities));
        }
        return null;
    }

    static StageMeasure read(JsonNode raw, Map<String, Field> fields, List<String> groups,
                             List<Metric> metrics, String request) {
        if (!raw.isArray() || raw.size() != 4) return null;
        var dimension = fields.get(raw.get(0).asText(""));
        var value = fields.get(raw.get(1).asText(""));
        if (dimension == null || value == null || !groups.contains(dimension.id())
                || metrics.stream().noneMatch(m -> value.id().equals(m.fieldId()) && "sum".equals(m.aggregation())))
            return null;
        if ("columns".equals(raw.get(2).textValue())) {
            var ordered = orderedSteps(raw.get(3), fields, metrics);
            if (!ordered.contains(value.id())) return null;
            return new StageMeasure(dimension.id(), value.id(), false, ordered);
        }
        if (!Set.of("compare", "funnel").contains(raw.get(2).asText(""))
                || !VisualizationIntentRouter.quoted(raw.get(3), request)) return null;
        return new StageMeasure(dimension.id(), value.id(), "funnel".equals(raw.get(2).textValue()));
    }

    private static List<String> orderedSteps(JsonNode columns, Map<String, Field> fields, List<Metric> metrics) {
        if (!columns.isArray() || columns.size() < 2 || columns.size() > metrics.size()) return List.of();
        var ordered = new LinkedHashSet<String>();
        for (var column : columns) {
            var field = fields.get(column.asText(""));
            if (field == null || !ordered.add(field.id()) || metrics.stream()
                    .noneMatch(m -> field.id().equals(m.fieldId()) && "sum".equals(m.aggregation()))) return List.of();
        }
        return List.copyOf(ordered);
    }

    static StageMeasure resolve(JsonNode source, Map<String, Field> fields, List<String> groups,
                                List<Metric> metrics, String request) {
        var proposed = source.path("stageColumns");
        if (proposed.isArray() && proposed.size() == 2 && VisualizationIntentRouter.quoted(proposed.get(1), request)) {
            var steps = orderedSteps(proposed.get(0), fields, metrics);
            if (!steps.isEmpty())
                return new StageMeasure(groups.isEmpty() ? null : groups.getFirst(), steps.getFirst(), false, steps);
        }
        return read(source.path("stages"), fields, groups, metrics, request);
    }

    static StageMeasure merge(StageMeasure first, StageMeasure second, Set<String> fields) {
        if (first == null) return second != null && fields.contains(second.metric) ? second : null;
        return second == null || first.equals(second) ? first : null;
    }

    List<String> aliases(Map<String, String> tokens) {
        if (wide()) return columns.stream().map(tokens::get).toList();
        return List.of(tokens.get(group), tokens.get(metric), funnel ? "funnel" : "compare");
    }

    private boolean breakdown(Chart chart) {
        return chart.dimensions().stream().anyMatch(d -> group.equals(d.fieldId()));
    }

    private static InvalidAnswer mismatch() {
        return new InvalidAnswer("请保留完整的分阶段比较。逐阶段计数不能跨阶段汇总，每张相关图都须"
                + "按 stages 中的阶段维度分组，或只统计作者明确指定的一个阶段。阶段内数量用 sum，"
                + "禁止用 max 或平均数替代阶段总数。删除错误的全量指标卡。"
                + "阶段趋势按[时间,阶段]分组，另一分类比较按[该分类,阶段]分组。"
                + "不要再补跨阶段的[时间,该分类]图。要做漏斗时使用 funnel（一个阶段维度和一个数量指标）。");
    }

    // An extra time × segment line would add the same people across stages.
    // Omit it only if both projections survive independently. The regular
    // stage review below must still group every remaining plot correctly.
    static Plan omitRedundantTrends(Plan plan, CreationFindings findings) {
        if (plan.design() != null || !plan.queries().isEmpty()) return plan;
        var redundant = new HashSet<String>();
        for (var observation : findings.observations()) {
            var source = observation.plan;
            var stages = source.stages();
            if (stages == null || stages.wide() || !source.periods().isEmpty()
                    || !source.requiredTime() || source.time() == null || source.split() != null) continue;
            var same = plan.charts().stream().filter(c -> source.dataset().id().equals(c.datasetId())
                    && c.limit() == null && c.slot() == null && c.questions().isEmpty()
                    && c.filters().equals(source.filters()) && c.metrics().size() == 1
                    && stages.metric.equals(c.metrics().getFirst().fieldId())
                    && "sum".equals(c.metrics().getFirst().aggregation())).toList();
            if (same.stream().noneMatch(c -> stages.breakdown(c) && c.dimensions().size() == 1
                    && Set.of("funnel", "bar", "bar-horizontal").contains(c.type()))) continue;
            var trends = same.stream().filter(c -> Set.of("line", "area").contains(c.type())
                    && c.dimensions().size() == 2 && c.dimensions().getFirst().fieldId().equals(source.time().fieldId())
                    && Objects.equals(c.dimensions().getFirst().dateStyle(), source.time().dateStyle())).toList();
            if (trends.stream().noneMatch(stages::breakdown)) continue;
            for (var line : trends) {
                String segment = line.dimensions().getLast().fieldId();
                if (stages.group.equals(segment) || !source.groups().contains(segment)
                        || source.series().stream().anyMatch(s -> segment.equals(s.group()))) continue;
                if (same.stream().anyMatch(c -> Set.of("bar", "bar-horizontal").contains(c.type())
                        && (c.dimensions().size() == 1 || c.dimensions().size() == 2 && stages.breakdown(c))
                        && c.dimensions().stream().anyMatch(d -> segment.equals(d.fieldId())))) redundant.add(line.key());
            }
        }
        if (redundant.isEmpty()) return plan;
        return plan.withContent(plan.charts().stream().filter(c -> !redundant.contains(c.key())).toList(), plan.queries());
    }

    // The proposal has already passed the native binding validator. Never invent
    // a stage predicate, change an explicit row or use the title to infer the scope.
    static Plan review(Plan plan, CreationFindings findings) {
        for (var observation : findings.observations()) {
            var source = observation.plan;
            if (source.stages() == null || !source.periods().isEmpty()) continue;
            plan = source.stages().review(plan, source);
        }
        return plan;
    }

    // Use the verified stage order on an automatic headline row. Never project
    // a partial query onto a new card, or invent an aggregation from a label.
    private Plan orderCards(Plan plan, CreationAnalysisPlan source) {
        if (plan.design() == null || plan.design().report() == null || columns.size() > 6) return plan;
        var rows = new ArrayList<>(plan.design().report().rows());
        var headlines = rows.stream().filter(r -> !r.isEmpty() && r.stream().allMatch(p -> "card".equals(p.kind()))).toList();
        if (headlines.size() != 1) return plan;
        var row = headlines.getFirst();
        var cards = new HashMap<String, ScreenPanel>();
        var byKey = new LinkedHashMap<String, Chart>();
        for (var c : plan.charts()) byKey.put(c.key(), c);
        for (var panel : row) {
            var c = byKey.get(panel.key());
            if (c == null || !"brief".equals(c.type()) || c.slot() != null || !c.dimensions().isEmpty()) return plan;
            if (c.metrics().size() != 1 || !source.dataset().id().equals(c.datasetId()) || !source.filters().equals(c.filters()))
                continue;
            var metric = c.metrics().getFirst();
            if (columns.contains(metric.fieldId()) && "sum".equals(metric.aggregation())
                    && cards.put(metric.fieldId(), panel) != null) return plan;
        }
        if (cards.isEmpty() || row.size() + columns.size() - cards.size() > 6) return plan;
        var added = new ArrayList<String>();
        for (var field : columns) {
            if (cards.containsKey(field)) continue;
            var measure = source.metrics().stream().filter(m -> m.fieldId().equals(field) && "sum".equals(m.aggregation()))
                    .findFirst().orElse(null);
            String key = "step" + (columns.indexOf(field) + 1);
            if (measure == null || byKey.containsKey(key)) return plan;
            String label = name(source, field);
            if (label.isBlank() || label.length() > 36) return plan;
            byKey.put(key, new Chart(key, label, "brief", source.dataset().id(), List.of(), List.of(measure),
                    source.filters(), null, List.of()));
            cards.put(field, new ScreenPanel("card", key, null, null, null, 1,
                    List.of(new ScreenValue(0, null, null, label, null, null)), null, null));
            added.add(key);
        }
        var ordered = new ArrayList<ScreenPanel>();
        columns.forEach(id -> ordered.add(cards.get(id)));
        row.stream().filter(p -> !cards.containsValue(p)).forEach(ordered::add);
        if (row.equals(ordered)) return plan;
        var queries = new ArrayList<Query>();
        for (var q : plan.queries()) {
            if (!added.isEmpty() && q.datasetId().equals(source.dataset().id())) {
                for (var c : plan.charts())
                    if (q.datasetId().equals(c.datasetId()) && !q.targets().contains(c.key())) return plan;
                var targets = new ArrayList<>(q.targets());
                targets.addAll(added);
                q = new Query(q.key(), q.title(), q.datasetId(), q.fieldId(), q.control(),
                        List.copyOf(targets), q.defaults(), q.row());
            }
            queries.add(q);
        }
        rows.set(rows.indexOf(row), List.copyOf(ordered));
        return ScreenCoverageReview.withRows(plan.withContent(List.copyOf(byKey.values()), List.copyOf(queries)), rows);
    }

    // Each step is its own metric. A funnel of the categories of one
    // step misrepresents peers as a sequence, even when its counts agree.
    private Plan compareCategories(Plan plan, CreationAnalysisPlan source) {
        var charts = new ArrayList<>(plan.charts());
        var corrected = new HashSet<String>();
        for (int i = 0; i < charts.size(); i++) {
            var c = charts.get(i);
            if (!source.dataset().id().equals(c.datasetId()) || !"funnel".equals(c.type())
                    || !breakdown(c) || c.metrics().size() != 1 || !c.questions().isEmpty()
                    || !columns.contains(c.metrics().getFirst().fieldId()) || !c.filters().containsAll(source.filters()))
                continue;
            String title = name(source, group) + " · " + name(source, c.metrics().getFirst().fieldId());
            var report = plan.design() == null ? null : plan.design().report();
            if (c.slot() != null || title.length() > 100 || plan.design() != null && (report == null
                    || report.rows().stream().flatMap(List::stream).noneMatch(p ->
                            "plot".equals(p.kind()) && c.key().equals(p.plot()))))
                throw new InvalidAnswer("阶段量各占一列，请用有序指标卡展示。横向分类只能比较各类别，不可当作漏斗阶段。");
            // Match an existing comparison of these categories when possible.
            // Horizontal labels leave the full short name visible in narrow panels.
            String orientation = plan.charts().stream().filter(peer -> c.datasetId().equals(peer.datasetId())
                    && breakdown(peer) && Set.of("bar-horizontal", "bar").contains(peer.type()))
                    .map(Chart::type).findFirst().orElse("bar-horizontal");
            charts.set(i, new Chart(c.key(), title, orientation, c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), null, c.questions(), c.slot(), c.limit()));
            corrected.add(c.key());
        }
        if (corrected.isEmpty()) return plan;
        var revised = plan.withContent(List.copyOf(charts), plan.queries());
        if (plan.design() == null) return revised;
        // Labels belonging to a rejected funnel can imply a false progression.
        var rows = plan.design().report().rows().stream().map(row -> row.stream().map(p ->
                corrected.contains(p.plot()) ? new ScreenPanel(p.kind(), p.key(), p.plot(), null, null,
                        p.weight(), p.values(), null, null) : p).toList()).toList();
        var result = ScreenCoverageReview.withRows(revised, rows);
        return CreationDesignAgent.inherit(result, result.design());
    }

    private static String name(CreationAnalysisPlan source, String field) {
        return source.dataset().fields().stream().filter(f -> f.id().equals(field))
                .map(Field::name).findFirst().orElseThrow();
    }

    private Plan review(Plan plan, CreationAnalysisPlan source) {
        if (wide()) return orderCards(group == null ? plan : compareCategories(plan, source), source);
        var touched = new ArrayList<Chart>();
        for (var chart : plan.charts()) {
            if (!source.dataset().id().equals(chart.datasetId()) || !chart.filters().containsAll(source.filters())
                    || CreationContentReview.fixedValue(chart, group)) continue;
            for (var measure : chart.metrics()) {
                if (!metric.equals(measure.fieldId())) continue;
                // A peak on a grouped supplementary plot can be intentional.
                // It cannot fulfil a stage total or bypass the grouping guard.
                if ("sum".equals(measure.aggregation())) {
                    touched.add(chart);
                    break;
                }
                if ("funnel".equals(chart.type()) || !breakdown(chart)) throw mismatch();
            }
        }
        if (touched.isEmpty()) return plan;
        var summary = touched.stream().filter(c -> breakdown(c) && c.dimensions().size() == 1
                && c.metrics().size() == 1 && c.limit() == null && c.filters().equals(source.filters())
                && Set.of("funnel", "bar", "bar-horizontal").contains(c.type())).findFirst().orElse(null);
        if (funnel && summary == null) throw mismatch();
        var dropped = new HashSet<String>();
        var grouped = new HashSet<String>();
        for (var chart : touched) {
            if (breakdown(chart)) continue;
            // Complete a missing series only when an independently bound chart
            // confirms the same stage, measure and population. Keep explicit
            // filters, ranked subsets and hand-placed slots out of this repair.
            if (summary != null && chart.slot() == null && chart.limit() == null
                    && chart.filters().equals(summary.filters()) && chart.metrics().size() == 1
                    && chart.dimensions().size() == 1 && chart.questions().isEmpty()
                    && Set.of("line", "bar", "bar-horizontal", "area").contains(chart.type())) {
                grouped.add(chart.key());
                continue;
            }
            // A stage chart already presents every part. Remove only an
            // automatic, unsliced duplicate KPI. Re-plan ambiguous cases.
            if (summary == null || !"indicator".equals(chart.type()) || chart.slot() != null
                    || plan.design() != null || !chart.filters().equals(summary.filters())) throw mismatch();
            dropped.add(chart.key());
        }
        boolean convert = funnel && !"funnel".equals(summary.type());
        if (dropped.isEmpty() && grouped.isEmpty() && !convert) return plan;
        if (plan.design() != null) throw mismatch();
        var charts = new ArrayList<Chart>();
        for (var c : plan.charts()) {
            if (dropped.contains(c.key())) continue;
            if (grouped.contains(c.key())) {
                var value = c.metrics().getFirst();
                // An ordering by the old cross-stage total is no longer valid.
                var count = new Metric(value.fieldId(), value.aggregation(), value.unit(), value.percentPoints());
                var dimensions = List.of(c.dimensions().getFirst(), new Dimension(group, null));
                c = new Chart(c.key(), c.title(), c.type(), c.datasetId(), dimensions, List.of(count),
                        c.filters(), c.basis(), c.questions());
            }
            if (convert && summary == c) c = new Chart(c.key(), c.title(), "funnel", c.datasetId(), c.dimensions(),
                    c.metrics(), c.filters(), c.basis(), c.questions(), c.slot(), c.limit());
            charts.add(c);
        }
        var queries = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var targets = query.targets().stream().filter(k -> !dropped.contains(k)).toList();
            if (targets.isEmpty()) throw mismatch();
            queries.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), query.control(),
                    targets, query.defaults(), query.row()));
        }
        return plan.withContent(List.copyOf(charts), List.copyOf(queries));
    }
}
