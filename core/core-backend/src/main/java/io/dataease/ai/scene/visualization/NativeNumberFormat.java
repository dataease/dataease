package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.Currency;
import java.util.Map;

/** Number-format enums used by the native editor. These validate structured model output. */
record NativeNumberFormat(int divisor, String language, String suffix, Integer decimalCount) {
    private static final Map<Integer,String> CHINESE = Map.of(1, "", 1000, "千", 10000, "万", 1000000, "百万", 100000000, "亿");
    private static final Map<Integer,String> ENGLISH = Map.of(1, "", 1000, "K", 1000000, "M", 1000000000, "B");

    static int divisor(Object value) {
        if (value instanceof String digits) {
            try { value = Integer.valueOf(digits); } catch (NumberFormatException invalid) { throw invalid(); }
        }
        if (value instanceof Number n && n.doubleValue() == n.intValue()
                && (CHINESE.containsKey(n.intValue()) || ENGLISH.containsKey(n.intValue()))) return n.intValue();
        throw invalid();
    }

    static NativeNumberFormat read(JsonNode data) {
        var precision = data.get("decimalCount");
        if (!data.isObject() || data.size() != (precision == null ? 3 : 4) || !data.path("unit").isIntegralNumber()
                || !data.path("unit").canConvertToInt() || !data.path("suffix").isTextual()) throw invalid();
        if (precision != null && (!precision.isIntegralNumber() || !precision.canConvertToInt()
                || precision.intValue() < 0 || precision.intValue() > 10))
            throw new InvalidAnswer("小数位数 decimalCount 必须是 0 到 10 的整数。未指定精度时请省略该项。");
        int unit = data.path("unit").intValue();
        String lang = data.path("unitLanguage").asText();
        String suffix = data.path("suffix").textValue();
        String magnitude = scales(lang).get(unit);
        if (magnitude == null || suffix.length() > 64 || suffix.chars().anyMatch(Character::isISOControl)
                || unit != 1 && repeatedScale(suffix.stripLeading(), magnitude)) throw invalid();
        return new NativeNumberFormat(unit, lang, suffix, precision == null ? null : precision.intValue());
    }

    String displayUnit() {
        return displayUnit(divisor, language, suffix);
    }

    private static Map<Integer, String> scales(Object language) {
        return "ch".equals(language) ? CHINESE : "en".equals(language) ? ENGLISH : Map.of();
    }

    static String displayUnit(Object divisor, Object language, String suffix) {
        if (!(divisor instanceof Number n) || n.doubleValue() != n.intValue()) return "";
        var magnitude = scales(language).get(n.intValue());
        return magnitude == null ? "" : magnitude + suffix;
    }

    // New chart bindings encode the scale in the unit string. Do not infer a
    // conversion or a percentage from the display suffix of another chart.
    static boolean plainUnit(String suffix) {
        return !suffix.isBlank() && suffix.equals(suffix.strip()) && suffix.length() <= 32
                && !suffix.contains("%") && !suffix.contains("％") && suffix.chars().noneMatch(Character::isISOControl)
                && !AuthoringDisplayUnit.hasMagnitude(suffix);
    }

    // 千米、千瓦时 and MB are units in their own right. Only strip a redundant
    // scale when the suffix actually starts with a magnitude, e.g. 万 + 万元.
    private static boolean repeatedScale(String suffix, String magnitude) {
        if (!suffix.startsWith(magnitude)) return false;
        return AuthoringDisplayUnit.hasMagnitude(suffix)
                || currencyCode(suffix.substring(magnitude.length()).stripLeading());
    }

    // The renderer supplies the magnitude. Native set operations can change the divisor
    // and suffix separately, so compare the effective values, not the individual patches.
    static String baseSuffix(Object unit, Object language, String suffix) {
        if (unit == null || suffix.isEmpty()) return suffix;
        String magnitude = scales(language == null ? "ch" : language).get(divisor(unit));
        String trimmed = suffix.strip();
        if (magnitude == null || magnitude.isEmpty() || !repeatedScale(trimmed, magnitude)) return suffix;
        String base = trimmed.substring(magnitude.length()).stripLeading();
        if (repeatedScale(base, magnitude)) throw invalid();
        return base;
    }

    private static boolean currencyCode(String value) {
        if (value.length() != 3) return false;
        try {
            Currency.getInstance(value);
            return true;
        } catch (IllegalArgumentException unknown) {
            return false;
        }
    }

    void verifyScale(String currentSuffix, Object currentDivisor) {
        if (currentSuffix.isEmpty() || currentSuffix.equals(suffix)) return;
        int old = divisor(currentDivisor);
        if (old != 1 && (currentSuffix.equals(CHINESE.getOrDefault(old, "") + suffix)
                || currentSuffix.equals(ENGLISH.getOrDefault(old, "") + suffix))) return;
        throw new InvalidAnswer("The stored base unit differs. Clarify the raw data unit before scaling.");
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Use a supported numeric unit, matching unitLanguage and suffix without duplicating the magnitude.");
    }
}
