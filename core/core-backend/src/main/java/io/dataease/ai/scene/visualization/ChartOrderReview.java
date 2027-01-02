package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.NativeComponentAdditions.BINDINGS;

/** Resolve order on a single category axis without changing the measure or its population. */
record ChartOrderReview(String type, String dimension, String metric) {
    static final String INSTRUCTION = AiPromptResources.section("visualization-intent-review.md", "单图阅读顺序");

    static ChartOrderReview forPlan(Plan plan, List<Dataset> datasets) {
        if (plan == null || plan.charts() == null || plan.questions() == null || !plan.questions().isEmpty()
                || plan.queries() == null || !plan.queries().isEmpty()) return null;
        String type, source, category, amount;
        if (plan.charts().size() == 1 && plan.changes() == null) {
            var chart = plan.charts().getFirst();
            if (chart.dimensions().size() != 1 || chart.metrics().size() != 1) return null;
            type = chart.type();
            source = chart.datasetId();
            category = chart.dimensions().getFirst().fieldId();
            amount = chart.metrics().getFirst().fieldId();
        } else if (plan.charts().isEmpty() && plan.changes() != null && plan.changes().size() == 1) {
            var change = plan.changes().getFirst();
            var values = change.values();
            if (!NativeComponentAdditions.OP.equals(change.op()) || values == null
                    || !(values.get(BINDINGS) instanceof Map<?, ?> binding)
                    || !(binding.get("axes") instanceof Map<?, ?> axes) || axes.size() != 2
                    || !(axes.get("/xAxis") instanceof List<?> x) || x.size() != 1
                    || !(axes.get("/yAxis") instanceof List<?> y) || y.size() != 1) return null;
            type = Objects.toString(values.get("/innerType"), "");
            source = Objects.toString(binding.get("datasetId"), "");
            category = Objects.toString(x.getFirst(), "");
            amount = Objects.toString(y.getFirst(), "");
        } else return null;
        return identify(type, source, category, amount, datasets);
    }

    private static ChartOrderReview identify(String type, String source, String category, String amount,
                                              List<Dataset> datasets) {
        if (!Set.of("bar", "bar-horizontal", "line", "area", "pie", "pie-donut").contains(Objects.toString(type, ""))) return null;
        for (var dataset : datasets) {
            if (!dataset.id().equals(source)) continue;
            var names = new HashMap<String, String>();
            dataset.fields().forEach(f -> names.put(f.id(), f.name()));
            if (names.get(category) != null && names.get(amount) != null)
                return new ChartOrderReview(type, names.get(category), names.get(amount));
        }
        return null;
    }

    // A reply that changed only the labels can still have missed a sorting
    // instruction. Check against the two authorized axes of the selected chart.
    static ChartOrderReview forEdit(Plan plan, Component component, List<Dataset> datasets, Map<String, Object> fields) {
        var axes = component.axes();
        if (plan.changes() == null || plan.changes().size() != 1 || axes == null
                || !fields.containsKey(X) || !fields.containsKey(Y)
                || axes.getOrDefault("/xAxis", List.of()).size() != 1
                || axes.getOrDefault("/yAxis", List.of()).size() != 1
                || axes.entrySet().stream().anyMatch(e -> !Set.of("/xAxis", "/yAxis").contains(e.getKey())
                        && !e.getValue().isEmpty())) return null;
        var change = plan.changes().getFirst();
        if (!"set".equals(change.op()) || !"canvasViewInfo".equals(change.scope()) || !component.id().equals(change.id())
                || change.values() == null || change.values().keySet().stream().anyMatch(k ->
                        k.equals("/type") || k.equals("/sortPriority") || k.equals("/xAxis") || k.equals("/yAxis")
                                || k.endsWith("/sort") && !X.equals(k) && !Y.equals(k))) return null;
        // The editor retains the other axis when the model patches only one.
        // Recheck a conflicting pair against this turn, never infer an order
        // from the chart type or erase an explicit multi-level sort.
        var values = change.values();
        if (values.containsKey(X) || values.containsKey(Y)) {
            if (values.containsKey(X) && values.containsKey(Y)) return null;
            String axis = values.containsKey(X) ? X : Y;
            if (!direction(values.get(axis)) || !direction(fields.get(X.equals(axis) ? Y : X))) return null;
        }
        return identify(component.type(), component.datasetId(), axes.get("/xAxis").getFirst().fieldId(),
                axes.get("/yAxis").getFirst().fieldId(), datasets);
    }

    private static final String X = "/xAxis/0/sort", Y = "/yAxis/0/sort";

    private static boolean direction(Object value) {
        return "asc".equals(value) || "desc".equals(value);
    }

    private static boolean ordered(JsonNode order, String request) {
        return order.isArray() && order.size() == 3 && VisualizationIntentRouter.quoted(order.get(2), request)
                && Set.of("dimension", "metric").contains(order.get(0).asText())
                && Set.of("asc", "desc").contains(order.get(1).asText());
    }

    static NativeChange orderedEdit(NativeChange edit, JsonNode reading, String request) {
        if (reading == null || !reading.isObject() || !ordered(reading.path("order"), request)) return edit;
        var order = reading.get("order");
        boolean byDimension = "dimension".equals(order.get(0).asText());
        var values = new LinkedHashMap<>(edit.values());
        values.put(X, byDimension ? order.get(1).textValue() : "none");
        values.put(Y, byDimension ? "none" : order.get(1).textValue());
        return new NativeChange(edit.op(), edit.scope(), edit.id(), values, edit.relativeTo(), edit.place(), edit.bindingMap());
    }

    Plan apply(Plan plan, JsonNode reading, String question, NativeComponentAdditions additions) {
        if (reading == null || !reading.isObject() || reading.isEmpty()) return plan;
        var direction = reading.path("direction");
        String target = type;
        if (("bar".equals(type) || "bar-horizontal".equals(type)) && direction.isArray() && direction.size() == 2 && VisualizationIntentRouter.quoted(direction.get(1), question)) {
            String preferred = switch (direction.get(0).asText()) {
                case "vertical" -> "bar";
                case "horizontal" -> "bar-horizontal";
                default -> type;
            };
            if (additions.dataChart(preferred)) target = preferred;
        }
        var order = reading.path("order");
        // An excerpt covering grouping and measure together does not identify
        // which of the two should replace the proposal's existing sort.
        boolean sort = ordered(order, question) && !(order.get(2).textValue().contains(dimension)
                && order.get(2).textValue().contains(metric));
        var title = reading.path("title");
        String label = title.path(0).textValue();
        if (!title.isArray() || title.size() != 2 || label == null || label.isBlank() || label.length() > 100
                || label.chars().anyMatch(Character::isISOControl)
                || !VisualizationIntentRouter.quoted(title.get(1), question) || !title.get(1).textValue().contains(label))
            label = null;
        if (!sort && type.equals(target) && label == null) return plan;
        String x = sort && "dimension".equals(order.get(0).asText()) ? order.get(1).asText() : null;
        String y = sort && "metric".equals(order.get(0).asText()) ? order.get(1).asText() : null;
        try {
            NativeChange change;
            if (!plan.charts().isEmpty()) {
                var chart = plan.charts().getFirst();
                var group = chart.dimensions().getFirst();
                var measure = chart.metrics().getFirst();
                var revised = new Chart(chart.key(), label == null ? chart.title() : label, target, chart.datasetId(),
                        sort ? List.of(new Dimension(group.fieldId(), group.dateStyle(), x)) : chart.dimensions(),
                        sort ? List.of(new Metric(measure.fieldId(), measure.aggregation(), measure.unit(),
                                measure.percentPoints(), y)) : chart.metrics(),
                        chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit());
                if (type.equals(target)) return plan.withCharts(List.of(revised));
                change = additions.normalize(revised);
            } else {
                var op = plan.changes().getFirst();
                var values = new LinkedHashMap<>(op.values());
                values.put("/innerType", target);
                if (label != null) values.put("/name", label);
                if (sort) {
                    var binding = new LinkedHashMap<Object, Object>((Map<?, ?>) values.get(BINDINGS));
                    var axes = (Map<?, ?>) binding.get("axes");
                    order(binding, "dimensions", axes.get("/xAxis"), x);
                    order(binding, "metrics", axes.get("/yAxis"), y);
                    values.put(BINDINGS, binding);
                }
                change = new NativeChange(op.op(), op.scope(), op.id(), values, op.relativeTo(), op.place(), op.bindingMap());
                additions.validateReceipt(change);
            }
            return new Plan(plan.name(), plan.layout(), plan.theme(), List.of(), List.of(), List.of(),
                    plan.advice(), plan.fontSize(), null, List.of(change), null);
        } catch (InvalidAnswer incompatible) {
            // A custom extension may reject an axis supported by the initial chart.
            return plan;
        }
    }

    private static void order(Map<Object, Object> binding, String key, Object axis, String sort) {
        var field = ((List<?>) axis).getFirst();
        var options = new LinkedHashMap<Object, Object>();
        if (binding.get(key) instanceof List<?> rows && !rows.isEmpty()) {
            if (rows.size() != 1 || !(rows.getFirst() instanceof Map<?, ?> row)
                    || !field.equals(row.get("fieldId"))) throw NativeChartSpec.invalid();
            options.putAll(row);
        } else if (sort == null) return;
        options.put("fieldId", field);
        if (sort == null) options.remove("sort");
        else options.put("sort", sort);
        binding.put(key, List.of(options));
    }
}
