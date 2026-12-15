package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.util.Map;

/** Number-format enums used by the native editor. These validate structured model output. */
record NativeNumberFormat(int divisor, String language, String suffix) {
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
        if (!data.isObject() || data.size() != 3 || !data.path("unit").isIntegralNumber()
                || !data.path("unit").canConvertToInt() || !data.path("suffix").isTextual()) throw invalid();
        int unit = data.path("unit").intValue();
        String lang = data.path("unitLanguage").asText();
        String suffix = data.path("suffix").textValue();
        String magnitude = scales(lang).get(unit);
        if (magnitude == null || suffix.length() > 64 || suffix.chars().anyMatch(Character::isISOControl)
                || unit != 1 && suffix.startsWith(magnitude)) throw invalid();
        return new NativeNumberFormat(unit, lang, suffix);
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
