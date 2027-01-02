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
    // This matches ordinal prefixes in verified member labels, never the author's sentence.
    private static final java.util.regex.Pattern ORDINAL = java.util.regex.Pattern.compile(
            "^(?:[一二三四五六七八九十百]+|[0-9]{1,3})(?:[、）)]\\s*|[.．]\\s+)(\\S.*)$");

    // Resolve an explicitly requested category only after the original literal
    // has passed scope review. No fuzzy search, negative predicates or partial samples.
    Plan resolveMembers(Plan page, String request) {
        if (request == null || observations.isEmpty() || !CreationLayoutAgent.eligible(page)) return page;
        var charts = new ArrayList<Chart>();
        for (var chart : page.charts()) {
            var scope = chart.filters();
            if (scope == null || scope.isEmpty()) {
                charts.add(chart);
                continue;
            }
            var filters = scope.stream().map(f -> resolveMember(chart, f, request)).toList();
            charts.add(scope.equals(filters) ? chart : new Chart(chart.key(), chart.title(), chart.type(),
                    chart.datasetId(), chart.dimensions(), chart.metrics(), filters, chart.basis(),
                    chart.questions(), chart.slot(), chart.limit()));
        }
        return charts.equals(page.charts()) ? page : page.withCharts(List.copyOf(charts));
    }

    // A quote about the overall subject need not contain a narrower, separately
    // stated category. Only trust the exact member on the same verified slice.
    boolean verifiedMember(Chart chart, Filter filter, String request) {
        return request != null && filter.values().size() == 1 && filter.values().getFirst().length() >= 2
                && resolveMember(chart, filter, request) != filter;
    }

    private Filter resolveMember(Chart chart, Filter filter, String request) {
        if (!Set.of("eq", "in").contains(filter.operator()) || filter.latestCompleteYear() != null
                || filter.values().size() != 1 || !request.contains(filter.values().getFirst())) return filter;
        var field = filter.fieldId();
        var scope = chart.filters().stream().filter(f -> !f.fieldId().equals(field)).toList();
        if (scope.size() + 1 != chart.filters().size()) return filter;
        Set<String> catalog = null;
        for (var obs : observations) {
            if (!chart.datasetId().equals(obs.plan.dataset().id()) || !obs.plan.periods().isEmpty()
                    || !sameFilters(obs.plan.filters(), scope) || !obs.completeMembers.containsKey(field)
                    || !Collections.disjoint(obs.limitations, Set.of("changed", "unavailable", "budget"))) continue;
            var labels = obs.completeMembers.get(field);
            if (catalog != null && !catalog.equals(labels)) return filter;
            catalog = labels;
        }
        var literal = filter.values().getFirst();
        if (catalog == null || catalog.contains(literal)) return filter;
        String exact = numberedLabels(catalog).get(literal);
        return exact == null ? filter : new Filter(field, filter.operator(), List.of(exact));
    }

    static Map<String, String> numberedLabels(Set<String> catalog) {
        var mapping = new LinkedHashMap<String, String>();
        for (String label : catalog) {
            var numbered = ORDINAL.matcher(label);
            if (!numbered.matches() || mapping.putIfAbsent(numbered.group(1), label) != null) return Map.of();
        }
        return mapping;
    }

    // A single annual bucket, filtered slice or top-one query is not
    // evidence that the source itself contains just one record.
    boolean singleRecord(String datasetId) {
        var facts = observations.stream().filter(o -> o.plan.dataset().id().equals(datasetId)).toList();
        return !facts.isEmpty() && facts.stream().allMatch(o -> verified(o) && o.singleRow()
                && o.limitations.isEmpty());
    }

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
    static final String RATE_TOTAL_ISSUE = " 多行比率的共同基数未经核实，不能自动求和、取算术平均或用极值代替总体比率。"
            + VisualizationRepair.MISSING_FORMULA
            + "自行补充的比率卡换为可核实的总量。分类内只有一条记录时允许按组 max 保留原值。"
            + "作者明确要求极值、算术平均或合计时才单独用指标卡展示并在标题中写明算法。";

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
        return sameFilters(source.filters(), chart.filters()) && sameMeasure(source, observed, page, chart);
    }

    private static boolean sameMeasure(CreationAnalysisPlan source, Metric observed, Plan page, Chart chart) {
        if (!chart.datasetId().equals(source.dataset().id())) return false;
        if (page.queries().stream().anyMatch(q -> !q.defaults().isEmpty() && q.targets().contains(chart.key()))) return false;
        return chart.metrics().stream().anyMatch(m -> m.fieldId().equals(observed.fieldId())
                && m.aggregation().equals(observed.aggregation()));
    }

    // A two-period comparison may show the full timeline or just the two
    // verified buckets. Never reuse this narrower scope for totals or rankings.
    private static boolean comparisonBinding(CreationObservations obs, Plan page, Chart chart) {
        var plan = obs.plan;
        if (matches(plan, plan.primary(), page, chart)) return true;
        if (chart.limit() != null || !obs.verifiedInterval() || !temporal(chart, plan.time())
                || !sameMeasure(plan, plan.primary(), page, chart)) return false;
        var scope = new ArrayList<>(plan.filters());
        scope.add(new Filter(plan.time().fieldId(), "between", plan.periods()));
        return sameFilters(scope, chart.filters());
    }

    boolean multipleRows(Chart chart) {
        return observations.stream().anyMatch(obs -> verified(obs) && obs.rows != null && obs.rows > 1
                && obs.plan.dataset().id().equals(chart.datasetId()) && sameFilters(obs.plan.filters(), chart.filters()));
    }

    /** At least one displayed group has multiple contributing rows. Exact
     * counts, category names and example records stay inside the query layer. */
    boolean repeatedGroup(Plan page, Chart chart) {
        if (chart.limit() != null || chart.dimensions().size() != 1
                || chart.dimensions().getFirst().dateStyle() != null
                || page.queries().stream().anyMatch(q -> !q.defaults().isEmpty() && q.targets().contains(chart.key())))
            return false;
        return observations.stream().anyMatch(obs -> verified(obs) && obs.plan.dataset().id().equals(chart.datasetId())
                && sameFilters(obs.plan.filters(), chart.filters()) && obs.hasDuplicates(chart.dimensions().getFirst().fieldId()));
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
                        || !Set.of("pie", "pie-donut", "bar-horizontal", "bar", "line", "funnel").contains(chart.type())) continue;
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
    List<CreationObservations> rateChecks(Plan page, Chart chart) {
        if (!Set.of("indicator", "brief").contains(chart.type()) || !chart.dimensions().isEmpty()
                || chart.metrics().size() != 1 || singlePeriod(page, chart)) return List.of();
        var metric = chart.metrics().getFirst();
        // One source can be inspected at several grains. The final review
        // visits every observation under these same filters, not just the
        // first one that requested a quote for the scalar aggregation.
        return observations.stream().filter(obs -> matches(obs.plan, metric, page, chart)
                && obs.unsupportedRateTotal(metric)).toList();
    }

    // An annual source can supply both a historical series and cards
    // scoped to one verified year. Do not apply the series row count to
    // a card whose annual predicate will be installed at delivery.
    boolean singlePeriod(Plan page, Chart chart) {
        return chart.dimensions().isEmpty() && observations.stream()
                .anyMatch(o -> CreationYear.singlePeriod(page, chart, o));
    }

    void review(Plan page) {
        review(page, false);
    }

    // A selector or an aggregate cell cannot answer a request for a
    // distribution. Verify again after recovery of an unrelated bad filter.
    void requireBreakdowns(Plan page) {
        if (!CreationLayoutAgent.eligible(page)) return;
        var missing = new LinkedHashSet<String>();
        var separate = new LinkedHashSet<String>();
        for (var obs : observations) {
            if (!verified(obs) || obs.rows == null || obs.rows < 2) continue;
            var source = obs.plan;
            for (var item : source.series()) {
                if (source.time() == null || !obs.values.containsKey(item.metric().fieldId())
                        || obs.distinct.getOrDefault(item.group(), 0L) < 2) continue;
                if (page.charts().stream().noneMatch(c -> groupsBy(c, source, item.group())
                        && temporal(c, source.time()) && matches(source, item.metric(), page, c)))
                    separate.add(source.tokens().get(source.time().fieldId()) + " (" + source.time().dateStyle() + ") × "
                            + source.tokens().get(item.group()) + " → " + source.tokens().get(item.metric().fieldId()));
            }
            for (String field : obs.plan.requestedGroups()) {
                if (obs.distinct.getOrDefault(field, 0L) < 2) continue;
                boolean present = page.charts().stream().anyMatch(c -> groupsBy(c, obs.plan, field));
                if (!present) missing.add(obs.plan.tokens().get(field));
            }
        }
        if (!separate.isEmpty())
            throw new InvalidAnswer("时间和分类需要在同一张图中联合分组：" + String.join("、", separate)
                    + "。时间轴在前、分类系列在后，每个指标一张折线图。也可用含这两个维度与全部对应度量的汇总表。"
                    + "分开的全期排行与总体趋势无法回答该要求，保留既有筛选。");
        if (!missing.isEmpty())
            throw new InvalidAnswer("请核对作者点名的分类比较 " + String.join("、", missing)
                    + "。查询框、总量卡或 matrix 不能展示分组。请在同源原生图表的 dimensions 中使用该字段，"
                    + "保留筛选、度量及时间分组。若用 screen，替换为 plot 并返回完整方案，不用 replacePanels。");
    }

    private static boolean groupsBy(Chart chart, CreationAnalysisPlan source, String field) {
        return source.dataset().id().equals(chart.datasetId()) && !chart.metrics().isEmpty()
                && chart.dimensions().stream().anyMatch(d -> field.equals(d.fieldId()))
                && !CreationContentReview.fixedValue(chart, field);
    }

    // A selector is not a breakdown. If the model omitted one of the quotes,
    // require both a literal field citation and an actual grouped peer before
    // asking for a second look. Never infer a join from matching field names.
    private boolean parallelGroup(Plan page, CreationAnalysisPlan source, String field, String request) {
        String name = source.field(field).name();
        boolean named = CreationContentReview.cited(request, name, false);
        boolean explicit = source.requestedGroups().contains(field);
        if (!explicit && !named) return false;
        for (var peer : observations) {
            if (!verified(peer) || source.dataset().id().equals(peer.plan.dataset().id())) continue;
            for (String id : peer.plan.groups()) {
                if (!name.equals(peer.plan.field(id).name())) continue;
                if (explicit && peer.plan.requestedGroups().contains(id)) return true;
                if (named && page.charts().stream().anyMatch(c -> groupsBy(c, peer.plan, id)
                        && sameFilters(peer.plan.filters(), c.filters()))) return true;
            }
        }
        return false;
    }

    private void checkParallelBreakdowns(Plan page, CreationObservations obs, String request, Set<String> missing) {
        var source = obs.plan;
        if (!verified(obs)) return;
        for (String field : source.groups()) {
            if (obs.distinct.getOrDefault(field, 0L) < 2 || !parallelGroup(page, source, field, request)) continue;
            for (var metric : source.metrics()) {
                if (!"sum".equals(metric.aggregation()) || !obs.values.containsKey(metric.fieldId())) continue;
                var views = page.charts().stream().filter(c -> binding(source, metric, page, c)).toList();
                if (views.stream().anyMatch(c -> c.dimensions().isEmpty())
                        && views.stream().noneMatch(c -> groupsBy(c, source, field)))
                    missing.add(source.tokens().get(field) + " × " + source.tokens().get(metric.fieldId()));
            }
        }
    }

    void reviewGroups(Plan page, String request) {
        if (!CreationLayoutAgent.eligible(page)) return;
        // Request a single semantic recheck instead of coercing an extremum
        // to a sum. A price, a rate or an explicitly requested peak may be correct.
        for (var chart : page.charts()) {
            if (chart.filters().stream().anyMatch(f -> "latest".equals(f.operator()))
                    && chart.metrics().stream().anyMatch(m -> Set.of("max", "min").contains(m.aggregation()))
                    && repeatedGroup(page, chart)) {
                throw new InvalidAnswer("核对 " + chart.key() + " 的聚合。latest 已限定到同一快照日，"
                        + "经查询至少一组当日有多条明细，max/min 只取其中一条。若按不同子类分行记录可加人数、"
                        + "库存等，组内总量须用 sum；明确要极值或非可加的重复值时保留相应口径并说明。不要去掉 latest。");
            }
        }
        var missing = new LinkedHashSet<String>();
        for (var obs : observations) {
            if (obs.rows == null || obs.rows < 2) continue;
            for (var entry : obs.citedMembers.entrySet()) {
                if (page.charts().stream().noneMatch(c -> c.datasetId().equals(obs.plan.dataset().id())
                        && c.filters().stream().anyMatch(f -> f.fieldId().equals(entry.getKey())
                        && !Collections.disjoint(f.values(), entry.getValue())))) {
                    throw new InvalidAnswer("原话中的类别已在已授权字段 " + obs.plan.tokens().get(entry.getKey())
                            + " 核实。请按原意区分要求该子集的图与全量比较。"
                            + "只为需要子集的图增加 eq 筛选，取 citedMembers 原文并在 fixedFilterQuote 引用。"
                            + "不同阶段的合计不是去重人数。若只是要分组或交互选项则不增加固定条件。");
                }
            }
            checkParallelBreakdowns(page, obs, request, missing);
            checkComparisonScopes(page, obs);
        }
        if (!missing.isEmpty())
            throw new InvalidAnswer("多来源分类对照不完整。以下度量只给出了汇总或趋势，缺少同维度分组："
                    + String.join("、", missing) + "。对照用户指定的各项指标与目标，分别补充原生对比图，"
                    + "各图使用同一类别排序。可在同源同单位的已有图增加度量，不跨数据集拼接。若作者只要总计则保留总计。");
    }

    private static boolean coversTimeScope(CreationAnalysisPlan plan, Chart chart, String request) {
        if (sameFilters(plan.filters(), chart.filters())) return true;
        // A subgroup or a cited calendar year can be narrower than the
        // exploratory overview. This checks only the presence of a trend.
        // The wider observation is not evidence for its filtered values.
        var time = plan.time().fieldId();
        return chart.filters().containsAll(plan.filters())
                && chart.filters().stream().allMatch(f -> plan.filters().contains(f)
                    || "eq".equals(f.operator()) && (!time.equals(f.fieldId()) || citedYear(plan, chart, f, request)))
                && chart.metrics().stream().anyMatch(m -> plan.metrics().stream()
                    .anyMatch(p -> p.fieldId().equals(m.fieldId()) && p.aggregation().equals(m.aggregation())));
    }

    private static boolean citedYear(CreationAnalysisPlan plan, Chart chart, Filter filter, String request) {
        if (filter.latestCompleteYear() != null || filter.values().size() != 1 || plan.annual() != null
                || !plan.periods().isEmpty() || !"none".equals(plan.comparison())
                || !ReferenceYearScope.mentions(request, filter.values().getFirst())) return false;
        // A year on a monthly axis still permits twelve points. Keep the
        // original time window when one was already verified.
        String time = plan.time().fieldId();
        return !CreationContentReview.fixedValue(chart, time)
                && plan.filters().stream().noneMatch(f -> time.equals(f.fieldId()))
                && chart.filters().stream().filter(f -> time.equals(f.fieldId())).count() == 1;
    }

    // Ask once when the time series and its contributors cover different
    // windows. A longer historical series may still be intentional. Do not
    // silently rewrite authored filters, add defaults or shorten the data.
    private static void checkComparisonScopes(Plan page, CreationObservations obs) {
        if (!obs.verifiedInterval() || obs.buckets <= 2) return;
        var series = page.charts().stream().filter(c -> temporal(c, obs.plan.time())
                && comparisonBinding(obs, page, c)).toList();
        var totals = series.stream().filter(c -> c.dimensions().size() == 1).toList();
        var groups = series.stream().filter(c -> c.dimensions().stream()
                .anyMatch(d -> obs.comparisonGroup().equals(d.fieldId()))).toList();
        if (totals.isEmpty() || groups.isEmpty()) return;
        if (totals.stream().noneMatch(t -> groups.stream().anyMatch(g -> sameFilters(t.filters(), g.filters())))) {
            throw new InvalidAnswer("来源 " + obs.plan.alias() + " 的总量趋势与分组对比时间范围不同，"
                    + "一张含全期，另一张只有指定两期。请复核原话，通常两张都用同一时间字段和作者指定的两期，"
                    + "用 fixedFilterQuote 引用原话。作者另有全期趋势要求时才保留不同范围，标题和 basis 分别说明。");
        }
    }

    void review(Plan page, boolean beforeDataReview) {
        review(page, beforeDataReview, null);
    }

    void review(Plan page, boolean beforeDataReview, String request) {
        if (!CreationLayoutAgent.eligible(page)) return;
        CreationYear.reviewDeclared(page, this);
        var issues = new LinkedHashSet<String>();
        var alternative = InvalidAnswer.Alternative.NONE;
        if (!beforeDataReview) {
            for (var chart : page.charts()) {
                if (observations.stream().map(o -> o.plan.dataset()).filter(d -> d.id().equals(chart.datasetId()))
                        .findFirst().map(d -> CreationRatioReview.mislabeled(chart, d)).orElse(false)) {
                    issues.add(chart.key() + " 的实际绑定为总量，不能以另一比率字段作为标题。"
                            + "按作者口径绑定真正的指标，禁止只展示分子或分母。" + VisualizationRepair.MISSING_FORMULA);
                    alternative = InvalidAnswer.Alternative.CALCULATED_FIELD;
                }
            }
        }
        for (var obs : observations) {
            // split is grounded in an explicit request. A drill-down chosen only for exploration
            // must not force extra charts onto a page with a different goal.
            var plan = obs.plan;
            CreationYear.review(page, obs);
            // Exploratory grains are optional. Only a grouping explicitly
            // quoted from this request can require an axis in the final page.
            if (plan.requiredTime() && obs.buckets > 0 && plan.time() != null && page.charts().stream()
                    .noneMatch(c -> plan.dataset().id().equals(c.datasetId()) && temporal(c, plan.time())
                            && !c.metrics().isEmpty() && (coversTimeScope(plan, c, request) || comparisonBinding(obs, page, c)))) {
                boolean grouped = page.charts().stream().anyMatch(c -> plan.dataset().id().equals(c.datasetId())
                        && temporal(c, plan.time()));
                issues.add(plan.alias() + (grouped
                        ? " 已有时间分组，需核对趋势的来源、度量、聚合及原始筛选范围。保持原有时间轴 "
                        : " 缺少作者明确要求的时间分组。保留筛选，使用 ")
                        + plan.tokens().get(plan.time().fieldId()) + " 并将 dateStyle 设为 " + plan.time().dateStyle()
                        + "。核对所有同口径趋势及标题，未按时间分组的多期合计不要命名为单期数据。");
            }
            if (obs.singleRow() && !plan.requiredTime() && !obs.limitations.contains("changed")
                    && page.charts().stream().anyMatch(c -> plan.dataset().id().equals(c.datasetId())
                    && ("line".equals(c.type()) || "area".equals(c.type())))) {
                issues.add(plan.alias() + " 全部数据只有一条，趋势只能画一个点。没有历史明细时用指标卡、明细或多指标分区。"
                        + "同值已有指标卡时移除单点趋势和对应的 plot 分区，保留其余内容，可将同一行的其他分区展开。"
                        + "普通指标卡或富文本即能讲清楚时，不要再添加只有一组的柱图或饼图。");
            }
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
                if (!chart.datasetId().equals(plan.dataset().id())) continue;
                for (var filter : plan.filters()) {
                    if (!"latest".equals(filter.operator()) || chart.dimensions().stream()
                            .anyMatch(d -> d.fieldId().equals(filter.fieldId()))) continue;
                    if (chart.filters().stream().noneMatch(f -> f.fieldId().equals(filter.fieldId())))
                        issues.add(plan.alias() + " 的时点值必须限定在同一快照，给本来源的非趋势图加同一个 latest 筛选，"
                                + "values 只写 [\"day\"]。不得把不同日期的余额求和。");
                }
                if (!sameFilters(plan.filters(), chart.filters()) || singlePeriod(page, chart)) continue;
                if (obs.finerGrain != null && "line".equals(chart.type()) && temporal(chart, plan.time())
                        && chart.metrics().stream().anyMatch(metric -> metric.fieldId().equals(plan.primary().fieldId())))
                    issues.add(chart.key() + (obs.buckets == 1 ? " 的时间粒度实测只有一个点。" : " 的数据只覆盖两个短的跨期片段。")
                            + "相同条件下已验证 " + obs.finerGrain
                            + " 有多期数据。保留原字段、聚合、单位和筛选，改用该粒度并同步标题。");
                // A limit restricts output groups, not the number of records in each group.
                if (chart.dimensions().stream().anyMatch(d -> d.dateStyle() == null && observations.stream()
                        .anyMatch(o -> o.plan.dataset().id().equals(chart.datasetId()) && o.singleRowPerGroup(d.fieldId())
                                && sameFilters(o.plan.filters(), chart.filters())))) continue;
                for (var m : chart.metrics()) {
                    if (obs.unsupportedRateTotal(m, !chart.dimensions().isEmpty())
                            && (!beforeDataReview || rateChecks(page, chart).isEmpty())) {
                        alternative = InvalidAnswer.Alternative.CALCULATED_FIELD;
                        issues.add(plan.tokens().get(m.fieldId()) + RATE_TOTAL_ISSUE);
                    }
                }
            }
            for (var metric : plan.metrics()) {
                String id = metric.fieldId();
                if (!obs.values.containsKey(id) || page.charts().stream().anyMatch(c -> covers(obs, metric, page, c)))
                    continue;
                if (plan.requiredMetrics().contains(id)) {
                    // A citation makes a rate relevant, never additive. The planner
                    // may have excluded it because it needs an aggregate formula.
                    if (obs.unsupportedRateTotal(metric)) {
                        alternative = InvalidAnswer.Alternative.CALCULATED_FIELD;
                        issues.add(plan.tokens().get(id) + RATE_TOTAL_ISSUE);
                        continue;
                    }
                    issues.add("核对 " + plan.alias() + " 明确要求的指标 " + plan.tokens().get(id)
                            + "，使用 " + metric.aggregation() + " 及共同筛选，避免遗漏、重复计数或改用其他聚合。"
                            + "保留已正确绑定的指标。补图、改公共口径或调整查询目标时直接返回完整页面，不使用局部替换。");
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
            var charts = page.charts().stream().filter(c -> comparisonBinding(obs, page, c)).toList();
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
            throw new InvalidAnswer(String.join(" ", issues), alternative);
        }
    }

    String sparseComparison(Plan page) {
        for (var obs : observations) {
            if (!obs.requestedSplit() || obs.buckets > 3) continue;
            var plan = obs.plan;
            for (var chart : page.charts()) {
                if (temporal(chart, plan.time()) && comparisonBinding(obs, page, chart)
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
                    && comparisonBinding(obs, page, chart)).toList();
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
                            && comparisonBinding(obs, page, chart) && temporal(chart, obs.plan.time()))
                    .flatMap(obs -> chart.dimensions().stream().filter(d -> obs.contributors.containsKey(d.fieldId()))
                            .map(d -> obs.plan.field(d.fieldId()).name())).findFirst().orElse(null);
            boolean total = observations.stream().anyMatch(obs -> obs.comparison != null
                    && obs.contributors.keySet().stream().anyMatch(id -> groupedTotal(chart, id))
                    && matches(obs.plan, obs.plan.primary(), page, chart));
            boolean history = observations.stream().anyMatch(obs -> obs.buckets > 2 && obs.verifiedInterval()
                    && temporal(chart, obs.plan.time()) && matches(obs.plan, obs.plan.primary(), page, chart)
                    && obs.plan.filters().stream().noneMatch(f -> f.fieldId().equals(obs.plan.time().fieldId())));
            if (!total && !history && (dimension == null || chart.title().contains(dimension))) continue;
            String prefix = total || history ? allPeriods : dimension;
            if (history && dimension != null && !chart.title().contains(dimension)) prefix += " · " + dimension;
            String title = prefix + " · " + chart.title();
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

    static boolean verified(CreationObservations obs) {
        return !obs.values.isEmpty() && Collections.disjoint(obs.limitations, Set.of("unavailable", "budget", "changed"));
    }

    private static final Set<String> SINGLE_VALUE = Set.of("min", "max", "sum", "avg");

    // A verified annual row has exactly one non-null value per required field.
    // Its sum/min/max/avg are equivalent for that field alone. Report the actual
    // card's aggregation and unit even if the probe used another equivalent one.
    private static Metric annualDisplay(CreationObservations obs, Plan page, Metric measured) {
        if (obs.year == null || !obs.singleRowInScope() || !verified(obs)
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
            String annotated = AuthoringDisplayUnit.annotated(field.name(), field.description());
            boolean sourceUnit = AuthoringDisplayUnit.alreadyIn(annotated, unit, metric.aggregation());
            if ("%".equals(unit)) {
                Boolean points = field.percentPoints() != null ? field.percentPoints() : metric.percentPoints();
                if (points == null && sourceUnit) points = true;
                return points == null ? new Scale("", 0) : new Scale(unit, points ? 0 : -2);
            }
            return new Scale(unit, AuthoringDisplayUnit.conversion(annotated, unit, metric.aggregation()).exponent());
        }

        String format(BigDecimal raw) { return raw == null ? null : number(raw.movePointLeft(exponent)); }
    }
}
