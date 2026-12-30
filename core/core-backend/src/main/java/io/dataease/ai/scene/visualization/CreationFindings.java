package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AnnualSnapshot;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.math.BigDecimal;
import java.util.*;

import static io.dataease.ai.scene.visualization.CreationAnalysisPlan.sameFilters;
import static io.dataease.ai.scene.visualization.CreationComparison.number;

/** Join observations back to the delivered native bindings, never to a title guessed by the model. */
record CreationFindings(List<CreationObservations> observations, int queries, long elapsedMillis, int expected,
                        List<DatasetEntry> selected, Map<String, CreationYear.Request> annualRequests) {
    Set<String> singleRowSources() {
        var sources = new HashSet<String>();
        for (var observation : observations) {
            if (observation.singleRow()) sources.add(observation.plan.alias());
        }
        return sources;
    }

    CreationFindings(List<CreationObservations> observations, int queries, long elapsedMillis, int expected,
                     List<DatasetEntry> selected) {
        this(observations, queries, elapsedMillis, expected, selected, Map.of());
    }

    CreationFindings withAnnualRequests(Map<String, CreationYear.Request> requested) {
        if (requested.isEmpty()) return this;
        var combined = new LinkedHashMap<>(annualRequests);
        combined.putAll(requested);
        return new CreationFindings(observations, queries, elapsedMillis, expected, selected, Map.copyOf(combined));
    }

    CreationFindings(List<CreationObservations> observations, int queries, long elapsedMillis, int expected) {
        this(observations, queries, elapsedMillis, expected, List.of());
    }

    CreationFindings withSelection(List<String> ids, List<Dataset> allowed) {
        var directory = new LinkedHashMap<String, DatasetEntry>();
        for (var source : allowed) directory.put(source.id(), new DatasetEntry(source.id(), source.name()));
        var choices = ids.stream().distinct().map(directory::get).filter(Objects::nonNull).toList();
        return new CreationFindings(observations, queries, elapsedMillis, Math.max(choices.size(), expected), choices, annualRequests);
    }
    static final String RATE_TOTAL_ISSUE = " 多行比率的共同基数未经核实，不能自动求和或取算术平均。"
            + "请保留分类与原始比率，在每组一行时用 max 显示原值并排序，汇总卡可展示极值或移除。"
            + "若作者明确要求算术平均或合计，单独用指标卡展示并在标题中写明算法。";

    private static boolean matches(CreationAnalysisPlan source, Metric observed, Plan page, Chart chart) {
        return chart.limit() == null && binding(source, observed, page, chart);
    }

    // A Top N is the entire result only when the exact grouping was counted
    // under the same filters. Missing members can form an extra (null) bucket.
    static boolean covers(CreationObservations obs, Metric metric, Plan page, Chart chart) {
        if (!binding(obs.plan, metric, page, chart)) return false;
        if (chart.limit() == null) return true;
        if (chart.dimensions().size() != 1 || !verified(obs)) return false;
        var dimension = chart.dimensions().getFirst();
        String id = dimension.fieldId();
        Long count = obs.distinct.get(id);
        return dimension.dateStyle() == null && obs.plan.candidateGroups().contains(id)
                && count != null && count > 0 && count <= chart.limit() && Long.valueOf(0).equals(obs.missing.get(id));
    }

    private static boolean binding(CreationAnalysisPlan source, Metric observed, Plan page, Chart chart) {
        if (!chart.datasetId().equals(source.dataset().id())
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
            if (obs.singleRowPerGroup(id) && binding(obs.plan, obs.plan.primary(), page, chart)) return true;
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
            // A multi-value panel is a single native aggregate read. Include
            // every scalar from that row, including the legend and change slots.
            int limit = obs.singleRow() && page.design() != null && page.design().report() != null
                    ? AnnualSnapshot.MAX_FIELDS : 4;
            for (var chart : page.charts()) {
                if (!Set.of("indicator", "brief").contains(chart.type()) || !chart.dimensions().isEmpty()) continue;
                for (var metric : chart.metrics()) {
                    if (fields.size() >= limit) break;
                    if (plan.tokens().containsKey(metric.fieldId()) && matches(plan, metric, page, chart)
                            && fields.add(metric.fieldId())) extra.add(metric);
                }
            }
            if (!extra.isEmpty()) missing.put(obs, List.copyOf(extra));
        }
        return missing;
    }

    // A report can legitimately choose a different aggregate for its final native
    // chart (e.g. a sum for a composition). Re-read the delivered aggregate rather
    // than attributing an exploratory maximum to that chart. Never change scope.
    Map<String, CreationAnalysisPlan> reportChecks(Plan page, List<Dataset> catalog, Map<String, String> aliases,
                                                   Set<String> pendingSources) {
        if (page.design() == null || page.design().report() == null || !CreationLayoutAgent.eligible(page)) return Map.of();
        var checks = new LinkedHashMap<String, CreationAnalysisPlan>();
        var mixes = new HashSet<String>();
        for (var row : page.design().report().rows())
            for (var panel : row) if ("mix".equals(panel.kind())) mixes.add(panel.plot());
        for (var obs : observations) {
            var prior = obs.plan;
            if (obs.confirmed || obs.rows == null || obs.rows == 0 || obs.values.isEmpty()
                    || !Collections.disjoint(obs.limitations, Set.of("changed", "unavailable", "budget"))
                    || !prior.requiredMetrics().isEmpty()) continue;
            boolean observed = source(obs, page) != null;
            for (var chart : page.charts()) {
                if (chart.metrics().size() != 1 || chart.dimensions().size() != 1
                        || !Set.of("pie", "pie-donut", "bar-horizontal", "bar", "line").contains(chart.type())) continue;
                var metric = chart.metrics().getFirst();
                // A count can be the exploratory primary while the ring shows a
                // sum. An observed total alone cannot certify slice colours.
                if (observed && (!mixes.contains(chart.key()) || prior.primary().fieldId().equals(metric.fieldId())
                        && prior.primary().aggregation().equals(metric.aggregation())
                        && obs.compositions.containsKey(chart.dimensions().getFirst().fieldId()))) continue;
                if (!matches(prior, metric, page, chart)
                        || !mixes.contains(chart.key()) && !obs.values.containsKey(metric.fieldId())) continue;
                var canonical = CreationAnalysisPlan.forChart(chart, catalog, aliases);
                if (canonical == null || canonical.time() != null) continue;
                checks.put(prior.dataset().id(), canonical);
                break;
            }
        }
        // If a planning fragment failed validation, use only an independently
        // validated final binding. Do not alter its filters, limits or measures.
        for (String id : pendingSources) {
            if (observations.stream().anyMatch(obs -> obs.plan.dataset().id().equals(id))) continue;
            var bound = page.charts().stream().filter(chart -> id.equals(chart.datasetId())).toList();
            if (bound.isEmpty() || bound.stream().anyMatch(chart -> chart.limit() != null
                    || !sameFilters(chart.filters(), bound.getFirst().filters()))) continue;
            var chart = bound.getFirst();
            if ("brief".equals(chart.type()) && chart.dimensions().isEmpty() && !chart.metrics().isEmpty()) {
                chart = new Chart(chart.key(), chart.title(), chart.type(), id, List.of(),
                        List.of(chart.metrics().getFirst()), chart.filters(), null, List.of());
            }
            var canonical = CreationAnalysisPlan.forChart(chart, catalog, aliases);
            if (canonical != null && canonical.time() == null && matches(canonical, canonical.primary(), page, chart))
                checks.put(id, canonical.reportScalars(page, bound));
        }
        return checks;
    }

    // Repetition is verified for the filtered source, not for every group in
    // the chart. Expose field references only, never counts or identifier values.
    List<String> repeatedIdentifiers(Plan page, Chart chart) {
        var ids = new LinkedHashSet<String>();
        for (var obs : observations) {
            if (!verified(obs)) continue;
            for (var metric : obs.plan.metrics()) {
                if (!"count_distinct".equals(metric.aggregation()) || !obs.hasDuplicates(metric.fieldId())) continue;
                if (chart.metrics().stream().anyMatch(m -> ("count".equals(m.aggregation())
                        || "count_distinct".equals(m.aggregation()))
                        && (m.fieldId().equals("-1") || m.fieldId().equals(metric.fieldId()))
                        && matches(obs.plan, m, page, chart))) ids.add(metric.fieldId());
            }
        }
        return List.copyOf(ids);
    }

    // Only a single, ungrouped indicator can be held for a second reading of
    // the author's request. The model cannot add bindings or change scope.
    CreationObservations rateCheck(Plan page, Chart chart) {
        if (!"indicator".equals(chart.type()) || !chart.dimensions().isEmpty() || chart.metrics().size() != 1)
            return null;
        var metric = chart.metrics().getFirst();
        for (var obs : observations)
            if (matches(obs.plan, metric, page, chart) && obs.unsupportedRateTotal(metric)) return obs;
        return null;
    }

    void review(Plan page) {
        review(page, false);
    }

    void review(Plan page, boolean beforeDataReview) {
        if (!CreationLayoutAgent.eligible(page)) return;
        CreationYear.reviewDeclared(page, this);
        var issues = new ArrayList<String>();
        for (var obs : observations) {
            // split is grounded in an explicit request. A drill-down chosen only for exploration
            // must not force extra charts onto a page with a different goal.
            var plan = obs.plan;
            CreationYear.review(page, obs);
            // A single-row source cannot yield multiple slices by grouping on
            // a year or an identifier, even if a measure is itself a share.
            if (obs.singleRow() && obs.limitations.isEmpty() && page.charts().stream()
                    .anyMatch(c -> plan.dataset().id().equals(c.datasetId())
                            && ("pie".equals(c.type()) || "pie-donut".equals(c.type())))) {
                throw new InvalidAnswer(plan.alias() + " 已核实只有一条记录，按维度分组只能得到一个扇区。"
                        + "请返回完整修正方案。环图只能绑定有多条分类记录的真实来源。没有这样的来源时，"
                        + "保留各项原值、单位和变化，用 ledger 或 matrix 替换 mix，删除相应的 plot 引用和原生饼图。"
                        + "全部为单行汇总分区时允许 charts 为空数组。常规图表页可改用指标卡和明细。");
            }
            for (var chart : page.charts()) {
                if (!chart.datasetId().equals(plan.dataset().id()) || !sameFilters(plan.filters(), chart.filters())) continue;
                // A limit restricts output groups, not the number of records in each group.
                if (chart.dimensions().stream().anyMatch(d -> d.dateStyle() == null && observations.stream()
                        .anyMatch(o -> o.plan.dataset().id().equals(chart.datasetId()) && o.singleRowPerGroup(d.fieldId())
                                && sameFilters(o.plan.filters(), chart.filters())))) continue;
                for (var m : chart.metrics()) {
                    if (obs.unsupportedRateTotal(m, !chart.dimensions().isEmpty())
                            && (!beforeDataReview || rateCheck(page, chart) == null))
                        issues.add(plan.tokens().get(m.fieldId()) + RATE_TOTAL_ISSUE);
                }
            }
            for (var metric : plan.metrics()) {
                String id = metric.fieldId();
                if (!obs.values.containsKey(id) || page.charts().stream().anyMatch(c -> covers(obs, metric, page, c)))
                    continue;
                if (plan.requiredMetrics().contains(id)) {
                    issues.add("核对 " + plan.alias() + " 明确要求的指标 " + plan.tokens().get(id)
                            + "，使用 " + metric.aggregation() + " 及共同筛选，避免遗漏、重复计数或改用其他聚合。");
                } else if ("count_distinct".equals(metric.aggregation()) && obs.hasDuplicates(id)) {
                    // Same source, filters and identifier, with a proven numerical difference.
                    // Keep intentional row totals and differently scoped charts independent.
                    var occurrences = new Metric(id, "count", null);
                    if (page.charts().stream().anyMatch(c -> matches(plan, occurrences, page, c)))
                        issues.add(plan.tokens().get(id) + " 已实测含重复值。原分析按标识去重，当前却只统计出现次数。"
                                + "请对该对象数使用 count_distinct。若还需统计出现次数，另列 count 并明确标为出现次数。");
                }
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
        if (!issues.isEmpty()) {
            if (observations.stream().anyMatch(CreationObservations::requestedSplit))
                issues.add("按首个维度画总量趋势，按两个维度画分组柱图。复用同一指标、单位、固定筛选和查询目标。"
                        + "全期排名不能代替两期总量趋势或分组变化。保留作者明确指定的内容和数量限制，可替换自行增加的全期汇总图。");
            throw new InvalidAnswer(String.join(" ", issues));
        }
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
        var delivered = new HashSet<String>();
        for (var observation : observations) {
            var report = source(observation, page);
            if (report == null) continue;
            sources.add(report);
            if (verified(observation)) delivered.add(observation.plan.dataset().id());
        }
        var coverage = selected.stream().map(dataset -> {
            var probes = observations.stream().filter(obs -> obs.plan.dataset().id().equals(dataset.id())).toList();
            boolean charted = page.charts().stream().anyMatch(chart -> dataset.id().equals(chart.datasetId()));
            int verified = (int) probes.stream().filter(CreationFindings::verified).count();
            String status;
            if (verified > 0) status = verified == probes.size() && delivered.contains(dataset.id()) ? "verified" : "partial";
            else if (probes.isEmpty()) status = "notProbed";
            else if (probes.stream().anyMatch(o -> o.limitations.contains("budget"))) status = "budget";
            else if (probes.stream().anyMatch(o -> Long.valueOf(0).equals(o.rows))) status = "empty";
            else status = "unavailable";
            return new SourceCoverage(dataset.name(), status, charted, probes.size(), verified);
        }).toList();
        return new CreationAnalysis(List.copyOf(sources), queries, elapsedMillis,
                Math.max(0, expected - delivered.size()), null, null, coverage);
    }

    private static boolean verified(CreationObservations obs) {
        return !obs.values.isEmpty() && Collections.disjoint(obs.limitations, Set.of("unavailable", "budget", "changed"));
    }

    private static final Set<String> SINGLE_VALUE = Set.of("min", "max", "sum", "avg");

    // A verified annual row has exactly one non-null value per required field.
    // Its sum/min/max/avg are equivalent for that field alone. Report the actual
    // card's aggregation and unit even if the probe used another equivalent one.
    private static Metric annualDisplay(CreationObservations obs, Plan page, Metric measured) {
        if (obs.year == null || !obs.singleRow() || !verified(obs)
                || !obs.year.required().contains(measured.fieldId())
                || !SINGLE_VALUE.contains(measured.aggregation())) return measured;
        for (var chart : page.charts()) {
            if (!chart.dimensions().isEmpty()) continue;
            for (var display : chart.metrics()) {
                if (display.fieldId().equals(measured.fieldId()) && SINGLE_VALUE.contains(display.aggregation())
                        && covers(obs, display, page, chart)) return display;
            }
        }
        return measured;
    }

    private SourceAnalysis source(CreationObservations obs, Plan page) {
        var plan = obs.plan;
        var annual = annualRequests.get(plan.dataset().id());
        boolean separateSeries = obs.year == null && annual != null;
        boolean acrossYears = separateSeries && plan.filters().isEmpty();
        var metrics = new ArrayList<ObservedMetric>();
        PeriodChange change = null;
        var leaders = new ArrayList<ObservedGroup>();
        boolean matched = false;
        var checked = new ArrayList<>(plan.metrics());
        checked.addAll(obs.additionalMetrics);
        for (Metric measured : checked) {
            var metric = annualDisplay(obs, page, measured);
            var bound = page.charts().stream().filter(chart -> covers(obs, metric, page, chart))
                    .filter(chart -> obs.year == null || chart.dimensions().isEmpty())
                    .filter(chart -> !separateSeries || !chart.dimensions().isEmpty()).toList();
            if (bound.isEmpty()) continue;
            matched = true;
            // Keep the historical row and missing-value checks. A sum, a maximum
            // or a leading member across years is not a value from the card's year.
            // A categorical year may be reported as an optional time grain.
            // Inspect the final native axes too, even if that probe was totals-only.
            if (acrossYears && (plan.groups().contains(annual.field()) || bound.stream()
                    .flatMap(c -> c.dimensions().stream()).anyMatch(d -> d.fieldId().equals(annual.field())))) continue;
            var value = obs.values.get(metric.fieldId());
            if (value == null) continue;
            var chart = bound.stream().filter(c -> c.dimensions().isEmpty()).findFirst().orElse(bound.getFirst());
            var display = chart.metrics().stream().filter(m -> m.fieldId().equals(metric.fieldId())
                    && m.aggregation().equals(metric.aggregation())).findFirst().orElseThrow();
            var scale = Scale.forMetric(plan.field(metric.fieldId()), display);
            String name = plan.field(metric.fieldId()).name();
            if (!obs.unsupportedRateTotal(display))
                metrics.add(new ObservedMetric(name, metric.aggregation(), scale.format(value), scale.unit));
            if (!measured.equals(plan.primary())) continue;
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
        var filters = new ArrayList<ObservedFilter>();
        for (var f : plan.filters()) filters.add(new ObservedFilter(plan.field(f.fieldId()).name(), f.operator(), f.values()));
        if (obs.year != null) filters.add(new ObservedFilter(plan.field(obs.year.field()).name(),
                obs.year.dynamic() ? "latestComplete" : "eq", List.of(obs.year.value())));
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
            return new Scale(unit, AuthoringDisplayUnit.conversion(field.name(), unit, metric.aggregation()).exponent());
        }

        String format(BigDecimal raw) { return raw == null ? null : number(raw.movePointLeft(exponent)); }
    }
}
