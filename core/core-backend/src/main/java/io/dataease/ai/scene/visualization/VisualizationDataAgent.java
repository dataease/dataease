package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.items;

/** A read-only audit of the actual, permission-checked bindings. No model IDs are accepted on handback. */
final class VisualizationDataAgent {
    private static final String PREPARATION = AiPromptResources.read("visualization-data-preparation.md");
    static final String REVIEW = AiPromptResources.read("visualization-source-review.md");

    private VisualizationDataAgent() { }

    /** Order the authorized projection only. Audit snapshots and their revisions
     * retain catalog order, while the model sees the same ordinals as the picker. */
    static List<Dataset> modelOrder(List<Dataset> available, List<String> selected) {
        if (selected.isEmpty() || available.size() < 2) return available;
        var positions = new HashMap<String, Integer>();
        for (int i = 0; i < selected.size(); i++) positions.putIfAbsent(selected.get(i), i);
        return available.stream().sorted(Comparator.comparingInt(ds ->
                positions.getOrDefault(ds.id(), selected.size()))).toList();
    }

    static String instruction(Open request) {
        if (!Set.of("create", "add").contains(request.action()) || request.filterChoice() != null
                || request.chartChoice() != null || request.nativeEdit() != null) return "";
        String specialist = request.route() == null ? null : request.route().specialist();
        String focus = "derive".equals(specialist) ? "本轮先核实能否直接绑定已有指标，再决定是否需要准备。"
                : "data".equals(specialist) ? "本轮重点逐图匹配并区分数据来源、时间及指标口径。" : "";
        return "\n" + PREPARATION + focus;
    }

    static Plan preparation(ObjectNode response, String name, Open request, Map<String,String> aliases, List<Dataset> datasets) {
        var task = response.get("dataPreparation");
        if (instruction(request).isEmpty() || response.size() != 1 || !task.isObject())
            throw new InvalidAnswer("Return only one standalone dataPreparation task.");
        String kind = task.path("kind").asText("");
        String purpose = text(task.path("purpose"), 1000);
        String dataset = null;
        if ("calculation".equals(kind) && task.size() == 3) {
            String alias = text(task.path("datasetId"), 32);
            String id = aliases.get(alias);
            if (id == null || !alias.matches("D[1-9][0-9]*")
                    || datasets.stream().noneMatch(ds -> id.equals(ds.id()) && !ds.fields().isEmpty()))
                throw new InvalidAnswer("Use an authorized dataset alias for calculation.");
            dataset = id;
        } else if (!"sql".equals(kind) || task.size() != 2) {
            throw new InvalidAnswer("Use kind calculation with datasetId or sql without datasetId.");
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(purpose), List.of(), null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                new DataPreparation(kind, dataset, purpose));
    }

    // A preparation proposal ends this turn and sends the user to a different editor.
    // Give a verified source one chance to use native bindings first, without interpreting
    // the user's language here. Genuine missing calculations and joins remain available.
    static void reviewPreparation(DataPreparation task, CreationFindings findings) {
        if (task == null) return;
        for (var obs : findings.observations()) {
            if (task.datasetId() != null && !task.datasetId().equals(obs.plan.dataset().id())) continue;
            if (obs.rows == null || obs.rows == 0 || obs.values.isEmpty()
                    || !Collections.disjoint(obs.limitations, Set.of("unavailable", "changed"))) continue;
            throw new InvalidAnswer("已从授权来源取得指标，请复核是否必须中断制图。原生图表可按单位换算金额、显示百分数、"
                    + "分组聚合与去重计数。保留已有字段和聚合，用度量的 unit 填目标展示单位；无需为这些操作新建字段。"
                    + "年度选择由 annualScope 与查询组件完成。可直接绑定时返回完整页面。确实缺少派生口径或需要联表时，"
                    + "才保留独立 dataPreparation，并在 purpose 说明缺少什么。");
        }
    }

    static List<Map<String,Object>> bindings(Open request, Plan plan, List<Dataset> datasets, CreationFindings findings) {
        if (instruction(request).isEmpty() || plan == null || !plan.questions().isEmpty() || plan.contextReads() != null)
            return List.of();
        var sources = new HashMap<String,Dataset>();
        for (var dataset : datasets) sources.put(dataset.id(), dataset);
        var result = new ArrayList<Map<String,Object>>();
        var used = new HashSet<String>();
        var selection = items(request.datasetIds(), 128).stream().distinct().toList();
        // Claims about a population or a grouping can be wrong even with one source.
        boolean checkTitles = CreationBrief.initial(request) && "create".equals(request.action());
        for (var chart : items(plan.charts(), 64)) {
            if (chart.questions() != null && !chart.questions().isEmpty()) return List.of();
            var binding = new LinkedHashMap<String,Object>();
            int index = 0;
            for (var dimension : chart.dimensions())
                binding.put("dimension" + ++index, Map.of("fieldId", dimension.fieldId(), "dateStyle", Objects.toString(dimension.dateStyle(), "")));
            index = 0;
            for (var metric : chart.metrics())
                binding.put("metric" + ++index, Map.of("fieldId", metric.fieldId(), "aggregation", Objects.toString(metric.aggregation(), ""),
                        "unit", Objects.toString(metric.unit(), "")));
            if (findings != null && findings.singleRowPerGroup(plan, chart)) binding.put("singleRowPerGroup", true);
            boolean checkTitle = checkTitles && reviewableTitle(chart)
                    && !Objects.toString(request.purpose(), "").contains(chart.title());
            // A query control is optional. Only the chart's own fixed conditions narrow its initial scope.
            // Supply the authorized field descriptions, without copying filter values into the review.
            if (checkTitle) {
                binding.put("fixedFilterFields", items(chart.filters(), 32).stream().map(Filter::fieldId).distinct().toList());
                if (chart.metrics().stream().anyMatch(m -> "-1".equals(m.fieldId()))) binding.put("recordCount", true);
                var source = sources.get(chart.datasetId());
                if (findings != null && source != null) {
                    var repeated = findings.repeatedIdentifiers(plan, chart).stream()
                            .filter(id -> source.fields().stream().anyMatch(field -> field.id().equals(id))).toList();
                    if (!repeated.isEmpty()) binding.put("repeatedIdentifiers", repeated);
                }
            }
            add(result, used, selection, sources.get(chart.datasetId()), chart.title(), binding);
            if ("create".equals(request.action()) && findings != null && findings.rateCheck(plan, chart) != null)
                result.getLast().put("checkRateTotal", true);
            if (checkTitle) result.getLast().put("checkTitle", true);
            if (checkTitles && !chart.metrics().isEmpty()) result.getLast().put("displayRole",
                    chart.dimensions().isEmpty() ? "summary" : "grouped");
            if (checkTitles && !items(chart.filters(), 32).isEmpty()) {
                var purpose = Objects.toString(request.purpose(), "");
                var source = sources.get(chart.datasetId());
                result.getLast().put("fixedScope", chart.filters().stream().map(f ->
                        Map.of("field", source.fields().stream().filter(field -> field.id().equals(f.fieldId()))
                                        .findFirst().orElseThrow().name(), "operator", f.operator(),
                                "values", f.values().stream().filter(value -> "period".equals(f.operator())
                                        || purpose.contains(value)).toList())).toList());
            }
        }
        for (var change : items(plan.changes(), 384)) {
            if (!NativeComponentAdditions.OP.equals(change.op()) || change.values() == null
                    || !(change.values().get(NativeComponentAdditions.BINDINGS) instanceof Map<?,?> binding)) continue;
            var selected = new LinkedHashMap<String,Object>();
            for (var key : List.of("axes","dimensions","metrics"))
                if (binding.containsKey(key)) selected.put(key, binding.get(key));
            add(result, used, selection, sources.get(binding.get("datasetId")), change.values().get("/name"), selected);
        }
        if (used.size() < 2 && (request.route() == null || !"data".equals(request.route().specialist()))
                && (plan.design() == null || plan.design().report() == null)
                && result.stream().noneMatch(item -> item.containsKey("checkTitle") || item.containsKey("checkRateTotal")
                        || item.containsKey("fixedScope")))
            return List.of();
        return result;
    }

    private static void add(List<Map<String,Object>> result, Set<String> used, List<String> selection,
                            Dataset ds, Object name, Map<?,?> binding) {
        if (ds == null) throw new InvalidAnswer("Unknown dataset.");
        used.add(ds.id());
        var fields = new HashMap<String,Field>();
        for (var field : ds.fields()) fields.put(field.id(), field);
        var row = new LinkedHashMap<String, Object>();
        row.put("ref", "b" + (result.size() + 1));
        row.put("title", Objects.toString(name, ""));
        row.put("dataset", ds.name());
        int index = selection.indexOf(ds.id());
        if (selection.size() > 1 && index >= 0) row.put("selectionIndex", index + 1);
        row.put("fields", describe(fields, binding));
        result.add(row);
    }

    private static Object describe(Map<String,Field> fields, Object value) {
        if (value instanceof Map<?,?> map) {
            var clean = new LinkedHashMap<String,Object>();
            map.forEach((key,item) -> clean.put(key.toString(), describe(fields, item)));
            return clean;
        }
        if (value instanceof List<?> list) return list.stream().map(item -> describe(fields, item)).toList();
        if (value instanceof String id && fields.containsKey(id)) {
            var field = fields.get(id);
            return Map.of("name",field.name(), "confirmedMeaning",Objects.toString(field.semantic(), ""), "aggregated",field.agg());
        }
        return value;
    }

    private static boolean reviewableTitle(Chart chart) {
        // A single measure can be mislabelled even if its aggregation is valid.
        // The reviewer must see the actual field for sums, snapshots and pre-aggregated measures too.
        if (Set.of("indicator", "gauge", "liquid").contains(chart.type())) return chart.metrics().size() == 1;
        return !chart.dimensions().isEmpty() && !chart.metrics().isEmpty();
    }

    // A title correction is optional and restricted to the reviewed binding.
    // It cannot replace an axis, a query or a component identity.
    static Plan checkedTitles(Plan plan, ObjectNode response, List<Map<String, Object>> bindings, String request) {
        var titles = new HashMap<String, String>();
        for (var item : response.path("reviews")) {
            if (!(item instanceof ObjectNode review)) continue;
            var title = CreationBrief.line(review.remove("correctedTitle"), 60);
            if (title != null && !title.contains("<") && !title.contains(">"))
                titles.put(review.path("ref").asText(""), title);
        }
        if (titles.isEmpty()) return plan;
        var charts = new ArrayList<>(plan.charts());
        for (int i = 0; i < charts.size() && i < bindings.size(); i++) {
            var binding = bindings.get(i);
            String title = titles.get(binding.get("ref"));
            var c = charts.get(i);
            if (title == null || !Boolean.TRUE.equals(binding.get("checkTitle")) || !reviewableTitle(c)
                    || Objects.toString(request, "").contains(c.title())) continue;
            charts.set(i, new Chart(c.key(), title, c.type(), c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), c.basis(), c.questions(), c.slot(), c.limit()));
        }
        return plan.withCharts(List.copyOf(charts));
    }

    /** One fixed binding set per data review, including its single response-format retry. */
    static final class ReviewDirectory {
        private final Set<String> references = new HashSet<>();
        private JsonNode priorLinks;

        ReviewDirectory(List<Map<String, Object>> bindings) {
            for (var binding : bindings) references.add((String) binding.get("ref"));
        }

        Plan resolve(Plan plan, ScreenCoverageReview coverage, ObjectNode verdict) {
            // A corrected reference list may omit earlier links. Revalidate them
            // against this exact directory, never against a new content proposal.
            if (priorLinks != null && !verdict.has("links")) verdict.set("links", priorLinks);
            JsonNode links = verdict.get("links");
            var grouped = coverage == null ? plan : coverage.applyRoles(plan, verdict);
            if (verdict.has("question")) return grouped;
            var reviews = verdict.path("reviews");
            var pending = new HashSet<>(references);
            boolean complete = reviews.isArray() && reviews.size() == references.size();
            if (complete) {
                for (var item : reviews) {
                    if (!pending.remove(item.path("ref").textValue())) {
                        complete = false;
                        break;
                    }
                }
            }
            if (!complete || !pending.isEmpty()) {
                if (grouped != plan && links != null && links.isObject()) priorLinks = links;
                throw new InvalidAnswer("请按本次图表目录逐一复核，每个绑定编号只返回一条依据。");
            }
            return grouped;
        }
    }

    // Missing analyst citations are recoverable without a second query. Only
    // the reviewer sees both the exact request and the complete native binding.
    // Store no quotes. Issue receipts only after the whole verdict is valid.
    static Plan verifyRatesAndMerge(Plan plan, ObjectNode response, List<Map<String, Object>> bindings,
                                    String request, CreationFindings findings) {
        if (findings == null || bindings.stream().noneMatch(item -> item.containsKey("checkRateTotal")))
            return merge(plan, response, bindings.size());
        var quotes = new HashMap<String, JsonNode>();
        for (var item : response.path("reviews")) {
            if (item instanceof ObjectNode review)
                quotes.put(review.path("ref").asText(""), review.remove("aggregationQuote"));
        }
        var verified = new LinkedHashMap<CreationObservations, Set<Metric>>();
        for (int i = 0; i < bindings.size(); i++) {
            var item = bindings.get(i);
            if (!item.containsKey("checkRateTotal")) continue;
            var chart = plan.charts().get(i);
            var source = findings.rateCheck(plan, chart);
            var metric = chart.metrics().getFirst();
            var quote = quotes.get(item.get("ref"));
            if (source == null || !CreationAnalysisPlan.rateQuote(source.plan.field(metric.fieldId()), quote, request))
                throw new InvalidAnswer(chart.key() + CreationFindings.RATE_TOTAL_ISSUE);
            verified.computeIfAbsent(source, ignored -> new HashSet<>()).add(metric);
        }
        var result = merge(plan, response, bindings.size());
        verified.forEach((source, metrics) -> source.reviewedRateTotals.addAll(metrics));
        return result;
    }

    static Plan merge(Plan plan, ObjectNode response, int count) {
        if (response.size() != 1) throw new InvalidAnswer("Return reviews or a question.");
        if (response.has("question"))
            return new Plan(plan.name(), "keep", "keep", List.of(), List.of(), List.of(text(response.path("question"), 500)), List.of(), null);
        var reviews = response.path("reviews");
        if (!reviews.isArray() || reviews.size() != count) throw new InvalidAnswer("Review every binding.");
        var evidence = new HashMap<String,String>();
        for (var item : reviews) {
            if (!item.isObject() || item.size() != 2) throw new InvalidAnswer("Return ref and basis only.");
            evidence.put(text(item.path("ref"), 16), text(item.path("basis"), 400));
        }
        var charts = new ArrayList<Chart>();
        var advice = new ArrayList<>(plan.advice());
        for (int i = 0; i < count; i++) {
            var basis = evidence.get("b" + (i + 1));
            if (basis == null) throw new InvalidAnswer("Missing binding reference.");
            if (i >= plan.charts().size()) {
                advice.add(basis);
                continue;
            }
            var c = plan.charts().get(i);
            charts.add(new Chart(c.key(), c.title(), c.type(), c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), basis, c.questions(), c.slot(), c.limit()));
        }
        return new Plan(plan.name(), plan.layout(), plan.theme(), List.copyOf(charts), plan.queries(), plan.questions(),
                List.copyOf(advice), plan.fontSize(), plan.placements(), plan.changes(), plan.contextReads(), plan.filterChoices(),
                plan.deletionMovableIds(), plan.route(), plan.readingSuggestions(), plan.checkFocus(), plan.layoutSuggestions(),
                plan.verifiedGridCandidateIds(), plan.verifiedLayoutComponentIds(), plan.stylePeerGroups(), plan.dataPreparation(),
                plan.visualRepairs(), plan.imageFindings(), plan.design(), plan.illustration());
    }

    private static String text(JsonNode value, int limit) {
        if (!value.isTextual() || value.asText().isBlank() || value.asText().length() > limit)
            throw new InvalidAnswer("Expected a non-empty short text.");
        return value.asText().strip();
    }
}
