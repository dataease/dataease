package io.dataease.ai.scene.visualization;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Only compare actual buckets. A missing bucket is not a period with zero sales. */
record CreationComparison(String from, String to, BigDecimal before, BigDecimal after) {
    static CreationComparison select(CreationAnalysisPlan plan, NavigableMap<String, BigDecimal> points) {
        if ("none".equals(plan.comparison()) || points.size() < 2) return null;
        String grain = plan.time().dateStyle();
        var periods = plan.periods();
        String end = periods.isEmpty() ? points.lastKey() : periods.getLast();
        String start = periods.isEmpty() ? previous(end, grain, "yearAgo".equals(plan.comparison())) : periods.getFirst();
        if (start == null || start.compareTo(end) >= 0 || points.get(start) == null || points.get(end) == null) return null;
        return new CreationComparison(start, end, points.get(start), points.get(end));
    }

    // Native y_Q groups use YYYY-1, while the planner uses YYYY-Q1. Display an unambiguous quarter
    // and use the same key for both the trend and the independently grouped contribution query.
    static String period(Object raw, String grain) {
        String key = Objects.toString(raw, "");
        if ("y_Q".equals(grain) && key.length() <= 7 && key.matches("[0-9]{4}(?:-|Q)[1-4]"))
            return key.substring(0, 4) + "-Q" + key.charAt(5);
        if ("y_W".equals(grain) && key.length() == 7 && key.matches("[0-9]{4}W[0-9]{2}"))
            return key.substring(0, 4) + "-" + key.substring(4);
        return key;
    }

    static String previous(String key, String grain, boolean yearly) {
        try {
            return switch (grain) {
                case "y" -> Year.parse(key).minusYears(1).toString();
                case "y_Q" -> {
                    if (!key.matches("[0-9]{4}-?Q[1-4]")) yield null;
                    int quarter = Integer.parseInt(key.substring(key.length() - 1));
                    Year year = Year.parse(key.substring(0, 4));
                    yield (yearly || quarter == 1 ? year.minusYears(1) : year)
                            + key.substring(4, key.length() - 1) + (yearly ? quarter : quarter == 1 ? 4 : quarter - 1);
                }
                case "y_W" -> {
                    if (yearly || !key.matches("[0-9]{4}-?W[0-9]{2}")) yield null;
                    String iso = key.substring(0, 4) + "-W" + key.substring(key.length() - 2) + "-1";
                    var formatter = java.time.format.DateTimeFormatter.ISO_WEEK_DATE;
                    String last = formatter.format(LocalDate.parse(iso, formatter).minusWeeks(1)).substring(0, 8);
                    yield key.length() == 8 ? last : last.replace("-", "");
                }
                case "y_M_d_H" -> {
                    if (key.length() != 13 || key.charAt(10) != ' ') yield null;
                    var hour = LocalDateTime.parse(key.replace(' ', 'T') + ":00");
                    var prior = yearly ? hour.minusYears(1) : hour.minusHours(1);
                    yield prior.toString().substring(0, 13).replace('T', ' ');
                }
                case "y_M" -> YearMonth.parse(key).minusMonths(yearly ? 12 : 1).toString();
                case "y_M_d" -> {
                    var day = LocalDate.parse(key);
                    yield (yearly ? day.minusYears(1) : day.minusDays(1)).toString();
                }
                default -> null;
            };
        } catch (DateTimeException invalid) {
            return null;
        }
    }

    BigDecimal difference() { return after.subtract(before); }

    String growth() {
        return before.signum() > 0 ? AnalysisEngine.percentage(difference(), before) : null;
    }

    List<AnalysisEngine.Contributor> reconcile(Map<String, BigDecimal> first, Map<String, BigDecimal> last) {
        return AnalysisEngine.changes(before, after, first, last).orElse(List.of());
    }

    static String number(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    static BigDecimal decimal(Object raw) {
        if (raw == null) return null;
        String value = raw.toString();
        if (value.isBlank() || value.length() > 100) return null;
        try {
            var amount = new BigDecimal(value);
            return amount.scale() < -64 || amount.scale() > 64 ? null : amount;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }
}
