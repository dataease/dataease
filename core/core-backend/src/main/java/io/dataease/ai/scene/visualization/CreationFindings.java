package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.math.BigDecimal;
import java.util.*;

import static io.dataease.ai.scene.visualization.CreationAnalysisPlan.sameFilters;
import static io.dataease.ai.scene.visualization.CreationComparison.number;

/** Join observations back to the delivered native bindings, never to a title guessed by the model. */
record CreationFindings(List<CreationObservations> observations, int queries, long elapsedMillis, int expected) {
    private static final Map<String, Integer> UNITS = Map.of("千", 3, "万", 4, "百万", 6, "亿", 8, "K", 3, "M", 6, "B", 9);

    private static boolean matches(CreationAnalysisPlan source, Metric observed, Plan page, Chart chart) {
        if (chart.limit() != null || !chart.datasetId().equals(source.dataset().id())
                || !sameFilters(source.filters(), chart.filters())) return false;
        if (page.queries().stream().anyMatch(q -> !q.defaults().isEmpty() && q.targets().contains(chart.key()))) return false;
        return chart.metrics().stream().anyMatch(m -> m.fieldId().equals(observed.fieldId())
                && m.aggregation().equals(observed.aggregation()));
    }

    /** The checked distribution and the native chart must describe the same population
     * and grouping. No samples, labels, amounts or exact counts leave the query layer. */
    boolean singleRowPerGroup(Plan page, Chart chart) {
        if (chart.dimensions().size() != 1) return false;
        var dimension = chart.dimensions().getFirst();
        if (dimension.dateStyle() != null && !dimension.dateStyle().isBlank()) return false;
        var id = dimension.fieldId();
        for (var obs : observations) {
            if (obs.rows == null || obs.rows < 2 || !obs.leaders.containsKey(id)
                    || !obs.rows.equals(obs.distinct.get(id)) || !Long.valueOf(0).equals(obs.missing.get(id))
                    || obs.limitations.contains("changed") || obs.limitations.contains("unavailable")) continue;
            if (matches(obs.plan, obs.plan.primary(), page, chart)) return true;
        }
        return false;
    }

    /** A local chart condition must never become the subtitle of the whole page. */
    static String sharedScope(Plan page, String quote) {
        if (quote == null || quote.isBlank() || quote.length() > 32 || quote.chars().anyMatch(Character::isISOControl)
                || page.charts().isEmpty()) return null;
        var first = page.charts().getFirst();
        if (first.filters().isEmpty() || first.filters().stream().anyMatch(f ->
                !Set.of("eq", "in").contains(f.operator()) || f.values().isEmpty()
                        || f.values().stream().anyMatch(value -> !quote.contains(value)))) return null;
        return page.charts().stream().allMatch(c -> first.datasetId().equals(c.datasetId())
                && sameFilters(first.filters(), c.filters())) ? quote : null;
    }

    // A presentation-only follow-up can keep the original subtitle. A changed scope
    // must not carry a caption that described the previous page's common filter.
    static PageDesign retainedDesign(Plan previous, Plan current, String quote) {
        var design = previous == null ? null : previous.design();
        if (design == null || sharedScope(previous, design.caption()) == null
                || sharedScope(current, design.caption()) != null) return design;
        return new PageDesign(design.version(), design.pattern(), design.composition(), design.intensity(),
                design.accent(), sharedScope(current, quote), design.marks(), design.asset(),
                design.palettePattern(), design.cardImages(), design.effects(), design.report());
    }

    private static boolean temporal(Chart chart, Dimension axis) {
        return axis != null && chart.dimensions().stream().anyMatch(dim ->
                dim.fieldId().equals(axis.fieldId()) && Objects.equals(axis.dateStyle(), dim.dateStyle()));
    }

    // The planner may focus on a change while the authoring step adds more KPIs.
    // Only supplement simple, fully authorized indicators at the exact observed scope.
    Map<CreationObservations, List<Metric>> missingIndicators(Plan page) {
        if (!CreationLayoutAgent.eligible(page)) return Map.of();
        var missing = new LinkedHashMap<CreationObservations, List<Metric>>();
        for (var obs : observations) {
            var plan = obs.plan;
            if (obs.confirmed || !obs.values.containsKey(plan.primary().fieldId())
                    || obs.limitations.contains("budget") || obs.limitations.contains("unavailable")) continue;
            var fields = new HashSet<String>();
            plan.metrics().forEach(m -> fields.add(m.fieldId()));
            var extra = new ArrayList<Metric>();
            for (var chart : page.charts()) {
                if (fields.size() >= 4) break;
                if (!"indicator".equals(chart.type()) || chart.metrics().size() != 1 || !chart.dimensions().isEmpty()) continue;
                var metric = chart.metrics().getFirst();
                if (plan.tokens().containsKey(metric.fieldId()) && matches(plan, metric, page, chart)
                        && fields.add(metric.fieldId())) extra.add(metric);
            }
            if (!extra.isEmpty()) missing.put(obs, List.copyOf(extra));
        }
        return missing;
    }

    void review(Plan page) {
        if (!CreationLayoutAgent.eligible(page)) return;
        var issues = new ArrayList<String>();
        for (var obs : observations) {
            // split is grounded in an explicit request. A drill-down chosen only for exploration
            // must not force extra charts onto a page with a different goal.
            var plan = obs.plan;
            for (var metric : plan.metrics()) {
                if (plan.requiredMetrics().contains(metric.fieldId()) && obs.values.containsKey(metric.fieldId())
                        && page.charts().stream().noneMatch(chart -> matches(plan, metric, page, chart)))
                    issues.add("核对 " + plan.alias() + " 明确要求的指标 " + plan.tokens().get(metric.fieldId())
                            + "，使用 " + metric.aggregation() + " 及共同筛选，避免遗漏、重复计数或改用其他聚合。");
            }
            if (!obs.requestedSplit()) continue;
            var charts = page.charts().stream().filter(c -> matches(plan, plan.primary(), page, c)).toList();
            if (charts.isEmpty()) {
                issues.add("来源 " + plan.alias() + " 的分期图没有复用核验过的指标、聚合和统计范围。");
                continue;
            }
            var series = charts.stream().filter(c -> temporal(c, plan.time())).toList();
            var missing = new ArrayList<String>();
            if (series.stream().noneMatch(c -> c.dimensions().size() == 1)) missing.add("仅按时间分组的总量趋势");
            if (series.stream().noneMatch(c -> c.dimensions().stream().anyMatch(d -> obs.comparisonGroup().equals(d.fieldId()))))
                missing.add("按时间和分类分组的分期对比");
            if (!missing.isEmpty()) issues.add("来源 " + plan.alias() + " 缺少" + String.join("、", missing) + "。");
        }
        if (!issues.isEmpty())
            throw new InvalidAnswer(String.join(" ", issues)
                    + "有 analysisProfile.comparisonView 时按首个维度画总量趋势，按两个维度画分组柱图。"
                    + "复用同一指标、单位、固定筛选和查询目标。全期排名不能代替两期总量趋势或分组变化。"
                    + "保留作者明确指定的内容和数量限制，可替换自行增加的全期汇总图。");
    }

    String sparseComparison(Plan page) {
        for (var obs : observations) {
            if (!obs.requestedSplit() || obs.buckets > 3) continue;
            var plan = obs.plan;
            for (var chart : page.charts()) {
                if (temporal(chart, plan.time()) && matches(plan, plan.primary(), page, chart)
                        && chart.dimensions().stream().anyMatch(d -> obs.comparisonGroup().equals(d.fieldId()))) return chart.key();
            }
        }
        return null;
    }

    List<String> focus(Plan page) {
        var charts = new LinkedHashSet<String>();
        for (var obs : observations) {
            var plan = obs.plan;
            if (!obs.leaders.isEmpty()) {
                page.charts().stream().filter(chart -> matches(plan, plan.primary(), page, chart)
                        && chart.dimensions().size() == 1 && obs.leaders.containsKey(chart.dimensions().getFirst().fieldId()))
                        .map(Chart::key).forEach(charts::add);
            }
            if (obs.comparison == null) continue;
            var trends = page.charts().stream().filter(chart -> temporal(chart, plan.time())
                    && matches(plan, plan.primary(), page, chart)).toList();
            if (obs.requestedSplit()) trends.stream().filter(chart -> chart.dimensions().stream()
                    .anyMatch(d -> obs.comparisonGroup().equals(d.fieldId()))).map(Chart::key).forEach(charts::add);
            for (var chart : trends) {
                if (chart.dimensions().stream().anyMatch(d -> obs.contributors.containsKey(d.fieldId())))
                    charts.add(chart.key());
            }
            trends.stream().map(Chart::key).forEach(charts::add);
        }
        return charts.stream().limit(3).toList();
    }

    private static boolean groupedTotal(Chart chart, String dimension) {
        return chart.dimensions().size() == 1 && chart.metrics().size() == 1
                && dimension.equals(chart.dimensions().getFirst().fieldId());
    }

    /** Label the actual grouping, without classifying the author's text or rewriting an authored title. */
    Plan scopeTitles(Plan page, String request, String allPeriods) {
        if (!CreationLayoutAgent.eligible(page)) return page;
        var charts = new ArrayList<>(page.charts());
        boolean changed = false;
        for (int i = 0; i < charts.size(); i++) {
            var chart = charts.get(i);
            if (request.contains(chart.title()) || chart.title().contains(allPeriods)) continue;
            String dimension = observations.stream().filter(obs -> obs.requestedSplit()
                            && matches(obs.plan, obs.plan.primary(), page, chart) && temporal(chart, obs.plan.time()))
                    .flatMap(obs -> chart.dimensions().stream().filter(d -> obs.contributors.containsKey(d.fieldId()))
                            .map(d -> obs.plan.field(d.fieldId()).name())).findFirst().orElse(null);
            boolean total = observations.stream().anyMatch(obs -> obs.comparison != null
                    && obs.contributors.keySet().stream().anyMatch(id -> groupedTotal(chart, id))
                    && matches(obs.plan, obs.plan.primary(), page, chart));
            if (!total && (dimension == null || chart.title().contains(dimension))) continue;
            String title = (total ? allPeriods : dimension) + " · " + chart.title();
            if (title.length() > 100) continue;
            charts.set(i, new Chart(chart.key(), title, chart.type(), chart.datasetId(), chart.dimensions(),
                    chart.metrics(), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit()));
            changed = true;
        }
        return changed ? page.withCharts(List.copyOf(charts)) : page;
    }

    CreationAnalysis report(Plan page) {
        if (!CreationLayoutAgent.eligible(page)) return null;
        var sources = new ArrayList<SourceAnalysis>();
        for (var observation : observations) {
            var report = source(observation, page);
            if (report != null) sources.add(report);
        }
        return new CreationAnalysis(List.copyOf(sources), queries, elapsedMillis, Math.max(0, expected - sources.size()));
    }

    private static SourceAnalysis source(CreationObservations obs, Plan page) {
        var plan = obs.plan;
        var metrics = new ArrayList<ObservedMetric>();
        PeriodChange change = null;
        var leaders = new ArrayList<ObservedGroup>();
        boolean matched = false;
        var checked = new ArrayList<>(plan.metrics());
        checked.addAll(obs.additionalMetrics);
        for (Metric metric : checked) {
            var bound = page.charts().stream().filter(chart -> matches(plan, metric, page, chart)).toList();
            if (bound.isEmpty()) continue;
            matched = true;
            var value = obs.values.get(metric.fieldId());
            if (value == null) continue;
            var chart = bound.stream().filter(c -> "indicator".equals(c.type())).findFirst().orElse(bound.getFirst());
            var display = chart.metrics().stream().filter(m -> m.fieldId().equals(metric.fieldId())
                    && m.aggregation().equals(metric.aggregation())).findFirst().orElseThrow();
            var scale = Scale.forMetric(plan.field(metric.fieldId()), display);
            String name = plan.field(metric.fieldId()).name();
            metrics.add(new ObservedMetric(name, metric.aggregation(), scale.format(value), scale.unit));
            if (!metric.equals(plan.primary())) continue;
            if (obs.comparison != null) change = change(obs, name, scale);
            var rankings = new LinkedHashMap<>(obs.leaders);
            obs.overall.forEach((id, leader) -> {
                if (bound.stream().anyMatch(c -> groupedTotal(c, id))) rankings.put(id, leader);
            });
            rankings.forEach((id, leader) -> leaders.add(new ObservedGroup(plan.field(id).name(), leader.label(),
                    name, scale.format(leader.value()), scale.unit, leader.share(), leader.tied())));
        }
        if (!matched) return null;
        var fields = new ArrayList<ProfileField>();
        var ids = new LinkedHashSet<>(obs.missing.keySet());
        ids.addAll(obs.distinct.keySet());
        for (var key : ids) fields.add(new ProfileField(plan.field(key).name(),
                Objects.toString(obs.missing.get(key), null), Objects.toString(obs.distinct.get(key), null)));
        var filters = plan.filters().stream().map(f -> new ObservedFilter(plan.field(f.fieldId()).name(),
                f.operator(), f.values())).toList();
        String time = plan.time() == null ? null : plan.field(plan.time().fieldId()).name();
        return new SourceAnalysis(plan.dataset().name(), filters, Objects.toString(obs.rows, null), fields, metrics,
                time, obs.first, obs.last, change, List.copyOf(leaders), List.copyOf(obs.limitations));
    }

    private static PeriodChange change(CreationObservations obs, String name, Scale scale) {
        var c = obs.comparison;
        var contributions = new ArrayList<GroupChange>();
        obs.contributors.forEach((id, list) -> list.forEach(member -> contributions.add(
                new GroupChange(obs.plan.field(id).name(), member.label(), scale.format(member.before()),
                        scale.format(member.after()), scale.format(member.difference()), member.share()))));
        return new PeriodChange(name, scale.unit, c.from(), c.to(), scale.format(c.before()), scale.format(c.after()),
                scale.format(c.difference()), c.growth(), contributions);
    }

    private record Scale(String unit, int exponent) {
        static Scale forMetric(Field field, Metric metric) {
            String unit = Objects.toString(metric.unit(), "");
            boolean sourceUnit = AuthoringDisplayUnit.alreadyIn(field.name(), unit, metric.aggregation());
            if ("%".equals(unit)) {
                Boolean points = field.percentPoints() != null ? field.percentPoints() : metric.percentPoints();
                if (points == null && sourceUnit) points = true;
                return points == null ? new Scale("", 0) : new Scale(unit, points ? 0 : -2);
            }
            if (sourceUnit) return new Scale(unit, 0);
            for (var entry : UNITS.entrySet()) {
                if (!unit.startsWith(entry.getKey())) continue;
                if (entry.getKey().matches("[KMB]") && unit.length() > 1 && Character.isLetter(unit.charAt(1))
                        && unit.charAt(1) < 128) continue;
                return new Scale(unit, entry.getValue());
            }
            return new Scale(unit, 0);
        }

        String format(BigDecimal raw) { return raw == null ? null : number(raw.movePointLeft(exponent)); }
    }
}
