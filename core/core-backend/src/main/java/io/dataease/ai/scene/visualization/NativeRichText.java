package io.dataease.ai.scene.visualization;

import java.util.List;
import java.util.Map;
import java.util.Set;

final class NativeRichText {
    static final String SELECTION = "/richTextSelection";
    static final String CONTENT = "/propValue/textValue";

    private NativeRichText() {
    }

    static boolean isProjection(Object value) {
        return value instanceof List<?> runs && runs.size() <= 256
                && runs.stream().allMatch(String.class::isInstance)
                && runs.stream().mapToLong(run -> ((String) run).length()).sum() <= 16384;
    }

    static Object excerpt(Object current) {
        if (!(current instanceof List<?> runs)) return null;
        return runs.stream().limit(16).map(value -> {
            String text = (String) value;
            return text.length() > 160 ? text.substring(0, 160) + "…" : text;
        }).toList();
    }

    static boolean accepts(Object value) {
        if (!(value instanceof List<?> edits) || edits.isEmpty() || edits.size() > 32) return false;
        for (Object edit : edits) {
            if (!(edit instanceof Map<?, ?> selection)
                    || !Set.of("text", "occurrence", "styles", "replacement").containsAll(selection.keySet())
                    || !(selection.get("text") instanceof String text) || text.isBlank() || text.length() > 2048
                    || selection.containsKey("occurrence") && !integer(selection.get("occurrence"), 1, 65536)
                    || !selection.containsKey("replacement") && !selection.containsKey("styles")) return false;
            // One text mutation per selection document keeps occurrence indexes stable.
            boolean replacing = selection.containsKey("replacement");
            if (replacing && (edits.size() != 1 || !(selection.get("replacement") instanceof String replacement)
                    || replacement.isBlank() || replacement.length() > 2048 || replacement.chars().anyMatch(Character::isISOControl)))
                return false;
            if (!selection.containsKey("styles")) continue;
            if (!(selection.get("styles") instanceof Map<?, ?> styles) || !replacing && styles.isEmpty()) return false;
            for (var entry : styles.entrySet()) {
                Object style = entry.getValue();
                boolean valid = switch (String.valueOf(entry.getKey())) {
                    case "color", "backgroundColor" -> NativeVisualEdit.color(style);
                    case "fontSize" -> integer(style, 1, 512);
                    case "letterSpacing" -> range(style, -16, 128);
                    case "lineHeight" -> range(style, 0.5, 12);
                    case "fontFamily" -> style instanceof String font && !font.isBlank()
                            && font.matches("[\\p{L}\\p{M}\\p{N} _,-]{1,120}");
                    case "fontWeight" -> "bold".equals(style) || "normal".equals(style);
                    case "fontStyle" -> "italic".equals(style) || "normal".equals(style);
                    case "textDecoration" -> "underline".equals(style) || "line-through".equals(style);
                    case "verticalAlign" -> "baseline".equals(style) || "super".equals(style) || "sub".equals(style);
                    case "textAlign" -> style instanceof String align && Set.of("left", "center", "right", "justify").contains(align);
                    default -> false;
                };
                if (!valid) return false;
            }
        }
        return true;
    }

    static boolean matches(Object current, Object value) {
        // Oversize documents omit the source projection. The editor always rematches on the full
        // sanitized snapshot before it can present or apply the change.
        if (!(current instanceof List<?> runs)) return true;
        for (Object edit : (List<?>) value) {
            Map<?, ?> selection = (Map<?, ?>) edit;
            String needle = (String) selection.get("text");
            int count = 0;
            for (Object run : runs) {
                String text = (String) run;
                for (int index = text.indexOf(needle); index >= 0; index = text.indexOf(needle, index + needle.length())) count++;
            }
            if (selection.get("occurrence") instanceof Number occurrence ? occurrence.intValue() > count : count != 1) return false;
        }
        return true;
    }

    private static boolean range(Object value, double min, double max) {
        return value instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= min && n.doubleValue() <= max;
    }

    private static boolean integer(Object value, int min, int max) {
        return range(value, min, max) && ((Number) value).doubleValue() == ((Number) value).intValue();
    }
}
