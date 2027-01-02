package io.dataease.chart.util;

import io.dataease.extensions.view.dto.ChartViewDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Natural order for explicitly enumerated categories in generated, unranked charts. */
public final class AuthoringCategoryOrder {
    private AuthoringCategoryOrder() { }

    // No member names or sampled values are persisted in the chart. Derive
    // ordering only from the rows visible in this particular query.
    private static final Map<String, Integer> NUMBERS = ordinals();

    private static Map<String, Integer> ordinals() {
        var numbers = new HashMap<String, Integer>();
        for (int n = 1; n <= 99; n++) {
            numbers.put(chineseOrdinal(n), n);
            numbers.put(Integer.toString(n), n);
        }
        return Map.copyOf(numbers);
    }

    public static String chineseOrdinal(int value) {
        if (value < 1 || value > 99) return null;
        String digits = "一二三四五六七八九";
        int tens = value / 10;
        int units = value % 10;
        String prefix = tens == 0 ? "" : (tens == 1 ? "十" : digits.charAt(tens - 1) + "十");
        return units == 0 ? prefix : prefix + digits.charAt(units - 1);
    }

    private static boolean marked(ChartViewFieldDTO field) {
        return field != null && Integer.valueOf(0).equals(field.getDeType()) && field.configurationExtensions() != null
                && Boolean.TRUE.equals(field.configurationExtensions().get("ordinalLabels"));
    }

    private static boolean conflicts(ChartViewFieldDTO field) {
        return field.getSort() != null && !"none".equals(field.getSort()) && !"asc".equals(field.getSort())
                || field.getCustomSort() != null && !field.getCustomSort().isEmpty();
    }

    private static boolean ranked(ChartViewFieldDTO metric) {
        return metric.getSort() != null && !"none".equals(metric.getSort())
                || metric.getCompareCalc() != null && !"none".equals(metric.getCompareCalc().getType());
    }

    public static List<String[]> arrange(ChartViewDTO view, List<ChartViewFieldDTO> dimensions,
                                         List<ChartViewFieldDTO> metrics, List<String[]> rows) {
        if (dimensions == null || dimensions.isEmpty() || dimensions.size() > 2) return rows;
        int column = dimensions.size() - 1;
        var field = dimensions.get(column);
        if (!marked(field) || column == 0 && !"asc".equals(field.getSort())) return rows;
        if (rows == null || rows.size() < 2 || view.getType() == null
                || !Set.of("bar", "line", "bar-group").contains(view.getType())
                || view.getSortPriority() != null && !view.getSortPriority().isEmpty()
                || view.getDrillFields() != null && !view.getDrillFields().isEmpty()
                || dimensions.stream().anyMatch(AuthoringCategoryOrder::conflicts)
                || metrics == null || metrics.stream().anyMatch(AuthoringCategoryOrder::ranked)) return rows;
        if ("custom".equals(view.getResultMode()) && view.getResultCount() != null
                && rows.size() >= view.getResultCount()) return rows;
        var order = new HashMap<String, Integer>();
        var used = new HashSet<Integer>();
        for (String[] row : rows) {
            if (row == null || row.length <= column || row[column] == null) return rows;
            String text = row[column];
            if (order.containsKey(text)) continue;
            int split = text.indexOf('、');
            if (split <= 0 || split > 3 || split + 1 == text.length()) return rows;
            Integer ordinal = NUMBERS.get(text.substring(0, split));
            if (ordinal == null || !used.add(ordinal)) return rows;
            order.put(text, ordinal);
        }
        // Only a complete 1..N enumeration. Ordinary strings, dates, page
        // fragments, ambiguous ordinals and metric-driven rankings stay as-is.
        if (used.size() < 2 || Collections.max(used) != used.size()) return rows;
        var sorted = new ArrayList<>(rows);
        Comparator<String[]> byOrdinal = Comparator.comparingInt(row -> order.get(row[column]));
        // Never reorder the dates/channels on the leading axis.
        for (int start = 0, end; start < sorted.size(); start = end) {
            end = start + 1;
            while (end < sorted.size() && (column == 0 || Objects.equals(sorted.get(start)[0], sorted.get(end)[0]))) {
                end++;
            }
            sorted.subList(start, end).sort(byOrdinal);
        }
        return sorted;
    }
}
