package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiPromptResources;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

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
            var source = datasets.stream().filter(ds -> ds.id().equals(id) && !ds.fields().isEmpty()).findFirst();
            if (!alias.matches("D[1-9][0-9]*") || source.isEmpty())
                throw new InvalidAnswer("Use an authorized dataset alias for calculation.");
            purpose = readableCalculation(purpose, source.get(), alias, aliases);
            dataset = id;
        } else if (!"sql".equals(kind) || task.size() != 2) {
            throw new InvalidAnswer("Use kind calculation with datasetId or sql without datasetId.");
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(purpose), List.of(), null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                new DataPreparation(kind, dataset, purpose));
    }

    // A field may be echoed as "display name (request-local alias)". The
    // calculation editor cannot resolve a previous conversation's aliases.
    // Remove only an exact annotation of the same authorized field.
    static String readableCalculation(String purpose, Dataset source, String dataset, Map<String, String> aliases) {
        if (!purpose.contains(dataset + "F")) return purpose;
        var names = new HashMap<String, String>();
        for (var field : source.fields())
            if (field.name() != null && !field.name().isBlank()) names.put(field.id(), field.name());
        for (var entry : aliases.entrySet()) {
            String token = entry.getKey();
            if (!token.startsWith(dataset + "F") || !purpose.contains(token)) continue;
            String name = names.get(entry.getValue());
            if (name == null) continue;
            purpose = purpose.replace(name + "（" + token + "）", name)
                    .replace(name + " (" + token + ")", name)
                    .replace(name + "(" + token + ")", name);
        }
        return purpose;
    }

    // A preparation proposal ends this turn and sends the user to a different editor.
    // Give a verified source one chance to use native bindings first, without interpreting
    // the user's language here. Genuine missing calculations and joins remain available.
    static void reviewPreparation(DataPreparation task, CreationFindings findings) {
        if (task == null) return;
        // Having the operands is not evidence of a bound aggregate ratio.
        // Keep a confirmed calculation handoff when several additive measures
        // exist, but the selected source has no pre-aggregated field at all.
        if ("calculation".equals(task.kind()) && canPrepare(findings, task.datasetId())) return;
        for (var obs : findings.observations()) {
            if (task.datasetId() != null && !task.datasetId().equals(obs.plan.dataset().id())) continue;
            if (obs.rows == null || obs.rows == 0 || obs.values.isEmpty()
                    || !Collections.disjoint(obs.limitations, Set.of("unavailable", "changed"))) continue;
            throw new InvalidAnswer("已从授权来源取得指标，请复核是否必须中断制图。原生图表可按单位换算金额、显示百分数、"
                    + "分组聚合与去重计数。保留已有字段和聚合，用度量的 unit 填目标展示单位；无需为这些操作新建字段。"
                    + "年度选择由 annualScope 与查询组件完成。可直接绑定时返回完整页面。确实缺少派生口径或需要联表时，"
                    + "才保留独立 dataPreparation，并在 purpose 说明缺少什么。多行明细的两个合计之比若无已聚合字段，"
                    + "必须保留 calculation；原始分子、分母和逐行比率可查不代表能直接展示合计之比。");
        }
    }

    static boolean canPrepare(CreationFindings findings, String datasetId) {
        return findings.observations().stream().anyMatch(obs ->
                Objects.equals(datasetId, obs.plan.dataset().id()) && obs.rows != null && obs.rows > 1
                        && obs.plan.dataset().fields().stream().noneMatch(Field::agg)
                        && obs.plan.metrics().stream().filter(m -> "sum".equals(m.aggregation()))
                        .map(Metric::fieldId).distinct().count() >= 2);
    }

    // A structurally valid page may reach the specialist on its last attempt.
    // Route a confirmed ratio of sums through the usual preparation validator
    // without asking the author to restart. No SQL, field creation or canvas edits.
    static Plan missingRatio(Plan page, ObjectNode verdict, List<Map<String, Object>> bindings, String question,
                             String name, Open request, Map<String, String> aliases, List<Dataset> datasets,
                             CreationFindings findings) {
        Plan handoff = null;
        for (var item : verdict.path("reviews")) {
            if (!(item instanceof ObjectNode review)) continue;
            var ratio = review.remove("ratioRequest");
            if (ratio == null || ratio.isNull() || ratio.isBoolean() && !ratio.booleanValue()) continue;
            var binding = bindings.stream().filter(b -> review.path("ref").asText("").equals(b.get("ref")))
                    .findFirst().orElse(null);
            if (findings == null || binding == null || !Boolean.TRUE.equals(binding.get("checkRatio"))
                    || review.hasNonNull("aggregationQuote") || review.path("omitOptionalRate").asBoolean()
                    || !ratio.isObject() || ratio.size() != 2 || !ratio.path("purpose").isTextual()
                    || !VisualizationIntentRouter.quoted(ratio.path("quote"), question))
                throw new InvalidAnswer("只有 checkRatio 且原话明确要求合计相除时才能给出 ratioRequest。");
            var chart = page.charts().get(bindings.indexOf(binding));
            var evidence = binding.containsKey("conflictingRateTitle")
                    ? findings.observations().stream().filter(obs -> chart.datasetId().equals(obs.plan.dataset().id())
                            && CreationRatioReview.mislabeled(chart, obs.plan.dataset()))
                    : findings.rateChecks(page, chart).stream();
            var source = evidence.filter(CreationFindings::verified)
                    .findFirst().orElseThrow(() -> new InvalidAnswer("未核实该卡片的汇总粒度。"));
            if (handoff != null) continue;
            var pending = verdict.objectNode();
            pending.putObject("dataPreparation").put("kind", "calculation").put("datasetId", source.plan.alias())
                    .put("purpose", text(ratio.path("purpose"), 500));
            var candidate = preparation(pending, name, request, aliases, datasets);
            if (!chart.datasetId().equals(candidate.dataPreparation().datasetId()))
                throw new InvalidAnswer("核对计算字段对应的来源。");
            reviewPreparation(candidate.dataPreparation(), findings);
            handoff = candidate;
        }
        return handoff;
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
            if (findings != null && !chart.dimensions().isEmpty() && findings.singleRecord(chart.datasetId()))
                binding.put("singleRecord", true);
            // Historical and snapshot requests may share the same source. The
            // verified annual predicate is added at delivery, after this review.
            if (findings != null && "create".equals(request.action()) && request.plan() == null
                    && findings.singlePeriod(plan, chart)) binding.put("annualSingleRow", true);
            else if (findings != null && findings.multipleRows(chart)) binding.put("multipleSourceRows", true);
            if (findings != null && findings.repeatedGroup(plan, chart)) binding.put("repeatedGroup", true);
            boolean checkTitle = checkTitles && reviewableTitle(chart)
                    && (!"brief".equals(chart.type()) || !CreationBrief.placed(request))
                    && !Objects.toString(request.purpose(), "").contains(chart.title());
            // A query control is optional. Only the chart's own fixed conditions narrow its initial scope.
            // Supply the authorized field descriptions, without copying filter values into the review.
            if (checkTitle) {
                binding.put("fixedFilterFields", items(chart.filters(), 32).stream().map(Filter::fieldId).distinct().toList());
                if (chart.metrics().stream().anyMatch(m -> "-1".equals(m.fieldId()))) binding.put("recordCount", true);
                if (items(chart.filters(), 32).isEmpty() && chart.metrics().stream()
                        .anyMatch(m -> "count_distinct".equals(m.aggregation())))
                    binding.put("unfilteredDistinct", true);
                var source = sources.get(chart.datasetId());
                if (findings != null && source != null) {
                    var repeated = findings.repeatedIdentifiers(plan, chart).stream()
                            .filter(id -> source.fields().stream().anyMatch(field -> field.id().equals(id))).toList();
                    if (!repeated.isEmpty()) binding.put("repeatedIdentifiers", repeated);
                }
            }
            add(result, used, selection, sources.get(chart.datasetId()), chart.title(), binding);
            if (checkTitles) result.getLast().put("chartType", chart.type());
            if (checkTitles && !CreationBrief.placed(request))
                CreationRequestReview.describe(chart, result.getLast());
            if ("detail".equals(chart.type()) && request.plan() == null && !CreationBrief.placed(request)
                    && (checkTitles || "add".equals(request.action()))) {
                CreationDetailReview.describe(chart, result.getLast());
                if (checkTitles) CreationDetailReview.offerColumns(plan, chart, sources.get(chart.datasetId()), result.getLast());
            }
            if ("create".equals(request.action()) && findings != null && !findings.rateChecks(plan, chart).isEmpty()) {
                result.getLast().put("checkRateTotal", true);
                if (checkTitles && !CreationBrief.placed(request)
                        && CreationValueReview.optionalRateCard(plan, chart, findings, request.purpose()))
                    result.getLast().put("mayOmitRate", true);
                if (checkTitles && !CreationBrief.placed(request) && request.plan() == null
                        && !result.getLast().containsKey("mayOmitRate") && canPrepare(findings, chart.datasetId())
                        && findings.rateChecks(plan, chart).stream().anyMatch(CreationFindings::verified))
                    result.getLast().put("checkRatio", true);
                result.getLast().put("requiredEvidence", "aggregationQuote");
            }
            if (checkTitles && !CreationBrief.placed(request) && findings != null && request.plan() == null
                    && CreationRatioReview.mislabeled(chart, sources.get(chart.datasetId()))) {
                result.getLast().put("conflictingRateTitle", true);
                if (canPrepare(findings, chart.datasetId())) result.getLast().put("checkRatio", true);
            }
            if (checkTitle) {
                result.getLast().put("checkTitle", true);
                // Grouped charts can also promise a second series that is
                // only present in a neighbouring chart.
                if ("brief".equals(chart.type())) result.getLast().put("compactTitle", true);
                else result.getLast().put("confirmTitle", true);
            }
            if (checkTitles) {
                CreationSnapshotReview.describe(plan, chart, sources.get(chart.datasetId()), findings, result.getLast());
                ScreenCaptionReview.describe(plan, chart, result.getLast(), request.purpose());
            }
            if (checkTitles && !chart.metrics().isEmpty()) result.getLast().put("displayRole",
                    chart.dimensions().isEmpty() ? "summary" : "grouped");
            if (checkTitles && !items(chart.filters(), 32).isEmpty()) {
                var purpose = Objects.toString(request.purpose(), "");
                var source = sources.get(chart.datasetId());
                result.getLast().put("fixedScope", chart.filters().stream().map(f ->
                        Map.of("field", source.fields().stream().filter(field -> field.id().equals(f.fieldId()))
                                        .findFirst().orElseThrow().name(), "operator", f.operator(),
                                "values", f.values().stream().filter(value -> "period".equals(f.operator())
                                        || CreationContentReview.cited(purpose, value, source.fields().stream()
                                                .anyMatch(field -> field.id().equals(f.fieldId()) && field.deType() == 1)))
                                        .toList())).toList());
            }
        }
        if (checkTitles && request.plan() == null && !CreationBrief.placed(request) && findings != null)
            CreationGroupingReview.offer(plan, result, sources, request.purpose());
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
                        || item.containsKey("conflictingRateTitle")
                        || item.containsKey("fixedScope") || item.containsKey("rawRows") || item.containsKey("snapshotMetrics")))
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
            var metadata = new LinkedHashMap<String, Object>();
            metadata.put("name", field.name());
            metadata.put("confirmedMeaning", Objects.toString(field.semantic(), ""));
            metadata.put("aggregated", field.agg());
            if (field.percentPoints() != null) metadata.put("percentPoints", field.percentPoints());
            var description = Objects.toString(field.description(), "").strip();
            if (!description.isEmpty() && !description.equals(field.name()))
                metadata.put("description", description.substring(0, Math.min(description.length(), 256)));
            return metadata;
        }
        return value;
    }

    private static boolean reviewableTitle(Chart chart) {
        // A single measure can be mislabelled even if its aggregation is valid.
        // The reviewer must see the actual field for sums, snapshots and pre-aggregated measures too.
        if (Set.of("indicator", "gauge", "liquid", "brief").contains(chart.type())) return chart.metrics().size() == 1;
        return !chart.dimensions().isEmpty() && !chart.metrics().isEmpty();
    }

    // A data review can describe the correct aggregation yet keep an
    // unsupported population or grouping in the proposed title. For a raw
    // scalar the field and operator, not the dataset name, determine its grain.
    private static String unfilteredTitle(Chart chart, Map<String, Object> binding, String reviewed) {
        if (!chart.dimensions().isEmpty() || chart.metrics().size() != 1 || !items(chart.filters(), 32).isEmpty()
                || !(binding.get("fields") instanceof Map<?, ?> fields)
                || !(fields.get("metric1") instanceof Map<?, ?> metric)
                || !(metric.get("fieldId") instanceof Map<?, ?> field)
                || !(field.get("name") instanceof String name) || name.isBlank()
                || name.contains("<") || name.contains(">") || name.chars().anyMatch(Character::isISOControl)) return null;
        var aggregation = chart.metrics().getFirst().aggregation();
        if ("indicator".equals(chart.type()) && Boolean.TRUE.equals(fields.get("multipleSourceRows"))
                && Boolean.FALSE.equals(field.get("aggregated")) && ("max".equals(aggregation) || "min".equals(aggregation))) {
            var key = "max".equals(aggregation) ? "i18n_ai_visualization_row_max" : "i18n_ai_visualization_row_min";
            String label = Translator.get(key, name.strip());
            return label.length() <= 60 ? label : null;
        }
        if (!"count_distinct".equals(aggregation) || !Boolean.TRUE.equals(fields.get("unfilteredDistinct"))) return null;
        // Accept a natural count title when the noun is exactly the bound
        // field (or its identifier stem). Never add an unproven status,
        // period or other qualification to a count with no predicate.
        String fieldName = name.strip();
        if (reviewed != null && plainCount(fieldName, reviewed)) return reviewed;
        String label = Translator.get("i18n_ai_visualization_distinct_count", fieldName);
        return label.length() <= 60 ? label : null;
    }

    private static boolean plainCount(String field, String title) {
        String stem = field;
        for (var suffix : List.of("编号", "編號", "号码", "號碼", "号", "號")) {
            if (field.length() > suffix.length() && field.endsWith(suffix)) {
                stem = field.substring(0, field.length() - suffix.length());
                break;
            }
        }
        for (var noun : List.of(field, stem)) {
            if (title.equals(noun + "数") || title.equals(noun + "數") || title.equals(noun + "数量")
                    || title.equals(noun + "數量") || title.equals(noun + "总数") || title.equals(noun + "總數"))
                return true;
        }
        return title.equalsIgnoreCase("Unique " + field) || title.equalsIgnoreCase("Distinct " + field);
    }

    // A second incomplete response can still supply sound data. For an
    // unfiltered amount use the authorized field name instead of interpreting
    // the reviewer's prose or retaining an unverified calculated claim.
    private static String scalarName(Chart chart, Map<String, Object> binding) {
        if (!Boolean.TRUE.equals(binding.get("confirmTitle")) || !chart.dimensions().isEmpty()
                || chart.metrics().size() != 1 || !items(chart.filters(), 32).isEmpty()
                || !"sum".equals(chart.metrics().getFirst().aggregation())
                || !(binding.get("fields") instanceof Map<?, ?> fields)
                || !(fields.get("metric1") instanceof Map<?, ?> metric)
                || !(metric.get("fieldId") instanceof Map<?, ?> field)
                || !(field.get("name") instanceof String name) || name.isBlank() || name.length() > 60
                || name.contains("<") || name.contains(">") || name.chars().anyMatch(Character::isISOControl)) return null;
        return name.strip();
    }

    // A title correction is restricted to the reviewed binding.
    // It cannot replace an axis, a query or a component identity.
    static Plan checkedTitles(Plan plan, ObjectNode response, List<Map<String, Object>> bindings, String request) {
        plan = ScreenCaptionReview.apply(plan, response, bindings);
        var titles = new HashMap<String, String>();
        for (var item : response.path("reviews")) {
            if (!(item instanceof ObjectNode review)) continue;
            var title = CreationBrief.line(review.remove("correctedTitle"), 60);
            if (title != null && !title.contains("<") && !title.contains(">"))
                titles.put(review.path("ref").asText(""), title);
        }
        if (!response.path("reviews").isArray()) return plan;
        var charts = new ArrayList<>(plan.charts());
        for (int i = 0; i < charts.size() && i < bindings.size(); i++) {
            var binding = bindings.get(i);
            var c = charts.get(i);
            if (!Boolean.TRUE.equals(binding.get("checkTitle")) || !reviewableTitle(c)
                    || Objects.toString(request, "").contains(c.title())) continue;
            String reviewed = titles.get(binding.get("ref"));
            if ("brief".equals(c.type()) && (reviewed == null || reviewed.length() > Math.max(c.title().length(), 16))) continue;
            String neutral = unfilteredTitle(c, binding, reviewed);
            String title = neutral != null ? neutral : reviewed;
            if (title == null) title = scalarName(c, binding);
            if (title == null || title.equals(c.title())) continue;
            charts.set(i, new Chart(c.key(), title, c.type(), c.datasetId(), c.dimensions(), c.metrics(),
                    c.filters(), c.basis(), c.questions(), c.slot(), c.limit()));
        }
        return charts.equals(plan.charts()) ? plan : plan.withCharts(List.copyOf(charts));
    }

    /** One fixed binding set per data review, including its single response-format retry. */
    static final class ReviewDirectory {
        private final Set<String> references = new HashSet<>();
        private final Set<String> requiredTitles = new HashSet<>();
        private final Set<String> rateChecks = new HashSet<>();
        private JsonNode priorLinks;
        private boolean retriedTitles;
        private final Set<String> ratios = new HashSet<>();
        private boolean retriedRates;

        ReviewDirectory(List<Map<String, Object>> bindings) {
            for (var binding : bindings) {
                String ref = (String) binding.get("ref");
                references.add(ref);
                if (Boolean.TRUE.equals(binding.get("checkRateTotal"))) rateChecks.add(ref);
                if (Boolean.TRUE.equals(binding.get("checkRatio"))) ratios.add(ref);
                if (Boolean.TRUE.equals(binding.get("confirmTitle"))) requiredTitles.add(ref);
            }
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
            if (!retriedRates && (!rateChecks.isEmpty() || !ratios.isEmpty())) {
                for (var item : reviews) {
                    var ref = item.path("ref").asText();
                    if (ratios.contains(ref) && !item.hasNonNull("aggregationQuote") && !item.has("ratioRequest")) {
                        retriedRates = true;
                        throw new InvalidAnswer("请为 checkRatio 填写 ratioRequest 或 false。");
                    }
                    if (rateChecks.contains(ref) && !item.has("aggregationQuote")) {
                        // Missing evidence is a format omission. An explicit null
                        // goes directly to the planner for a different calculation.
                        retriedRates = true;
                        throw new InvalidAnswer("请为每个 checkRateTotal 条目填写 aggregationQuote 或 null。");
                    }
                }
            }
            if (!retriedTitles && !requiredTitles.isEmpty()) {
                for (var item : reviews) {
                    if (!requiredTitles.contains(item.path("ref").asText())) continue;
                    var title = CreationBrief.line(item.path("correctedTitle"), 60);
                    if (title == null || title.contains("<") || title.contains(">")) {
                        // A second malformed optional title must not discard the
                        // verified chart. Never parse a replacement out of prose.
                        retriedTitles = true;
                        throw new InvalidAnswer("请为每个 confirmTitle 条目在 basis 同级填写 correctedTitle。");
                    }
                }
            }
            return grouped;
        }
    }

    // Missing analyst citations are recoverable without a second query. Only
    // the reviewer sees both the exact request and the complete native binding.
    // Store no quotes. Issue receipts only after the whole verdict is valid.
    static Plan verifyRatesAndMerge(Plan plan, ObjectNode response, List<Map<String, Object>> bindings,
                                    String request, CreationFindings findings) {
        return verifyRatesAndMerge(plan, response, bindings, request, findings, Set.of());
    }

    static Plan verifyRatesAndMerge(Plan plan, ObjectNode response, List<Map<String, Object>> bindings,
                                    String request, CreationFindings findings, Set<String> stale) {
        if (findings == null || bindings.stream().noneMatch(item -> item.containsKey("checkRateTotal")))
            return merge(plan, response, bindings.size(), stale);
        var quotes = new HashMap<String, JsonNode>();
        var proposed = new HashSet<String>();
        var omitted = new HashSet<String>();
        for (var item : response.path("reviews")) {
            if (!(item instanceof ObjectNode review)) continue;
            String ref = review.path("ref").asText("");
            quotes.put(ref, review.remove("aggregationQuote"));
            if (review.path("omitOptionalRate").booleanValue()) proposed.add(ref);
            if (review.path("omitOptionalRate").isBoolean()) review.remove("omitOptionalRate");
        }
        var verified = new LinkedHashMap<CreationObservations, Set<Metric>>();
        for (int i = 0; i < bindings.size(); i++) {
            var item = bindings.get(i);
            if (!item.containsKey("checkRateTotal")) continue;
            var chart = plan.charts().get(i);
            var sources = findings.rateChecks(plan, chart);
            var metric = chart.metrics().getFirst();
            var quote = quotes.get(item.get("ref"));
            if (sources.isEmpty()) throw new InvalidAnswer(chart.key() + CreationFindings.RATE_TOTAL_ISSUE);
            if (proposed.remove(item.get("ref"))) {
                if (!Boolean.TRUE.equals(item.get("mayOmitRate")) || quote == null || !quote.isNull()
                        || !CreationValueReview.optionalRateCard(plan, chart, findings, request))
                    throw new InvalidAnswer(chart.key() + CreationFindings.RATE_TOTAL_ISSUE);
                omitted.add(chart.key());
                continue;
            }
            for (var source : sources) {
                if (!CreationAnalysisPlan.rateQuote(source.plan.field(metric.fieldId()), quote, request))
                    throw new InvalidAnswer(chart.key() + CreationFindings.RATE_TOTAL_ISSUE,
                            InvalidAnswer.Alternative.CALCULATED_FIELD);
                verified.computeIfAbsent(source, ignored -> new HashSet<>()).add(metric);
            }
        }
        if (!proposed.isEmpty()) throw new InvalidAnswer("仅可对标明 mayOmitRate 的额外比率卡提出省略。");
        var merged = merge(plan, response, bindings.size(), stale);
        var result = CreationValueReview.omitOptionalPanels(merged, omitted);
        verified.forEach((source, metrics) -> source.reviewedRateTotals.addAll(metrics));
        return result;
    }

    // Later evidence can resolve a comparison or invalidate an optional ratio.
    // Include the actual proposal's advice, never server-generated warnings.
    record ComparisonNotes(Map<String, String> notes, List<Comparison> verified, boolean checkDisplay) {
        record Comparison(String dataset, String metric, String from, String to, String dimension, boolean shares) { }

        static ComparisonNotes prepare(Plan plan, JsonNode draft, CreationAnalysis report) {
            return prepare(plan, draft, report, false);
        }

        static ComparisonNotes prepare(Plan plan, JsonNode draft, CreationAnalysis report, boolean checkOptionalRate) {
            return prepare(plan, draft, report, checkOptionalRate, false);
        }

        static ComparisonNotes forProposal(Plan plan, ObjectNode proposal, CreationAnalysis report,
                                           List<Map<String, Object>> bindings) {
            // A compacted chart or an inherited rate scale can invalidate an
            // earlier claim even when all remaining bindings are correct.
            // Reuse the data review and expose only notes from the proposal.
            var keys = new HashSet<String>();
            boolean rates = false;
            for (var chart : plan.charts()) {
                keys.add(chart.key());
                if (chart.metrics().stream().anyMatch(m -> "%".equals(m.unit()))) rates = true;
            }
            var charts = proposal.path("charts");
            boolean removed = charts.isArray() && charts.valueStream()
                    .anyMatch(c -> c.hasNonNull("key") && !keys.contains(c.path("key").textValue()));
            boolean optional = bindings.stream().anyMatch(b -> Boolean.TRUE.equals(b.get("mayOmitRate")));
            return prepare(plan, proposal.path("advice"), report, optional, !optional && (removed || rates));
        }

        private static ComparisonNotes prepare(Plan plan, JsonNode draft, CreationAnalysis report,
                                               boolean checkOptionalRate, boolean checkDisplay) {
            if (!draft.isArray() || draft.isEmpty()) return null;
            var verified = new ArrayList<Comparison>();
            for (var source : report == null ? List.<SourceAnalysis>of() : report.sources()) {
                var change = source.change();
                if (change == null || change.contributions() == null) continue;
                var dimensions = new LinkedHashMap<String, Boolean>();
                for (var row : change.contributions()) {
                    dimensions.merge(row.dimension(), row.share() != null && !row.share().isBlank(), Boolean::logicalAnd);
                }
                dimensions.forEach((dimension, shares) -> verified.add(new Comparison(source.dataset(), change.metric(),
                        change.from(), change.to(), dimension, shares)));
            }
            if (verified.isEmpty() && !checkOptionalRate && !checkDisplay) return null;
            var notes = new LinkedHashMap<String, String>();
            for (var item : draft) {
                if (item.isTextual() && plan.advice().contains(item.textValue().strip()))
                    notes.put("n" + (notes.size() + 1), item.textValue().strip());
            }
            return notes.isEmpty() ? null : new ComparisonNotes(notes, verified, checkDisplay);
        }

        Set<String> takeSuperseded(ObjectNode verdict) {
            var keys = verdict.remove("supersededNotes");
            if (verified.isEmpty() && !checkDisplay) {
                // The option alone does not invalidate any advice. The
                // binding and the omission are checked before merging.
                for (var review : verdict.path("reviews")) {
                    if (review.path("omitOptionalRate").booleanValue()) return superseded(keys);
                }
                return Set.of();
            }
            return superseded(keys);
        }

        Set<String> superseded(JsonNode keys) {
            if (keys == null || !keys.isArray()) return Set.of();
            var result = new HashSet<String>();
            for (var key : keys) {
                if (key.isTextual() && notes.containsKey(key.textValue())) result.add(notes.get(key.textValue()));
            }
            return result;
        }
    }

    static Plan merge(Plan plan, ObjectNode response, int count) {
        return merge(plan, response, count, Set.of());
    }

    private static Plan merge(Plan plan, ObjectNode response, int count, Set<String> stale) {
        // A reviewer can echo the optional empty list even when there were
        // no comparison notes to reconsider. Never accept an unbound note.
        var notes = response.path("supersededNotes");
        if (response.has("reviews") && notes.isArray() && notes.isEmpty()) response.remove("supersededNotes");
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
        stale.forEach(advice::remove);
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
