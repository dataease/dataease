package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Resolve redundant presentation hints only for native chart pages, before normal validation. */
final class ChartPageBindings {
    private static final Set<String> DECORATION = Set.of("badge", "title", "subtitle", "kicker", "art", "scene",
            "accent", "datasetId", "aggregation", "period");
    private static final Set<String> CELL = Set.of("key", "type", "plot", "span");
    private static final Set<String> GROUPED = Set.of("bar", "bar-horizontal", "pie", "pie-donut", "line", "funnel");

    private ChartPageBindings() { }

    static String complete(String text, CreationFindings findings) {
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        var charts = page.path("charts");
        boolean changed = page.hasNonNull("screen");
        if (changed) {
            var screen = page.get("screen");
            if (!(screen.isObject() && screen.isEmpty()) && !paletteOnly(screen, charts) && !redundant(screen, charts))
                throw new InvalidAnswer("已选原生图表页。请只返回完整的顶层 charts、queries 及页面基础属性，去掉 screen。"
                        + "独立的数据绑定要转成原生指标卡、分组图或明细，保留有效字段、排序、筛选和作者要求。"
                        + "装饰和布局交给设计步骤，不要把数值、图表或图片放在分区里。");
            page.remove("screen");
        }
        changed |= completeSnapshotScope(page, findings);
        if (page.path("fixedFilterQuote").isTextual()) changed |= completeReportScope(page, findings);
        if (page.path("queries").isEmpty()) {
            for (var chart : charts) changed |= restoreGrouping(chart, findings);
        }
        return changed ? AiVisualizationScene.json(page) : text;
    }

    // A colour hint sometimes arrives in a report envelope on a native
    // page. Design reads the original request and visualBrief. Do not
    // discard a section, binding or any other content to recover a palette.
    private static boolean paletteOnly(JsonNode screen, JsonNode charts) {
        if (!charts.isArray() || charts.isEmpty() || !screen.isObject() || screen.size() != 1) return false;
        var palette = screen.path("palette");
        return palette.isArray() && !palette.isEmpty() && palette.size() <= 5
                && palette.valueStream().allMatch(c -> c.isTextual() && c.textValue().matches("#[0-9a-fA-F]{6}"));
    }

    // The period totals and their grouped counterpart are sufficient for
    // verified attribution. An extra % KPI computed by summing an amount
    // can never show a change. On a failed retry, retain the complete pair
    // only if every other tile repeats that binding without the time axis.
    static String recoverComparison(String text, CreationFindings findings) {
        if (findings.observations().size() != 1) return text;
        var obs = findings.observations().getFirst();
        var source = obs.plan;
        if (!obs.requestedSplit() || obs.comparison == null || !CreationFindings.verified(obs)
                || !"sum".equals(source.primary().aggregation()) || source.time() == null
                || source.requiredMetrics().stream().anyMatch(id -> !id.equals(source.primary().fieldId()))
                || source.requestedGroups().stream().anyMatch(id -> !id.equals(obs.comparisonGroup()))) return text;
        var field = source.field(source.primary().fieldId());
        if (field.agg() || Boolean.TRUE.equals(field.percentPoints())
                || AuthoringDisplayUnit.compatible(AuthoringDisplayUnit.annotated(field.name(), field.description()), "%", "sum"))
            return text;
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        if (page.hasNonNull("screen") || page.has("repeatQuote") || !page.path("authorRows").isEmpty()
                || !page.path("questions").isEmpty() || !page.path("advice").isEmpty()
                || !(page.path("charts") instanceof ArrayNode charts)
                || charts.size() < 3 || charts.size() > 64 || !(page.path("pageSpec") instanceof ObjectNode spec)
                || spec.has("metrics") || !spec.path("commonFilters").isObject()) return text;
        var tokens = source.tokens();
        String time = tokens.get(source.time().fieldId());
        String group = tokens.get(obs.comparisonGroup());
        String measure = tokens.get(field.id());
        if (time == null || group == null || measure == null) return text;
        for (var query : page.path("queries")) {
            if (!source.alias().equals(query.path("datasetId").textValue())
                    || !"all".equals(query.path("targets").textValue())) return text;
        }
        var window = spec.path("commonFilters").path(source.alias());
        if (!window.isArray() || window.size() != 1) return text;
        var interval = window.path(0);
        var dates = interval.path("values");
        if (!time.equals(interval.path("fieldId").textValue()) || !"between".equals(interval.path("operator").textValue())
                || dates.size() != 2 || !obs.comparison.from().equals(dates.path(0).textValue())
                || !obs.comparison.to().equals(dates.path(1).textValue())) return text;
        JsonNode trend = null, grouped = null;
        boolean invalidRate = false;
        var keys = new HashSet<String>();
        for (var chart : charts) {
            var dims = chart.path("dimensions");
            var metrics = chart.path("metrics");
            var binding = metrics.path(0);
            String key = chart.path("key").asText("");
            String type = chart.path("type").asText("");
            if (key.isBlank() || !keys.add(key) || !dims.isArray() || !metrics.isArray() || metrics.size() != 1
                    || !source.alias().equals(chart.path("datasetId").textValue())
                    || !measure.equals(binding.path("fieldId").textValue()) || !"sum".equals(binding.path("aggregation").textValue())
                    || !chart.path("filters").isEmpty() || chart.hasNonNull("limit") || chart.hasNonNull("slot")
                    || !chart.path("sourceRequirements").isEmpty() || !chart.path("questions").isEmpty()) return text;
            if (dims.isEmpty() && "indicator".equals(type)) {
                invalidRate |= "%".equals(binding.path("unit").asText("").replace('％', '%'));
                continue;
            }
            if (dims.size() == 1 && group.equals(dims.path(0).path("fieldId").textValue())
                    && Set.of("bar", "bar-horizontal").contains(type)) continue;
            if (!time.equals(dims.path(0).path("fieldId").textValue())
                    || !source.time().dateStyle().equals(dims.path(0).path("dateStyle").textValue())) return text;
            if (dims.size() == 1 && trend == null) trend = chart;
            else if (dims.size() == 2 && grouped == null && group.equals(dims.path(1).path("fieldId").textValue()))
                grouped = chart;
            else return text;
        }
        if (!invalidRate || trend == null || grouped == null) return text;
        // Keep the original common scope, evidence and style. The normal
        // binding, period, authorization and coverage checks still apply.
        charts.removeAll().add(trend).add(grouped);
        String focus = grouped.path("key").textValue();
        var rows = spec.putArray("sections");
        rows.addArray().add(trend.path("key").textValue());
        rows.addArray().add(focus);
        spec.put("primary", focus);
        if (spec.path("style") instanceof ObjectNode style && style.path("marks") instanceof ObjectNode marks)
            marks.retain(trend.path("key").textValue(), focus);
        return AiVisualizationScene.json(page);
    }

    // Rich-text KPIs are charts too. If both the authorized analysis and the
    // native charts agree on one dynamic daily snapshot, an omitted scope on
    // a sibling would silently add up multiple balances. Only copy the exact
    // day marker. A trend, another source or an explicit predicate is separate.
    static boolean completeSnapshotScope(ObjectNode page, CreationFindings findings) {
        if (findings == null || page.hasNonNull("filterScopeQuote") || page.path("reuseContent").asBoolean())
            return false;
        var screen = page.path("screen");
        boolean changed = false;
        for (var obs : findings.observations()) {
            var plan = obs.plan;
            if (plan.filters().size() != 1 || obs.values.isEmpty()) continue;
            var filter = plan.filters().getFirst();
            if (!"latest".equals(filter.operator()) || findings.observations().stream()
                    .anyMatch(other -> other.plan.alias().equals(plan.alias())
                            && !CreationAnalysisPlan.sameFilters(plan.filters(), other.plan.filters()))) continue;
            String date = plan.tokens().get(filter.fieldId());
            if (date == null) continue;
            var scope = page.arrayNode();
            scope.addObject().put("fieldId", date).put("operator", "latest").putArray("values").add("day");
            boolean shared = plan.alias().equals(screen.path("datasetId").textValue());
            boolean echoed = shared && scope.equals(screen.path("filters"));
            for (var chart : page.path("charts")) {
                if (plan.alias().equals(chart.path("datasetId").textValue()) && scope.equals(chart.path("filters")))
                    echoed = true;
            }
            // A single-row daily bulletin can consist entirely of rich-text
            // cards. There may be no native plot to echo the verified day.
            // Keep the dynamic day binding, never copy a sampled date literal.
            if (!echoed && !(shared && screen.path("rows").isArray() && Long.valueOf(1).equals(obs.rows)
                    && CreationFindings.verified(obs) && plan.periods().isEmpty() && plan.annual() == null
                    && screen.path("filters").isEmpty() && page.path("queries").isEmpty())) continue;
            if (shared && screen instanceof ObjectNode report && absentFilters(report)) {
                report.set("filters", scope.deepCopy());
                changed = true;
            }
            for (var chart : page.path("charts")) {
                if (!(chart instanceof ObjectNode view) || !plan.alias().equals(chart.path("datasetId").textValue())
                        || !absentFilters(view) || !chart.path("dimensions").isArray()) continue;
                boolean timeline = false;
                for (var dim : chart.path("dimensions")) {
                    if (date.equals(dim.path("fieldId").textValue())) timeline = true;
                }
                if (timeline) continue;
                view.set("filters", scope.deepCopy());
                changed = true;
            }
        }
        return changed;
    }

    // A screen feature or ledger may own a KPI even if it looks like
    // decoration. Only propagate the same verified constraint as the
    // source analysis and its scoped siblings. An unfiltered timeline,
    // separate comparison period or explicit local scope stays independent.
    static boolean completeReportScope(ObjectNode page, CreationFindings findings) {
        if (findings == null || page.hasNonNull("filterScopeQuote") || page.path("reuseContent").asBoolean())
            return false;
        var screen = page.path("screen");
        String shared = screen.path("datasetId").asText("");
        boolean changed = false;
        for (var obs : findings.observations()) {
            var plan = obs.plan;
            if (plan.filters().size() != 1 || !CreationFindings.verified(obs) || !plan.periods().isEmpty()
                    || plan.annual() != null || findings.observations().stream().anyMatch(other ->
                    other.plan.alias().equals(plan.alias()) && !CreationAnalysisPlan.sameFilters(plan.filters(), other.plan.filters())))
                continue;
            var filter = plan.filters().getFirst();
            String token = plan.tokens().get(filter.fieldId());
            if (token == null) continue;
            var field = plan.field(filter.fieldId());
            boolean date = field.deType() == 1;
            if (date) {
                if (!screen.isObject() || !Set.of("eq", "latest", "between").contains(filter.operator())) continue;
            } else {
                // Values were checked against the request before querying.
                // Also require the page's fixed-scope citation. A selector
                // or a dimension name alone is not a fixed condition.
                String quote = page.path("fixedFilterQuote").textValue();
                if (quote == null || field.deType() != 0 || !"d".equals(field.groupType()) || field.agg()
                        || field.parameterized() || !page.path("queries").isEmpty()
                        || !Set.of("eq", "in").contains(filter.operator()) || filter.values().isEmpty()
                        || filter.values().stream().anyMatch(v -> !CreationContentReview.cited(quote, v, false))) continue;
            }
            var constraint = page.arrayNode();
            var values = constraint.addObject().put("fieldId", token).put("operator", filter.operator()).putArray("values");
            filter.values().forEach(values::add);
            String dataset = plan.alias();
            if (dataset.equals(shared) && !screen.path("filters").isEmpty()) continue;
            int matching = 0;
            boolean mixed = false;
            var missing = new java.util.ArrayList<ObjectNode>();
            for (var chart : page.path("charts")) {
                if (!dataset.equals(chart.path("datasetId").textValue())) continue;
                if (constraint.equals(chart.path("filters"))) matching++;
                else if (!date && chart instanceof ObjectNode card && !card.has("filters")
                        && "indicator".equals(card.path("type").textValue()) && card.path("dimensions").isEmpty())
                    missing.add(card);
                else mixed = true;
            }
            for (var row : screen.path("rows")) for (var panel : row) {
                if (!(panel instanceof ObjectNode slot) || !dataset.equals(panel.path("datasetId").asText(shared))
                        || !panel.path("items").isArray() || panel.path("items").isEmpty()
                        || "plot".equals(panel.path("kind").asText())) continue;
                if (constraint.equals(slot.path("filters"))) matching++;
                else if (date ? absentFilters(slot) : !slot.has("filters")) missing.add(slot);
                else mixed = true;
            }
            if (!mixed && matching >= (date ? 1 : 2) && !missing.isEmpty()) {
                for (var panel : missing) panel.set("filters", constraint.deepCopy());
                changed = true;
            }
        }
        return changed;
    }

    private static boolean absentFilters(ObjectNode item) {
        var filters = item.path("filters");
        return !item.hasNonNull("filters") || filters.isArray() && filters.isEmpty();
    }

    // A chart-only reply may repeat all native chart keys in a decorative
    // sketch. Keep genuine panel bindings, incomplete or ambiguous references
    // for validation. Row constraints still have to come from the author.
    private static boolean redundant(JsonNode screen, JsonNode charts) {
        if (!screen.path("rows").isArray() || !charts.isArray() || charts.isEmpty()) return false;
        for (var entry : screen.properties()) {
            String key = entry.getKey();
            var value = entry.getValue();
            if ("rows".equals(key)) continue;
            if ("art".equals(key) && value.isObject() && value.properties().stream()
                    .allMatch(v -> Set.of("scene", "description").contains(v.getKey()) && v.getValue().isTextual()))
                continue;
            if (!value.isValueNode() || !DECORATION.contains(key)) return false;
        }
        var remaining = new HashMap<String, String>();
        for (var chart : charts) {
            String key = chart.path("key").asText("");
            if (key.isBlank() || remaining.put(key, chart.path("type").asText("")) != null) return false;
        }
        for (var row : screen.path("rows")) {
            if (row.isArray()) {
                if (row.isEmpty()) return false;
                for (var cell : row) if (!reference(cell, remaining)) return false;
            } else if (!reference(row, remaining)) return false;
        }
        return remaining.isEmpty();
    }

    private static boolean reference(JsonNode cell, Map<String, String> remaining) {
        var keys = cell.path("charts");
        if (cell.size() == 1 && keys.isArray() && !keys.isEmpty()) {
            for (var key : keys) if (!key.isTextual() || remaining.remove(key.textValue()) == null) return false;
            return true;
        }
        if (!cell.isObject() || cell.properties().stream()
                .anyMatch(e -> !CELL.contains(e.getKey()) || !e.getValue().isValueNode())) return false;
        String key = cell.path("key").asText("");
        String type = remaining.remove(key);
        return type != null && type.equals(cell.path("type").asText()) && key.equals(cell.path("plot").asText(key));
    }

    // "none" on an ordinary grouped value is not a legal native aggregation.
    // Reuse an observed min/max only with a proof of exactly one row per group
    // and identical source, scope, series and grain. Never guess a reducer.
    private static boolean restoreGrouping(JsonNode chart, CreationFindings findings) {
        var axes = chart.path("dimensions");
        var metrics = chart.path("metrics");
        if (!GROUPED.contains(chart.path("type").asText("")) || chart.hasNonNull("limit")
                || !chart.path("filters").isEmpty() || axes.size() != 1 || metrics.size() != 1
                || axes.path(0).hasNonNull("dateStyle") || !(metrics.path(0) instanceof ObjectNode metric)
                || !"none".equals(metric.path("aggregation").textValue())) return false;
        String dimension = axes.path(0).path("fieldId").asText("");
        String field = metric.path("fieldId").asText("");
        for (var obs : findings.observations()) {
            var plan = obs.plan;
            var primary = plan.primary();
            if (!plan.alias().equals(chart.path("datasetId").textValue()) || !plan.filters().isEmpty()
                    || plan.time() != null || !field.equals(plan.tokens().get(primary.fieldId()))
                    || !Set.of("min", "max").contains(primary.aggregation())
                    || !obs.values.containsKey(primary.fieldId())) continue;
            if (plan.groups().stream().anyMatch(id -> dimension.equals(plan.tokens().get(id)) && obs.singleRowPerGroup(id))) {
                metric.put("aggregation", primary.aggregation());
                return true;
            }
        }
        return false;
    }
}
