package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.AddableComponent;
import io.dataease.api.ai.conversation.AiVisualizationDtos.AxisRule;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Field;

import java.util.*;
import java.util.function.Function;

/**
 * Project native field-drop constraints into the model and recheck before signing a plan.
 * A toolbar rule can restrict an authorized binding, never grant field or chart access.
 */
final class NativeAxisRules {
    private NativeAxisRules() { }

    static void groupedPoints(Map<String, List<String>> axes, Function<String, Field> lookup) {
        if (axes.getOrDefault("/extColor", List.of()).size() != 1
                || axes.getOrDefault("/xAxis", List.of()).size() != 1
                || axes.getOrDefault("/yAxis", List.of()).size() != 1)
            throw new InvalidAnswer("按对象分组的多维散点图需要一个 /extColor 对象维度、一个 /xAxis 指标和一个 /yAxis 指标。");
        for (var entry : axes.entrySet()) {
            boolean category = "/extColor".equals(entry.getKey());
            for (var id : entry.getValue()) {
                var field = lookup.apply(id);
                if (field == null || !(category ? "d" : "q").equals(field.groupType()))
                    throw new InvalidAnswer("按对象分组时，只有 /extColor 是维度，坐标和其他轴都要用指标。按时间或明细逐行绘制时用 detail。");
            }
        }
    }

    static void checkDirectory(AddableComponent chart) {
        if (chart.axisRules() == null) return;
        if (chart.axes() == null || !chart.axes().containsAll(chart.axisRules().keySet())) throw invalid();
        for (var rule : chart.axisRules().values()) {
            if (rule == null || rule.type() != null && !Set.of("d", "q").contains(rule.type())
                    || rule.limit() != null && (rule.limit() < 0 || rule.limit() > 65535)
                    || rule.sameTypeAs() != null && !NativeChartBindings.axisPaths().contains(rule.sameTypeAs())
                    || (rule.limitAxis() == null) != (rule.limitWhen() == null)
                    || rule.limitAxis() != null && (!NativeChartBindings.axisPaths().contains(rule.limitAxis())
                            || rule.limitWhen() < 0 || rule.limitWhen() > 65535)
                    || !bounded(rule.deTypes()) || !bounded(rule.summaries()) || !bounded(rule.excludeIds())
                    || !bounded(rule.alternatives())) throw invalid();
            if (rule.alternatives() != null) for (var alt : rule.alternatives())
                if (alt.type() == null || !Set.of("q", "d").contains(alt.type()) || !bounded(alt.deTypes())) throw invalid();
        }
    }

    private static boolean bounded(List<?> values) {
        return values == null || values.size() <= 64 && values.stream().allMatch(Objects::nonNull);
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("请重新读取当前编辑器中的图表轴定义。");
    }

    // Compact contracts are shared by compatible chart families. Never put a native ID in a prompt.
    static List<String> describe(AddableComponent chart) {
        if (chart.axisRules() == null) return List.of();
        var result = new ArrayList<String>();
        for (var axis : chart.axes()) {
            var rule = chart.axisRules().get(axis);
            if (rule == null || "/drillFields".equals(axis) || "/extLabel".equals(axis) || "/extTooltip".equals(axis)) continue;
            String role = roles(rule);
            String count = rule.limit() != null && rule.limit() > 0 ? String.valueOf(rule.limit()) : "*";
            String need = Boolean.TRUE.equals(rule.required()) ? "!" : "";
            result.add(axis + "=" + role + need + count);
        }
        return result;
    }

    private static String roles(AxisRule rule) {
        if (rule.alternatives() == null || rule.alternatives().isEmpty()) return Objects.toString(rule.type(), "d|q");
        var types = new LinkedHashSet<String>();
        rule.alternatives().forEach(alt -> types.add(alt.type()));
        return String.join("|", types);
    }

    private static boolean typeMatches(List<Integer> types, Field field) {
        return types == null || types.contains(field.deType());
    }

    private static boolean accepts(AxisRule rule, Field field, String role) {
        if (!typeMatches(rule.deTypes(), field)
                || Boolean.TRUE.equals(rule.excludeCount()) && "-1".equals(field.id())
                || rule.excludeIds() != null && rule.excludeIds().contains(field.id())) return false;
        if (rule.alternatives() != null) return rule.alternatives().stream()
                .anyMatch(alt -> alt.type().equals(role) && typeMatches(alt.deTypes(), field));
        return rule.type() == null || rule.type().equals(role);
    }

    // An explicit count is an aggregate on a copy of the field. Keep the physical field
    // and the distinction between row count and distinct values, including in receipts.
    private static Set<String> counts(AddableComponent chart, Object metrics) {
        if ("metric-board".equals(chart.innerType()) || !(metrics instanceof List<?> rows)) return Set.of();
        var result = new HashSet<String>();
        for (var row : rows) if (row instanceof Map<?, ?> m && m.get("fieldId") instanceof String id
                && ("count".equals(m.get("aggregation")) || "count_distinct".equals(m.get("aggregation")))) result.add(id);
        return result;
    }

    private static String role(Field field, String axis, AxisRule rule, Set<String> counts) {
        if (("/yAxis".equals(axis) || "/yAxisExt".equals(axis)) && "q".equals(rule.type())
                && !field.agg() && counts.contains(field.id())) return "q";
        return field.groupType();
    }

    /**
     * Correct a fully reversed categorical/value pair only on a new chart. Do not infer
     * assignments between two numeric axes or change any fields, aggregations or filters.
     */
    private static void orient(Map<String, AxisRule> rules, Map<String, List<String>> axes,
                               Function<String, Field> lookup, Set<String> counts) {
        var x = rules.get("/xAxis");
        var y = rules.get("/yAxis");
        if (x == null || y == null || !"d".equals(roles(x)) || !"q".equals(roles(y))) return;
        var a = axes.get("/xAxis");
        var b = axes.get("/yAxis");
        if (a == null || a.isEmpty() || b == null || b.isEmpty()) return;
        if (a.stream().map(lookup).allMatch(f -> accepts(y, f, role(f, "/yAxis", y, counts)))
                && b.stream().map(lookup).allMatch(f -> accepts(x, f, f.groupType()))
                && b.stream().noneMatch(counts::contains)) {
            axes.put("/xAxis", b);
            axes.put("/yAxis", a);
        }
    }

    static void validate(AddableComponent chart, Map<String, List<String>> axes, Function<String, Field> lookup,
                         boolean fresh, boolean orient, Object metrics) {
        if (chart == null || chart.axisRules() == null || axes.values().stream().allMatch(List::isEmpty)) return;
        var rules = chart.axisRules();
        var counts = counts(chart, metrics);
        if (orient) orient(rules, axes, lookup, counts);
        for (var entry : rules.entrySet()) {
            String axis = entry.getKey();
            if (!fresh && !axes.containsKey(axis)) continue;
            var rule = entry.getValue();
            var ids = axes.getOrDefault(axis, List.of());
            int limit = Objects.requireNonNullElse(rule.limit(), 0);
            int minimum = Boolean.TRUE.equals(rule.required()) ? Math.max(1, limit) : 0;
            if (rule.limitAxis() != null && !axes.getOrDefault(rule.limitAxis(), List.of()).isEmpty())
                limit = rule.limitWhen();
            String expected = chart.label() + " 的 " + axis + " 要求 role=" + roles(rule);
            if (ids.size() < minimum || limit > 0 && ids.size() > limit)
                throw new InvalidAnswer(expected + "，数量至少 " + minimum + (limit > 0 ? "，至多 " + limit : "")
                        + "，当前 " + ids.size() + "。"
                        + (limit > 0 && ids.size() > limit ? "核对 chartAxisGroups，作者未限定图型时优先选同轴能容纳全部字段的图型。"
                        + "不要把多出的指标放在维度轴上，metrics 中的字段也必须在轴上。" : ""));
            if (!Boolean.TRUE.equals(rule.duplicate()) && new HashSet<>(ids).size() != ids.size())
                throw new InvalidAnswer(expected + "，不能重复放入同一字段。");
            for (int i = 0; i < ids.size(); i++) {
                Field field = lookup.apply(ids.get(i));
                String currentRole = role(field, axis, rule, counts);
                if (!accepts(rule, field, currentRole) || "/drillFields".equals(axis) && field.agg()) {
                    throw new InvalidAnswer(expected + "，当前位置 " + (i + 1) + " 是 role=" + field.groupType()
                            + "、type=" + field.deType() + "。请按字段目录核对所有同类图表。"
                            + "需要数值时选可用指标。标签和提示扩展只接受指标，非必要扩展可省略。");
                }
                if (rule.sameTypeAs() != null && !axes.getOrDefault(rule.sameTypeAs(), List.of()).isEmpty()) {
                    var other = lookup.apply(axes.get(rule.sameTypeAs()).getFirst());
                    var otherRule = rules.get(rule.sameTypeAs());
                    String otherRole = otherRule == null ? other.groupType() : role(other, rule.sameTypeAs(), otherRule, counts);
                    if (!Objects.equals(currentRole, otherRole)
                            || "d".equals(currentRole) && field.deType() != other.deType())
                        throw new InvalidAnswer(expected + "，字段类型必须与 " + rule.sameTypeAs() + " 一致。");
                }
            }
        }
    }

    static void aggregates(AddableComponent chart, Map<String, List<String>> axes, Object metrics) {
        if (chart.axisRules() == null || !(metrics instanceof List<?> rows)) return;
        for (var axis : axes.entrySet()) {
            var rule = chart.axisRules().get(axis.getKey());
            if (rule == null || rule.summaries() == null || rule.summaries().isEmpty()) continue;
            for (var row : rows) if (row instanceof Map<?, ?> metric && axis.getValue().contains(metric.get("fieldId"))
                    && metric.get("aggregation") instanceof String aggregation && !"none".equals(aggregation)
                    && !rule.summaries().contains(aggregation))
                throw new InvalidAnswer(chart.label() + " 的 " + axis.getKey() + " 不接受当前聚合方式。请核对可用指标。");
        }
    }
}
