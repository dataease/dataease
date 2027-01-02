package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;
import java.util.regex.Pattern;

/**
 * A panel is a set of typed metric bindings and optionally a native plot. Expand it before
 * normal field and query authorization. Only axis indices survive in the visual description.
 */
final class ScreenReportCompiler {
    // Eight entries can each have a value, a comparison and a secondary measure.
    static final int MAX_FIELDS = 24;
    private static final Set<String> CARD_FORMAT = Set.of("v", "unit", "percentPoints", "digits");
    private static final Set<String> KINDS = Set.of("card", "mix", "feature", "ledger", "matrix", "plot");
    private static final Pattern EDITION = Pattern.compile("(?<!\\d)(?:19|20)\\d{2}(?!\\d)");
    private final ObjectNode spec;
    private final Map<String, String> aliases;
    private final ArrayNode charts;
    private final Set<String> plots = new HashSet<>();
    private final List<List<ScreenPanel>> rows = new ArrayList<>();
    private final Map<String, String> marks = new LinkedHashMap<>();
    private final String purpose;
    private final boolean automatic;
    private final boolean compactPlots;
    private JsonNode feature;

    private ScreenReportCompiler(ObjectNode spec, ArrayNode charts, Map<String, String> aliases, Open open,
                                 boolean compactPlots) {
        this.spec = spec;
        this.compactPlots = compactPlots;
        this.charts = charts;
        this.aliases = aliases;
        this.purpose = Objects.toString(open.purpose(), "");
        this.automatic = open.creative() != null && Boolean.TRUE.equals(open.creative().automatic());
    }

    static boolean supported(Open open) {
        if (!"dataV".equals(open.canvasType()) || !"create".equals(open.action())) return false;
        var frame = CreationSurface.of(open.canvasType(), open.creationFrame());
        double ratio = frame.width() / (double) frame.height();
        return frame.width() >= 1200 && frame.height() >= 675 && ratio >= 1.45 && ratio <= 2.2;
    }

    // Restore only information the current request proves. Never infer an aggregation
    // from a field name or the absence of a dimension. The ordinary validator still
    // checks every field, role, aggregation and permission after this shorthand.
    static String completeBindings(String text, Set<String> singleRowSources, CreationBrief.ReportHints hints) {
        return completeBindings(text, singleRowSources, hints, null);
    }

    static String completeBindings(String text, Set<String> singleRowSources, CreationBrief.ReportHints hints,
                                   CreationFindings findings) {
        ObjectNode page;
        try {
            page = AiVisualizationScene.answerObject(text);
        } catch (AiErrors.Failure malformed) {
            return text;
        }
        var screen = page.path("screen");
        if (!screen.path("rows").isArray()) return text;
        boolean changed = wrapCardValues(screen);
        if (screen.get("rows") instanceof ArrayNode rows) changed |= separateCards(rows);
        String scene = hints.scene();
        // Keep a verified all-measures request through partial and full rewrites.
        if (!hints.allMeasures().isEmpty()) {
            ObjectNode requirements = screen.path("allMeasures") instanceof ObjectNode existing
                    ? existing : ((ObjectNode) screen).putObject("allMeasures");
            hints.allMeasures().forEach(requirements::put);
            changed = true;
        }
        // Preserve an explicitly planned freehand subject across rewrites.
        // A fallback skyline cannot represent a particular building or object.
        if ("custom".equals(scene) && !screen.path("art").asText("").isBlank()
                && Set.of("", "city", "geometry").contains(screen.path("scene").asText(""))) {
            ((ObjectNode) screen).put("scene", scene);
            changed = true;
        }
        // A specific landscape selected during planning is more informative
        // than a generic custom renderer. Never override a different subject.
        if (scene != null && Set.of("city", "harbor", "landscape", "energy").contains(scene)
                && Set.of("", "custom", "geometry").contains(screen.path("scene").asText(""))
                && !("custom".equals(screen.path("scene").asText()) && !screen.path("art").asText("").isBlank())) {
            ((ObjectNode) screen).put("scene", scene);
            changed = true;
        }
        for (var row : screen.path("rows")) for (var item : row) {
            if (!(item instanceof ObjectNode panel) || !panel.path("items").isArray()
                    || panel.path("items").isEmpty() || "plot".equals(panel.path("kind").asText())) continue;
            String source = panel.path("datasetId").asText(screen.path("datasetId").asText(""));
            if (source.isEmpty() && !panel.hasNonNull("datasetId") && !screen.hasNonNull("datasetId")) {
                source = explicitSource(panel.path("items"));
                if (source.isEmpty()) continue;
                panel.put("datasetId", source);
                changed = true;
            }
            if (singleRowSources.contains(source) && !panel.hasNonNull("aggregation")
                    && !screen.hasNonNull("aggregation") && panel.path("filters").isEmpty()) {
                panel.put("aggregation", "max");
                changed = true;
            }
        }
        changed |= ChartPageBindings.completeSnapshotScope(page, findings);
        changed |= ChartPageBindings.completeReportScope(page, findings);
        changed |= CreationYear.completeSelector(page, findings);
        changed |= ScreenMetricAllocation.separateReadings(page, findings);
        if (page.path("queries").isEmpty() && !page.hasNonNull("repeatQuote") && !screen.hasNonNull("repeatQuote")) {
            boolean fill = !hints.allMeasures().isEmpty() && page.path("authorRows").isEmpty()
                    && screen.path("filters").isEmpty() && page.path("questions").isEmpty();
            if (fill && findings != null) completeCoverage((ObjectNode) screen, hints, findings);
            changed |= ScreenMetricAllocation.keepHeadlinePairs(screen, singleRowSources, hints.groups());
            changed |= ScreenMetricAllocation.alignInheritedMetrics(screen, findings);
            if (fill) changed |= ScreenMetricAllocation.shareFeature(screen, singleRowSources, hints.allMeasures().keySet());
        }
        return changed ? AiVisualizationScene.json(page) : text;
    }

    // A composition slice keeps its share and amount. Only an unused, source-qualified
    // change can occupy the empty middle slot. The ordinary role review checks it again.
    record Slice(ArrayNode items, int index, ObjectNode cell, String share, String amount) {
        void addChange(String alias) {
            items.set(index, cell.deepCopy().put("delta", alias));
        }
    }

    record Coverage(Set<String> bound, List<Slice> slices, ArrayNode band, ObjectNode matrix) { }

    static Coverage coverage(JsonNode screen, String source) {
        var bound = new LinkedHashSet<String>();
        var slices = new ArrayList<Slice>();
        ArrayNode band = null;
        ObjectNode matrix = null;
        for (var row : screen.path("rows")) {
            if (!(row instanceof ArrayNode panels) || panels.isEmpty()) return null;
            for (var cell : panels) {
                if (!(cell instanceof ObjectNode panel) || !(panel.path("items") instanceof ArrayNode items)
                        || !source.equals(panel.path("datasetId").asText(screen.path("datasetId").asText()))) continue;
                if (!panel.path("filters").isEmpty()) return null;
                String kind = panel.path("kind").asText();
                for (int i = 0; i < items.size(); i++) {
                    var fields = expandValue(items.get(i), panel);
                    for (var slot : List.of("v", "delta", "detail")) {
                        if (fields.path(slot).isTextual()) bound.add(alias(source, fields.path(slot).textValue()));
                    }
                    if (i < 3 && "mix".equals(kind) && fields instanceof ObjectNode value
                            && fields.path("v").isTextual() && fields.path("detail").isTextual()
                            && !fields.hasNonNull("delta") && !fields.hasNonNull("aggregation")
                            && "max".equals(panel.path("aggregation").asText(screen.path("aggregation").asText()))) {
                        slices.add(new Slice(items, i, value, alias(source, fields.path("v").textValue()),
                                alias(source, fields.path("detail").textValue())));
                    }
                }
                if (panels.size() < 3 && "matrix".equals(kind)) {
                    band = panels;
                    matrix = panel;
                }
            }
        }
        return new Coverage(bound, slices, band, matrix);
    }

    // Only an explicit, verified all-measures request may extend a model's proposal.
    // Fill a bounded gap with the actual authorized field aliases from a single-row
    // source. The result goes through the ordinary compiler, permission and role checks.
    private static void completeCoverage(ObjectNode screen, CreationBrief.ReportHints hints, CreationFindings findings) {
        for (var observation : findings.observations()) {
            var plan = observation.plan;
            String source = plan.alias();
            if (!observation.singleRow() || !hints.allMeasures().containsKey(source)
                    || !Collections.disjoint(observation.limitations, Set.of("changed", "unavailable", "budget"))) continue;
            var names = new LinkedHashMap<String, String>();
            for (var field : plan.dataset().fields()) {
                if (CreationBrief.measure(field) && plan.tokens().containsKey(field.id()))
                    names.put(plan.tokens().get(field.id()), field.name());
            }
            var missing = new LinkedHashSet<>(names.keySet());
            var coverage = coverage(screen, source);
            if (coverage == null) continue;
            missing.removeAll(coverage.bound);
            if (missing.isEmpty() || missing.size() > 3 * MAX_FIELDS) continue;
            for (var group : hints.groups()) {
                if (group.change() == null || !missing.contains(group.change())) continue;
                var eligible = coverage.slices.stream()
                        .filter(slot -> slot.amount.equals(group.value()) && (group.detail() == null
                                || slot.share.equals(group.detail()))).toList();
                if (eligible.size() == 1) {
                    eligible.getFirst().addChange(group.change());
                    missing.remove(group.change());
                }
            }
            var band = coverage.band;
            var matrix = coverage.matrix;
            if (missing.isEmpty()) continue;
            var additions = screen.arrayNode();
            for (var group : hints.groups()) {
                if (!missing.contains(group.value())) continue;
                var cell = additions.addObject().put("v", group.value());
                missing.remove(group.value());
                if (missing.remove(group.change())) cell.put("delta", group.change());
                if (missing.remove(group.detail())) cell.put("detail", group.detail());
            }
            missing.forEach(additions::add);
            if (band != null) {
                extendHeadline(screen, source, additions, names);
                if (additions.size() > capacity("matrix")
                        && additions.size() <= capacity("matrix") + capacity("feature"))
                    ScreenMetricAllocation.shareFeatureCells(screen, source, additions);
            }
            if (band == null || additions.size() > capacity("matrix")) {
                appendMeasureRow(screen, source, additions);
                continue;
            }
            // Avoid a single tiny tile next to an overcrowded matrix. Move
            // intact source-qualified cells only, never change their aggregation.
            var original = (ArrayNode) matrix.get("items");
            var aggregation = matrix.path("aggregation").asText(screen.path("aggregation").asText());
            if ("max".equals(aggregation)) {
                while (original.size() > additions.size() + 1 && original.size() > 3)
                    additions.insert(0, original.remove(original.size() - 1));
            }
            if (additions.size() < 3 && original.size() + additions.size() <= capacity("matrix")
                    && "max".equals(aggregation)) {
                original.addAll(additions);
                continue;
            }
            var panel = newMatrix(band, source);
            // A four-column supplement must not get less width than an adjacent
            // three-column matrix. Keep the author's existing panel weights intact.
            int columns = (additions.size() + 1) / 2;
            int peer = matrix.path("weight").asInt(3);
            int width = columns >= 4 ? peer + Math.max(0, columns - (original.size() + 1) / 2) : columns;
            panel.put("weight", Math.clamp(width, 3, 12));
            panel.set("items", additions);
        }
    }

    static ObjectNode newMatrix(ArrayNode band, String source) {
        return band.addObject().put("kind", "matrix").put("aggregation", "max")
                .put("datasetId", source).put("title", Translator.get("i18n_ai_visualization_other_measures"));
    }

    // Use a free row only if the entire remainder fits. Each entry keeps its
    // companions and the confirmed single-row aggregation. The section review
    // can then regroup and name the new panels without copying the field IDs.
    private static void appendMeasureRow(ObjectNode screen, String source, ArrayNode values) {
        int size = values.size();
        int columns = Math.ceilDiv(size, capacity("matrix"));
        if (columns > 3 || size < 4 || !(screen.path("rows") instanceof ArrayNode rows) || rows.size() >= 4) return;
        var row = rows.addArray();
        for (int col = 0; col < columns; col++) {
            var panel = newMatrix(row, source);
            if (columns > 1) panel.put("title", panel.path("title").asText() + " " + (col + 1));
            var items = panel.putArray("items");
            for (int index = col * size / columns; index < (col + 1) * size / columns; index++) {
                items.add(values.get(index));
            }
        }
    }

    static boolean canExtendHeadline(JsonNode screen, ArrayNode cards, String source, int needed) {
        if (needed <= 0 || cards.size() < 3 || cards.size() + needed > 6) return false;
        for (var card : cards) {
            if (!"card".equals(card.path("kind").asText()) || !card.path("filters").isEmpty()
                    || !source.equals(card.path("datasetId").asText(screen.path("datasetId").asText()))
                    || !"max".equals(card.path("aggregation").asText(screen.path("aggregation").asText()))) return false;
        }
        return true;
    }

    // A matrix has eight visual cells, not eight fields. Keep analyst-approved
    // totals and changes paired, and use free headline slots before asking for
    // a new composition. Never promote a rate or a raw unmatched column.
    private static void extendHeadline(ObjectNode screen, String source, ArrayNode additions, Map<String, String> names) {
        int needed = additions.size() - capacity("matrix");
        if (!(screen.path("rows").path(0) instanceof ArrayNode cards)
                || !canExtendHeadline(screen, cards, source, needed)) return;
        var extra = new ArrayList<JsonNode>();
        for (var item : additions) {
            String title = names.get(item.path("v").asText());
            if (!item.hasNonNull("delta") || title == null || title.isBlank() || title.length() > 64) continue;
            extra.add(item);
            if (extra.size() == needed) break;
        }
        if (extra.size() != needed) return;
        for (var cell : extra) {
            cards.addObject().put("kind", "card").put("datasetId", source).put("aggregation", "max")
                    .put("title", names.get(cell.path("v").asText())).putArray("items").add(cell);
        }
        for (int i = additions.size() - 1; i >= 0; i--) {
            if (extra.contains(additions.get(i))) additions.remove(i);
        }
    }

    private static String explicitSource(JsonNode items) {
        String source = "";
        for (var item : items) {
            if (item.isNull()) continue;
            var main = item.isArray() ? item.path(0) : item;
            var alias = (main.isObject() ? main.path("v") : main).asText("");
            if (!alias.matches("D[0-9]+F[0-9]+")) return "";
            String dataset = alias.substring(0, alias.indexOf('F'));
            if (!source.isEmpty() && !source.equals(dataset)) return "";
            source = dataset;
        }
        return source;
    }

    static ScreenReportCompiler expand(ObjectNode page, Open open, Map<String, String> aliases) {
        var screen = page.remove("screen");
        var data = page.path("charts");
        for (var chart : data) require(!"brief".equals(chart.path("type").asText()), "富文本数据块只写在 screen.rows 内。");
        if (screen == null || screen.isNull()) return null;
        require(supported(open) && screen.isObject() && !page.path("reuseContent").asBoolean()
                && !page.hasNonNull("templateName") && !page.hasNonNull("materialName")
                && !page.hasNonNull("cardMaterials") && !page.hasNonNull("pageSpec") && page.path("authorRows").isEmpty(),
                "当前画布条件不适合 screen，请使用常规 charts 和布局步骤。");
        // Accept only an exact echo of the report's own palette. Conflicting
        // settings and all other unknown properties still need a correction.
        if (screen.path("palette").isTextual() && screen.get("palette").equals(page.get("palette")))
            page.remove("palette");
        if (data.isMissingNode()) data = page.putArray("charts");
        require(data.isArray() && data.size() <= 12, "charts 仅提供分区引用的原生图表。");
        wrapCardValues(screen);
        boolean automatic = CreationBrief.initial(open) && !CreationBrief.placed(open) && !page.hasNonNull("filterScopeQuote");
        boolean compact = !VisualizationIntentRouter.quoted(page.path("repeatQuote"), open.purpose())
                && !VisualizationIntentRouter.quoted(screen.path("repeatQuote"), open.purpose());
        if (automatic && compact) {
            ScreenMetricAllocation.mergeHeadlineCopies(screen, (ArrayNode) data, page.path("queries"));
            repairRepeatedPlot(screen.path("rows"), data);
        }
        var compiler = new ScreenReportCompiler((ObjectNode) screen, (ArrayNode) data, aliases, open,
                automatic && compact && page.path("queries").isEmpty());
        int nativeCount = data.size();
        compiler.read(automatic);
        if (open.plan() == null && !page.has("filterScopeQuote"))
            compiler.bindNewPanels(page.path("queries"), nativeCount);
        if (compact) {
            ScreenMetricAllocation.compact(compiler.rows, compiler.charts, page.path("queries"));
            if (automatic && page.path("queries").isEmpty())
                ScreenMetricAllocation.packFacts(compiler.rows, compiler.charts);
        }
        return compiler;
    }

    // A request targeting every native chart of a source is made before
    // the compiler creates the queryable rich-text views. Keep them in
    // sync. Never extend a subset, unknown key, default or quoted scope.
    private void bindNewPanels(JsonNode queries, int nativeCount) {
        for (var query : queries) {
            if (!(query.path("targets") instanceof ArrayNode targets) || targets.isEmpty()
                    || !query.path("defaults").isEmpty() || !query.path("datasetId").isTextual()) continue;
            var original = new LinkedHashSet<String>();
            var generated = new ArrayList<String>();
            for (int i = 0; i < charts.size(); i++) {
                var chart = charts.get(i);
                if (!query.get("datasetId").equals(chart.path("datasetId"))) continue;
                String key = chart.path("key").asText();
                if (i < nativeCount) original.add(key);
                else if (chart.path("filters").isEmpty()) generated.add(key);
            }
            if (original.size() != targets.size()) continue;
            for (var target : targets) original.remove(target.textValue());
            if (original.isEmpty()) generated.forEach(targets::add);
        }
    }

    // An illustration panel has no plot slot. If its native chart is
    // otherwise unplaced, keep both in the same band as separate panels.
    // Leave conflicts for explicit validation, without dropping any data.
    private static void separateArtwork(JsonNode bands, Map<String, JsonNode> graphs) {
        var references = new HashMap<String, Integer>();
        for (var row : bands) for (var item : row) {
            if (item.path("plot").isTextual()) references.merge(item.path("plot").textValue(), 1, Integer::sum);
        }
        for (var row : bands) {
            if (!(row instanceof ArrayNode panels) || panels.size() > 2) continue;
            for (int i = 0; i < panels.size(); i++) {
                if (!(panels.get(i) instanceof ObjectNode item) || !"feature".equals(item.path("kind").asText())) continue;
                String key = item.path("plot").asText();
                if (!graphs.containsKey(key) || !Integer.valueOf(1).equals(references.get(key))) continue;
                item.remove("plot");
                var plot = panels.addObject().put("kind", "plot").put("plot", key);
                if (item.path("weight").isIntegralNumber()) {
                    int weight = item.path("weight").intValue();
                    if (weight >= 6 && weight <= 12) {
                        item.put("weight", weight / 2);
                        plot.put("weight", weight - weight / 2);
                    }
                }
                break;
            }
        }
    }

    // Rebalance an overflowing run of ordinary plots in reading order.
    // Preserve section boundaries around cards, illustrations and rich text.
    // Unknown layouts and over-capacity plans still go to the normal validator.
    static void wrapPlots(ArrayNode bands) {
        for (int from = 0; from < bands.size();) {
            int to = from;
            var plots = new ArrayList<JsonNode>();
            boolean overflow = false;
            while (to < bands.size() && bands.get(to) instanceof ArrayNode row && !row.isEmpty()
                    && row.size() <= 12 && row.valueStream().allMatch(v -> "plot".equals(v.path("kind").asText()))) {
                overflow |= row.size() > 3;
                row.forEach(plots::add);
                to++;
            }
            if (overflow) {
                int count = Math.max(to - from, (plots.size() + 2) / 3);
                if (bands.size() + count - (to - from) <= 4) {
                    int next = 0;
                    for (int i = 0; i < count; i++) {
                        int length = Math.ceilDiv(plots.size() - next, count - i);
                        var row = bands.arrayNode();
                        for (int j = 0; j < length; j++) {
                            var item = plots.get(next++).deepCopy();
                            if (item instanceof ObjectNode panel) panel.put("weight", 12 / length);
                            row.add(item);
                        }
                        if (from + i < to) bands.set(from + i, row);
                        else bands.insert(from + i, row);
                    }
                    to = from + count;
                }
            }
            from = Math.max(from + 1, to);
        }
    }

    // In an automatic report, the model may copy one plot reference to the
    // next slot even though it supplied every native chart. Only use declaration
    // order if there is a single mismatch and the misplaced key occurs twice.
    // A ranked plot, a mix or a separately bound value needs an explicit repair.
    private static void repairRepeatedPlot(JsonNode rows, JsonNode data) {
        if (!rows.isArray() || rows.size() > 4 || data.size() < 2) return;
        if (rows.valueStream().anyMatch(row -> !row.isArray() || row.size() > 6)) return;
        var plots = new ArrayList<ObjectNode>();
        for (var row : rows) for (var panel : row) {
            if (!"plot".equals(panel.path("kind").textValue())) {
                if (panel.hasNonNull("plot") || panel.hasNonNull("chartKeys")) return;
                continue;
            }
            if (!(panel instanceof ObjectNode node) || !panel.path("plot").isTextual()
                    || panel.hasNonNull("rank") || !panel.path("items").isEmpty()
                    || panel.hasNonNull("filters") || panel.hasNonNull("datasetId")) return;
            plots.add(node);
        }
        if (plots.size() != data.size()) return;
        var keys = new LinkedHashSet<String>();
        int misplaced = -1;
        for (int index = 0; index < plots.size(); index++) {
            String key = data.get(index).path("key").asText("");
            if (key.isBlank() || !keys.add(key)) return;
            if (!key.equals(plots.get(index).path("plot").textValue())) {
                if (misplaced >= 0) return;
                misplaced = index;
            }
        }
        if (misplaced < 0) return;
        var slot = plots.get(misplaced);
        String repeated = slot.get("plot").textValue();
        if (!keys.contains(repeated)) return;
        // Slot captions may describe the wrong series. Keep the original
        // chart titles and every chart's own filters and query targets.
        for (var panel : plots) {
            if (repeated.equals(panel.get("plot").textValue())) panel.remove(List.of("title", "tag", "note"));
        }
        slot.put("plot", data.get(misplaced).get("key").textValue());
    }

    // Recover layout omissions only after the authoring agent has supplied
    // complete, distinct native charts. Never move scalar bindings or change
    // their scope. The normal chart validator still checks every reference.
    static void placePlots(ArrayNode bands, Set<String> keys) {
        if (keys.isEmpty() || keys.size() > 12) return;
        var missing = new LinkedHashSet<>(keys);
        ArrayNode lastPlots = null;
        var replacements = new LinkedHashMap<Integer, ArrayNode>();
        for (int i = 0; i < bands.size(); i++) {
            if (!(bands.get(i) instanceof ArrayNode row) || row.isEmpty()) return;
            var expanded = row.arrayNode();
            for (var panel : row) {
                var links = panel.path("chartKeys");
                String kind = panel.path("kind").asText();
                if (!links.isMissingNode()) {
                    // Some proposals express an adjacent comparison as an
                    // empty matrix of chart keys. It contains no scalar cells.
                    if (!Set.of("matrix", "ledger").contains(kind) || !links.isArray() || links.isEmpty()
                            || !panel.path("items").isEmpty() || panel.hasNonNull("extra") || panel.hasNonNull("plot")
                            || panel.hasNonNull("filters") || panel.hasNonNull("datasetId")) return;
                    for (var link : links) {
                        if (!link.isTextual() || !missing.remove(link.textValue())) return;
                        expanded.addObject().put("kind", "plot").put("plot", link.textValue());
                    }
                    replacements.put(i, expanded);
                } else {
                    if (Set.of("mix", "plot").contains(kind)) {
                        if (!missing.remove(panel.path("plot").textValue())) return;
                    } else if (panel.hasNonNull("plot")) return;
                    expanded.add(panel);
                }
            }
            if (expanded.valueStream().allMatch(p -> "plot".equals(p.path("kind").asText())))
                lastPlots = replacements.getOrDefault(i, row);
            else if (replacements.containsKey(i)) return;
        }
        replacements.forEach((index, row) -> bands.set(index, row));
        if (missing.isEmpty()) return;
        // A mixed band (illustration, ring, or ledger next to a chart)
        // cannot be wrapped like a plot-only band. Keep it intact.
        if (lastPlots == null) {
            if (bands.size() >= 4 || missing.size() > 3 || missing.size() < 2) return;
            lastPlots = bands.addArray();
        }
        // wrapPlots balances overflow in reading order, keeping the original
        // header, metric cards, feature and chart bindings intact.
        for (var key : missing) lastPlots.addObject().put("kind", "plot").put("plot", key);
    }

    // A card and a chart have different minimum heights. Split mixed
    // bands without changing a binding or its order within each group.
    // Do this before publishing the panel addresses for partial repairs.
    static boolean separateCards(ArrayNode bands) {
        if (bands.size() >= 4) return false;
        var result = bands.arrayNode();
        for (var band : bands) {
            if (!(band instanceof ArrayNode row) || row.isEmpty() || row.size() > 9) return false;
            var cards = row.arrayNode();
            var panels = row.arrayNode();
            for (var panel : row) {
                if (!KINDS.contains(panel.path("kind").asText(""))) return false;
                ("card".equals(panel.path("kind").asText()) ? cards : panels).add(panel);
            }
            if (cards.isEmpty() || panels.isEmpty()) result.add(row);
            else if (cards.size() <= 6 && panels.size() <= 3) result.add(cards).add(panels);
            else return false;
        }
        if (result.size() == bands.size() || result.size() > 4) return false;
        bands.removeAll().addAll(result);
        return true;
    }

    // An automatic page has one underlying illustration. Additional
    // metric groups can keep their own slots and bindings as live ledgers.
    // Leave conflicting art briefs and unbound slots for a full replan.
    private static void shareArtwork(ArrayNode bands) {
        boolean seen = false;
        for (var row : bands) for (var panel : row) {
            if (!(panel instanceof ObjectNode item) || !"feature".equals(item.path("kind").asText())) continue;
            if (!seen) {
                seen = true;
            } else if (item.path("items").isArray() && !item.path("items").isEmpty() && !item.hasNonNull("art")
                    && !item.hasNonNull("scene") && !item.hasNonNull("plot")) {
                item.put("kind", "ledger");
            }
        }
    }

    private void read(boolean automaticLayout) {
        var bands = spec.path("rows");
        require(bands.isArray() && !bands.isEmpty() && bands.size() <= 4, "screen.rows 使用二维数组，优先三行内排完。多主题用并排分区。");
        var graphs = new LinkedHashMap<String, JsonNode>();
        for (var chart : charts) {
            String key = chart.path("key").asText("");
            require(!key.isEmpty() && graphs.put(key, chart) == null, "原生图表 key 必须唯一。");
        }
        separateArtwork(bands, graphs);
        if (bands instanceof ArrayNode layout) {
            if (automaticLayout) {
                separateCards(layout);
                shareArtwork(layout);
                placePlots(layout, graphs.keySet());
            }
            wrapPlots(layout);
        }
        for (var band : bands) {
            require(!band.has("charts"), "screen.rows 不接受 charts 列表。普通图表页只返回完整的顶层 charts 和 queries，"
                    + "去掉 screen，保留已有数据绑定和筛选。确需独立的富文本数据分区时，使用二维数组与 plot 引用，不重复嵌套 charts。");
            boolean cards = "card".equals(band.path(0).path("kind").asText());
            require(band.isArray() && !band.isEmpty() && band.size() <= (cards ? 6 : 3),
                    "screen.rows 第 " + (rows.size() + 1) + " 行分区结构不合法。调整行结构并返回完整方案，不用 replacePanels。"
                            + "保留已确定的字段、计算、筛选与业务口径。card 必须单独成行。"
                            + "卡片最多六个同排，其余每行最多三个分区。多余的分区另起一行。"
                            + "若使用 mix 且作者要在环图下方放小卡和说明，应直接作为 mix 第四至第七项，不再独立成区。");
            var panels = new ArrayList<ScreenPanel>();
            for (var item : band) {
                // An empty table with only an existing plot reference is the
                // same native graph. Do not discard independent data bindings.
                if (!cards && item instanceof ObjectNode wrapper && wrapper.hasNonNull("plot")
                        && Set.of("ledger", "matrix").contains(wrapper.path("kind").asText(""))
                        && wrapper.properties().stream().allMatch(p ->
                                Set.of("kind", "plot", "title", "key", "weight", "tag", "note", "rank").contains(p.getKey())))
                    wrapper.put("kind", "plot");
                if (feature != null && "feature".equals(item.path("kind").asText())) {
                    throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + panels.size() + "] 重复设置主插画。"
                            + "整页只保留一个 feature。有独立数据的其他分区改为 ledger 或 matrix，无数据的重复插画移除。"
                            + "保留图表、筛选与指标口径，核对所有图表各引用一次。返回完整修正方案，不用 replacePanels。");
                }
                String plot = claimPlot(item, graphs, panels.size());
                try {
                    panels.add(readPanel(item, cards, graphs, plot));
                } catch (InvalidAnswer invalid) {
                    String hint = "feature".equals(item.path("kind").asText())
                            ? "若这里只需要插画，保留原 key 和 title，移除 items 和 filters，不要引用其他分区的图表。" : "";
                    throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + panels.size() + "] "
                            + invalid.getMessage() + hint + " 局部修正时用 replacePanels，row=" + rows.size()
                            + "，column=" + panels.size() + "。panel 需包含修正后的完整分区。");
                }
            }
            rows.add(List.copyOf(panels));
        }
        if (plots.size() < graphs.size()) completePlot(graphs);
        if (!plots.equals(graphs.keySet())) {
            var missing = new LinkedHashSet<>(graphs.keySet());
            missing.removeAll(plots);
            throw new InvalidAnswer("所有 charts 须在 screen.rows 的 plot 或 mix 各引用一次。缺少 "
                    + String.join("、", missing) + "。直接返回完整修正方案，不用 replacePanels。");
        }
    }

    // A complete chart binding can lack its placement. Fill a unique free slot at the
    // end of a row without changing any existing panel address or inventing a metric.
    private void completePlot(Map<String, JsonNode> graphs) {
        if (graphs.size() - plots.size() != 1) return;
        int slot = -1;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (row.size() == 3 || "card".equals(row.getFirst().kind())) continue;
            if (slot >= 0 || row.size() != 2) return;
            slot = i;
        }
        if (slot < 0) return;
        var key = graphs.keySet().stream().filter(k -> !plots.contains(k)).findFirst().orElseThrow();
        var plot = spec.objectNode().put("kind", "plot").put("plot", key);
        var completed = new ArrayList<>(rows.get(slot));
        plots.add(key);
        completed.add(readPanel(plot, false, graphs, key));
        rows.set(slot, List.copyOf(completed));
    }

    // The partial panel protocol preserves chart keys and references. When a
    // link itself is broken, asking for a partial repair cannot fix the page.
    private String claimPlot(JsonNode panel, Map<String, JsonNode> graphs, int column) {
        String kind = panel.path("kind").asText("");
        String plot = text(panel, "plot", 64);
        boolean linked = "mix".equals(kind) || "plot".equals(kind);
        boolean available = plot != null && graphs.containsKey(plot) && !plots.contains(plot);
        if (linked ? !available : plot != null) {
            if (linked && plot != null && plots.contains(plot))
                throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + column + "] 重复引用已经放置的图表。"
                        + "图表定义已存在，不要使用 replaceCharts。保留各图的字段、筛选、聚合与标题，"
                        + "让每张图仅出现在一个对应的分区，直接返回完整方案。");
            throw new InvalidAnswer("screen.rows[" + rows.size() + "][" + column + "] 的原生图表引用缺失、重复或不允许。"
                    + "逐一核对 charts 与 screen.rows。仅有一处已有引用缺少图表定义时，按原 key 用 replaceCharts 补齐。"
                    + "其他情况直接返回完整修正方案，不用 replacePanels。"
                    + "每个原生图表 key 只能在一个 plot 或 mix 分区中引用一次，其余分区不带 plot。"
                    + "需要另一张图时，用目录中已选来源的实际字段创建独立图表并绑定新 key。保留其他分区、数据口径和筛选。");
        }
        if (linked) plots.add(plot);
        return plot;
    }

    // With no sidebar bindings a mix describes the existing ring alone. The
    // optional defaults apply only to sidebar cells, never to the native plot.
    private static boolean noSidebar(JsonNode panel) {
        var items = panel.path("items");
        if (panel.hasNonNull("items") && !(items.isArray() && items.isEmpty())) return false;
        return panel.properties().stream().allMatch(p -> p.getValue().isNull()
                || Set.of("kind", "plot", "key", "title", "tag", "note", "weight",
                        "datasetId", "aggregation", "items").contains(p.getKey()));
    }

    private ScreenPanel readPanel(JsonNode item, boolean cards, Map<String, JsonNode> graphs, String plot) {
        String kind = item.path("kind").asText("");
        require(KINDS.contains(kind) && cards == "card".equals(kind), "card 独立成行，其余分区选 mix、feature、ledger、matrix、plot。");
        if ("feature".equals(kind)) {
            feature = item;
            // Validate both possible locations here so a malformed art brief can be
            // corrected by the content step instead of failing at illustration time.
            text(item, "art", 320);
            text(spec, "art", 320);
        }
        if (plot != null) {
            String type = graphs.get(plot).path("type").asText();
            if ("mix".equals(kind) && Set.of("pie", "pie-donut").contains(type) && noSidebar(item)) kind = "plot";
            if ("plot".equals(kind)) {
                String title = text(item, "title", 64);
                if (title != null) ((ObjectNode) graphs.get(plot)).put("title", title);
                var items = item.path("items");
                require(!item.hasNonNull("items") || items.isArray() && items.isEmpty(),
                        "独立 plot 不接受附属指标，请移除 items。需要在环图旁展示指标时用 mix。");
            }
            if ("mix".equals(kind)) {
                require(Set.of("pie", "pie-donut").contains(type), "mix 的 plot 需要单维度环形图。");
                normalizeShareOrder(graphs.get(plot));
            }
            if ("pie-donut".equals(type) || "mix".equals(kind)) marks.put(plot, "donut");
            if ("bar-horizontal".equals(type) || "bar".equals(type) && item.hasNonNull("rank"))
                marks.put(plot, "horizontal");
        }
        String key = "plot".equals(kind) ? plot : text(item, "key", 64);
        if (key == null || "mix".equals(kind) && key.equals(plot)) key = "panel" + (charts.size() + 1);
        var items = item.path("items");
        boolean artOnly = "feature".equals(kind) && (!item.hasNonNull("items") || items.isArray() && items.isEmpty());
        String artTitle = null;
        if (artOnly) {
            artTitle = text(item, "title", 64);
            boolean noFilters = !item.hasNonNull("filters") || item.path("filters").isArray() && item.path("filters").isEmpty();
            require(artTitle != null && noFilters && !item.hasNonNull("rank"),
                    "独立插画需要标题，不能包含筛选或排名。需要查数时在 items 绑定指标。");
            // This reserved key never enters a query or collides with a chart key.
            key = "__report_artwork";
        }
        var values = "plot".equals(kind) || artOnly ? List.<ScreenValue>of() : bind(item, kind, key);
        int weight = item.path("weight").asInt("feature".equals(kind) ? 5 : 3);
        require(!item.hasNonNull("weight") || item.path("weight").isIntegralNumber()
                && item.path("weight").canConvertToInt() && weight > 0 && weight <= 12,
                "分区 weight 应为 1 至 12 的整数。");
        return new ScreenPanel(kind, key, plot, text(item, "tag", 38),
                text(item, "note", 26), cards ? 1 : weight, values, ranking(item, graphs.get(plot)), artTitle);
    }

    // The ring legend in a mix is ordered by descending share. The only
    // unambiguous chart-level shorthand is desc on its sole measure.
    private static void normalizeShareOrder(JsonNode graph) {
        if (graph instanceof ObjectNode chart && "desc".equals(chart.path("sort").textValue())
                && chart.path("dimensions").size() == 1 && chart.path("metrics").size() == 1
                && chart.path("metrics").get(0) instanceof ObjectNode metric
                && "desc".equals(metric.path("sort").asText("desc"))
                && "none".equals(chart.path("dimensions").path(0).path("sort").asText("none"))) {
            chart.remove("sort");
            metric.put("sort", "desc");
        }
    }

    private static ScreenRank ranking(JsonNode item, JsonNode graph) {
        if (!item.hasNonNull("rank")) return null;
        var rank = item.path("rank");
        require(rank.isObject() && graph != null && Set.of("bar", "bar-horizontal").contains(graph.path("type").asText())
                && graph.path("dimensions").size() == 1 && graph.path("metrics").size() == 1
                && graph.path("metrics").get(0) instanceof ObjectNode,
                "rank 仅用于单维度、单指标的横向排名图。");
        var top = rank.path("top");
        require(top.isIntegralNumber() && top.canConvertToInt() && top.intValue() >= 0 && top.intValue() <= 20,
                "rank.top 为 0 至 20 的整数。");
        String accent = text(rank, "accent", 7);
        require(accent == null || accent.matches("#[0-9a-fA-F]{6}"), "rank.accent 使用六位十六进制颜色。");
        var measure = (ObjectNode) graph.path("metrics").get(0);
        var category = graph.path("dimensions").path(0);
        // A ranking with the same descending hint on both fields is a
        // measure ranking. A different or dimension-only order is ambiguous.
        if (category instanceof ObjectNode axis && "desc".equals(measure.path("sort").textValue())
                && "desc".equals(axis.path("sort").textValue())) axis.remove("sort");
        require("desc".equals(measure.path("sort").asText("desc"))
                        && "none".equals(category.path("sort").asText("none")),
                "rank 按度量降序，不能同时指定其他排序。");
        measure.put("sort", "desc");
        return new ScreenRank(top.intValue(), accent);
    }

    static int capacity(String kind) {
        return switch (kind) {
            case "card" -> 1;
            case "feature" -> 6;
            case "mix" -> 7;
            default -> 8;
        };
    }

    private record Measure(String field, String aggregation) { }

    // Resolve optional repeated details before creating the axis. A ring legend
    // cannot lose a slice. Otherwise a measure stays with its own companions, or
    // with a measure that has no other companion. Ties retain reading order.
    private static Map<Measure, JsonNode> detailOwners(List<JsonNode> cells, String source, String agg, String kind) {
        var owners = new HashMap<Measure, JsonNode>();
        var reserved = new HashSet<Measure>();
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            String aggregation = cell.path("aggregation").asText(agg);
            String main = alias(source, text(cell, "v", 32));
            String detail = text(cell, "detail", 32);
            if (cell.hasNonNull("delta") || detail != null) reserved.add(new Measure(main, aggregation));
            if (detail == null) continue;
            var key = new Measure(alias(source, detail), aggregation);
            if ("mix".equals(kind) && i < 3) reserved.add(key);
            owners.merge(key, cell, (prior, next) ->
                    prior.hasNonNull("delta") && !next.hasNonNull("delta") ? next : prior);
        }
        reserved.forEach(owners::remove);
        return owners;
    }

    // F<n> is local to the rich-text panel, including its own filters.
    // Expand only aliases from this dataset. Normal binding and operator
    // validation still apply and the shared screen defaults stay untouched.
    private void bindFilters(ObjectNode chart, JsonNode panel, String source) {
        JsonNode filters = panel.get("filters");
        if ((filters == null || filters.isNull()) && source.equals(spec.path("datasetId").textValue()))
            filters = spec.get("filters");
        if (filters == null || filters.isNull()) return;
        JsonNode copy = filters.deepCopy();
        for (var raw : copy) {
            if (!(raw instanceof ObjectNode filter) || !filter.path("fieldId").isTextual()) continue;
            String field = filter.get("fieldId").textValue();
            String resolved = alias(source, field);
            if (!resolved.equals(field) && aliases.containsKey(resolved)) filter.put("fieldId", resolved);
        }
        chart.set("filters", copy);
    }

    private List<ScreenValue> bind(JsonNode panel, String kind, String key) {
        String source = panel.path("datasetId").asText(spec.path("datasetId").asText(""));
        require(source.matches("D[0-9]+") && aliases.containsKey(source), "分区的 datasetId 必须是本轮目录中的来源别名。");
        String title = text(panel, "title", 64);
        String agg = panel.path("aggregation").asText(spec.path("aggregation").asText(""));
        require(title != null, "富文本分区需给出 title。");
        var chart = charts.addObject().put("datasetId", source).put("key", key).put("title", title).put("type", "brief");
        bindFilters(chart, panel, source);
        chart.putArray("dimensions");
        var metrics = chart.putArray("metrics");
        var items = panel.path("items");
        // A model may separate the small cards below the ring from its three
        // keyed slices. Merge only this exact shape, before any binding checks.
        if ("mix".equals(kind) && panel.hasNonNull("extra")) {
            var extra = panel.get("extra");
            require(items instanceof ArrayNode && items.size() == 3 && extra instanceof ArrayNode && extra.size() <= 4,
                    "请将环图三项和下方补充项依次写入一个 items 数组，共三至七项。");
            items = ((ArrayNode) items).deepCopy().addAll((ArrayNode) extra);
        }
        int max = capacity(kind);
        require(items.isArray() && !items.isEmpty() && items.size() <= MAX_FIELDS,
                kind + " 的 items 需要 1 至 " + max + " 项。");
        require(!"mix".equals(kind) || items.size() >= 3, "mix 需要至少三项。plot 绑定分类表，items 从包含逐项占比的宽表取字段，二者数据集可以不同。前三项 v 取各自占比，detail 取金额，delta 取增速。缺少占比字段才使用独立 plot。");
        var values = new ArrayList<ScreenValue>();
        var used = new HashMap<String, String>();
        var primary = new HashMap<String, String>();
        var cells = new ArrayList<JsonNode>();
        for (var raw : items) {
            // Some responses pad optional mix tiles with nulls or an empty caption slot.
            boolean optional = "mix".equals(kind) && cells.size() >= 3;
            if (optional && raw.isNull()) continue;
            var cell = expandValue(raw, panel);
            if (optional && !cell.hasNonNull("v") && !cell.hasNonNull("delta") && !cell.hasNonNull("detail")
                    && cell.properties().stream().allMatch(e -> e.getValue().isNull() || e.getKey().equals("label"))) {
                text(cell, "label", 36);
                continue;
            }
            String field = text(cell, "v", 32);
            require(field != null, "items 每项用 v 提供字段别名，不能直接返回数值。");
            // A row of mixed measures may specify every aggregation locally.
            // Never fill in a missing operation from a neighbouring measure.
            require(!cell.path("aggregation").asText(agg).isBlank(),
                    "每个指标需指定 aggregation，也可在分区或整屏指定默认汇总方式。");
            cells.add(cell);
        }
        if ("card".equals(kind) && cells.size() == 2) combineCardFormat(cells, source, agg);
        if ("mix".equals(kind)) joinSliceChanges(cells, source, agg);
        var details = detailOwners(cells, source, agg, kind);
        for (var cell : cells) {
            var aggregation = cell.path("aggregation").asText(agg);
            String main = alias(source, text(cell, "v", 32));
            String delta = text(cell, "delta", 32);
            String extra = text(cell, "detail", 32);
            boolean optional = !"card".equals(kind) && (!"mix".equals(kind) || values.size() >= 3);
            if (optional && extra != null && (main.equals(alias(source, extra))
                    || details.get(new Measure(alias(source, extra), aggregation)) != cell)) extra = null;
            // Some lists repeat an already displayed total for each additional
            // fact. Keep the total once, then show the distinct secondary field
            // under its own source name and unit. Never guess at a comparison.
            boolean separate = ("ledger".equals(kind) || "matrix".equals(kind))
                    && aggregation.equals(primary.get(main)) && delta == null && extra != null;
            if (separate) {
                main = alias(source, extra);
                extra = null;
            }
            Integer digits = precision(cell.path("digits"));
            String code = text(cell, "code", 12);
            if (code == null && "card".equals(kind)) code = text(panel, "code", 12);
            String label = text(cell, "label", 36);
            // A secondary figure may reappear as a separate tile. Remove only
            // completely redundant bindings. Preserve the three ordered slices.
            if (optional && aggregation.equals(used.get(main))
                    && (delta == null || aggregation.equals(used.get(alias(source, delta))))
                    && (extra == null || aggregation.equals(used.get(alias(source, extra))))) continue;
            int index = metric(metrics, source, main, aggregation, used);
            // Only the original primary may carry a requested display unit.
            // Normal field, unit and scale validation runs on the resulting metric.
            if (!separate && cell.hasNonNull("unit")) {
                ObjectNode axis = (ObjectNode) metrics.get(index);
                axis.set("unit", cell.get("unit"));
                if (cell.hasNonNull("percentPoints")) axis.set("percentPoints", cell.get("percentPoints"));
            }
            primary.put(main, aggregation);
            Integer change = metric(metrics, source, delta, aggregation, used);
            Integer detail = metric(metrics, source, extra, aggregation, used);
            values.add(separate ? new ScreenValue(index, null, null, null, null, null)
                    : new ScreenValue(index, change, detail, label, code, digits));
        }
        require(values.size() <= max,
                kind + " 当前有 " + values.size() + " 项，items 需要 1 至 " + max + " 项。"
                        + "同一指标的总量和增速放进同一项。不同主题分开编排，调整多个分区时一起返回。");
        return List.copyOf(values);
    }

    // A legend may include [share, null, amount] and repeat [amount, change]
    // as a tile. Keep the change with that same amount in the ordered slice.
    // The normal duplicate check removes the now redundant tile. A differing
    // aggregation, custom format, competing change or unit still needs review.
    private static void joinSliceChanges(List<JsonNode> cells, String source, String agg) {
        for (int i = 3; i < cells.size(); i++) {
            var tile = cells.get(i);
            if (!tile.path("delta").isTextual() || tile.hasNonNull("detail")
                    || tile.hasNonNull("unit") || tile.hasNonNull("percentPoints") || tile.hasNonNull("digits")) continue;
            var amount = alias(source, tile.path("v").asText());
            for (int j = 0; j < 3; j++) {
                var slice = cells.get(j);
                if (!(slice instanceof ObjectNode original) || slice.hasNonNull("delta") || !slice.path("detail").isTextual()
                        || !amount.equals(alias(source, slice.get("detail").textValue()))
                        || !slice.path("aggregation").asText(agg).equals(tile.path("aggregation").asText(agg))) continue;
                cells.set(j, original.deepCopy().set("delta", tile.get("delta")));
                break;
            }
        }
    }

    // A single-value card sometimes arrives as a binding tuple followed
    // by its format object. Never combine two business bindings. Conflicts
    // still go through the usual duplicate check and proposal correction.
    private static void combineCardFormat(List<JsonNode> cells, String source, String aggregation) {
        for (int i = 0; i < 2; i++) {
            var format = cells.get(i);
            if (!format.hasNonNull("unit")
                    || format.properties().stream().anyMatch(entry -> !CARD_FORMAT.contains(entry.getKey()))) continue;
            var binding = cells.get(1 - i);
            if (!alias(source, text(format, "v", 32)).equals(alias(source, text(binding, "v", 32)))
                    || !aggregation.equals(binding.path("aggregation").asText(aggregation))) return;
            ObjectNode merged = binding.deepCopy();
            for (var entry : format.properties()) {
                String key = entry.getKey();
                if ("v".equals(key)) continue;
                if (binding.hasNonNull(key) && !binding.get(key).equals(entry.getValue())) return;
                merged.set(key, entry.getValue());
            }
            cells.clear();
            cells.add(merged);
            return;
        }
    }

    private static Integer precision(JsonNode number) {
        if (number.isMissingNode() || number.isNull()) return null;
        if (number.isTextual() && number.textValue().matches("[0-4]")) return Integer.valueOf(number.textValue());
        require(number.isIntegralNumber() && number.canConvertToInt() && number.intValue() >= 0 && number.intValue() <= 4,
                "digits 为 0 至 4 的小数位数。");
        return number.intValue();
    }

    private static final List<String> VALUE_KEYS = List.of("v", "delta", "detail", "label", "code", "digits");

    // Compact cells and explicit bindings follow exactly the same validation and authorization path.
    // Cards allow exactly one value. A tuple with null placeholders and
    // a caption is unambiguous even if its enclosing array was omitted.
    // Never reinterpret a list of bare field aliases as value + change.
    private static boolean wrapCardValues(JsonNode screen) {
        boolean wrapped = false;
        for (var row : screen.path("rows")) for (var item : row) {
            if (!(item instanceof ObjectNode card) || !"card".equals(card.path("kind").textValue())
                    || !(card.get("items") instanceof ArrayNode values) || values.size() < 3
                    || values.size() > VALUE_KEYS.size() || !values.get(0).isTextual()
                    || !values.get(1).isNull() && !values.get(2).isNull()) continue;
            card.putArray("items").add(values);
            wrapped = true;
        }
        return wrapped;
    }

    static JsonNode expandValue(JsonNode value, JsonNode panel) {
        if (value.isObject()) return value;
        var cell = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        if (value.isTextual()) return cell.put("v", value.textValue());
        require(value.isArray() && !value.isEmpty() && value.size() <= VALUE_KEYS.size(),
                "指标简写为 [主值,变化,补充,短标签,代码,小数位数]，缺项用 null。");
        // A precise metric object may occupy the first slot of a tuple.
        // An explicit field alias in a positional companion slot is still
        // subject to the usual source, unit, duplicate and role checks. Never
        // override an inner binding or interpret arbitrary captions as fields.
        if (value.get(0) instanceof ObjectNode metric) {
            var expanded = metric.deepCopy();
            for (int i = 1; i < value.size(); i++) {
                var entry = value.get(i);
                if (entry.isNull()) continue;
                var key = VALUE_KEYS.get(i);
                boolean companion = entry.isTextual() && entry.textValue().matches("(?:D[0-9]+)?F[0-9]+");
                require((i >= 3 || companion) && (!metric.hasNonNull(key) || metric.path(key).equals(entry)),
                        "指标对象与简写的字段、短标签、代码和小数位数不能冲突。变化量和补充项使用字段别名。");
                expanded.set(key, entry);
            }
            return expanded;
        }
        // A three-slot card may repeat its caption or code instead of a
        // third field. Only accept text already attested by the card itself.
        if (value.size() == 3 && "card".equals(panel.path("kind").asText()) && value.get(2).isTextual()) {
            String caption = value.get(2).textValue();
            if (caption.matches(".*\\p{L}.*") && !caption.matches("(?i)(?:D[0-9]+)?F[0-9]+")
                    && (caption.equals(panel.path("code").textValue()) || panel.path("title").asText("").contains(caption))) {
                cell.set("v", value.get(0));
                cell.set("delta", value.get(1));
                if (!caption.equals(panel.path("code").textValue())) cell.put("label", caption);
                return cell;
            }
        }
        // A label followed by a short code unambiguously identifies a missing
        // null before the label. An alias (including an unknown one) stays a
        // field and must pass the normal source and metric checks.
        boolean shortLabel = (value.size() == 4 || value.size() == 5 && value.get(4).isIntegralNumber())
                && value.get(2).isTextual() && value.get(2).textValue().matches(".*\\p{L}.*")
                && !value.get(2).textValue().matches("(?i)(?:D[0-9]+)?F[0-9]+")
                && value.get(3).asText("").matches("[A-Z][A-Z0-9_-]{0,11}");
        for (int i = 0; i < value.size(); i++) cell.set(VALUE_KEYS.get(shortLabel && i >= 2 ? i + 1 : i), value.get(i));
        return cell;
    }

    static String alias(String source, String field) {
        return field.matches("F[0-9]+") ? source + field : field;
    }

    private Integer metric(ArrayNode metrics, String source, String field, String agg, Map<String, String> used) {
        if (field == null) return null;
        String alias = alias(source, field);
        require(alias.startsWith(source + "F") && aliases.containsKey(alias),
                "分区内的 v、delta、detail 只能是同一数据集中的真实度量别名。");
        require(used.putIfAbsent(alias, agg) == null, "同一富文本分区不能重复绑定 " + alias
                + "。不同统计方式请拆成同一行的独立 card，保留各自的 aggregation、标题、单位、筛选及查询目标。"
                + "需要增加分区时返回完整方案。");
        require(metrics.size() < MAX_FIELDS, "单个富文本分区最多绑定 " + MAX_FIELDS + " 个字段。");
        int index = metrics.size();
        metrics.addObject().put("fieldId", alias).put("aggregation", agg);
        return index;
    }

    Plan finish(Plan plan, List<Dataset> datasets) {
        if (!CreationLayoutAgent.eligible(plan)) return plan;
        require(plan.queries().size() <= 5, "分区大屏可容纳一行五个查询项，更多查询请使用普通图表布局。");
        var byKey = new HashMap<String, Chart>();
        for (var chart : plan.charts()) byKey.put(chart.key(), chart);
        for (var row : rows) for (var panel : row) {
            if (panel.artTitle() != null) continue;
            var chart = byKey.get(panel.key());
            require(chart != null && ("plot".equals(panel.kind()) || "brief".equals(chart.type())),
                    "请保留每个分区的原始绑定。");
        }
        // Do not ask the model to invent another population or predicate
        // just to fill a repeated plot. Only unpinned standalone plots can
        // be omitted; a mix also carries independently bound values.
        var visible = List.copyOf(rows);
        var excluded = new HashSet<String>();
        if (compactPlots && plan.queries().isEmpty() && plan.charts().stream().noneMatch(c -> c.slot() != null)) {
            excluded.addAll(ScreenMetricAllocation.repeatedTotals(rows, byKey, datasets));
            var standalone = new HashSet<String>();
            for (var row : rows) for (var panel : row) {
                if ("plot".equals(panel.kind())) standalone.add(panel.key());
            }
            CreationValueReview.redundant(plan).forEach((key, retained) -> {
                if (standalone.contains(key) && standalone.contains(retained)) excluded.add(key);
            });
            if (!excluded.isEmpty()) {
                visible = rows.stream().map(row -> row.stream().filter(p -> !excluded.contains(p.key())).toList())
                        .filter(row -> !row.isEmpty()).toList();
                plan = plan.withCharts(plan.charts().stream().filter(c -> !excluded.contains(c.key())).toList());
            }
        }
        var report = new ScreenReport(text(spec, "badge", 3), text(spec, "kicker", 72),
                period(plan, datasets), quoted("source", 64), visible);
        String accent = text(spec, "accent", 7);
        if (accent != null && !accent.matches("#[a-fA-F0-9]{6}")) accent = null;
        String scene = feature == null ? "" : spec.path("scene").asText(feature.path("scene").asText(""));
        String pattern = Set.of("city", "landscape", "geometry", "flow").contains(scene) ? scene : "geometry";
        var display = new LinkedHashMap<>(marks);
        display.keySet().removeAll(excluded);
        if (automatic) {
            for (var chart : plan.charts()) {
                if (categoryRanking(chart, datasets)) display.putIfAbsent(chart.key(), "horizontal");
            }
        }
        // Earlier aliases describe the requested graph, before all native
        // bindings are known. Use the same compatibility check as application
        // so that an unsupported variant cannot invalidate a complete receipt.
        return CreationDesignAgent.inherit(plan, new PageDesign(1, pattern, "balanced", 75, accent, null, Map.copyOf(display),
                null, CreationDesignAgent.palette(spec), Map.of(),
                feature != null ? new PageEffects("panorama", null, null, null, null) : null, report));
    }

    // Native vertical bars skip category labels under pressure. Let automatic
    // rankings use the label column, without changing the query or its order.
    private static boolean categoryRanking(Chart chart, List<Dataset> datasets) {
        if (!"bar".equals(chart.type()) || chart.dimensions().size() != 1 || chart.metrics().size() != 1
                || !"desc".equals(chart.metrics().getFirst().sort())) return false;
        var axis = chart.dimensions().getFirst();
        return axis.dateStyle() == null && datasets.stream().filter(d -> d.id().equals(chart.datasetId()))
                .flatMap(d -> d.fields().stream())
                .anyMatch(f -> f.id().equals(axis.fieldId()) && f.deType() == 0);
    }

    static ObjectNode artwork(JsonNode spec, PageDesign design) {
        var style = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        if (design.effects() == null) return style;
        JsonNode panel = spec;
        for (var row : spec.path("rows")) for (var cell : row)
            if ("feature".equals(cell.path("kind").asText())) panel = cell;
        String scene = spec.path("scene").asText(panel.path("scene").asText(""));
        var drawing = style.putObject("drawing");
        drawing.put("scene", IllustrationSpec.SCENES.contains(scene) ? scene : design.pattern());
        var brief = text(spec, "art", 320);
        if (brief == null) brief = text(panel, "art", 320);
        if (brief == null) brief = text(panel, "title", 64);
        if (brief != null) drawing.put("description", brief);
        return style;
    }

    // A version badge may use the single common year in the bound dataset
    // titles. Never create a filter, publication date or attribution from a name.
    private String period(Plan plan, List<Dataset> datasets) {
        String value = text(spec, "period", 12);
        // An empty free-generation response may still have a verifiable
        // common edition. In an authored request an explicit null opts out.
        if (value == null && spec.has("period") && !automatic) return null;
        if (value != null && purpose.contains(value)) return value;
        if (value != null && !EDITION.matcher(value).matches()) return null;
        var bound = new HashSet<String>();
        plan.charts().forEach(chart -> bound.add(chart.datasetId()));
        if (bound.size() < 2) return null;
        for (var dataset : datasets) {
            if (!bound.remove(dataset.id())) continue;
            var years = EDITION.matcher(Objects.toString(dataset.name(), ""));
            if (!years.find()) return null;
            if (value == null) value = years.group();
            if (!value.equals(years.group()) || years.find()) return null;
        }
        return bound.isEmpty() ? value : null;
    }

    private String quoted(String key, int limit) {
        String value = text(spec, key, limit);
        return value != null && purpose.contains(value) ? value : null;
    }

    static String text(JsonNode node, String field, int max) {
        var value = node.get(field);
        if (value == null || value.isNull()) return null;
        String raw = value.asText("").strip();
        require(value.isTextual(), "screen." + field + " 只能是单个字符串。");
        require(raw.length() <= max && raw.chars().noneMatch(c -> c < 32 || "<>[]".indexOf(c) >= 0),
                "screen." + field + " 最多 " + max + " 个字符，不可包含 HTML、变量标记或控制字符。");
        return raw.isEmpty() ? null : raw;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new InvalidAnswer(reason);
    }
}
