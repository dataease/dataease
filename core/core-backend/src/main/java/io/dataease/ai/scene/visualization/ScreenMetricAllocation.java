package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenPanel;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenValue;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.*;

/**
 * Assign repeated measures once before decoding, using source-qualified aliases
 * and aggregations. Only identical filter predicates and controls are comparable.
 * Never trade away a unique measure, a required slice, a headline or an illustration.
 */
final class ScreenMetricAllocation {
    private ScreenMetricAllocation() { }

    // A page-wide query stays on both the headline and the plot. A
    // subset or default may make apparently identical values differ.
    private static boolean sharedScope(JsonNode queries) {
        return queries.isMissingNode() || queries.isArray() && queries.valueStream().allMatch(
                q -> "all".equals(q.path("targets").textValue()) && q.path("defaults").isEmpty());
    }

    // A headline card is already a queryable chart. Some providers also
    // list it in charts. Remove only an unreferenced copy of its main value,
    // before automatic placement can turn the copy into a second panel.
    static void mergeHeadlineCopies(JsonNode screen, ArrayNode charts, JsonNode queries) {
        if (!sharedScope(queries)) return;
        separateAggregates(screen);
        var refs = new HashSet<String>();
        var cards = new ArrayList<JsonNode>();
        for (var row : screen.path("rows")) for (var panel : row) {
            if (panel.hasNonNull("plot")) refs.add(panel.path("plot").asText());
            if ("card".equals(panel.path("kind").asText()) && panel.path("items").isArray()
                    && panel.path("items").size() == 1) cards.add(panel);
        }
        var keys = new HashSet<String>();
        for (var chart : charts) {
            String key = chart.path("key").asText("");
            if (key.isBlank() || !keys.add(key)) return;
        }
        // A chart with fewer than three breakdown cells cannot form a mix.
        // If all its cells already exist verbatim in the headline, the chart
        // can stand on its own without dropping a metric or a comparison.
        for (var row : screen.path("rows")) for (var panel : row) {
            if (!(panel instanceof ObjectNode node) || !"mix".equals(node.path("kind").textValue())
                    || !node.path("plot").isTextual() || !node.path("items").isArray()
                    || node.path("items").size() >= 3 || node.hasNonNull("filters")
                    || screen.hasNonNull("filters")) continue;
            var key = node.get("plot");
            var graph = charts.valueStream().filter(c -> key.equals(c.get("key"))).findFirst().orElse(null);
            if (!(graph instanceof ObjectNode chart) || !graph.path("filters").isEmpty()
                    || node.hasNonNull("extra") || node.hasNonNull("rank")) continue;
            boolean ring = Set.of("pie", "pie-donut").contains(chart.path("type").asText(""));
            if (!ring && (node.path("items").isEmpty() || !node.path("datasetId").asText(
                    screen.path("datasetId").asText("")).equals(chart.path("datasetId").textValue()))) continue;
            if (!node.get("items").valueStream().allMatch(item -> cards.stream()
                    .anyMatch(card -> sameHeadline(screen, node, item, card)))) continue;
            node.remove(List.of("items", "datasetId", "aggregation"));
            node.put("kind", "plot");
            if (ring) chart.put("type", "pie-donut");
            else node.remove(List.of("title", "tag", "note")); // Keep the native chart's own title.
        }
        if (!queries.isEmpty()) return;
        charts.removeIf(chart -> {
            if (!"indicator".equals(chart.path("type").textValue()) || refs.contains(chart.path("key").asText())
                    || !chart.path("metrics").isArray() || chart.path("metrics").isEmpty()
                    || chart.path("metrics").size() > cards.size() || !chart.path("dimensions").isEmpty()
                    || !chart.path("questions").isEmpty() || chart.hasNonNull("sourceRequirements")
                    || chart.hasNonNull("slot") || chart.hasNonNull("limit")) return false;
            // Providers sometimes repeat two adjacent cards as a single
            // (invalid) multi-measure indicator. Merge only if every metric
            // has its own matching card. Stage units on copies until then.
            var matches = new LinkedHashMap<Integer, JsonNode>();
            for (var metric : chart.path("metrics")) {
                if (!metric.path("fieldId").isTextual() || !metric.path("aggregation").isTextual()) return false;
                int match = -1;
                for (int i = 0; i < cards.size(); i++) {
                    JsonNode card = cards.get(i).deepCopy();
                    if (!mergeHeadline(screen, card, chart, metric)) continue;
                    if (match >= 0 || matches.containsKey(i)) return false;
                    match = i;
                    matches.put(i, card.get("items"));
                }
                if (match < 0) return false;
            }
            matches.forEach((index, items) -> ((ObjectNode) cards.get(index)).set("items", items));
            return true;
        });
    }

    // Native rich text resolves a variable by field name. Two aggregates of
    // one field in the same view would both display the first value. Give
    // each labelled measure its own native binding and keep the same scope.
    static void separateAggregates(JsonNode screen) {
        if (!(screen.path("rows") instanceof ArrayNode rows) || rows.size() > 4) return;
        var updated = rows.arrayNode();
        for (var row : rows) {
            if (!(row instanceof ArrayNode band) || row.isEmpty() || row.size() > 3) {
                updated.add(row);
                continue;
            }
            var remaining = band.arrayNode();
            for (var panel : row) {
                var cards = aggregateCards(screen, panel);
                if (cards == null) remaining.add(panel);
                else updated.add(cards);
            }
            if (!remaining.isEmpty()) updated.add(remaining);
        }
        if (updated.size() <= 4 && !updated.equals(rows)) rows.removeAll().addAll(updated);
    }

    private static ArrayNode aggregateCards(JsonNode screen, JsonNode panel) {
        if (!(panel instanceof ObjectNode block) || !Set.of("matrix", "ledger").contains(panel.path("kind").asText())
                || panel.hasNonNull("plot") || panel.hasNonNull("rank") || panel.hasNonNull("extra")) return null;
        var items = panel.path("items");
        var key = panel.path("key").asText("");
        if (!items.isArray() || items.size() < 2 || items.size() > 6 || key.isBlank() || key.length() > 60) return null;
        var fields = new HashSet<String>();
        var labels = new HashSet<String>();
        var measures = new HashSet<List<String>>();
        var cards = block.arrayNode();
        for (var item : items) {
            JsonNode cell;
            try {
                cell = ScreenReportCompiler.expandValue(item, panel);
            } catch (InvalidAnswer malformed) {
                return null; // Let the regular reader report the original location.
            }
            if (!cell.path("v").isTextual() || cell.hasNonNull("delta") || cell.hasNonNull("detail")) return null;
            var field = scalar(screen, panel, cell).field();
            var agg = cell.path("aggregation").asText(operation(screen, panel));
            var label = cell.path("label").asText("");
            if (agg.isBlank() || label.isBlank() || !labels.add(label) || !measures.add(List.of(field, agg))) return null;
            fields.add(field);
            var card = block.deepCopy().put("kind", "card").put("title", label);
            card.remove("tag"); // The panel tag describes the group, not one statistic.
            if (!cards.isEmpty()) card.put("key", key + "_" + cards.size());
            card.putArray("items").add(cell);
            cards.add(card);
        }
        return fields.size() < measures.size() ? cards : null;
    }

    private record Scalar(String source, String field, JsonNode filters) { }

    // A repeated measure in a ledger can inherit the operation of an
    // unrelated neighbour. Require two independent signals: an unambiguous
    // operation in the verified analysis AND a card with the same scope.
    // An explicit per-cell operation or a paired value is never overwritten.
    static boolean alignInheritedMetrics(JsonNode screen, CreationFindings findings) {
        if (findings == null || screen.hasNonNull("filters")) return false;
        var measured = new HashMap<String, String>();
        for (var obs : findings.observations()) {
            var plan = obs.plan;
            for (var metric : plan.metrics()) {
                String key = plan.tokens().get(metric.fieldId());
                if (key == null) continue;
                String operation = CreationFindings.verified(obs) && obs.values.containsKey(metric.fieldId())
                        && !plan.percentage(metric) ? metric.aggregation() : "";
                measured.merge(key, operation, ScreenMetricAllocation::agree);
            }
        }
        if (measured.isEmpty()) return false;
        var cards = new HashMap<Scalar, String>();
        var groups = new ArrayList<JsonNode>();
        for (var row : screen.path("rows")) for (var panel : row) {
            var kind = panel.path("kind").asText("");
            var items = panel.path("items");
            if (!items.isArray() || items.isEmpty()) continue;
            if ("card".equals(kind) && items.size() == 1) {
                var value = ScreenReportCompiler.expandValue(items.get(0), panel);
                var key = scalar(screen, panel, value);
                var agg = value.path("aggregation").asText(operation(screen, panel));
                cards.merge(key, agg, ScreenMetricAllocation::agree);
            } else if (Set.of("ledger", "matrix", "feature").contains(kind)) {
                // A lone value may accidentally inherit the whole page's
                // aggregation too. Its own panel operation is intentional.
                if (items.size() > 1 || !panel.hasNonNull("aggregation")) groups.add(panel);
            }
        }
        boolean changed = false;
        for (var panel : groups) {
            var items = (ArrayNode) panel.path("items");
            String inherited = operation(screen, panel);
            for (int i = 0; i < items.size(); i++) {
                var cell = ScreenReportCompiler.expandValue(items.get(i), panel);
                if (!(cell instanceof ObjectNode value) || value.hasNonNull("aggregation")
                        || value.hasNonNull("delta") || value.hasNonNull("detail")) continue;
                var key = scalar(screen, panel, cell);
                String target = cards.getOrDefault(key, "");
                if (!Set.of("sum", "avg").contains(target) || !target.equals(measured.get(key.field()))
                        || target.equals(inherited) || !key.field().startsWith(key.source() + "F")) continue;
                // A panel-wide sum often accompanies a mix of counts and
                // scores. Otherwise require an inherited page default.
                if (panel.hasNonNull("aggregation") && !"sum".equals(inherited)) continue;
                items.set(i, value.deepCopy().put("aggregation", target));
                changed = true;
            }
        }
        return changed;
    }

    // A record count and a reading cannot share an inherited SUM. The
    // side slots of a rich-text value share its aggregation and the first
    // renders a change sign. Give verified readings their own native binding
    // when the same measure is also plotted under exactly the same scope.
    static boolean separateReadings(ObjectNode page, CreationFindings findings) {
        if (findings == null || page.has("filterScopeQuote") || !sharedScope(page.path("queries"))) return false;
        var screen = page.path("screen");
        boolean changed = false;
        for (var row : screen.path("rows")) for (var panel : row) {
            if (!"feature".equals(panel.path("kind").textValue()) || panel.hasNonNull("rank")
                    || !(panel.path("items") instanceof ArrayNode items) || items.size() != 1
                    || !"sum".equals(operation(screen, panel))) continue;
            var cell = ScreenReportCompiler.expandValue(items.get(0), panel);
            if (!(cell instanceof ObjectNode record) || cell.hasNonNull("aggregation")
                    || !cell.path("v").isTextual() || !cell.path("delta").isTextual()) continue;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            var measures = findings.observations().stream().filter(o -> source.equals(o.plan.alias())).toList();
            if (measures.size() != 1) continue;
            var obs = measures.getFirst();
            var plan = obs.plan;
            if (!CreationFindings.verified(obs) || plan.annual() != null || !plan.periods().isEmpty()
                    || !ScreenReportCompiler.alias(source, cell.get("v").textValue()).equals(plan.tokens().get("-1"))) continue;
            var filters = panel.has("filters") ? panel.path("filters") : screen.path("filters");
            if (!sameScope(filters, plan)) continue;
            var values = items.arrayNode();
            var count = record.deepCopy();
            count.remove(List.of("delta", "detail"));
            values.add(count);
            for (String role : List.of("delta", "detail")) {
                if (!cell.hasNonNull(role)) continue;
                String token = ScreenReportCompiler.alias(source, cell.path(role).asText(""));
                String agg = reading(obs, token, filters, page.path("charts"));
                if (agg == null) {
                    values.removeAll();
                    break;
                }
                values.addObject().put("v", token).put("aggregation", agg);
            }
            if (!values.isEmpty()) {
                items.removeAll().addAll(values);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean sameScope(JsonNode filters, CreationAnalysisPlan plan) {
        if (filters.isEmpty()) return plan.filters().isEmpty();
        if (!filters.isArray() || filters.size() != 1 || plan.filters().size() != 1) return false;
        var fixed = plan.filters().getFirst();
        var slot = filters.get(0);
        return slot.path("fieldId").asText("").equals(plan.tokens().get(fixed.fieldId()))
                && fixed.operator().equals(slot.path("operator").textValue()) && slot.path("values").isArray()
                && fixed.values().equals(slot.get("values").valueStream().map(JsonNode::textValue).toList());
    }

    private static String reading(CreationObservations obs, String token, JsonNode filters, JsonNode charts) {
        var plan = obs.plan;
        var metrics = plan.metrics().stream().filter(m -> token.equals(plan.tokens().get(m.fieldId()))).toList();
        if (metrics.size() != 1) return null;
        var metric = metrics.getFirst();
        if (!obs.values.containsKey(metric.fieldId()) || plan.percentage(metric)
                || !Set.of("avg", "max", "min").contains(metric.aggregation())) return null;
        for (var chart : charts) {
            if (!plan.alias().equals(chart.path("datasetId").textValue())
                    || !filters.equals(chart.path("filters")) && !(filters.isEmpty() && chart.path("filters").isEmpty()))
                continue;
            for (var axis : chart.path("metrics"))
                if (token.equals(axis.path("fieldId").textValue())
                        && metric.aggregation().equals(axis.path("aggregation").textValue())) return metric.aggregation();
        }
        return null;
    }

    private static String operation(JsonNode screen, JsonNode panel) {
        return panel.path("aggregation").asText(screen.path("aggregation").asText(""));
    }

    private static Scalar scalar(JsonNode screen, JsonNode panel, JsonNode cell) {
        String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
        var field = ScreenReportCompiler.alias(source, cell.path("v").asText(""));
        return new Scalar(source, field, panel.path("filters"));
    }

    private static String agree(String first, String second) {
        return first.equals(second) ? first : "";
    }

    private static boolean sameHeadline(JsonNode screen, JsonNode panel, JsonNode item, JsonNode card) {
        if (card.hasNonNull("filters")) return false;
        for (String property : List.of("datasetId", "aggregation")) {
            var source = panel.path(property).asText(screen.path(property).asText(""));
            if (source.isBlank() || !source.equals(card.path(property).asText(screen.path(property).asText(""))))
                return false;
        }
        var cell = ScreenReportCompiler.expandValue(item, panel);
        var headline = ScreenReportCompiler.expandValue(card.path("items").get(0), card);
        // A different short caption or code does not make the same field a
        // percentage breakdown. Never collapse a detail, unit or filtered value.
        if (!cell.path("v").isTextual() || !cell.get("v").equals(headline.get("v"))) return false;
        String agg = panel.path("aggregation").asText(screen.path("aggregation").asText(""));
        for (var candidate : List.of(cell, headline)) {
            // A unit on the retained headline is not lost by keeping it.
            if (candidate.hasNonNull("aggregation") && !agg.equals(candidate.path("aggregation").asText())) return false;
            if (candidate.properties().stream().anyMatch(field -> !field.getValue().isNull()
                    && !Set.of("v", "label", "code", "aggregation", "unit").contains(field.getKey()))) return false;
        }
        return !cell.hasNonNull("unit") || cell.get("unit").equals(headline.get("unit"));
    }

    private static boolean mergeHeadline(JsonNode screen, JsonNode card, JsonNode chart, JsonNode metric) {
        String source = card.path("datasetId").asText(screen.path("datasetId").asText(""));
        if (source.isBlank() || !source.equals(chart.path("datasetId").textValue())) return false;
        JsonNode local = card.hasNonNull("filters") || !source.equals(screen.path("datasetId").asText())
                ? card.path("filters") : screen.path("filters");
        if (!filters(local).equals(filters(chart.path("filters")))) return false;
        var items = (ArrayNode) card.get("items");
        var cell = ScreenReportCompiler.expandValue(items.get(0), card);
        var agg = cell.path("aggregation").asText(card.path("aggregation").asText(screen.path("aggregation").asText()));
        if (!(cell instanceof ObjectNode value) || !cell.path("v").isTextual() || !agg.equals(metric.path("aggregation").asText())
                || !ScreenReportCompiler.alias(source, cell.get("v").textValue()).equals(metric.get("fieldId").textValue()))
            return false;
        for (String key : List.of("unit", "percentPoints")) {
            if (value.hasNonNull(key) && metric.hasNonNull(key) && !value.get(key).equals(metric.get(key))) return false;
        }
        if (metric.hasNonNull("percentPoints") && !metric.hasNonNull("unit") && !value.hasNonNull("unit")) return false;
        if (metric.hasNonNull("unit")) value.set("unit", metric.get("unit"));
        if (metric.hasNonNull("percentPoints")) value.set("percentPoints", metric.get("percentPoints"));
        items.set(0, value);
        return true;
    }

    private static JsonNode filters(JsonNode node) {
        return node.isMissingNode() || node.isNull() || (node.isArray() && node.isEmpty())
                ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : node;
    }

    // A verified headline pair takes precedence over a standalone copy of its
    // change. Resolve this before compact() treats every standalone as primary.
    // Keep explicit formatting, filtered populations and the ordered mix slices.
    static boolean keepHeadlinePairs(JsonNode screen, Set<String> snapshots, List<CreationBrief.MetricGroup> groups) {
        if (snapshots.isEmpty() || groups.isEmpty()) return false;
        var paired = new HashSet<String>();
        var candidates = new ArrayList<JsonNode>();
        for (var row : screen.path("rows")) for (var panel : row) {
            var items = panel.path("items");
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            if (!items.isArray() || !snapshots.contains(source) || !panel.path("filters").isEmpty()
                    || !"max".equals(panel.path("aggregation").asText(screen.path("aggregation").asText()))) continue;
            var kind = panel.path("kind").asText("");
            if ("card".equals(kind) && items.size() == 1) {
                var cell = ScreenReportCompiler.expandValue(items.get(0), panel);
                if (cell.hasNonNull("aggregation") || !cell.path("delta").isTextual()) continue;
                var value = ScreenReportCompiler.alias(source, cell.path("v").asText(""));
                var change = ScreenReportCompiler.alias(source, cell.get("delta").textValue());
                if (value.startsWith(source + "F") && groups.stream()
                        .anyMatch(group -> value.equals(group.value()) && change.equals(group.change())))
                    paired.add(change);
            } else if (Set.of("matrix", "ledger", "mix", "feature").contains(kind)) candidates.add(panel);
        }
        if (paired.isEmpty()) return false;
        boolean changed = false;
        for (var panel : candidates) {
            var items = (ArrayNode) panel.get("items");
            int slices = "mix".equals(panel.path("kind").asText()) ? 3 : 0;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText());
            for (int i = items.size() - 1; i >= slices && items.size() > 1; i--) {
                var cell = ScreenReportCompiler.expandValue(items.get(i), panel);
                var field = ScreenReportCompiler.alias(source, cell.path("v").asText(""));
                if (!field.startsWith(source + "F") || !paired.contains(field)) continue;
                if (cell.hasNonNull("delta") || cell.hasNonNull("detail")) continue;
                ObjectNode options = cell.deepCopy();
                options.remove(List.of("v", "label", "delta", "detail"));
                if (!options.isEmpty()) continue;
                items.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    // A wide snapshot may contain all the requested measures but overfill one panel.
    // Offer the existing feature's unused slots to the section reviewer. Move intact
    // cells only, leaving headline cards, slice order, artwork and plot references alone.
    static boolean shareFeature(JsonNode screen, Set<String> snapshots, Set<String> required) {
        for (var row : screen.path("rows")) for (var panel : row) {
            String kind = panel.path("kind").asText("");
            if (!Set.of("matrix", "ledger").contains(kind) || !(panel.get("items") instanceof ArrayNode values)
                    || !movable(screen, panel)) continue;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            if (!snapshots.contains(source) || !required.contains(source)) continue;
            int capacity = ScreenReportCompiler.capacity(kind);
            if (values.size() <= capacity || !(row instanceof ArrayNode panels)) continue;
            // Reserve room for a sibling matrix only if the current row has
            // a free column. Do not move anything unless the entire group fits.
            int slots = capacity + (panels.size() < 3 ? ScreenReportCompiler.capacity("matrix") : 0);
            if (values.size() > slots + ScreenReportCompiler.capacity("feature")) continue;
            shareFeatureCells(screen, source, values);
            if (values.size() <= capacity) return true;
            if (values.size() > slots) continue;
            var sibling = ScreenReportCompiler.newMatrix(panels, source).putArray("items");
            int keep = (values.size() + 1) / 2;
            while (values.size() > keep) sibling.add(values.remove(keep));
            return true;
        }
        return false;
    }

    static void shareFeatureCells(JsonNode screen, String source, ArrayNode values) {
        int available = ScreenReportCompiler.capacity("feature");
        ObjectNode feature = null;
        for (var row : screen.path("rows")) for (var panel : row) {
            if (!"feature".equals(panel.path("kind").asText())) continue;
            if (feature != null || !(panel instanceof ObjectNode candidate) || !movable(screen, panel)
                    || !source.equals(panel.path("datasetId").asText(screen.path("datasetId").asText()))
                    || panel.hasNonNull("items") && (!panel.path("items").isArray() || !panel.path("items").isEmpty()))
                return;
            feature = candidate;
        }
        if (feature == null) return;
        int count = Math.min(available, values.size() / 2);
        var shared = feature.putArray("items");
        for (int i = 0; i < count; i++) shared.add(values.remove(0));
    }

    private static boolean movable(JsonNode screen, JsonNode panel) {
        return "max".equals(operation(screen, panel)) && panel.path("filters").isEmpty()
                && !panel.hasNonNull("extra") && !panel.hasNonNull("rank");
    }

    static void compact(List<List<ScreenPanel>> rows, ArrayNode charts) {
        compact(rows, charts, charts.arrayNode());
    }

    private record Scope(JsonNode source, JsonNode filters, List<Integer> queries) { }

    static void compact(List<List<ScreenPanel>> rows, ArrayNode charts, JsonNode queries) {
        var axes = new HashMap<String, ObjectNode>();
        for (var chart : charts) {
            if (!(chart instanceof ObjectNode item) || !"brief".equals(chart.path("type").textValue())) continue;
            if (axes.put(chart.path("key").asText(), item) != null) return;
        }
        var controls = new HashMap<String, List<Integer>>();
        for (int i = 0; i < queries.size(); i++) {
            var targets = queries.path(i).path("targets");
            // "all" is expanded from the surviving native bindings after
            // compilation. Only an explicit target list pins a chart key.
            if ("all".equals(targets.textValue())) continue;
            if (!targets.isArray() || targets.isEmpty()) return;
            for (var target : targets) controls.computeIfAbsent(target.asText(), ignored -> new ArrayList<>()).add(i);
        }
        var panels = new LinkedHashMap<String, Allocation>();
        var groups = new LinkedHashMap<Scope, List<Allocation>>();
        for (var row : rows) for (var panel : row) {
            var chart = axes.get(panel.key());
            if (chart == null || panel.values().isEmpty()) continue;
            var filters = chart.path("filters");
            if (!filters.isMissingNode() && !filters.isArray()) continue;
            var queryIds = controls.getOrDefault(panel.key(), List.of());
            var scope = new Scope(chart.path("datasetId"), filters, queryIds);
            var allocation = new Allocation(panel, chart);
            if (panels.put(panel.key(), allocation) != null) return;
            groups.computeIfAbsent(scope, ignored -> new ArrayList<>()).add(allocation);
        }
        groups.forEach((scope, group) -> trimGroup(group, scope.queries().isEmpty()));
        for (int i = 0; i < rows.size(); i++) {
            var row = new ArrayList<>(rows.get(i));
            // The surviving plot or artwork gives this band an independent purpose.
            // A table that repeats only the headlines does not need a second copy.
            boolean hasVisual = row.stream().anyMatch(panel -> "plot".equals(panel.kind()) || panel.artTitle() != null);
            for (var it = row.listIterator(); it.hasNext();) {
                var panel = it.next();
                var allocation = panels.get(panel.key());
                if (allocation == null) continue;
                if (allocation.values.isEmpty()) {
                    // All primary values are already on the cards. Keep the
                    // illustration, title, location and neighbouring panels.
                    it.set(new ScreenPanel("feature", "__report_artwork", null, panel.tag(), panel.note(),
                            panel.weight(), List.of(), null, allocation.chart.path("title").textValue()));
                    charts.removeIf(chart -> chart == allocation.chart);
                } else if (hasVisual && allocation.redundant) {
                    it.remove();
                    charts.removeIf(chart -> chart == allocation.chart);
                } else it.set(allocation.finish());
            }
            rows.set(i, List.copyOf(row));
        }
    }

    // Only compact a small, automatic, chartless bulletin. Trimming can
    // leave several one-cell sections competing for the same fact. Bind
    // one native card per distinct value and keep the original feature.
    // A different unit, period, precision, filter or change stays separate.
    static void packFacts(List<List<ScreenPanel>> rows, ArrayNode charts) {
        if (rows.size() < 2 || charts.size() < 3 || charts.size() > 24) return;
        var axes = new HashMap<String, ObjectNode>();
        for (var chart : charts) {
            if (!(chart instanceof ObjectNode node) || !"brief".equals(chart.path("type").asText())
                    || axes.put(chart.path("key").asText(), node) != null) return;
        }
        record Fact(JsonNode dataset, JsonNode filters, JsonNode metric, Integer digits) { }
        var seen = new HashSet<Fact>();
        var dropped = new HashSet<String>();
        var top = new ArrayList<ScreenPanel>();
        var extra = new ArrayList<ScreenPanel>();
        ScreenPanel art = null;
        for (var row : rows) for (var panel : row) {
            if ("feature".equals(panel.kind()) && panel.values().isEmpty() && art == null) {
                art = panel;
                continue;
            }
            if ("card".equals(panel.kind())) {
                top.add(panel);
                continue;
            }
            if (!Set.of("ledger", "matrix").contains(panel.kind()) || panel.values().size() != 1) return;
            var value = panel.values().getFirst();
            var chart = axes.get(panel.key());
            if (chart == null || chart.path("metrics").size() != 1 || value.change() != null || value.detail() != null
                    || value.label() == null || value.label().isBlank()) return;
            var fact = new Fact(chart.path("datasetId"), chart.path("filters"),
                    chart.path("metrics").get(value.index()), value.digits());
            if (!seen.add(fact)) {
                dropped.add(panel.key());
                continue;
            }
            extra.add(new ScreenPanel("card", panel.key(), null, null, panel.note(), 1,
                    panel.values(), null, null));
        }
        if (art == null || top.size() < 2 || top.size() > 6 || extra.size() < 2 || extra.size() > 6) return;
        for (var panel : extra) axes.get(panel.key()).put("title", panel.values().getFirst().label());
        charts.removeIf(c -> dropped.contains(c.path("key").asText()));
        rows.clear();
        rows.add(List.copyOf(top));
        rows.add(List.of(art));
        rows.add(List.copyOf(extra));
    }

    private static void trimGroup(List<Allocation> group, boolean canRemove) {
        if (group.size() < 2) return;
        var primary = new HashSet<JsonNode>();
        for (var panel : group)
            panel.values.forEach(value -> primary.add(panel.axis.get(value.index())));
        var counts = new HashMap<JsonNode, Integer>();
        group.forEach(panel -> panel.count(primary, counts));
        // Preserve a query's target key and an intentional single-metric hero.
        // A multi-metric hero can become pure artwork only if every value
        // (including units, precision, changes and detail) is still displayed.
        for (var panel : group) {
            if (canRemove) panel.redundant = panel.repeatsHeadline(group);
            if (Set.of("ledger", "matrix").contains(panel.panel.kind()) && !panel.redundant) {
                for (int i = panel.values.size() - 1; i >= 0 && panel.values.size() > 1; i--) {
                    var value = panel.values.get(i);
                    if (value.change() != null || value.detail() != null || !panel.coveredOnCard(group, value)) continue;
                    panel.values.remove(i);
                    counts.merge(panel.axis.get(value.index()), -1, Integer::sum);
                }
            }
            if (!"feature".equals(panel.panel.kind()) || panel.values.size() <= 1) continue;
            for (int i = panel.values.size() - 1; i >= 0; i--) {
                if (!canRemove && panel.values.size() == 1) break;
                var value = panel.values.get(i);
                if (value.change() != null || value.detail() != null) continue;
                var axis = panel.axis.get(value.index());
                if (group.stream().noneMatch(other -> other.cardShows(axis, value.digits()))) continue;
                panel.values.remove(i);
                counts.merge(axis, -1, Integer::sum);
            }
        }
        // Prefer shortening the most crowded section. Keep ordered slices
        // and every value which would otherwise disappear.
        int largest = group.stream().mapToInt(panel -> panel.values.size()).max().orElse(0);
        for (int n = largest; n > 1; n--) {
            for (var panel : group) if (panel.values.size() >= n) panel.trim(counts);
        }
    }

    // An unfiltered, verified one-record bulletin cannot yield a trend
    // by grouping the headline by its edition. Keep the original card
    // (including its change/detail) and let its neighbours use the space.
    static Plan compactSnapshotPlots(Plan plan, CreationFindings findings) {
        if (plan.design() == null || plan.design().report() == null || !plan.queries().isEmpty()
                || plan.charts().stream().anyMatch(c -> c.slot() != null)) return plan;
        var rows = plan.design().report().rows();
        var charts = new HashMap<String, Chart>();
        for (var chart : plan.charts()) charts.put(chart.key(), chart);
        var cards = rows.stream().flatMap(Collection::stream)
                .filter(p -> "card".equals(p.kind()) && p.values().size() == 1).toList();
        if (cards.isEmpty()) return plan;
        var excluded = new HashSet<String>();
        for (var row : rows) {
            if (row.size() < 2) continue;
            var repeated = new HashSet<String>();
            for (var panel : row) {
                if (!"plot".equals(panel.kind()) || panel.rank() != null) continue;
                var plot = charts.get(panel.key());
                if (plot == null || plot.dimensions().size() != 1 || plot.metrics().size() != 1
                        || plot.limit() != null || !plot.filters().isEmpty() || !plot.questions().isEmpty()
                        || !Set.of("bar", "bar-horizontal", "line", "area").contains(plot.type())
                        || !findings.singleRecord(plot.datasetId())) continue;
                if (cards.stream().anyMatch(c -> repeatsSnapshot(plot, charts.get(c.key()), c.values().getFirst(), findings)))
                    repeated.add(panel.key());
            }
            if (repeated.size() < row.size()) excluded.addAll(repeated);
        }
        return CreationValueReview.omitOptionalPanels(plan, excluded);
    }

    private static boolean repeatsSnapshot(Chart plot, Chart card, ScreenValue cell, CreationFindings findings) {
        if (card == null || !card.datasetId().equals(plot.datasetId()) || !card.dimensions().isEmpty()
                || cell.index() < 0 || cell.index() >= card.metrics().size()) return false;
        var value = plot.metrics().getFirst();
        var headline = card.metrics().get(cell.index());
        if (!value.fieldId().equals(headline.fieldId())) return false;
        var group = plot.dimensions().getFirst().fieldId();
        return findings.observations().stream().filter(o -> o.plan.dataset().id().equals(plot.datasetId()))
                .allMatch(o -> !o.plan.requiredTime() && o.plan.requestedGroups().isEmpty()
                        && o.plan.stages() == null && o.plan.series().isEmpty()
                        && o.values.containsKey(value.fieldId())
                        && (card.filters().isEmpty() || o.year != null && o.year.field().equals(group)
                            && card.filters().equals(List.of(o.year.current())))
                        && sameValue(headline, value, cell.digits(), null, card.datasetId(), List.of(o.plan.dataset())));
    }

    // Compare again once aliases, relative dates and native units have
    // been resolved. An ungrouped total in a large ledger is still the
    // same number as its headline, even if only one specifies the unit.
    static Set<String> repeatedTotals(List<List<ScreenPanel>> rows, Map<String, Chart> charts, List<Dataset> datasets) {
        var cards = rows.stream().flatMap(Collection::stream)
                .filter(p -> p.kind().equals("card") && p.values().size() == 1).toList();
        var omitted = new HashSet<String>();
        for (var row : rows) {
            // A native plot can reclaim the space just like a feature panel.
            // Keep dedicated rows and any section carrying additional data.
            if (row.stream().noneMatch(p -> "feature".equals(p.kind()) || "plot".equals(p.kind()))) continue;
            for (var panel : row) {
                if (!Set.of("matrix", "ledger").contains(panel.kind()) || panel.values().size() != 1
                        || panel.plot() != null || panel.rank() != null) continue;
                var cell = panel.values().getFirst();
                var data = charts.get(panel.key());
                if (cell.change() != null || cell.detail() != null || data == null || data.metrics().size() != 1
                        || !data.dimensions().isEmpty()) continue;
                for (var card : cards) {
                    var head = charts.get(card.key());
                    if (head == null || !head.datasetId().equals(data.datasetId()) || !Objects.equals(head.filters(), data.filters())
                            || !head.dimensions().isEmpty() || head.metrics().size() != 1) continue;
                    var digits = card.values().getFirst().digits();
                    if (sameValue(head.metrics().getFirst(), data.metrics().getFirst(), digits, cell.digits(),
                            head.datasetId(), datasets)) {
                        omitted.add(panel.key());
                        break;
                    }
                }
            }
        }
        return omitted;
    }

    private static boolean sameValue(Metric a, Metric b, Integer cardDigits, Integer digits,
                                     String datasetId, List<Dataset> datasets) {
        boolean samePrecision = Objects.equals(cardDigits, digits);
        if (a.equals(b) && samePrecision) return true;
        if (!a.fieldId().equals(b.fieldId()) || !a.aggregation().equals(b.aggregation())
                || !Objects.equals(a.percentPoints(), b.percentPoints()) || !Objects.equals(a.sort(), b.sort())) return false;
        var field = datasets.stream().filter(d -> d.id().equals(datasetId)).flatMap(d -> d.fields().stream())
                .filter(f -> f.id().equals(a.fieldId())).findFirst().orElse(null);
        if (field == null) return false;
        var name = AuthoringDisplayUnit.annotated(field.name(), field.description());
        var unit = AuthoringDisplayUnit.declaredUnit(name, a.aggregation());
        if (!Objects.equals(a.unit() == null ? unit : a.unit(), b.unit() == null ? unit : b.unit())) return false;
        // The automatic formatter already uses zero decimal places for an
        // unscaled integer sum. Do not collapse a converted amount or a rate.
        return samePrecision || field.deType() == 2 && !field.agg() && field.percentPoints() == null
                && "sum".equals(a.aggregation()) && Objects.requireNonNullElse(cardDigits, 0) == 0
                && Objects.requireNonNullElse(digits, 0) == 0 && !"%".equals(unit)
                && (a.unit() == null || a.unit().equals(unit)) && (b.unit() == null || b.unit().equals(unit));
    }

    // Compare the first proposal with the actual post-compaction bindings.
    // An intentional one-metric hero and a purely illustrative panel are valid.
    // Only replan when duplicates removed the substance of a multi-metric section.
    static void reviewSections(Plan plan, JsonNode screen, List<Dataset> catalog, Map<String, String> aliases) {
        if (plan.design() == null || plan.design().report() == null || !plan.queries().isEmpty()) return;
        var rows = plan.design().report().rows();
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).size(); c++) {
                var panel = rows.get(r).get(c);
                if (!Set.of("feature", "ledger", "matrix").contains(panel.kind()) || panel.values().size() != 1) continue;
                var original = screen.path("rows").path(r).path(c);
                if (!panel.kind().equals(original.path("kind").asText()) || original.path("items").size() < 3) continue;
                var chart = plan.charts().stream().filter(item -> item.key().equals(panel.key())).findFirst().orElse(null);
                if (chart == null || !chart.filters().isEmpty()) continue;
                var suggestion = suggestAlternatives(plan, chart, catalog, aliases);
                if (suggestion == null) continue;
                throw new InvalidAnswer("screen.rows[" + r + "][" + c + "] " + suggestion);
            }
        }
    }

    private static String suggestAlternatives(Plan plan, Chart chart, List<Dataset> catalog, Map<String, String> aliases) {
        var source = aliases.entrySet().stream().filter(e -> e.getValue().equals(chart.datasetId())
                && e.getKey().matches("D[0-9]+")).map(Map.Entry::getKey).findFirst().orElse(null);
        if (source == null) return null;
        var coverage = ScreenCoverageReview.prepare(plan, catalog, aliases, false);
        if (coverage == null) return null;
        var available = coverage.unassigned().keySet().stream()
                .filter(k -> k.startsWith(source + "F")).limit(16).toList();
        if (available.isEmpty()) return null;
        var remaining = new ArrayList<String>();
        for (var metric : chart.metrics()) {
            aliases.forEach((key, id) -> {
                if (key.startsWith(source + "F") && id.equals(metric.fieldId())) remaining.add(key);
            });
        }
        return "与其他分区大量重复，去重后只剩一组 " + String.join("、", remaining)
                + "。用 replacePanels 只重编这个分区，保留这组独有数据。从同源尚未使用的 "
                + String.join("、", available) + " 中选择能共同解释一个主题的指标，同步调整 title、tag 和 note。"
                + "禁止复制首行和其他分区的指标。没有相关项时只保留原组并准确命名。";
    }

    private static final class Allocation {
        final ScreenPanel panel;
        final ObjectNode chart;
        final JsonNode axis;
        final List<ScreenValue> values;
        final int slices;
        boolean redundant;

        Allocation(ScreenPanel panel, ObjectNode chart) {
            this.panel = panel;
            this.chart = chart;
            axis = chart.path("metrics");
            values = new ArrayList<>(panel.values());
            slices = "mix".equals(panel.kind()) ? 3 : 0;
        }

        boolean cardShows(JsonNode measure, Integer digits) {
            if (!"card".equals(panel.kind()) || values.size() != 1) return false;
            var headline = values.getFirst();
            return Objects.equals(digits, headline.digits()) && measure.equals(axis.get(headline.index()));
        }

        boolean repeatsHeadline(Collection<Allocation> panels) {
            if (!Set.of("ledger", "matrix").contains(panel.kind()) || values.isEmpty()) return false;
            // A full ledger of header copies would otherwise shrink to one
            // redundant row after trimming. Preserve any extra information.
            return values.stream().allMatch(value -> value.change() == null && value.detail() == null
                    && coveredOnCard(panels, value));
        }

        private boolean coveredOnCard(Collection<Allocation> panels, ScreenValue value) {
            var measure = axis.get(value.index());
            for (var other : panels) {
                if (!other.panel.kind().equals("card") || other.values.size() != 1
                        || value.digits() != null && !value.digits().equals(other.values.getFirst().digits())
                        || !chart.path("datasetId").equals(other.chart.path("datasetId")))
                    continue;
                var head = other.axis.get(other.values.getFirst().index());
                if (!measure.path("fieldId").equals(head.path("fieldId"))
                        || !measure.path("aggregation").equals(head.path("aggregation"))) continue;
                // Only the card may add a display unit. Never drop a second,
                // explicitly different conversion or precision.
                if (measure.equals(head) || !measure.hasNonNull("unit") && !measure.hasNonNull("percentPoints"))
                    return true;
            }
            return false;
        }

        void count(Set<JsonNode> primary, Map<JsonNode, Integer> counts) {
            for (int i = 0; i < values.size(); i++) {
                var value = values.get(i);
                if (i >= slices) {
                    // A standalone fact should not acquire a sign because a
                    // neighbouring section also used it as a secondary number.
                    Integer change = value.change();
                    Integer detail = value.detail();
                    if (change != null && primary.contains(axis.get(change))) change = null;
                    if (detail != null && primary.contains(axis.get(detail))) detail = null;
                    value = new ScreenValue(value.index(), change, detail, value.label(), value.code(), value.digits());
                    values.set(i, value);
                }
                fields(value).forEach(field -> counts.merge(field, 1, Integer::sum));
            }
        }

        private List<JsonNode> fields(ScreenValue value) {
            var result = new ArrayList<JsonNode>(3);
            result.add(axis.get(value.index()));
            if (value.change() != null) result.add(axis.get(value.change()));
            if (value.detail() != null) result.add(axis.get(value.detail()));
            return result;
        }

        void trim(Map<JsonNode, Integer> counts) {
            if (values.size() <= Math.max(1, slices)) return;
            for (int i = values.size() - 1; i >= slices; i--) {
                if (values.get(i).digits() != null) continue;
                var fields = fields(values.get(i));
                if (fields.stream().anyMatch(field -> counts.get(field) <= 1)) continue;
                values.remove(i);
                fields.forEach(field -> counts.merge(field, -1, Integer::sum));
                return;
            }
        }

        ScreenPanel finish() {
            if (values.equals(panel.values())) return panel;
            var next = chart.arrayNode();
            var remapped = new ArrayList<ScreenValue>();
            for (var value : values) {
                remapped.add(new ScreenValue(copy(next, value.index()), copy(next, value.change()),
                        copy(next, value.detail()), value.label(), value.code(), value.digits()));
            }
            chart.set("metrics", next);
            return new ScreenPanel(panel.kind(), panel.key(), panel.plot(), panel.tag(), panel.note(),
                    panel.weight(), List.copyOf(remapped), panel.rank(), panel.artTitle());
        }

        private Integer copy(ArrayNode next, Integer index) {
            if (index == null) return null;
            next.add(axis.get(index));
            return next.size() - 1;
        }
    }
}
