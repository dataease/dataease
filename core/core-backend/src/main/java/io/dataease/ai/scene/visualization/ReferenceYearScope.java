package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.chart.util.AnnualSnapshot;

import java.util.*;

/** Keep a verified, author-specified reporting year when assembling a page. */
final class ReferenceYearScope {
    private ReferenceYearScope() { }

    // Check only a supplied value. Do not mistake the digits in an order
    // identifier (e.g. 120250) for evidence of a reporting year.
    static boolean mentions(String text, String year) {
        if (text == null || !AnnualSnapshot.valid(year)) return false;
        for (int i = text.indexOf(year); i >= 0; i = text.indexOf(year, i + 1)) {
            int end = i + year.length();
            if ((i == 0 || !Character.isDigit(text.codePointBefore(i)))
                    && (end == text.length() || !Character.isDigit(text.codePointAt(end)))) return true;
        }
        return false;
    }

    // A period printed on a report is only a caption. When every verified
    // analysis of a source used the same fixed year, keep that actual predicate
    // through chart generation too. Do not cross sources, add a rolling scope,
    // overwrite a selector, or narrow a separately planned historical series.
    static Plan retainSharedYear(Plan page, CreationFindings findings, String message) {
        if (message == null || message.isBlank() || findings.observations().isEmpty()) return page;
        var bySource = new LinkedHashMap<String, List<CreationObservations>>();
        for (var observation : findings.observations()) {
            String id = observation.plan.dataset().id();
            bySource.computeIfAbsent(id, ignored -> new ArrayList<>()).add(observation);
        }
        var charts = new ArrayList<>(page.charts());
        for (var source : bySource.entrySet()) {
            String id = source.getKey();
            if (findings.annualRequests().containsKey(id)) continue;
            var filters = sharedYear(source.getValue(), message);
            if (filters.isEmpty()) continue;
            String field = filters.getFirst().fieldId();
            if (page.queries().stream().anyMatch(q -> id.equals(q.datasetId()) && field.equals(q.fieldId()))
                    || charts.stream().anyMatch(c -> id.equals(c.datasetId()) && !c.filters().isEmpty()
                            && !CreationAnalysisPlan.sameFilters(filters, c.filters()))) continue;
            for (int i = 0; i < charts.size(); i++) {
                Chart chart = charts.get(i);
                if (!id.equals(chart.datasetId()) || !chart.filters().isEmpty() || !chart.questions().isEmpty()) continue;
                charts.set(i, withScope(chart, filters));
            }
        }
        return charts.equals(page.charts()) ? page : page.withCharts(List.copyOf(charts));
    }

    private static List<Filter> sharedYear(List<CreationObservations> observations, String message) {
        var source = observations.getFirst().plan;
        var filters = source.filters();
        if (filters.size() != 1 || observations.stream().noneMatch(CreationFindings::verified)
                || observations.stream().anyMatch(o -> o.plan.annual() != null || !o.plan.periods().isEmpty()
                        || o.plan.time() != null && !"none".equals(o.plan.comparison())
                        || !CreationAnalysisPlan.sameFilters(filters, o.plan.filters())))
            return List.of();
        var predicate = filters.getFirst();
        if (!"eq".equals(predicate.operator()) || predicate.values().size() != 1
                || predicate.latestCompleteYear() != null && !predicate.latestCompleteYear().isEmpty()
                || !mentions(message, predicate.values().getFirst())) return List.of();
        var field = source.field(predicate.fieldId());
        return field.deType() == 1 || CreationYear.yearColumn(field) ? filters : List.of();
    }

    private static Chart withScope(Chart chart, List<Filter> filters) {
        return new Chart(chart.key(), chart.title(), chart.type(), chart.datasetId(), chart.dimensions(),
                chart.metrics(), filters, chart.basis(), chart.questions(), chart.slot(), chart.limit());
    }

    // A planner can propose both a fixed filter and a moving selector. A
    // second reading may confirm the existing filter, never change its value.
    record Conflict(ObjectNode proposal, int index, String field, String value) {
        String confirm(JsonNode answer, String message) {
            if (answer.size() != 2 || !"fixed".equals(answer.path("role").asText())
                    || !VisualizationIntentRouter.quoted(answer.get("quote"), message)
                    || !mentions(answer.path("quote").asText(), value)) return null;
            var copy = proposal.deepCopy();
            ((ObjectNode) copy.path("sources").get(index)).remove("annual");
            return copy.toString();
        }
    }

    static Conflict conflict(ObjectNode proposal, List<Dataset> datasets, Map<String, String> aliases, String message) {
        var sources = proposal.path("sources");
        if (!sources.isArray() || sources.size() > 128) return null;
        Conflict candidate = null;
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            var annual = source.path("annual");
            var filters = source.path("filters");
            if (!annual.isObject() || annual.has("seriesQuote") || !filters.isArray() || filters.size() != 1
                    || source.has("inheritScope") || !Set.of("followQuery", "latestComplete").contains(annual.path("mode").asText()))
                continue;
            var filter = filters.get(0);
            var alias = source.path("dataset").asText("");
            var token = annual.path("field").asText("");
            if (!filter.isArray() || !token.startsWith(alias + "F") || !token.equals(filter.path(0).asText())
                    || !Set.of("eq", "in").contains(filter.path(1).asText())
                    || !filter.path(2).isArray() || filter.path(2).size() != 1) continue;
            String value = filter.path(2).path(0).textValue();
            if (value == null || !mentions(message, value)) continue;
            var column = datasets.stream().filter(d -> d.id().equals(aliases.get(alias)))
                    .flatMap(d -> d.fields().stream()).filter(f -> f.id().equals(aliases.get(token)))
                    .filter(CreationYear::yearColumn).findFirst();
            if (column.isEmpty()) continue;
            if (candidate != null) return null;
            candidate = new Conflict(proposal, i, column.get().name(), value);
        }
        return candidate;
    }

    // Restore a missing predicate only for an unambiguous, single-record
    // reporting source in this turn. Never copy it to other sources or alter
    // a trend, comparison, existing predicate, or interactive year selector.
    static Plan retain(Plan page, CreationFindings findings, String message) {
        if (message == null || message.isBlank() || findings.observations().isEmpty()) return page;
        var charts = new ArrayList<>(page.charts());
        boolean changed = false;
        for (var observed : findings.observations()) {
            var source = observed.plan;
            String id = source.dataset().id();
            if (!Long.valueOf(1).equals(observed.rows) || !observed.limitations.isEmpty() || source.annual() != null
                    || source.time() != null || !source.periods().isEmpty() || source.filters().size() != 1
                    || findings.annualRequests().containsKey(id)
                    || findings.observations().stream().anyMatch(o -> o != observed && id.equals(o.plan.dataset().id()))) continue;
            Filter filter = source.filters().getFirst();
            String field = filter.fieldId();
            if (!Set.of("eq", "in").contains(filter.operator()) || filter.values().size() != 1
                    || filter.latestCompleteYear() != null && !filter.latestCompleteYear().isEmpty()
                    || !mentions(message, filter.values().getFirst())
                    || source.dataset().fields().stream().noneMatch(f -> field.equals(f.id()) && CreationYear.yearColumn(f))
                    || source.groups().stream().anyMatch(g -> !field.equals(g))
                    || page.queries().stream().anyMatch(q -> id.equals(q.datasetId()) && field.equals(q.fieldId()))
                    || charts.stream().anyMatch(c -> id.equals(c.datasetId()) && !c.filters().isEmpty()
                            && !CreationAnalysisPlan.sameFilters(c.filters(), source.filters()))) continue;
            for (int i = 0; i < charts.size(); i++) {
                Chart c = charts.get(i);
                if (!id.equals(c.datasetId()) || !c.filters().isEmpty() || !c.questions().isEmpty()) continue;
                boolean scalar = "indicator".equals(c.type()) && c.dimensions().isEmpty();
                boolean summary = "table".equals(c.type()) && c.dimensions().size() == 1
                        && field.equals(c.dimensions().getFirst().fieldId());
                if (!scalar && !summary) continue;
                charts.set(i, withScope(c, source.filters()));
                changed = true;
            }
        }
        return changed ? page.withContent(List.copyOf(charts), page.queries()) : page;
    }
}
