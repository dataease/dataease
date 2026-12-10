package io.dataease.ai.configuration;

import io.dataease.ai.support.AiErrors;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

/** The numeric policy and the administrator's independent choice of display unit. */
record AiLengthLimit(int value, String unit) {
    // A positive int has at most 10 integral digits. Dividing it by 2^20 needs at most 20 decimal places.
    // Discard padding in the grammar so even long equivalent representations do bounded arithmetic.
    private static final Pattern LENGTH = Pattern.compile("(?=[0-9]|\\.[0-9])0*+([0-9]{0,10})(?:\\.([0-9]{1,20})0*+)?\\s*([kKmM]?)");

    static AiLengthLimit resolve(String text, Integer numeric, int previous, String previousUnit) {
        if (text == null) return numeric == null || numeric == previous
                ? new AiLengthLimit(previous, previousUnit) : new AiLengthLimit(numeric, null);
        // Older pages spread the entire GET response into their POST. Only the integer was edited.
        if (numeric != null && numeric != previous && display(previous, previousUnit).equals(text.strip()))
            return new AiLengthLimit(numeric, null);
        var match = LENGTH.matcher(text.strip());
        if (!match.matches()) throw AiErrors.error("invalid");
        String unit = match.group(3).toUpperCase(Locale.ROOT);
        try {
            String whole = match.group(1).isEmpty() ? "0" : match.group(1);
            String decimal = match.group(2) == null ? whole : whole + "." + match.group(2);
            int value = new BigDecimal(decimal).multiply(scale(unit)).intValueExact();
            if ((value == 0 && !unit.isEmpty()) || (numeric != null && numeric != value)) throw AiErrors.error("invalid");
            return new AiLengthLimit(value, unit.isEmpty() ? null : unit);
        } catch (ArithmeticException invalid) {
            throw AiErrors.error("invalid");
        }
    }

    static String display(int value, String unit) {
        return unit == null ? Integer.toString(value) : BigDecimal.valueOf(value).divide(scale(unit))
                .stripTrailingZeros().toPlainString() + unit;
    }

    private static BigDecimal scale(String unit) {
        return BigDecimal.valueOf(switch (unit) { case "K" -> 1024; case "M" -> 1048576; default -> 1; });
    }
}
