package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Filter;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Query;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.regex.Pattern;
import java.util.*;
import java.util.stream.Collectors;

/** Review the first complete content proposal before spending a request on layout.
 * The author may intentionally repeat an indicator or retain a previously agreed scope.
 * Ask the model to check both once, without silently changing an aggregation or a filter.
 */
final class CreationContentReview {
    private CreationContentReview() { }


    // Check the first page only. A follow-up may intentionally remove the last chart of a dataset.
    // Chart bindings have been decoded. An unused source is identified by its alias, never by
    // substring matching in prose, since different folders may have datasets with identical names.
    static void checkSelectedSources(ObjectNode answer, List<String> selected, List<Dataset> catalog, Map<String, String> aliases) {
        var unused = answer.remove("unusedDatasets");
        if (selected == null || selected.size() < 2 || !answer.path("questions").isEmpty()) return;
        var missing = new LinkedHashSet<>(selected);
        for (var chart : answer.path("charts")) {
            if (!chart.path("questions").isEmpty()) return;
            missing.remove(chart.path("datasetId").textValue());
        }
        if (unused != null && !unused.isNull()) {
            // A list of alias-to-reason objects is equivalent to one map. A revised
            // chart list may now cover a source the earlier draft marked as unused.
            // Never publish that stale note, or let it excuse a different missing ID.
            var mentioned = new HashSet<String>();
            if (!unused.isContainerNode() || unused.size() > selected.size())
                throw new InvalidAnswer("unusedDatasets 应按未用数据集别名说明具体原因。");
            Iterable<JsonNode> groups = unused.isArray() ? unused : List.of(unused);
            var names = catalog.stream().collect(Collectors.toMap(Dataset::id, Dataset::name));
            if (answer.hasNonNull("advice") && !answer.path("advice").isArray())
                throw new InvalidAnswer("advice 应为文字数组。");
            var notes = answer.withArray("advice");
            for (var group : groups) {
                if (!group.isObject()) throw new InvalidAnswer("unusedDatasets 只填写数据集别名和未用原因。");
                for (var entry : group.properties()) {
                    var id = aliases.get(entry.getKey());
                    var reason = entry.getValue().textValue();
                    if (id == null || entry.getKey().contains("F") || !selected.contains(id) || !mentioned.add(id)
                            || reason == null || reason.isBlank() || reason.length() > 400)
                        throw new InvalidAnswer("unusedDatasets 只填写确实未用的已选数据集别名和具体原因，每条不超过 400 字。");
                    if (!missing.remove(id)) continue;
                    notes.add("#" + (selected.indexOf(id) + 1) + " · " + names.get(id) + " — " + reason.strip());
                }
            }
        }
        if (missing.isEmpty()) return;
        var tokens = aliases.entrySet().stream().filter(e -> !e.getKey().contains("F") && missing.contains(e.getValue()))
                .map(Map.Entry::getKey).sorted().toList();
        throw new InvalidAnswer("整页方案遗漏了作者已选的数据集 " + tokens
                + "。保留已确定的需求和图表，根据遗漏数据集自己的字段补齐有用的分析，返回完整方案。"
                + "确受作者要求或可用字段限制时，在 unusedDatasets 中按数据集别名逐项说明具体原因。");
    }

    static void check(Plan plan, String request, boolean quotedScope) {
        check(plan, request, quotedScope, false);
    }

    static void check(Plan plan, String request, boolean quotedScope, boolean intentionalRepeat) {
        var charts = plan.charts();
        var issues = new ArrayList<String>();
        // A composition panel displays one heading for both its bound text and its ring.
        // The embedded plot still participates in all source, filter and metric checks.
        var embedded = new HashSet<String>();
        if (plan.design() != null && plan.design().report() != null) {
            for (var row : plan.design().report().rows()) for (var panel : row)
                if ("mix".equals(panel.kind())) embedded.add(panel.plot());
        }
        var byTitle = charts.stream().filter(chart -> !embedded.contains(chart.key()))
                .collect(Collectors.groupingBy(c -> c.title().strip().toLowerCase(Locale.ROOT),
                        Collectors.mapping(Chart::datasetId, Collectors.toSet())));
        if (byTitle.values().stream().anyMatch(sources -> sources.size() > 1))
            issues.add("不同数据集存在同名图表。整页按业务问题分工，避免为每个来源复制一套相同的图。"
                    + "保留每个所选集的有效分析和用户指定的全部内容，同一指标跨集比较时用简短、真实的来源限定词区分。"
                    + "如作者明确要求同名则保留原题，同步更新筛选目标和布局要求。");
        if (!intentionalRepeat) CreationValueReview.suggest(plan);
        if (!quotedScope && unconfirmedScope(charts, Objects.toString(request, "")))
            issues.add("同一固定 filters 条件限制了整页数据，原话中未找到对应取值。字段说明和枚举只说明有哪些值。"
                    + "请移除自行添加的限制，同步修正标题、basis 和建议，保留交互查询。"
                    + "若有明确依据，请保留条件并在顶层用 fixedFilterQuote 摘录本轮的限定要求，历史已确认的要求继续沿用。");
        if (!issues.isEmpty()) throw new InvalidAnswer(String.join(" ", issues));
    }

    // Unlike a style suggestion, an impossible intersection remains invalid after a corrective reply.
    static boolean conflictingPeriods(List<Filter> filters) {
        var periods = new HashMap<List<String>, String>();
        for (var filter : filters) {
            String grain = filter.periodGranularity();
            if (grain == null) continue;
            var period = filter.values().getFirst();
            var existing = periods.putIfAbsent(List.of(filter.fieldId(), grain), period);
            if (existing != null && !period.equals(existing)) return true;
        }
        return false;
    }

    static void checkPeriods(List<Chart> charts) {
        for (var chart : charts) {
            if (chart.filters() != null && conflictingPeriods(chart.filters()))
                throw new InvalidAnswer("同一日期字段上互斥的 period 经过且运算会导致空图。最近两期变化分析使用一条连续时间轴，"
                        + "不要同时绑定本期和上期。仅在作者明确要求固定日历范围时才限制图表日期。");
        }
    }

    private static boolean retained(Chart prior, Filter filter) {
        return prior.filters() != null && prior.filters().stream().anyMatch(old ->
                CreationAnalysisPlan.sameFilters(List.of(old), List.of(filter)));
    }

    // Reconcile model-provided calendar literals with the native date
    // contract. This runs on the decoded proposal only. Never alter a stored
    // receipt, a dynamic period without explicit evidence, or a string column.
    static Plan calendarScope(Plan page, List<Dataset> catalog, String quote, String request) {
        if (page.charts() == null || request == null) return page;
        String evidence = quote != null && request.contains(quote) ? quote : null;
        var dates = dateFields(catalog);
        var charts = new ArrayList<Chart>();
        for (var chart : page.charts()) {
            if (chart == null || chart.filters() == null || chart.filters().isEmpty()) {
                charts.add(chart);
                continue;
            }
            var fields = dates.getOrDefault(chart.datasetId(), Set.of());
            var filters = chart.filters().stream().map(filter -> filter != null && filter.fieldId() != null
                    && fields.contains(filter.fieldId()) ? calendarFilter(filter, evidence, request) : filter).toList();
            charts.add(filters.equals(chart.filters()) ? chart : new Chart(chart.key(), chart.title(), chart.type(),
                    chart.datasetId(), chart.dimensions(), chart.metrics(), filters, chart.basis(),
                    chart.questions(), chart.slot(), chart.limit()));
        }
        return page.charts().equals(charts) ? page : page.withCharts(charts);
    }

    private static Map<String, Set<String>> dateFields(List<Dataset> catalog) {
        var dates = new HashMap<String, Set<String>>();
        for (var dataset : catalog) {
            dates.put(dataset.id(), dataset.fields().stream().filter(f -> f.deType() == 1)
                    .map(f -> f.id()).collect(Collectors.toSet()));
        }
        return dates;
    }

    // This is a formatted literal check on a typed DATE field. The model
    // still supplies the operation, endpoints and grain. In a list of months
    // the year may be omitted only directly after another dated month.
    private static final Pattern MONTH = Pattern.compile(
            "(?<![0-9])(?:(?:([0-9]{4})\\h*年\\h*)|(?:\\G\\h*[、,，和及至到~～—-]\\h*))([0-9]{1,2})\\h*月");
    private static final Pattern DAY = Pattern.compile("\\h*([0-9]{1,2})\\h*日");

    static boolean cited(String evidence, String value, boolean date) {
        if (evidence == null || value == null || value.isBlank()) return false;
        if (evidence.contains(value)) return true;
        if (!date || value.length() != 7 && value.length() != 10) return false;
        try {
            LocalDate day = value.length() == 10 ? LocalDate.parse(value) : null;
            YearMonth month = day == null ? YearMonth.parse(value) : YearMonth.from(day);
            var months = MONTH.matcher(evidence);
            int year = -1;
            while (months.find()) {
                if (months.group(1) != null) year = Integer.parseInt(months.group(1));
                int index = Integer.parseInt(months.group(2));
                if (index < 1 || index > 12) year = -1;
                if (year != month.getYear() || index != month.getMonthValue()) continue;
                if (day == null) return true;
                var days = DAY.matcher(evidence).region(months.end(), evidence.length());
                if (days.lookingAt() && Integer.parseInt(days.group(1)) == day.getDayOfMonth()) return true;
            }
        } catch (DateTimeException invalid) {
            return false;
        }
        return false;
    }

    static Filter calendarFilter(Filter filter, String evidence, String request) {
        var values = filter.values();
        if (filter.latestCompleteYear() != null || values == null || values.stream().anyMatch(Objects::isNull)) return filter;
        String absolute = null;
        try {
            if ("between".equals(filter.operator()) && values.size() == 2) {
                // Accept an expanded year only when both bounds cover the whole
                // year. Do not excuse a model-chosen subset or a missing month.
                String first = values.getFirst();
                String last = values.getLast();
                if (first.length() == 7 && last.length() == 7) {
                    var month = YearMonth.parse(first);
                    if (month.getMonthValue() == 1 && month.plusMonths(11).equals(YearMonth.parse(last)))
                        absolute = first.substring(0, 4);
                } else if (first.length() == 10 && last.length() == 10) {
                    var from = LocalDate.parse(first);
                    if (from.getDayOfYear() == 1 && from.plusYears(1).minusDays(1).equals(LocalDate.parse(last)))
                        absolute = first.substring(0, 4);
                    else if (from.getDayOfMonth() == 1 && from.plusMonths(1).minusDays(1).equals(LocalDate.parse(last)))
                        absolute = first.substring(0, 7);
                }
            } else if ("period".equals(filter.operator()) && filter.periodGranularity() != null && evidence != null) {
                String literal = evidence.strip();
                if (literal.endsWith("年")) literal = literal.substring(0, literal.length() - 1).strip();
                if (literal.length() == 4) absolute = Year.parse(literal).toString();
                else if (literal.length() == 7) absolute = YearMonth.parse(literal).toString();
                else if (literal.length() == 10) absolute = LocalDate.parse(literal).toString();
            } else if (("in".equals(filter.operator()) || "eq".equals(filter.operator())) && values.size() > 1
                    && values.stream().allMatch(v -> v.length() == 7)) {
                // Native date enums compare exact dates, not month prefixes.
                // Convert only a fully cited, gapless set; never add months.
                var months = values.stream().map(YearMonth::parse).distinct().sorted().toList();
                String source = evidence == null ? request : evidence;
                if (months.size() > 1 && months.getFirst().plusMonths(months.size() - 1).equals(months.getLast())
                        && values.stream().allMatch(v -> cited(source, v, true)))
                    return new Filter(filter.fieldId(), "between",
                            List.of(months.getFirst().toString(), months.getLast().toString()));
            } else if ("in".equals(filter.operator()) && values.size() == 1) {
                // An enum of a year or month prefix would match no DATE rows.
                String literal = values.getFirst();
                if (literal.length() == 4) absolute = Year.parse(literal).toString();
                else if (literal.length() == 7) absolute = YearMonth.parse(literal).toString();
            }
        } catch (DateTimeException invalid) {
            return filter;
        }
        if (absolute == null || request == null || !cited(evidence == null ? request : evidence, absolute, true)) return filter;
        return new Filter(filter.fieldId(), "eq", List.of(absolute));
    }

    static void checkNewFilters(List<Chart> charts, String request) {
        checkNewFilters(charts, request, null);
    }

    static void checkNewFilters(List<Chart> charts, String request, String quote) {
        checkNewFilters(charts, request, quote, null);
    }

    // Only use a preview already matched to a live authorized turn. A chart
    // can inherit its own local conditions, or the common dataset scope, never
    // a condition from a different section or a same-named field elsewhere.
    static void checkNewFilters(List<Chart> charts, String request, String quote, Plan pending) {
        checkNewFilters(charts, request, quote, pending, List.of());
    }

    static void checkNewFilters(List<Chart> charts, String request, String quote, Plan pending, List<Dataset> catalog) {
        checkNewFilters(charts, request, quote, pending, catalog, null);
    }

    static void checkNewFilters(List<Chart> charts, String request, String quote, Plan pending, List<Dataset> catalog,
                                CreationFindings findings) {
        var dates = dateFields(catalog);
        var historical = new HashMap<String, List<Chart>>();
        if (CreationLayoutAgent.eligible(pending)) {
            for (var prior : pending.charts())
                historical.computeIfAbsent(prior.datasetId(), key -> new ArrayList<>()).add(prior);
        }
        String text = Objects.toString(request, "");
        boolean quoted = quote != null && !quote.isBlank() && text.contains(quote);
        for (int i = 0; i < charts.size(); i++) {
            var chart = charts.get(i);
            if (chart.filters() == null || chart.questions() != null && !chart.questions().isEmpty()) continue;
            var prior = historical.getOrDefault(chart.datasetId(), List.of());
            for (var filter : chart.filters()) {
                if (!prior.isEmpty() && (prior.stream().allMatch(p -> retained(p, filter))
                        || prior.stream().anyMatch(p -> p.key().equals(chart.key()) && retained(p, filter)))) continue;
                if ("latest".equals(filter.operator())) continue;
                if (quoted && "period".equals(filter.operator()) && filter.periodGranularity() != null) continue;
                String evidence = quoted ? quote : text;
                boolean date = dates.getOrDefault(chart.datasetId(), Set.of()).contains(filter.fieldId());
                if (filter.values().stream().allMatch(value -> cited(evidence, value, date))) continue;
                if (quoted && !date && findings != null && findings.verifiedMember(chart, filter, text)) continue;
                if (quoted && filter.values().stream().allMatch(value -> cited(text, value, date)))
                    throw new InvalidAnswer("charts[" + i + "].filters 的值出现在作者问题中，但 fixedFilterQuote 摘录不完整。"
                            + "请引用涵盖所有固定条件的连续原话。多张图范围不同且各项取值均为原文时，省略 fixedFilterQuote，保留各图筛选。");
                throw new InvalidAnswer("charts[" + i + "].filters 含本轮未给出的固定取值。请一并核对所有图表。"
                        + "若自行补充的指标需要猜测固定值，改用不依赖这个条件的度量，filters 填 []，不要改动查询目标来规避。"
                        + "不要按字段名或示例猜测状态、分类等数据值。需要对比时按原字段分组，保留整页可切换的查询，"
                        + "移除自行添加的固定限制并同步修正标题和依据。若原话明确要求限定统计范围，"
                        + "在页面顶层 fixedFilterQuote 逐字摘录限定要求，不能用整页主题代替。");
            }
        }
    }

    // Validate the expanded plan, including inherited pageSpec conditions. Run
    // this after each correction. A retry can otherwise reintroduce a frozen
    // selector, or turn the only axis of a trend into a single point.
    // Quoting a value does not establish whether to include or exclude it.
    // Require agreement between verified exploration and a peer on the same
    // dataset. Mixed scopes and author-quoted exceptions remain independent.
    static void checkDetailScope(List<Chart> charts, CreationFindings findings) {
        if (findings == null) return;
        for (int index = 0; index < charts.size(); index++) {
            var chart = charts.get(index);
            var source = chart.datasetId();
            var observed = findings.observations().stream().filter(o -> source.equals(o.plan.dataset().id())).toList();
            if (observed.stream().noneMatch(o -> !o.values.isEmpty())) continue;
            var filters = observed.getFirst().plan.filters();
            if (filters.isEmpty() || observed.stream().anyMatch(o -> !CreationAnalysisPlan.sameFilters(filters, o.plan.filters())))
                continue;
            var peers = charts.stream().filter(c -> c != chart && !"detail".equals(c.type()) && source.equals(c.datasetId())).toList();
            if (peers.stream().noneMatch(c -> CreationAnalysisPlan.sameFilters(filters, c.filters()))) continue;
            if ("detail".equals(chart.type()) && chart.filters().isEmpty()
                    && peers.stream().allMatch(c -> CreationAnalysisPlan.sameFilters(filters, c.filters()))) {
                throw new InvalidAnswer("charts[" + index + "] 明细缺少同源汇总图和数据探索共同使用的固定条件。"
                        + "回看作者口径，若属于全页范围，把相同 filters 补到该明细，检查同源其他明细。"
                        + "查询栏不能替代固定条件，不要用它再次限定已固定单值的字段。"
                        + "若作者明确要求明细另用范围，保留原意，并在页面顶层用 filterScopeQuote 摘录对应原话。");
            }
            if (observed.stream().noneMatch(CreationFindings::verified)) continue;
            for (var expected : filters) {
                if (chart.filters().stream().noneMatch(actual -> excludesScope(expected, actual))) continue;
                throw new InvalidAnswer("charts[" + index + "].filters 与同源图表和已核实的数据范围相反。"
                        + "对照作者原话核实包含或排除条件，统一所有相关图、指标和明细的 filters、标题和依据。"
                        + "不可只改标题。自行补充且无法满足范围的图表连同分区一起移除。"
                        + "仅当作者明确要求分开统计时才用 filterScopeQuote 引用对应原话。");
            }
        }
    }

    private static boolean excludesScope(Filter expected, Filter actual) {
        if (!expected.fieldId().equals(actual.fieldId())) return false;
        return excludes(expected, actual) || excludes(actual, expected);
    }

    private static boolean excludes(Filter exclude, Filter include) {
        return Set.of("not_eq", "not_in").contains(exclude.operator())
                && Set.of("eq", "in").contains(include.operator()) && !include.values().isEmpty()
                && exclude.values().containsAll(include.values());
    }

    // A generated date preset duplicating an explicit fixed interval makes
    // selecting another period look valid but return no data. Drop only the
    // redundant preset. Leave any requested defaults and mixed scopes for review.
    static Plan clearDuplicateDateDefaults(Plan plan, String fixedQuote) {
        if (fixedQuote == null || plan.queries() == null || plan.charts() == null
                || !plan.questions().isEmpty()) return plan;
        var queries = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var defaults = query.defaults();
            if ("date-range".equals(query.control()) && defaults.size() == 2
                    && !query.targets().isEmpty()
                    && query.targets().stream().allMatch(key -> repeatsInterval(plan, query, key, fixedQuote)))
                queries.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(), query.control(),
                        query.targets(), List.of(), query.row()));
            else queries.add(query);
        }
        return queries.equals(plan.queries()) ? plan : plan.withContent(plan.charts(), List.copyOf(queries));
    }

    private static boolean repeatsInterval(Plan plan, Query query, String key, String quote) {
        return plan.charts().stream().anyMatch(c -> c.key().equals(key) && c.datasetId().equals(query.datasetId())
                && c.filters().stream().anyMatch(f -> f.fieldId().equals(query.fieldId())
                && "between".equals(f.operator()) && f.values().size() == 2
                && f.values().stream().allMatch(v -> cited(quote, v, true))
                && repeatsDates(f.values(), query.defaults())));
    }

    // A native date control can expand month bounds to inclusive days. Only
    // eliminate the same window, never a shorter or a rolling selection.
    private static boolean repeatsDates(List<String> fixed, List<String> defaults) {
        if (fixed.equals(defaults)) return true;
        try {
            var start = YearMonth.parse(fixed.getFirst()).atDay(1);
            var end = YearMonth.parse(fixed.getLast()).atEndOfMonth();
            return !end.isBefore(start) && start.toString().equals(defaults.getFirst())
                    && end.toString().equals(defaults.getLast());
        } catch (DateTimeException invalid) {
            return false;
        }
    }

    static void checkScopes(Plan plan) {
        var issues = new ArrayList<String>();
        for (int i = 0; i < plan.charts().size(); i++) {
            var chart = plan.charts().get(i);
            if (!Set.of("line", "area").contains(chart.type()) || chart.dimensions().size() != 1) continue;
            String axis = chart.dimensions().getFirst().fieldId();
            if (fixedValue(chart, axis) || chart.filters().stream()
                    .anyMatch(f -> "latest".equals(f.operator()) && axis.equals(f.fieldId()))) {
                issues.add("charts[" + i + "] 把唯一趋势维度固定成单个值，最多只能画一个点。"
                        + "检查 pageSpec.commonFilters 以及各图 filters。若指标卡限定单期而趋势跨期，"
                        + "去掉该公共条件，只给相应指标卡保留局部筛选，趋势保留完整的分析范围。"
                        + "若作者要求全页固定范围，保留限定，用范围内可变化的维度或合适的其他图型。");
                break;
            }
        }
        if (frozenDefault(plan))
            issues.add("查询默认值同时被写成了同一字段的固定筛选，用户切换选项后可能没有结果。"
                    + "若只要求初始选中值，保留 queries.defaults 并移除对应的 charts.filters。仅保留作者独立要求的固定范围。");
        else if (plan.queries().stream().anyMatch(query -> plan.charts().stream().anyMatch(chart ->
                query.targets().contains(chart.key()) && query.datasetId().equals(chart.datasetId())
                        && fixedTarget(chart, query))))
            issues.add("查询目标把同一字段固定成了单个值，其他选项会把图表查空。保留作者要求的固定指标和标题，"
                    + "从 queries.targets 排除这些固定图，只关联范围可变化的图表。未要求交互查询则移除该查询组件，设 queries=[]。"
                    + "若作者只要求初始选中，改用 queries.defaults，移除重复的固定条件。");
        if (issues.isEmpty()) return;
        var alternative = issues.size() == 1 && redundantSelector(plan)
                ? InvalidAnswer.Alternative.REMOVE_FIXED_SELECTOR : InvalidAnswer.Alternative.NONE;
        throw new InvalidAnswer(String.join(" ", issues), alternative);
    }

    private static boolean redundantSelector(Plan page) {
        if (page.queries().size() != 1) return false;
        var query = page.queries().getFirst();
        if (query.row() != null || !query.defaults().isEmpty() || query.targets().isEmpty()
                || !Set.of("single", "multiple").contains(query.control())) return false;
        var source = page.charts().stream().filter(c -> query.datasetId().equals(c.datasetId())).toList();
        return source.size() == query.targets().size() && source.stream()
                .allMatch(c -> query.targets().contains(c.key()) && fixedTarget(c, query));
    }

    // Matching field names do not make two filters interchangeable. Qualify
    // only default labels on a fresh page, never rebind a control or its defaults.
    static Plan distinguishControls(Plan plan, List<Dataset> catalog) {
        if (plan.queries() == null || plan.queries().size() < 2 || !plan.questions().isEmpty()) return plan;
        var byLabel = new LinkedHashMap<String, Set<String>>();
        for (var query : plan.queries())
            byLabel.computeIfAbsent(query.title(), key -> new LinkedHashSet<>()).add(query.datasetId());
        if (byLabel.values().stream().noneMatch(ids -> ids.size() > 1)) return plan;
        var qualifiers = new LinkedHashMap<String, String>();
        for (var dataset : catalog) {
            if (byLabel.values().stream().noneMatch(ids -> ids.size() > 1 && ids.contains(dataset.id()))) continue;
            String name = Objects.toString(dataset.name(), "").strip();
            if (name.codePointCount(0, name.length()) > 7) name = name.substring(name.offsetByCodePoints(name.length(), -7));
            if (name.isBlank() || name.codePoints().anyMatch(Character::isISOControl)) continue;
            qualifiers.put(dataset.id(), name);
        }
        var controls = new ArrayList<Query>();
        for (var query : plan.queries()) {
            var ids = byLabel.get(query.title());
            var label = qualifiers.get(query.datasetId());
            if (label == null || ids.size() < 2 || catalog.stream().noneMatch(d -> d.id().equals(query.datasetId())
                    && d.fields().stream().anyMatch(f -> f.id().equals(query.fieldId()) && query.title().equals(f.name())))) {
                controls.add(query);
                continue;
            }
            long matches = ids.stream().map(qualifiers::get).filter(label::equals).count();
            String suffix = matches > 1 ? String.valueOf(new ArrayList<>(ids).indexOf(query.datasetId()) + 1) : "";
            String title = label + suffix + " · " + query.title();
            controls.add(title.length() > 100 ? query : new Query(query.key(), title, query.datasetId(), query.fieldId(),
                    query.control(), query.targets(), query.defaults(), query.row()));
        }
        return controls.equals(plan.queries()) ? plan : plan.withContent(plan.charts(), List.copyOf(controls));
    }

    // The blank-page "generate from my data" action has no user-defined
    // scope. Complete a partial list against the already validated charts
    // before deduplication. Never change a default or cross a data source.
    static Plan completeAutomaticTargets(Plan page, CreationFindings findings) {
        if (page.queries().isEmpty() || page.queries().stream().anyMatch(q -> !q.defaults().isEmpty())) return page;
        var controls = new ArrayList<Query>();
        for (var query : page.queries()) {
            var targets = new LinkedHashSet<>(query.targets());
            var preserved = CreationYear.preservedSeries(query, page, findings);
            for (var chart : page.charts()) {
                if (query.datasetId().equals(chart.datasetId()) && !preserved.contains(chart.key()) && !fixedTarget(chart, query))
                    targets.add(chart.key());
            }
            controls.add(targets.size() == query.targets().size() ? query : new Query(query.key(), query.title(),
                    query.datasetId(), query.fieldId(), query.control(), List.copyOf(targets), query.defaults(), query.row()));
        }
        return controls.equals(page.queries()) ? page : page.withContent(page.charts(), List.copyOf(controls));
    }

    // "all" means every compatible target. Resolve it against validated
    // chart filters, including inherited ones and real date granularities.
    // Explicit target lists and initial selections must still be reviewed.
    static Plan eligibleTargets(Plan plan, Set<String> allTargets) {
        if (plan.queries() == null || plan.charts() == null || !plan.questions().isEmpty()) return plan;
        var controls = new ArrayList<Query>();
        for (var query : plan.queries()) {
            if (!allTargets.contains(query.key()) || !query.defaults().isEmpty()) {
                controls.add(query);
                continue;
            }
            var fixed = plan.charts().stream().filter(c -> c.datasetId().equals(query.datasetId())
                    && fixedTarget(c, query)).map(Chart::key).collect(Collectors.toSet());
            var kept = query.targets().stream().filter(key -> !fixed.contains(key)).toList();
            // No eligible target is a conflict for the planner to resolve.
            if (kept.isEmpty() || kept.equals(query.targets())) controls.add(query);
            else controls.add(new Query(query.key(), query.title(), query.datasetId(), query.fieldId(),
                    query.control(), kept, query.defaults(), query.row()));
        }
        return controls.equals(plan.queries()) ? plan : plan.withContent(plan.charts(), List.copyOf(controls));
    }

    static boolean fixedTarget(Chart chart, Query query) {
        // A date control can narrow a whole year or month even on a scalar KPI.
        return fixedValue(chart, query.fieldId(), "date-range".equals(query.control()) ? "y_M_d" : null);
    }

    static boolean fixedValue(Chart chart, String field) {
        String style = chart.dimensions().stream().filter(d -> field.equals(d.fieldId()))
                .map(d -> d.dateStyle()).filter(Objects::nonNull).findFirst().orElse(null);
        return fixedValue(chart, field, style);
    }

    private static boolean fixedValue(Chart chart, String field, String style) {
        return chart.filters() != null && chart.filters().stream().anyMatch(filter ->
                filter.latestCompleteYear() == null && field.equals(filter.fieldId()) && filter.values().size() == 1
                        && ("in".equals(filter.operator()) || "eq".equals(filter.operator())
                        && !containsSeveralBuckets(filter.values().getFirst(), style)));
    }

    // Native date equality expands to the entire supplied calendar interval in
    // CustomWhere2Str. A year on a monthly axis is twelve potential points,
    // whereas the same text on a categorical axis is one exact value.
    private static boolean containsSeveralBuckets(String value, String style) {
        if (style == null) return false;
        if (value.matches("[0-9]{4}")) return !"y".equals(style);
        if (value.matches("[0-9]{4}[-/][0-9]{2}")) return !Set.of("y", "y_Q", "y_M").contains(style);
        return value.matches("[0-9]{4}[-/][0-9]{2}[-/][0-9]{2}") && (style.startsWith("y_M_d_H") || "H_m_s".equals(style));
    }

    private static boolean frozenDefault(Plan plan) {
        for (var query : plan.queries()) {
            if (query.defaults().isEmpty()) continue;
            for (var chart : plan.charts()) {
                if (!query.targets().contains(chart.key()) || !query.datasetId().equals(chart.datasetId())) continue;
                if (chart.filters().stream().anyMatch(filter -> filter.latestCompleteYear() == null && query.fieldId().equals(filter.fieldId())
                        && Set.of("eq", "in", "between").contains(filter.operator())
                        && filter.values().equals(query.defaults()))) return true;
            }
        }
        return false;
    }

    private static boolean unconfirmedScope(List<Chart> charts, String request) {
        var first = charts.getFirst();
        for (var filter : first.filters()) {
            if ("latest".equals(filter.operator()) || filter.values().stream().allMatch(request::contains)) continue;
            if (charts.stream().allMatch(chart -> Objects.equals(first.datasetId(), chart.datasetId())
                    && chart.filters().contains(filter))) return true;
        }
        return false;
    }
}
