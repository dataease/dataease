package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Native number formatters divide by unit and render its magnitude before appending the suffix. */
final class NativeNumberFormat {
    private record Scale(String label, int divisor, String language) { }

    private static final List<Scale> SCALES = List.of(
            new Scale("百万", 1_000_000, "ch"), new Scale("百萬", 1_000_000, "ch"),
            new Scale("亿", 100_000_000, "ch"), new Scale("億", 100_000_000, "ch"),
            new Scale("万", 10_000, "ch"), new Scale("萬", 10_000, "ch"), new Scale("千", 1_000, "ch"),
            new Scale("K", 1_000, "en"), new Scale("M", 1_000_000, "en"), new Scale("B", 1_000_000_000, "en"));
    private static final Set<Integer> DIVISORS = Set.of(1, 1_000, 10_000, 1_000_000, 100_000_000, 1_000_000_000);
    private static final Pattern LITERAL = Pattern.compile(
            "(?iu)(?:只.{0,8}(?:后缀|後綴)|不(?:做|要|需)?(?:换算|換算|转换|轉換|缩放|縮放)"
                    + "|(?:literal|only|just)\\b.{0,16}\\bsuffix|(?:without|no)\\s+(?:scal\\w*|conversion))");
    private static final Pattern SUFFIX = Pattern.compile("(?iu)后缀|後綴|\\bsuffix\\b");
    private static final Pattern CONVERT = Pattern.compile(
            "(?iu)(?:单位|單位|换算|換算|转换|轉換|\\b(?:units?|convert|conversion)\\b)");

    private NativeNumberFormat() { }

    static Object divisor(Object value) {
        if (value instanceof String digits && DIVISORS.stream().anyMatch(i -> i.toString().equals(digits))) {
            return Integer.valueOf(digits);
        }
        if (value instanceof Number n && n.doubleValue() == n.intValue() && DIVISORS.contains(n.intValue())) {
            return n.intValue();
        }
        throw new InvalidAnswer("Use a numeric divisor from the native formatter unit list.");
    }

    static void normalize(Map<String, Object> writes, Set<String> fields, Function<String, Object> current, String request) {
        boolean conversion = CONVERT.matcher(request).find();
        boolean literal = LITERAL.matcher(request).find() || SUFFIX.matcher(request).find() && !conversion;
        var groups = writes.keySet().stream().filter(p -> p.endsWith("/unit") || p.endsWith("/suffix"))
                .map(p -> p.substring(0, p.lastIndexOf('/') + 1)).distinct().toList();
        for (String path : groups) {
            if (!fields.containsAll(List.of(path + "unit", path + "unitLanguage", path + "suffix"))) continue;
            var changedUnit = writes.get(path + "unit");
            String suffix = Objects.toString(writes.getOrDefault(path + "suffix", current.apply(path + "suffix")), "");
            if (literal) {
                if (changedUnit != null && !changedUnit.toString().equals(Objects.toString(current.apply(path + "unit"), "1"))) {
                    throw new InvalidAnswer("For a literal suffix edit, retain the existing number format divisor.");
                }
                continue;
            }
            for (var scale : SCALES) {
                boolean includesMagnitude = suffix.startsWith(scale.label());
                String display = includesMagnitude ? suffix : scale.label() + suffix;
                boolean duplicate = includesMagnitude && Objects.equals(changedUnit, scale.divisor()) && writes.containsKey(path + "suffix");
                if (isWordPrefix(scale, display) || !duplicate && !(conversion && containsUnit(request, display))) continue;
                if (changedUnit == null) {
                    // A plain suffix edit alone establishes a conversion only for an explicitly requested
                    // magnitude and a verifiable base unit (including the common currency suffix).
                    String oldSuffix = Objects.toString(current.apply(path + "suffix"), "");
                    if (!includesMagnitude || !(suffix.substring(scale.label().length()).equals(oldSuffix)
                            || suffix.matches("(?:百万|百萬|[万萬千亿億])(?:元|圆|圓|美元|港元|日元|欧元)"))) continue;
                } else if (!Objects.equals(changedUnit, scale.divisor())) {
                    continue;
                }
                if ("percent".equals(writes.getOrDefault(path + "type", current.apply(path + "type")))) {
                    throw new InvalidAnswer("This formatter displays a percentage. Apply a monetary scale to the requested amount formatter.");
                }
                writes.put(path + "unit", scale.divisor());
                writes.put(path + "unitLanguage", scale.language());
                if (fields.contains(path + "explicitUnitLanguage")) writes.put(path + "explicitUnitLanguage", true);
                if (includesMagnitude) writes.put(path + "suffix", suffix.substring(scale.label().length()));
                break;
            }
        }
    }

    private static boolean containsUnit(String request, String unit) {
        int at = request.indexOf(unit);
        while (at >= 0) {
            if (at == 0 || "十百千万萬亿億".indexOf(request.charAt(at - 1)) < 0) return true;
            at = request.indexOf(unit, at + unit.length());
        }
        return false;
    }

    private static boolean isWordPrefix(Scale scale, String unit) {
        return "en".equals(scale.language()) && unit.length() > 1
                && ((unit.charAt(1) >= 'a' && unit.charAt(1) <= 'z') || (unit.charAt(1) >= 'A' && unit.charAt(1) <= 'Z'));
    }

    record Unit(int divisor, String language, String suffix) { }

    static boolean hasScale(String display) {
        return SCALES.stream().anyMatch(scale -> display.startsWith(scale.label()) && !isWordPrefix(scale, display));
    }

    /** Resolve an explicit display scale only when it preserves the metric's known base unit. */
    static Unit scaledUnit(String display, String existingSuffix, Object existingDivisor) {
        if (!(existingDivisor instanceof Number n) || n.doubleValue() != n.intValue() || !DIVISORS.contains(n.intValue())) return null;
        for (var scale : SCALES) {
            if (!display.startsWith(scale.label()) || isWordPrefix(scale, display)) continue;
            String suffix = display.substring(scale.label().length());
            boolean sameBase = suffix.equals(existingSuffix) || SCALES.stream()
                    .anyMatch(s -> s.divisor() == n.intValue() && (s.label() + suffix).equals(existingSuffix));
            if (sameBase) return new Unit(scale.divisor(), scale.language(), suffix);
        }
        return null;
    }
}
