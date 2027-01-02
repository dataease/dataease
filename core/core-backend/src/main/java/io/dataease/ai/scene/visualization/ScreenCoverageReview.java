package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenPanel;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenReport;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ScreenValue;

import java.util.*;

import static io.dataease.ai.scene.visualization.CreationBrief.percentage;

/** The read-only audit may flag omissions and unrelated comparisons, never construct a binding. */
record ScreenCoverageReview(List<List<String>> panels, Map<String, String> unassigned,
                            Map<String, Pair> pairs, Map<String, Single> standalone, boolean allowCompanion,
                            Set<String> rowRates) {
    record Single(int row, int column, int item, String dataset, String value, String label, String section) { }
    record Pair(int row, int column, int item, String value, String delta, String detail, String label, boolean slice) {
        // Resolve local slots against this exact pair. A reviewer never
        // has to transcribe a label, unit or identifier. Older replies with
        // exact names still use the same one-to-one permutation check.
        private ScreenValue arrange(ScreenValue cell, JsonNode role, List<ScreenValue> values, String kind) {
            if (!role.isArray() || role.isEmpty() || role.size() > 3) throw invalid();
            var axes = new LinkedHashMap<String, Integer>();
            axes.put(value, cell.index());
            if (delta != null) axes.put(delta, cell.change());
            if (detail != null) axes.put(detail, cell.detail());
            if (axes.size() != 1 + (delta == null ? 0 : 1) + (detail == null ? 0 : 1)) throw invalid();
            String primary = source(role.get(0));
            Integer index = axes.remove(primary);
            if (index == null) throw invalid();
            Integer change = take(axes, role.get(1));
            // Some reviewers count the single secondary column as slot 1;
            // others use the destination slot 2. Both explicitly request
            // neutral text. Never infer a signed change, a new primary or
            // a missing third field from an invalid reference.
            var last = role.path(2);
            boolean neutral = Objects.equals(index, cell.index()) && role.path(1).isNull() && axes.size() == 1
                    && last.isInt() && (last.intValue() == 1 || last.intValue() == 2);
            Integer extra = neutral ? axes.remove(axes.keySet().iterator().next()) : take(axes, role.get(2));
            if (slice && !percentage(primary) && (percentage(value) || percentage(detail))
                    || slice && axes.size() > 1) throw invalid();
            if (extra == null && !axes.isEmpty()) extra = axes.remove(axes.keySet().iterator().next());
            if (!axes.isEmpty()) {
                // Three static quantities cannot share a signed change slot. Give
                // the remaining field its own label, preserving its original axis.
                if (slice || values.size() >= ScreenReportCompiler.capacity(kind)) throw invalid();
                values.add(new ScreenValue(axes.values().iterator().next(), null, null, null, null, null));
            }
            if (index != cell.index()) return new ScreenValue(index, change, extra, null, null, null);
            if (!slice && cell.change() != null && cell.detail() == null && change == null && extra != null
                    && combinesNames(cell.label(), primary)) {
                // A headline covering two quantities would attach their joint
                // name to only the first number. Give each its own native label.
                if (("ledger".equals(kind) || "matrix".equals(kind)) && values.size() < ScreenReportCompiler.capacity(kind)) {
                    values.add(new ScreenValue(extra, null, null, null, null, null));
                    extra = null;
                }
                return new ScreenValue(index, null, extra, null, null, cell.digits());
            }
            if (Objects.equals(change, cell.change()) && Objects.equals(extra, cell.detail())) return cell;
            return new ScreenValue(index, change, extra, cell.label(), cell.code(), cell.digits());
        }

        private String source(JsonNode slot) {
            if (slot.isTextual()) return slot.textValue();
            if (!slot.isInt()) throw invalid();
            return switch (slot.intValue()) {
                case 0 -> value;
                case 1 -> delta;
                case 2 -> detail;
                default -> throw invalid();
            };
        }

        private Integer take(Map<String, Integer> axes, JsonNode name) {
            if (name == null || name.isNull()) return null;
            Integer index = axes.remove(source(name));
            if (index == null) throw invalid();
            return index;
        }

        private InvalidAnswer invalid() {
            return new InvalidAnswer("screen.rows[" + row + "][" + column + "] 的 items["
                    + item + "] 请核对主值及其本身的增量或增速。普通总量、占比和附属指标放在 detail 或分开展示。"
                    + "环图前三项以占比为主。仅修正对应分区，保留已有正确字段。");
        }
    }
    private static final int MAX_CANDIDATES = 96;
    private static final int MAX_CHARS = 6000;

    // Verify content, independently of the number of charts and of a successful
    // visual review. Only metric bindings count. A field used by a filter, a
    // dimension, an illustration or a repeated card cannot fill another slot.
    static void requireComplete(Plan plan, JsonNode screen, String request, List<Dataset> catalog,
                                Map<String, String> aliases) {
        var required = screen.path("allMeasures");
        if (!required.isObject() || required.isEmpty() || plan.design() == null || plan.design().report() == null) return;
        var omissions = new ArrayList<String>();
        for (var source : catalog) {
            var alias = aliases.entrySet().stream().filter(e -> e.getKey().matches("D[0-9]+")
                    && source.id().equals(e.getValue())).map(Map.Entry::getKey).findFirst().orElse(null);
            if (alias == null || !CreationBrief.measureScope(required.path(alias), request)) continue;
            var bound = new HashSet<String>();
            for (var chart : plan.charts()) {
                if (source.id().equals(chart.datasetId())) chart.metrics().forEach(m -> bound.add(m.fieldId()));
            }
            var missing = new HashSet<String>();
            for (var field : source.fields()) {
                if (CreationBrief.measure(field) && !bound.contains(field.id())) missing.add(field.id());
            }
            aliases.forEach((key, id) -> {
                if (key.startsWith(alias + "F") && missing.contains(id)) omissions.add(key);
            });
        }
        if (omissions.isEmpty()) return;
        omissions.sort(Comparator.naturalOrder());
        throw new InvalidAnswer("原文要求完整展示度量，实际绑定还缺 " + omissions.size() + " 项："
                + String.join("、", omissions.stream().limit(48).toList())
                + "。请逐项查目录，保留现有指标和口径。用 replacePanels 补全对应分区。检查 ledger 底部小卡、"
                + "mix 下方补充和 matrix。总量和它的变化合为一项，静态量使用 detail 或另列，不能编造增速。"
                + "容量不足可返回完整页面重排。所有已要求的字段都应实际绑定。");
    }

    // A designer can place a second metric's rate in the first metric's
    // supplementary slot, leaving its own total alone in the same panel.
    // Reunite only disjoint, observed single-row pairs from the analyst. The
    // independent reviewer below still has to verify both pairs by field name.
    static Plan alignChanges(Plan plan, List<CreationBrief.MetricGroup> groups, Map<String, String> aliases) {
        if (groups.isEmpty() || plan.design() == null || plan.design().report() == null || !plan.queries().isEmpty())
            return plan;
        var primary = new HashMap<String, String>();
        for (var group : groups) {
            if (group.change() != null && aliases.containsKey(group.change()) && aliases.containsKey(group.value()))
                primary.put(aliases.get(group.change()), aliases.get(group.value()));
        }
        if (primary.isEmpty()) return plan;
        var charts = new HashMap<String, Chart>();
        // A verified snapshot also carries a period filter. Its fields
        // share the very same native query, and no axis crosses a panel.
        for (var chart : plan.charts()) if ("brief".equals(chart.type())) charts.put(chart.key(), chart);
        var rows = new ArrayList<>(plan.design().report().rows());
        boolean changed = false;
        for (int r = 0; r < rows.size(); r++) {
            var row = new ArrayList<>(rows.get(r));
            for (int c = 0; c < row.size(); c++) {
                var panel = row.get(c);
                var chart = charts.get(panel.key());
                if (chart == null || !Set.of("feature", "ledger", "matrix").contains(panel.kind())) continue;
                var revised = alignPanel(panel, chart, primary);
                if (panel != revised) {
                    row.set(c, revised);
                    changed = true;
                }
            }
            rows.set(r, List.copyOf(row));
        }
        return changed ? withRows(plan, rows) : plan;
    }

    private static ScreenPanel alignPanel(ScreenPanel panel, Chart chart, Map<String, String> primary) {
        var values = new ArrayList<>(panel.values());
        var fields = chart.metrics();
        var singles = new HashMap<String, Integer>();
        for (int i = 0; i < values.size(); i++) {
            var cell = values.get(i);
            if (cell.change() == null && cell.detail() == null)
                singles.merge(fields.get(cell.index()).fieldId(), i, (a, b) -> -1);
        }
        for (int i = 0; i < values.size(); i++) {
            var cell = values.get(i);
            if (cell.change() == null || cell.detail() == null) continue;
            var change = fields.get(cell.change());
            var detail = fields.get(cell.detail());
            String first = primary.get(change.fieldId());
            String second = primary.get(detail.fieldId());
            // A designer can attach a change to the wrong primary and put its
            // actual subject in the detail slot. Preserve all three original
            // axes and let the independent reviewer verify the revised pairing.
            boolean paired = detail.fieldId().equals(first);
            if (paired || change.fieldId().equals(second)) {
                int subject = paired ? cell.detail() : cell.change();
                int rate = paired ? cell.change() : cell.detail();
                if (values.size() < ScreenReportCompiler.capacity(panel.kind())) {
                    values.set(i, new ScreenValue(cell.index(), null, null, cell.label(), cell.code(), cell.digits()));
                    values.add(new ScreenValue(subject, rate, null, null, null, null));
                } else {
                    values.set(i, new ScreenValue(subject, rate, cell.index(), null, null, null));
                }
                continue;
            }
            if (!fields.get(cell.index()).fieldId().equals(first)) continue;
            Integer target = singles.remove(second);
            if (target == null || target < 0) continue;
            var total = values.get(target);
            values.set(i, new ScreenValue(cell.index(), cell.change(), null, cell.label(), cell.code(), cell.digits()));
            values.set(target, new ScreenValue(total.index(), cell.detail(), null, total.label(), total.code(), total.digits()));
        }
        return values.equals(panel.values()) ? panel : withValues(panel, values);
    }

    static ScreenCoverageReview prepare(Plan plan, List<Dataset> catalog, Map<String, String> aliases, boolean firstProposal) {
        if (plan.design() == null || plan.design().report() == null) return null;
        var arranged = plan.design().report().rows().stream()
                .map(row -> row.stream().map(ScreenPanel::kind).toList()).toList();
        var used = new HashMap<String, Set<String>>();
        var byKey = new HashMap<String, Chart>();
        for (var chart : plan.charts()) {
            byKey.put(chart.key(), chart);
            var assigned = used.computeIfAbsent(chart.datasetId(), ignored -> new HashSet<>());
            chart.metrics().forEach(metric -> assigned.add(metric.fieldId()));
            chart.dimensions().forEach(dimension -> assigned.add(dimension.fieldId()));
        }
        var sources = new HashMap<String, String>();
        var identifiers = new HashMap<String, String>();
        aliases.forEach((name, id) -> {
            if (name.matches("D[0-9]+")) sources.put(id, name);
            else if (name.matches("D[0-9]+F[0-9]+")) identifiers.put(name.substring(0, name.indexOf('F')) + ":" + id, name);
        });
        var names = new HashMap<String, Map<String, String>>();
        var unused = new LinkedHashMap<String, String>();
        var rates = new LinkedHashSet<String>();
        int remaining = MAX_CHARS;
        for (var dataset : catalog) {
            var assigned = used.get(dataset.id());
            if (assigned == null || !sources.containsKey(dataset.id())) continue;
            var fields = new HashMap<String, String>();
            names.put(dataset.id(), fields);
            for (var field : dataset.fields()) {
                if (field.name() == null || field.name().length() > 128) continue;
                if (assigned.contains(field.id())) {
                    fields.put(field.id(), field.name());
                    continue;
                }
                if (remaining <= 0 || unused.size() >= MAX_CANDIDATES || !CreationBrief.measure(field)) continue;
                var alias = identifiers.get(sources.get(dataset.id()) + ":" + field.id());
                if (alias == null) continue;
                remaining -= alias.length() + field.name().length();
                if (remaining >= 0) {
                    unused.put(alias, field.name());
                    if (!field.agg() && field.percentPoints() != null) rates.add(alias);
                }
            }
        }
        var standalone = new LinkedHashMap<String, Single>();
        // Local repairs may change one cell while leaving a rate in another.
        // Rebuild the directory on every pass. Only the first pass may request
        // a new companion field, but every pass can reunite existing fields.
        var pairs = comparisons(plan.design().report().rows(), byKey, names, sources, standalone);
        return unused.isEmpty() && pairs.isEmpty() ? null
                : new ScreenCoverageReview(arranged, unused, pairs, standalone, firstProposal, Set.copyOf(rates));
    }

    // A chart audit sees a flat axis list. Preserve the actual value / delta relationship
    // so an unrelated rate cannot pass solely because both fields exist on the same axis.
    private static Map<String, Pair> comparisons(List<List<ScreenPanel>> rows, Map<String, Chart> charts,
                                                  Map<String, Map<String, String>> names, Map<String, String> sources,
                                                  Map<String, Single> standalone) {
        var result = new LinkedHashMap<String, Pair>();
        int remaining = MAX_CHARS;
        for (int row = 0; row < rows.size(); row++) {
            var panels = rows.get(row);
            for (int col = 0; col < panels.size(); col++) {
                var panel = panels.get(col);
                var chart = charts.get(panel.key());
                if (chart == null || !"brief".equals(chart.type())) continue;
                var fields = names.get(chart.datasetId());
                if (fields == null) continue;
                for (int i = 0; i < panel.values().size(); i++) {
                    var item = panel.values().get(i);
                    var primary = fields.get(chart.metrics().get(item.index()).fieldId());
                    if (primary == null) continue;
                    if (item.change() == null && item.detail() == null) {
                        if (standalone.size() < 24)
                            standalone.put("s" + (standalone.size() + 1),
                                    new Single(row, col, i, sources.get(chart.datasetId()), primary, item.label(), chart.title()));
                        continue;
                    }
                    var delta = item.change() == null ? null : fields.get(chart.metrics().get(item.change()).fieldId());
                    var detail = item.detail() == null ? null : fields.get(chart.metrics().get(item.detail()).fieldId());
                    if (item.change() != null && delta == null || item.detail() != null && detail == null)
                        continue;
                    remaining -= primary.length() + Objects.toString(delta, "").length()
                            + Objects.toString(detail, "").length() + Objects.toString(item.label(), "").length();
                    if (remaining < 0 || result.size() >= MAX_CANDIDATES) return result;
                    result.put("p" + (result.size() + 1), new Pair(row, col, i, primary, delta, detail, item.label(),
                            "mix".equals(panel.kind()) && i < 3));
                }
            }
        }
        return result;
    }

    // A supplemental measure and its rate may be split across two cells
    // of the same panel. The reviewer must identify both by their exact source
    // names. Keep both cells, reuse each axis once and never move a plot slice.
    private ScreenValue linkRate(Pair pair, JsonNode link, List<ScreenValue> values, ScreenValue cell,
                                 Set<Single> linked) {
        if (link == null || !link.isObject() || pair.slice() || pair.delta() != null || pair.detail() == null
                || cell.detail() == null || cell.change() != null) return cell;
        var single = standalone.get(link.path("single").asText(""));
        if (single == null || single.row() != pair.row() || single.column() != pair.column()
                || !single.value().equals(link.path("rate").textValue()) || !percentage(single.value())) return cell;
        var separate = values.get(single.item());
        if (separate.change() != null || separate.detail() != null) return cell;
        var primary = link.path("value").textValue();
        if (percentage(primary) || !pair.detail().equals(primary) && !pair.value().equals(primary)
                || !linked.add(single)) return cell;
        if (pair.detail().equals(primary)) {
            values.set(single.item(), new ScreenValue(cell.detail(), separate.index(), null, null, null, null));
            return new ScreenValue(cell.index(), null, null, cell.label(), cell.code(), cell.digits());
        }
        values.set(single.item(), new ScreenValue(cell.detail(), null, null, null, null, null));
        return new ScreenValue(cell.index(), separate.index(), null, cell.label(), cell.code(), cell.digits());
    }

    // Reorder presentation of the same verified axes. A verdict can never
    // supply a new field, change an aggregation or move data across panels.
    Plan applyRoles(Plan plan, ObjectNode answer) {
        var roles = answer.remove("roles");
        var links = answer.remove("links");
        if (pairs.isEmpty() || answer.has("question")) return plan;
        if (roles == null || !roles.isObject() || roles.size() != pairs.size())
            throw new InvalidAnswer("需要复核所有指标的变化量。请将静态比重和附属数值放到 detail，增速和增量放入 delta。");
        var design = plan.design();
        var report = design.report();
        var rows = new ArrayList<>(report.rows());
        boolean adjusted = false;
        var linked = new HashSet<Single>();
        for (var entry : pairs.entrySet()) {
            Pair pair = entry.getValue();
            var row = new ArrayList<>(rows.get(pair.row()));
            var panel = row.get(pair.column());
            var values = new ArrayList<>(panel.values());
            var cell = values.get(pair.item());
            var revised = pair.arrange(cell, roles.path(entry.getKey()), values, panel.kind());
            if (links != null && revised == cell && !"mix".equals(panel.kind()))
                revised = linkRate(pair, links.get(entry.getKey()), values, cell, linked);
            if (revised == cell) continue;
            values.set(pair.item(), revised);
            row.set(pair.column(), withValues(panel, values));
            rows.set(pair.row(), List.copyOf(row));
            adjusted = true;
        }
        return adjusted ? withRows(plan, rows) : plan;
    }

    static ScreenPanel withValues(ScreenPanel panel, List<ScreenValue> values) {
        return new ScreenPanel(panel.kind(), panel.key(), panel.plot(), panel.tag(), panel.note(),
                panel.weight(), List.copyOf(values), panel.rank(), panel.artTitle(), panel.linkedLegend());
    }

    static Plan withRows(Plan plan, List<List<ScreenPanel>> rows) {
        var design = plan.design();
        var report = design.report();
        var revised = new ScreenReport(report.badge(), report.kicker(), report.period(), report.source(), List.copyOf(rows));
        return plan.withDesign(new PageDesign(design.version(), design.pattern(), design.composition(), design.intensity(),
                design.accent(), design.caption(), design.marks(), design.asset(), design.palettePattern(),
                design.cardImages(), design.effects(), revised));
    }

    // Require a verbatim pair or a verbatim author request with an unused, in-scope measure.
    // Do not interpolate the model's free text into the correction.
    void check(ObjectNode answer, String request) {
        var mismatch = answer.remove("mismatch");
        if (mismatch != null && mismatch.isObject()) {
            var pair = pairs.get(mismatch.path("id").asText(""));
            if (pair != null && pair.value().equals(mismatch.path("value").textValue())
                    && mismatch.path("delta").isTextual()
                    && (mismatch.get("delta").textValue().equals(pair.delta())
                    || mismatch.get("delta").textValue().equals(pair.detail()))) {
                throw new InvalidAnswer("screen.rows[" + pair.row() + "][" + pair.column() + "] 的 items["
                        + pair.item() + "] 变化量与主值不匹配。请核对这一分区所有 v 和 delta 的业务对象。"
                        + "占比、里程等补充量放入 detail 或独立成项。只用 replacePanels 修正涉及的分区。");
            }
        }
        // A ratio without its corresponding amount can be misleading even when
        // the author did not name individual fields. Allow a single local replan
        // on the first proposal, never a binding change from this review.
        var misplaced = answer.remove("misplaced");
        if (allowCompanion && misplaced != null && misplaced.isObject()) {
            var from = standalone.get(misplaced.path("ref").asText(""));
            var peer = standalone.get(misplaced.path("beside").asText(""));
            if (from != null && peer != null && from.dataset() != null && from.dataset().equals(peer.dataset())
                    && from.value().equals(misplaced.path("value").textValue())
                    && !Objects.equals(from.section(), peer.section())
                    && (from.row() != peer.row() || from.column() != peer.column())) {
                throw new InvalidAnswer("screen.rows[" + from.row() + "][" + from.column() + "] 的 items["
                        + from.item() + "] 和本分区主题不符。对照 screen.rows[" + peer.row() + "][" + peer.column()
                        + "] 的 items[" + peer.item() + "]，在原需求下核对这两个分区的归属、标题和容量。"
                        + "用 replacePanels 原样保留同源、筛选、主值及变化量关系，成组调位，不增加或丢失指标。");
            }
        }
        var companion = answer.remove("companion");
        if (allowCompanion && companion != null && companion.isObject()) {
            var cell = standalone.get(companion.path("ref").asText(""));
            String field = companion.path("field").asText("");
            if (cell != null && field.startsWith(cell.dataset() + "F") && unassigned.containsKey(field)) {
                throw new InvalidAnswer("screen.rows[" + cell.row() + "][" + cell.column() + "] 的 items["
                        + cell.item() + "] 孤立展示了比重或变化。按原需求核对同一数据集的 " + field
                        + " 是否是其对应的主值，优先将主值和比重或变化放在同一项。用 replacePanels 保留该分区其他原有绑定。");
            }
        }
        JsonNode missing = answer.remove("missing");
        if (missing == null || !missing.isObject() || !VisualizationIntentRouter.quoted(missing.get("quote"), request))
            return;
        var row = missing.path("row");
        var col = missing.path("column");
        if (!valid(row, panels.size()) || !valid(col, panels.get(row.intValue()).size())) return;
        var fields = missing.path("fields");
        // This is a page-wide list of omissions, not the field list for one text panel.
        if (!fields.isArray() || fields.isEmpty() || fields.size() > MAX_CANDIDATES) return;
        var candidates = new LinkedHashSet<String>();
        for (var item : fields) {
            if (!item.isTextual() || !unassigned.containsKey(item.textValue())) return;
            candidates.add(item.textValue());
        }
        // A reviewer sometimes approves all bindings and also cites the entire
        // generic request for an extra field. Do not discard valid associations
        // for a suggestion that has no specific excerpt or named measure.
        if (answer.path("reviews").isArray() && !CreationBrief.measureScope(missing.get("quote"), request)
                && candidates.stream().map(unassigned::get).noneMatch(field -> namesMeasure(request, field))) return;
        // A row-level rate can be deliberately absent because the requested
        // ratio of sums cannot be represented by a source field. The same
        // calculation handoff must work whether coverage or aggregation ran first.
        if (!Collections.disjoint(candidates, rowRates))
            throw new InvalidAnswer("作者要求的指标还未完整呈现，核对 " + String.join("、", candidates)
                    + " 的粒度。逐行比率不能代替汇总比率。能直接绑定的按实际粒度补齐。" + VisualizationRepair.MISSING_FORMULA,
                    InvalidAnswer.Alternative.CALCULATED_FIELD);
        if (candidates.size() > ScreenReportCompiler.MAX_FIELDS)
            throw new InvalidAnswer("作者明确要求的内容还缺 " + candidates.size() + " 个字段，超过单个分区容量。请按主题分区返回完整页面，"
                    + "保留原图表、字段和筛选，逐一核对并补齐 " + String.join("、", candidates)
                    + "。不要把这些字段塞入同一分区，也不要只返回一个 replacePanels。");
        throw new InvalidAnswer("作者明确要求的内容在 screen.rows[" + row.intValue() + "][" + col.intValue()
                + "] 未完整呈现。请按原话和目录核对被遗漏的字段 " + String.join("、", candidates)
                + "。已有构成环图旁还要展示各类占比、变化和补充指标时用 mix，保留 plot，"
                + "items 所在数据集可以不同于环图。只用 replacePanels 修正相关分区，保留已有正确项。");
    }

    private static boolean combinesNames(String label, String field) {
        if (label == null || label.equals(field)) return false;
        String name = measureName(field);
        return !name.isEmpty() && label.startsWith(name) && label.length() > name.length();
    }

    private static boolean namesMeasure(String request, String field) {
        String name = measureName(field);
        return !name.isEmpty() && request.contains(name);
    }

    private static String measureName(String field) {
        int end = field.replace('（', '(').lastIndexOf('(');
        return (end > 0 && (field.endsWith("）") || field.endsWith(")")) ? field.substring(0, end) : field).strip();
    }

    private static boolean valid(JsonNode index, int length) {
        return index.isIntegralNumber() && index.canConvertToInt() && index.intValue() >= 0 && index.intValue() < length;
    }
}
