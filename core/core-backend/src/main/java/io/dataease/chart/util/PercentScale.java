package io.dataease.chart.util;

import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import org.apache.calcite.sql.SqlCall;
import org.apache.calcite.sql.SqlKind;
import org.apache.calcite.sql.SqlLiteral;
import org.apache.calcite.sql.SqlNode;
import org.apache.calcite.sql.fun.SqlCase;
import org.apache.calcite.sql.parser.SqlParseException;
import org.apache.calcite.sql.parser.SqlParser;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Determines how to display an explicitly requested percentage without exposing the underlying formula. */
public final class PercentScale {
    private static final Pattern FIELD = Pattern.compile("\\[[^\\[\\]\\r\\n]{1,128}]");
    private static final Pattern POINTS = Pattern.compile("0\\s*[-~～至到]\\s*100(?![\\d.])");
    private static final Pattern FRACTION = Pattern.compile("0\\s*[-~～至到]\\s*1(?![\\d.%])");
    // Only an explicit scale annotation on the field is evidence. An
    // instruction in a chat, a rate-like name or a sampled value is not.
    private static final Pattern SCALED_PERCENT = Pattern.compile(
            "(?:百分数|百分比|百分值|[%％])\\s*[，,（(]?\\s*已(?:经)?\\s*(?:乘以?|[×*])\\s*100(?![\\d.])");
    private PercentScale() { }

    /** True means percentage points, false means a fraction, null means the source scale is unknown. */
    public static Boolean isPercentagePoints(ChartViewFieldDTO field) {
        String expression = field.getOriginName();
        if (ExtFieldConstant.EXT_CALC.equals(field.getExtField()) && expression != null && expression.length() <= 8192) {
            try {
                var parsed = SqlParser.create(FIELD.matcher(expression).replaceAll("de_field")).parseExpression();
                var known = scale(parsed);
                if (known != null) return known;
            } catch (SqlParseException ignored) {
                // A provider-specific expression can still have an explicit documented unit.
            }
        }
        String meaning = Objects.toString(field.getDescription(), "") + " " +
                (Boolean.TRUE.equals(field.getSemanticConfirmed()) ? Objects.toString(field.getSemanticDescription(), "") : "");
        boolean points = POINTS.matcher(meaning).find() || SCALED_PERCENT.matcher(meaning).find();
        boolean fraction = FRACTION.matcher(meaning).find();
        return points == fraction ? null : points;
    }

    private static Boolean scale(SqlNode node) {
        if (!(node instanceof SqlCall call) || call.operandCount() == 0) return null;
        if (call instanceof SqlCase conditional) {
            // The calculation assistant guards a zero denominator with a
            // CASE. Null and zero are scale-neutral. Require every other
            // result branch to give the same proof, never inspect WHEN.
            Boolean result = null;
            var outputs = new java.util.ArrayList<>(conditional.getThenOperands().getList());
            outputs.add(conditional.getElseOperand());
            for (var output : outputs) {
                if (output == null || output instanceof SqlLiteral literal && (literal.getValue() == null
                        || literal.getValue() instanceof BigDecimal value && value.signum() == 0)) continue;
                Boolean branch = scale(output);
                if (branch == null || result != null && !result.equals(branch)) return null;
                result = branch;
            }
            return result;
        }
        if (node.getKind() == SqlKind.CAST || Set.of("ROUND", "COALESCE", "NULLIF").contains(call.getOperator().getName())) {
            return scale(call.operand(0));
        }
        if (node.getKind() == SqlKind.DIVIDE) {
            return timesHundred(call.operand(0));
        }
        if (timesHundred(call) && (Boolean.FALSE.equals(scale(call.operand(0))) || Boolean.FALSE.equals(scale(call.operand(1))))) {
            return true;
        }
        return null;
    }

    private static boolean timesHundred(SqlNode node) {
        return node instanceof SqlCall call && node.getKind() == SqlKind.TIMES &&
                call.getOperandList().stream().anyMatch(n -> n instanceof SqlLiteral literal &&
                        literal.getValue() instanceof BigDecimal value && value.compareTo(BigDecimal.valueOf(100)) == 0);
    }
}
