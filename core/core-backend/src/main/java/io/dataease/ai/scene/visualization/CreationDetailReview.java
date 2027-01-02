package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

/** Reconcile an explicit row selection with the actual raw query, never with its title. */
final class CreationDetailReview {
    private CreationDetailReview() { }

    static void describe(Chart chart, Map<String, Object> binding) {
        var current = new LinkedHashMap<String, Object>();
        if (chart.limit() != null) current.put("limit", chart.limit());
        var order = chart.dimensions().stream().map(d -> Objects.toString(d.sort(), "none")).toList();
        current.put("order", order);
        binding.put("rawRows", current);
    }

    // A table showing only categories can pass a page-wide coverage check.
    // Offer raw numeric columns already used at exactly the same scope. Only
    // local positions, never physical field ids, are shared with the reviewer.
    private record Candidate(int chart, int metric) { }

    static void offerColumns(Plan plan, Chart detail, Dataset source, Map<String, Object> binding) {
        if (source == null || detail.dimensions().isEmpty() || detail.dimensions().size() >= 16) return;
        var raw = new HashSet<String>();
        for (var field : source.fields()) {
            if (!"-1".equals(field.id()) && !field.agg() && !field.parameterized()
                    && "q".equals(field.groupType()) && (field.deType() == 2 || field.deType() == 3))
                raw.add(field.id());
        }
        if (detail.dimensions().stream().anyMatch(d -> raw.contains(d.fieldId()))) return;
        var choices = new ArrayList<Candidate>();
        for (int i = 0; i < plan.charts().size(); i++) {
            var peer = plan.charts().get(i);
            if (!peer.datasetId().equals(detail.datasetId()) || peer.metrics().isEmpty()
                    || !CreationAnalysisPlan.sameFilters(peer.filters(), detail.filters())
                    || plan.queries().stream().anyMatch(q -> q.targets().contains(detail.key()) != q.targets().contains(peer.key())))
                continue;
            for (int j = 0; j < peer.metrics().size(); j++) {
                var metric = peer.metrics().get(j);
                if (!Set.of("sum", "avg", "min", "max").contains(metric.aggregation()) || !raw.remove(metric.fieldId())) continue;
                choices.add(new Candidate(i + 1, j + 1));
            }
        }
        if (!choices.isEmpty()) binding.put("detailCandidates", List.copyOf(choices));
    }

    private static Chart append(Chart chart, Plan plan, Map<String, Object> binding, JsonNode projection, String request) {
        var columns = projection.path("columns");
        if (!(binding.get("detailCandidates") instanceof List<?> offered) || !"detail".equals(chart.type())
                || !columns.isArray() || columns.size() > 16 - chart.dimensions().size() || projection.size() != 2
                || !VisualizationIntentRouter.quoted(projection.get("quote"), request))
            throw invalidColumns();
        var dimensions = new ArrayList<>(chart.dimensions());
        var seen = new HashSet<Integer>();
        for (var column : columns) {
            if (!column.isInt() || column.intValue() < 1 || column.intValue() > offered.size()
                    || !seen.add(column.intValue()) || !(offered.get(column.intValue() - 1) instanceof Candidate option))
                throw invalidColumns();
            var peer = plan.charts().get(option.chart() - 1);
            dimensions.add(new Dimension(peer.metrics().get(option.metric() - 1).fieldId(), null));
        }
        return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), List.copyOf(dimensions),
                chart.metrics(), chart.filters(), chart.basis(), chart.questions(), chart.slot(), chart.limit());
    }

    private static InvalidAnswer invalidColumns() {
        return new InvalidAnswer("仅在有 detailCandidates 的明细条目填写 detailProjection，columns 按候选数组从 1 编号且不重复，quote 须引用作者索要明细的原话。");
    }

    static Plan apply(Plan plan, ObjectNode reply, List<Map<String, Object>> bindings, String request) {
        if (reply.has("selection")) throw invalid();
        var charts = new ArrayList<>(plan.charts());
        boolean changed = false;
        for (var node : reply.path("reviews")) {
            if (!(node instanceof ObjectNode review)) continue;
            var selection = review.remove("selection");
            var projection = review.remove("detailProjection");
            boolean selected = selection != null && !selection.isNull() && (!selection.isBoolean() || selection.booleanValue());
            boolean added = projection != null && !projection.isNull();
            if (!selected && !added) continue;
            int index = 0;
            while (index < bindings.size() && !review.path("ref").asText().equals(bindings.get(index).get("ref"))) index++;
            if (index >= charts.size() || index >= bindings.size() || !bindings.get(index).containsKey("rawRows"))
                throw invalid();
            var chart = charts.get(index);
            var amended = selected ? reconcile(chart, selection, request) : chart;
            if (added) amended = append(amended, plan, bindings.get(index), projection, request);
            if (!amended.equals(chart)) {
                charts.set(index, amended);
                changed = true;
            }
        }
        return changed ? plan.withCharts(List.copyOf(charts)) : plan;
    }

    static Chart reconcile(Chart chart, JsonNode selection, String request) {
        if (!"detail".equals(chart.type()) || !selection.isObject()
                || !VisualizationIntentRouter.quoted(selection.get("quote"), request)) throw invalid();
        boolean ordered = selection.has("column");
        boolean bounded = selection.has("limit");
        if (!ordered && !bounded || selection.size() != 1 + (ordered ? 2 : 0) + (bounded ? 1 : 0)) throw invalid();
        Integer limit = chart.limit();
        if (bounded) {
            var size = selection.get("limit");
            if (!size.isInt() || size.intValue() < 1 || size.intValue() > 1_000_000
                    || !quotedNumber(selection.get("quote").textValue(), size.asText())
                    || limit != null && limit != size.intValue()) throw invalid();
            limit = size.intValue();
        }
        var dimensions = new ArrayList<>(chart.dimensions());
        if (ordered) {
            var column = selection.get("column");
            String direction = selection.path("sort").asText("");
            if (!column.isInt() || column.intValue() < 1 || column.intValue() > dimensions.size()
                    || !Set.of("asc", "desc").contains(direction)) throw invalid();
            int index = column.intValue() - 1;
            var field = dimensions.get(index);
            // Do not turn an independent reviewer into an editor. Preserve
            // all existing sorts, including the tie-breaks in multi-key orders.
            if (!direction.equals(field.sort())) {
                if (dimensions.stream().anyMatch(d -> d.sort() != null && !"none".equals(d.sort()))) throw invalid();
                dimensions.set(index, new Dimension(field.fieldId(), field.dateStyle(), direction));
            }
        }
        return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), List.copyOf(dimensions),
                chart.metrics(), chart.filters(), chart.basis(), chart.questions(), chart.slot(), limit);
    }

    // Check a model-supplied literal only. Never extract an order, a target
    // or a count from the author's prose, or match 50 inside 500.
    static boolean quotedNumber(String quote, String number) {
        for (int at = quote.indexOf(number); at != -1; at = quote.indexOf(number, at + 1)) {
            int end = at + number.length();
            if ((at == 0 || !Character.isDigit(quote.charAt(at - 1)))
                    && (end == quote.length() || !Character.isDigit(quote.charAt(end)))) return true;
        }
        return false;
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("仅在原始明细表对应的 review 中补 selection。保留原有排序和限制，"
                + "column 从 1 起，sort 仅 asc 或 desc，limit 逐字核对作者原话。未指定时省略。");
    }
}
