package io.dataease.chart.util;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Resolve a display scale from an explicit field annotation, never from a chart title or a user's prose. */
public final class AuthoringDisplayUnit {
    private AuthoringDisplayUnit() { }

    private static final Pattern ANNOTATION = Pattern.compile("(?:\\(([^()]{1,32})\\)|\\[([^\\[\\]]{1,32})])$");
    private static final Pattern PREFIX = Pattern.compile("^(万亿|百万|亿|万|千(?!瓦|克|米|焦|伏|安|赫|欧|卡|牛|升|帕|分)|[KMB](?=$|[^a-zA-Z]))(.*)$");
    private static final Map<String, Integer> POWERS = Map.of("千", 3, "万", 4, "百万", 6, "亿", 8, "万亿", 12,
            "K", 3, "M", 6, "B", 9);

    private record Unit(String prefix, String base) {
        static Unit read(String value) {
            var matcher = PREFIX.matcher(value);
            return matcher.matches() ? new Unit(matcher.group(1), matcher.group(2).stripLeading()) : new Unit("", value);
        }

        int power() { return POWERS.getOrDefault(prefix, 0); }
    }

    public record Conversion(int source, int target, String suffix, String language) {
        public int exponent() { return target - source; }
        // The editor's largest supported divisor is 10^9. A larger
        // display scale stays in the suffix and uses one exact decimal ratio.
        public BigDecimal multiplier() {
            int power = target > 9 ? source - target : source;
            if (power == 0) return null;
            return power > 0 ? BigDecimal.TEN.pow(power) : BigDecimal.ONE.scaleByPowerOfTen(power);
        }
        public int divisor() { return target > 9 ? 1 : (int) Math.pow(10, target); }
    }

    public static String annotation(String field, String aggregation) {
        if (field == null || aggregation != null && Set.of("count", "count_distinct").contains(aggregation)) return "";
        var suffix = field.stripTrailing().replace('（', '(').replace('）', ')').replace('％', '%');
        var matcher = ANNOTATION.matcher(suffix);
        return matcher.find() ? (matcher.group(1) != null ? matcher.group(1) : matcher.group(2)).strip() : "";
    }

    /** Inherit only a declared unit. A trailing qualifier such as (tax included)
     * or the original unit of a counted identifier is not a measure label. */
    public static String declaredUnit(String field, String aggregation) {
        String unit = annotation(field, aggregation);
        return physical(Unit.read(unit).base) ? unit : null;
    }

    public static boolean alreadyIn(String field, String unit, String aggregation) {
        return unit != null && !unit.isBlank() && unit.equals(annotation(field, aggregation));
    }

    /** A nullable multiplier keeps old charts and exact stored units byte-compatible.
     * E.g. 12,500 万元 to 亿元 has source 4 and target 8, not source 0 and target 8. */
    public static Conversion conversion(String field, String display, String aggregation) {
        var stored = annotation(field, aggregation);
        if (display == null || display.isBlank() || display.equals(stored))
            return new Conversion(0, 0, display == null ? "" : display, "ch");
        var from = Unit.read(stored);
        var to = Unit.read(display);
        var source = from.base.equals(to.base) || to.base.isEmpty() ? from.power() : 0;
        return new Conversion(source, to.power(), to.power() > 9 ? display : to.base,
                Set.of("K", "M", "B").contains(to.prefix) ? "en" : "ch");
    }

    public static boolean sameBase(String field, String display) {
        var from = Unit.read(annotation(field, null));
        var to = Unit.read(display);
        return !from.base.isEmpty() && from.base.equals(to.base);
    }

    public static boolean compatible(String field, String display, String aggregation) {
        if (display == null || display.isBlank()) return true;
        var from = Unit.read(annotation(field, aggregation));
        var to = Unit.read(display);
        if (from.base.isEmpty() || to.base.isEmpty() || from.base.equals(to.base)) return true;
        // A qualifier like "含税" is not a unit. Only reject proven dimension/currency conflicts.
        return !physical(from.base);
    }

    private static boolean physical(String unit) {
        return Set.of("元", "美元", "日元", "欧元", "港元", "人民币", "人", "人次", "吨", "吨次", "件",
                "单", "户", "家", "个", "米", "千米", "千克", "千瓦时", "平方米", "公顷", "公里", "次",
                "座", "TEU", "标箱", "%", "个百分点", "CNY", "USD", "EUR", "份", "元/人", "笔", "套", "项",
                "人天", "元/平方米", "公尺", "秒", "小时", "天", "车次", "个点", "度", "艘", "家次",
                "条", "张", "微克/立方米", "平方公里").contains(unit);
    }
}
