package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.extensions.view.dto.ChartExtFilterDTO;
import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.i18n.Translator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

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
        boolean temporal() {
            return list(view.getXAxis()).size() == 1 && Objects.equals(dimension().getDeType(), 1)
                    && PERIODS.contains(Objects.toString(dimension().getDateStyle(), ""));
        }
        boolean additive() {
            if (!GROUPED.contains(view.getType()) || list(view.getXAxis()).size() != 1
                    || list(view.getYAxis()).size() != 1 || !list(view.getXAxisExt()).isEmpty()
                    || !list(view.getYAxisExt()).isEmpty() || !list(view.getExtStack()).isEmpty()
                    || !list(view.getChartExtRequest().getDrill()).isEmpty()) return false;
            var y = measure();
            var calculation = y.getCompareCalc();
            return !y.isAgg() && ("sum".equals(y.getSummary()) || "count".equals(y.getSummary()))
                    && (calculation == null || "none".equalsIgnoreCase(calculation.getType()))
                    && (y.getFormatterCfg() == null || !"percent".equals(y.getFormatterCfg().getType()))
                    && list(y.getFilter()).isEmpty() && list(dimension().getFilter()).isEmpty();
        }
        boolean comparesWith(Source group) {
            if (!temporal() || !additive() || !group.additive() || Objects.equals(group.dimension().getDeType(), 1)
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
            row.put("dimensions", list(view.getXAxis()).stream().limit(6).map(f -> clip(f.getName())).toList());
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
        if (!bounds.equals(LAST_TWO) && (bounds.get(0).compareTo(bounds.get(1)) >= 0
                || bounds.stream().anyMatch(period -> !validPeriod(chosen.getFirst().dimension(), period))))
            throw AiErrors.error("response_invalid");
        return new Selection(chosen, bounds);
    }

    private static final List<String> LAST_TWO = List.of("previous", "latest");

    record Interval(String start, String end, BigDecimal before, BigDecimal after) { }

    static Interval interval(Source source, JsonNode points, List<String> requested) {
        if (!complete(source, points)) return null;
        var timeline = new TreeMap<String, BigDecimal>();
        for (var point : points) {
            var period = timeBucket(source.dimension(), point.path("dimensionList"));
            if (period == null || !measurePoint(source, point) || timeline.put(period, point.path("value").decimalValue()) != null)
                return null;
        }
        if (timeline.size() < 2) return null;
        String end = requested.equals(LAST_TWO) ? timeline.lastKey() : requested.getLast();
        String start = requested.equals(LAST_TWO) ? timeline.lowerKey(end) : requested.getFirst();
        if (!timeline.containsKey(start) || !timeline.containsKey(end)) return null;
        return new Interval(start, end, timeline.get(start), timeline.get(end));
    }

    private static boolean complete(Source source, JsonNode points) {
        // A result filling its native row cap cannot prove that every period/member was returned.
        return points.isArray() && !points.isEmpty() && points.size() < source.view.getChartExtRequest().getResultCount();
    }

    private static boolean measurePoint(Source source, JsonNode point) {
        return point.path("value").isNumber() && point.path("quotaList").size() == 1
                && String.valueOf(source.measure().getId()).equals(point.path("quotaList").get(0).path("id").asText());
    }

    private record Member(String label, BigDecimal before, BigDecimal after) {
        // An absent member contributes nothing to this period's sum, but it is not an observed zero.
        BigDecimal change() {
            return Objects.requireNonNullElse(after, BigDecimal.ZERO).subtract(Objects.requireNonNullElse(before, BigDecimal.ZERO));
        }
    }

    /** Only aggregate numbers go to the model. Member names are rendered locally after delivery authorization. */
    record Contribution(Map<String, Object> evidence, String details) { }

    static Contribution breakdown(Source timeline, Source group, Interval interval, JsonNode points, Locale locale) {
        if (!timeline.comparesWith(group) || !complete(group, points)) return null;
        var before = new LinkedHashMap<String, BigDecimal>();
        var after = new LinkedHashMap<String, BigDecimal>();
        for (var point : points) {
            var dims = point.path("dimensionList");
            if (dims.size() != 2 || !String.valueOf(timeline.dimension().getId()).equals(dims.path(0).path("id").asText())
                    || !String.valueOf(group.dimension().getId()).equals(dims.path(1).path("id").asText())) return null;
            var period = dims.path(0).path("value").asText();
            if (!period.equals(interval.start()) && !period.equals(interval.end())) continue;
            String label = dims.path(1).path("value").textValue();
            var rows = period.equals(interval.start()) ? before : after;
            if (label == null || label.isBlank() || label.length() > 100 || !measurePoint(group, point)
                    || rows.put(label, point.path("value").decimalValue()) != null) return null;
        }
        if (before.isEmpty() || after.isEmpty() || !matches(before, interval.before) || !matches(after, interval.after))
            return null;
        var difference = interval.after.subtract(interval.before);
        if (difference.signum() == 0) return null;
        var y = timeline.measure();
        var labels = new HashSet<>(before.keySet());
        labels.addAll(after.keySet());
        var rows = labels.stream().map(label -> new Member(label, before.get(label), after.get(label)))
                .filter(member -> member.change().signum() == difference.signum())
                .sorted(Comparator.comparing((Member member) -> member.change().abs()).reversed().thenComparing(Member::label))
                .limit(3).toList();
        var details = new StringBuilder();
        String dimension = clip(group.dimension().getName());
        String suffix = y.getFormatterCfg() == null ? "" : clip(y.getFormatterCfg().getSuffix());
        details.append(Translator.getForLocale(locale, "i18n_ai_visualization_contributions", dimension,
                clip(group.view.getTitle()), interval.start, interval.end, number(displayNumber(y, difference)) + suffix));
        var top = new ArrayList<Map<String, Object>>();
        for (var member : rows) {
            var delta = displayNumber(y, member.change());
            var share = member.change().movePointRight(2).divide(difference, 2, RoundingMode.HALF_UP);
            var observed = new LinkedHashMap<String, Object>();
            if (member.before() != null) observed.put("before", displayNumber(y, member.before()));
            if (member.after() != null) observed.put("after", displayNumber(y, member.after()));
            observed.put("change", delta);
            observed.put("netChangePercent", share);
            top.add(observed);
            details.append("\n").append(Translator.getForLocale(locale, "i18n_ai_visualization_contributor",
                    member.label().replace('\n', ' ').replace('\r', ' '), amount(observed, "before", suffix, locale),
                    amount(observed, "after", suffix, locale), number(delta) + suffix, number(share)));
        }
        return new Contribution(Map.of("dimension", dimension, "chart", clip(group.view.getTitle()),
                "from", interval.start, "to", interval.end, "metric", metric(y), "totalBefore", displayNumber(y, interval.before),
                "totalAfter", displayNumber(y, interval.after), "netChange", displayNumber(y, difference),
                "largestSameDirectionChanges", top), details.toString());
    }

    private static boolean matches(Map<String, BigDecimal> groups, BigDecimal total) {
        return groups.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(total) == 0;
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
