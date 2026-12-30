package io.dataease.chart.util;

import java.util.Set;

/** Only an explicit unit annotation on a source field is evidence of its stored scale.
 * Counting rows has its own scale. Neither conversation text nor chart titles are examined. */
public final class AuthoringDisplayUnit {
    private AuthoringDisplayUnit() { }

    public static boolean alreadyIn(String field, String unit, String aggregation) {
        if (field == null || unit == null || unit.isBlank()
                || aggregation != null && Set.of("count", "count_distinct").contains(aggregation)) return false;
        String suffix = field.stripTrailing().replace('（', '(').replace('）', ')').replace('％', '%');
        return suffix.endsWith("(" + unit + ")") || suffix.endsWith("[" + unit + "]");
    }
}
