package io.dataease.chart.util;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

/** One annual fact per row. Resolve all measures against one observed year, even when years are sparse. */
public final class AnnualSnapshot {
    public static final int MAX_YEARS = 128;
    public static final int MAX_FIELDS = 96;
    public static final String MARKER = "latestCompleteYear";
    public static final String MISSING_YEAR = "i18n_ai_visualization_missing_year";
    private static final Pattern YEAR = Pattern.compile("(?:19|20|21)\\d{2}");
    private AnnualSnapshot() { }

    public static boolean valid(String value) {
        return value != null && YEAR.matcher(value).matches();
    }

    public static String select(List<? extends Map<?, ?>> rows, String year, String count, List<String> required) {
        if (rows.isEmpty() || rows.size() > MAX_YEARS || required.isEmpty() || required.size() > MAX_FIELDS) return null;
        String latest = null;
        var seen = new HashSet<String>();
        for (var row : rows) {
            var raw = row.get(year);
            if (raw == null) continue;
            String key = raw instanceof Number n ? decimal(n).stripTrailingZeros().toPlainString() : raw.toString();
            if (!valid(key) || !seen.add(key)) return null;
            if (!one(row.get(count)) || required.stream().anyMatch(field -> !one(row.get(field)))) continue;
            if (latest == null || key.compareTo(latest) > 0) latest = key;
        }
        return latest;
    }

    private static boolean one(Object value) {
        return value instanceof Number n ? decimal(n).compareTo(BigDecimal.ONE) == 0 : "1".equals(value);
    }

    private static BigDecimal decimal(Number value) {
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException invalid) {
            return BigDecimal.ZERO;
        }
    }
}
