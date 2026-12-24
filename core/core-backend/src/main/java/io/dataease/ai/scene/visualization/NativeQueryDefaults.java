package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Defaults for new VQuery conditions. Existing values never need to enter the model context. */
final class NativeQueryDefaults {
    private static final Set<String> RANGES = Set.of("today", "yesterday", "thisMonth", "lastMonth",
            "thisQuarter", "lastQuarter", "thisYear", "lastYear", "LastThreeDays", "LastThreeMonths", "LastSixMonths",
            "LastTwelveMonths", "YearToThisMonth", "YearToLastMonthEnd", "monthToYesterday", "LastMonthFull",
            "monthBeginning", "yearBeginning");

    static void copy(Map<?,?> item, String type, Map<String,Object> result) {
        if (item.containsKey("multiple")) {
            if (!(item.get("multiple") instanceof Boolean multiple) || !Set.of("0", "2").contains(type)) throw invalid();
            result.put("multiple", multiple);
        }
        if (item.containsKey("relativeRange")) {
            if (!"7".equals(type) || !(item.get("relativeRange") instanceof String range) || !RANGES.contains(range)
                    || item.containsKey("defaults")) throw invalid();
            result.put("relativeRange", range);
        }
        if (!item.containsKey("defaults")) return;
        if (!(item.get("defaults") instanceof List<?> values) || values.isEmpty() || values.size() > 64
                || values.stream().anyMatch(value -> !(value instanceof String s) || s.isBlank() || s.length() > 256
                || s.chars().anyMatch(Character::isISOControl))) throw invalid();
        List<String> defaults = values.stream().map(String.class::cast).toList();
        boolean range = Set.of("7", "22").contains(type);
        if (range ? defaults.size() != 2 : (defaults.size() > 1 && !Boolean.TRUE.equals(result.get("multiple"))
                || new HashSet<>(defaults).size() != defaults.size())) throw invalid();
        try {
            if (Set.of("1", "7").contains(type)) {
                var dates = defaults.stream().map(LocalDate::parse).toList();
                if (dates.getFirst().isAfter(dates.getLast()) || dates.getFirst().getYear() < 1000 || dates.getLast().getYear() > 9999) throw invalid();
            } else if (Set.of("2", "5", "22").contains(type)) {
                var numbers = defaults.stream().map(BigDecimal::new).toList();
                if (numbers.stream().anyMatch(n -> !Double.isFinite(n.doubleValue()))
                        || range && numbers.getFirst().compareTo(numbers.getLast()) > 0) throw invalid();
            }
        } catch (NumberFormatException | DateTimeParseException ex) {
            throw invalid();
        }
        result.put("defaults", defaults);
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("请核对筛选控件和默认值。多选仅适用下拉，区间须先小后大，固定日期采用 YYYY-MM-DD，动态日期区间只填 relativeRange。");
    }
}
