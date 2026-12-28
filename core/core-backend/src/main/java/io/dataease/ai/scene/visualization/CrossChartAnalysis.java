package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.i18n.Translator;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Stream;

import static io.dataease.ai.scene.visualization.AiVisualizationReadScene.*;
import static io.dataease.ai.scene.visualization.VisualizationReadQuery.list;

/** A comparison is a server-selected pair of published axes, never a model-authored query. */
final class CrossChartAnalysis {
    static final int MAX_CANDIDATES = 16;
    static final int MAX_QUERIES = 4;
    private static final Set<String> GROUPED = Set.of("line", "bar", "bar-horizontal", "pie");
    private static final Set<String> PERIODS = Set.of("y", "y_M", "y_Q", "y_W");

    record Source(String ref, ChartViewDTO view) {
        ChartViewFieldDTO dimension() { return view.getXAxis().getFirst(); }
        ChartViewFieldDTO measure() { return view.getYAxis().getFirst(); }
        boolean series() { return !list(view.getXAxisExt()).isEmpty(); }
        boolean temporal() {
            return !series() && list(view.getXAxis()).size() == 1 && Objects.equals(dimension().getDeType(), 1)
                    && PERIODS.contains(Objects.toString(dimension().getDateStyle(), ""));
        }

        // Native grouped bars and multi-series lines already have a second dimension.
        // Its order depends on which field is on the category axis and which is the series.
        ChartViewFieldDTO category() {
            return series() && Objects.equals(dimension().getDeType(), 1) ? view.getXAxisExt().getFirst() : dimension();
        }

        private boolean samePeriod(ChartViewFieldDTO time) {
            if (!series()) return true;
            var date = Objects.equals(dimension().getDeType(), 1) ? dimension() : view.getXAxisExt().getFirst();
            return Objects.equals(date.getDeType(), 1) && Objects.equals(date.getId(), time.getId())
                    && Objects.equals(date.getDateStyle(), time.getDateStyle())
                    && Objects.equals(date.getDatePattern(), time.getDatePattern());
        }

        boolean additive() {
            if (list(view.getXAxis()).size() != 1 || list(view.getYAxis()).size() != 1
                    || !list(view.getYAxisExt()).isEmpty() || !list(view.getExtStack()).isEmpty()
                    || !list(view.getChartExtRequest().getDrill()).isEmpty()) return false;
            if (series()) {
                if (!Set.of("bar-group", "line").contains(view.getType()) || view.getXAxisExt().size() != 1
                        || !list(view.getXAxisExt().getFirst().getFilter()).isEmpty()) return false;
            } else if (!GROUPED.contains(view.getType())) return false;
            var y = measure();
            var calculation = y.getCompareCalc();
            return !y.isAgg() && ("sum".equals(y.getSummary()) || "count".equals(y.getSummary()))
                    && (calculation == null || "none".equalsIgnoreCase(calculation.getType()))
                    && (y.getFormatterCfg() == null || !"percent".equals(y.getFormatterCfg().getType()))
                    && list(y.getFilter()).isEmpty() && list(dimension().getFilter()).isEmpty();
        }
        boolean comparesWith(Source group) {
            if (!temporal() || !additive() || !group.additive() || !group.samePeriod(dimension())
                    || Objects.equals(group.category().getDeType(), 1)
                    || Objects.equals(group.category().getId(), dimension().getId())
                    || !Objects.equals(view.getTableId(), group.view.getTableId())
                    || !Objects.equals(measure().getId(), group.measure().getId())
                    || !measure().getSummary().equals(group.measure().getSummary())
                    || !Objects.equals(view.getCustomFilter(), group.view.getCustomFilter())) return false;
            var a = view.getChartExtRequest();
            var b = group.view.getChartExtRequest();
            return sameFilters(a.getFilter(), b.getFilter()) && sameFilters(a.getLinkageFilters(), b.getLinkageFilters());
        }
        Map<String, Object> entry(List<Source> candidates) {
            var row = new LinkedHashMap<String, Object>();
            row.put("ref", ref);
            row.put("chart", clip(view.getTitle()));
            row.put("type", view.getType());
            row.put("dimensions", Stream.concat(list(view.getXAxis()).stream(), list(view.getXAxisExt()).stream())
                    .limit(6).map(f -> clip(f.getName())).toList());
            row.put("metrics", list(view.getYAxis()).stream().limit(8).map(AiVisualizationReadScene::metric).toList());
            if (temporal()) {
                row.put("grain", dimension().getDateStyle());
                row.put("breakdowns", candidates.stream().filter(this::comparesWith).map(Source::ref).toList());
            }
            return row;
        }
    }

    // Target chart ids and component ids only route a filter. All effective predicates must match.
    private static boolean sameFilters(List<ChartExtFilterDTO> a, List<ChartExtFilterDTO> b) {
        if (a.size() != b.size()) return false;
        var unmatched = new ArrayList<>(b);
        for (var filter : a) {
            var match = unmatched.stream().filter(x -> x.getFilterType() == filter.getFilterType()
                    && Objects.equals(x.getFieldId(), filter.getFieldId()) && Objects.equals(x.getOperator(), filter.getOperator())
                    && Objects.equals(x.getValue(), filter.getValue()) && Objects.equals(x.getTimeZone(), filter.getTimeZone())
                    && Objects.equals(x.getDateStyle(), filter.getDateStyle()) && Objects.equals(x.getDatePattern(), filter.getDatePattern()))
                    .findFirst();
            if (match.isEmpty()) return false;
            unmatched.remove(match.get());
        }
        return true;
    }

    record Selection(List<Source> sources, List<String> periods) {
        boolean comparing() { return !periods.isEmpty(); }
    }

    static Selection select(List<Source> sources, JsonNode answer) {
        if (answer == null || !answer.isObject() || !answer.path("charts").isArray()
                || answer.path("charts").isEmpty() || answer.path("charts").size() > MAX_QUERIES
                || answer.size() != (answer.has("periods") ? 2 : 1)) throw AiErrors.error("response_invalid");
        var chosen = new ArrayList<Source>();
        for (var id : answer.path("charts")) {
            var source = sources.stream().filter(s -> s.ref.equals(id.textValue())).findFirst()
                    .orElseThrow(() -> AiErrors.error("response_invalid"));
            if (chosen.contains(source)) throw AiErrors.error("response_invalid");
            chosen.add(source);
        }
        var periods = answer.path("periods");
        if (periods.isMissingNode() || periods.isArray() && periods.isEmpty()) return new Selection(chosen, List.of());
        if (!periods.isArray() || periods.size() != 2 || !periods.get(0).isTextual() || !periods.get(1).isTextual()
                || chosen.size() < 2 || !chosen.subList(1, chosen.size()).stream().allMatch(chosen.getFirst()::comparesWith))
            throw AiErrors.error("response_invalid");
        var bounds = List.of(periods.get(0).textValue(), periods.get(1).textValue());
        if (!bounds.equals(LAST_TWO)) {
            var axis = chosen.getFirst().dimension();
            var start = canonicalPeriod(axis, bounds.getFirst());
            var end = canonicalPeriod(axis, bounds.getLast());
            if (start == null || end == null || start.compareTo(end) >= 0) throw AiErrors.error("response_invalid");
            bounds = List.of(start, end);
        }
        return new Selection(chosen, bounds);
    }

    private static final List<String> LAST_TWO = List.of("previous", "latest");

    record Interval(String start, String end, BigDecimal before, BigDecimal after) { }

    static NavigableMap<String, BigDecimal> observations(Source source, JsonNode points) {
        if (!complete(source, points)) return Collections.emptyNavigableMap();
        var timeline = new TreeMap<String, BigDecimal>();
        for (var point : points) {
            var period = timeBucket(source.dimension(), point.path("dimensionList"));
            if (period == null || !measurePoint(source, point) || timeline.put(period, point.path("value").decimalValue()) != null)
                return Collections.emptyNavigableMap();
        }
        return timeline;
    }

    static Interval interval(Source source, NavigableMap<String, BigDecimal> timeline, List<String> requested) {
        if (timeline.size() < 2 || requested.size() != 2) return null;
        boolean latest = requested.equals(LAST_TWO);
        String end = latest ? timeline.lastKey() : canonicalPeriod(source.dimension(), requested.getLast());
        String start = latest ? CreationComparison.previous(end, source.dimension().getDateStyle(), false)
                : canonicalPeriod(source.dimension(), requested.getFirst());
        if (start == null || end == null || start.compareTo(end) >= 0
                || !timeline.containsKey(start) || !timeline.containsKey(end)) return null;
        return new Interval(start, end, timeline.get(start), timeline.get(end));
    }

    /** Local, authorized evidence for incomplete periods or a failed narrative. No extra queries. */
    static String describe(Source source, NavigableMap<String, BigDecimal> timeline, List<String> requested,
                           Interval verified, Locale locale) {
        String title = clip(source.view().getTitle());
        if (verified != null) {
            var y = source.measure();
            String suffix = y.getFormatterCfg() == null ? "" : clip(y.getFormatterCfg().getSuffix());
            return Translator.getForLocale(locale, "i18n_ai_visualization_checked_periods", title,
                    verified.start(), number(displayNumber(y, verified.before())) + suffix,
                    verified.end(), number(displayNumber(y, verified.after())) + suffix,
                    number(displayNumber(y, verified.after().subtract(verified.before()))) + suffix);
        }
        if (timeline.isEmpty()) return Translator.getForLocale(locale, "i18n_ai_visualization_periods_unverified", title);
        var missing = requested.equals(LAST_TWO)
                ? List.of(Objects.toString(CreationComparison.previous(timeline.lastKey(),
                        source.dimension().getDateStyle(), false), ""))
                : requested.stream().filter(key -> !timeline.containsKey(key)).toList();
        if (missing.isEmpty() || missing.contains(""))
            return Translator.getForLocale(locale, "i18n_ai_visualization_periods_unverified", title);
        return Translator.getForLocale(locale, "i18n_ai_visualization_missing_periods", title,
                String.join(" / ", missing), timeline.firstKey(), timeline.lastKey());
    }

    private static boolean complete(Source source, JsonNode points) {
        // A result filling its native row cap cannot prove that every period/member was returned.
        return points.isArray() && !points.isEmpty() && points.size() < source.view.getChartExtRequest().getResultCount();
    }

    private static boolean measurePoint(Source source, JsonNode point) {
        return point.path("value").isNumber() && point.path("quotaList").size() == 1
                && String.valueOf(source.measure().getId()).equals(point.path("quotaList").get(0).path("id").asText());
    }

    /** Only aggregate numbers go to the model. Member names are rendered locally after delivery authorization. */
    record Contribution(Map<String, Object> evidence, String details) { }

    static Contribution breakdown(Source timeline, Source group, Interval interval, JsonNode points, Locale locale) {
        if (!timeline.comparesWith(group) || !complete(group, points)) return null;
        var before = new LinkedHashMap<String, BigDecimal>();
        var after = new LinkedHashMap<String, BigDecimal>();
        String timeId = String.valueOf(timeline.dimension().getId());
        String categoryId = String.valueOf(group.category().getId());
        for (var point : points) {
            var dims = point.path("dimensionList");
            if (!dims.isArray() || dims.size() != 2) return null;
            int timeIndex = timeId.equals(dims.path(0).path("id").asText()) ? 0 : 1;
            var date = dims.path(timeIndex);
            var member = dims.path(1 - timeIndex);
            if (!timeId.equals(date.path("id").asText()) || !categoryId.equals(member.path("id").asText())) return null;
            var period = canonicalPeriod(timeline.dimension(), date.path("value").asText());
            if (period == null) return null;
            if (!period.equals(interval.start()) && !period.equals(interval.end())) continue;
            String label = member.path("value").textValue();
            var rows = period.equals(interval.start()) ? before : after;
            if (label == null || label.isBlank() || label.length() > 100 || !measurePoint(group, point)
                    || rows.put(label, point.path("value").decimalValue()) != null) return null;
        }
        var selection = AnalysisEngine.changes(interval.before, interval.after, before, after);
        if (selection.isEmpty()) return null;
        var difference = interval.after.subtract(interval.before);
        var y = timeline.measure();
        var details = new StringBuilder();
        String dimension = clip(group.category().getName());
        String suffix = y.getFormatterCfg() == null ? "" : clip(y.getFormatterCfg().getSuffix());
        details.append(Translator.getForLocale(locale, "i18n_ai_visualization_contributions", dimension,
                clip(group.view.getTitle()), interval.start, interval.end, number(displayNumber(y, difference)) + suffix));
        var top = new ArrayList<Map<String, Object>>();
        var offsets = new ArrayList<Map<String, Object>>();
        for (var member : selection.get()) {
            var delta = displayNumber(y, member.difference());
            var observed = new LinkedHashMap<String, Object>();
            if (member.before() != null) observed.put("before", displayNumber(y, member.before()));
            if (member.after() != null) observed.put("after", displayNumber(y, member.after()));
            observed.put("change", delta);
            if (member.share() != null) observed.put("netChangePercent", new BigDecimal(member.share()));
            if (member.difference().signum() == difference.signum()) top.add(observed);
            else offsets.add(observed);
            String item = member.share() == null ? "i18n_ai_visualization_movement" : "i18n_ai_visualization_contributor";
            details.append("\n").append(Translator.getForLocale(locale, item,
                    member.label().replace('\n', ' ').replace('\r', ' '), amount(observed, "before", suffix, locale),
                    amount(observed, "after", suffix, locale), number(delta) + suffix, member.share()));
        }
        return new Contribution(Map.of("dimension", dimension, "chart", clip(group.view.getTitle()),
                "from", interval.start, "to", interval.end, "metric", metric(y), "totalBefore", displayNumber(y, interval.before),
                "totalAfter", displayNumber(y, interval.after), "netChange", displayNumber(y, difference),
                "largestSameDirectionChanges", top,
                difference.signum() == 0 ? "balancedChanges" : "offsettingChanges", offsets), details.toString());
    }

    private static String amount(Map<String, Object> observed, String key, String suffix, Locale locale) {
        return observed.get(key) instanceof BigDecimal amount ? number(amount) + suffix
                : Translator.getForLocale(locale, "i18n_ai_visualization_unobserved");
    }

    private static String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private CrossChartAnalysis() { }
}
