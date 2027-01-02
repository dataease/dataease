package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.NativeChartBindings.ADD_QUERY;
import static io.dataease.ai.scene.visualization.NativeChartBindings.CONDITIONS;

/** Candidate identities come from authorized metadata and the current editor layer. No business rows are needed. */
final class NativeFilterSuggestions {
    private static final int DIRECTORY_LIMIT = 12;
    private static final int ALTERNATIVE_LIMIT = 5;
    private static final Set<Integer> CONTROL_CODES = Set.of(0, 1, 2, 5, 7, 8, 22);
    private static final Set<String> MEDIA = Set.of("rich-text", "picture-group");
    private record QueryIntent(String mode, String scope, String datasetId, Set<String> charts, List<String> fieldNames,
                               Boolean multiple) {
        private static final QueryIntent DEFAULT = new QueryIntent("auto", "compatible", null, Set.of(), List.of(), null);

        boolean allowsNew() {
            return "compatible".equals(scope) || "new".equals(scope);
        }
    }
    record Intent(List<QueryIntent> queries) {
        static Intent automatic() { return new Intent(List.of()); }

        private QueryIntent query(int index) {
            return queries.isEmpty() ? QueryIntent.DEFAULT : queries.get(index);
        }
    }
    private record Candidate(FilterChoice choice, Field field, int uses, int groupings) {
        Candidate withChoice(FilterChoice replacement) {
            return new Candidate(replacement, field, uses, groupings);
        }
    }
    private final Open opening;
    private final List<Dataset> datasets;
    private final Set<String> denied;
    private final Set<String> nativeTargets;

    NativeFilterSuggestions(Open opening, List<Dataset> datasets, List<String> denied) {
        this.opening = opening;
        this.datasets = datasets;
        this.denied = Set.copyOf(denied);
        this.nativeTargets = opening.nativeEdit() == null || opening.nativeEdit().items() == null ? null : opening.nativeEdit().items().stream()
                .filter(item -> "UserView".equals(item.kind()) && !"VQuery".equals(item.chartType())
                        && (item.values() == null || !Boolean.FALSE.equals(item.values().get("/isShow"))))
                .map(NativeItem::id).collect(Collectors.toSet());
    }

    boolean eligible(Component c) {
        if (nativeTargets != null && !nativeTargets.contains(c.id()) || denied.contains(c.id())
                || Boolean.FALSE.equals(c.filterTarget()) || "VQuery".equals(c.type())
                || c.datasetId() == null || c.datasetId().isBlank()) return false;
        boolean bound = c.fieldIds() != null && !c.fieldIds().isEmpty();
        // Native report cards are rich text backed by a live chart. Require
        // both an actual field binding and the editor's visible-target flag.
        if (MEDIA.contains(Objects.toString(c.type(), ""))) return bound && Boolean.TRUE.equals(c.filterTarget());
        return bound || Boolean.TRUE.equals(c.filterTarget());
    }

    // Check new bindings after native expansion. Retained controls, confirmed
    // field picks and previously approved defaults are never widened here.
    boolean restrictedNewQuery(Plan plan, CreationFindings findings) {
        if (opening.filterChoice() != null || opening.chartChoice() != null || opening.plan() != null
                || !plan.questions().isEmpty()) return false;
        if ("create".equals(opening.action()) && plan.queries() != null) {
            for (var query : plan.queries()) {
                if (query.defaults() != null && !query.defaults().isEmpty()) return true;
                // The planner may already have excluded the same historical
                // series that the annual binding will preserve at delivery.
                var preserved = CreationYear.preservedSeries(query, plan, findings);
                if (query.targets() != null && plan.charts().stream().anyMatch(chart ->
                        Objects.equals(chart.datasetId(), query.datasetId()) && !query.targets().contains(chart.key())
                                && !preserved.contains(chart.key()) && !CreationContentReview.fixedTarget(chart, query)))
                    return true;
            }
        }
        var changes = plan.changes();
        if (changes == null || changes.isEmpty()) return false;
        boolean append = VisualizationTaskPlanner.requested(opening, "appendFilters")
                || VisualizationTaskPlanner.requested(opening, "add") && VisualizationTaskPlanner.requested(opening, "filters");
        var charts = currentCharts(changes);
        for (var change : changes) {
            if (!(ADD_QUERY.equals(change.op()) || append && "set".equals(change.op()))
                    || change.values() == null || !(change.values().get(CONDITIONS) instanceof List<?> rows)) continue;
            for (var value : rows) {
                if (!(value instanceof Map<?, ?> row) || row.containsKey("index") || row.containsKey("retainIndex")) continue;
                if (row.get("relativeRange") != null || row.get("defaults") instanceof List<?> defaults && !defaults.isEmpty()) return true;
                if (row.get("targets") instanceof Map<?, ?> targets && charts.stream().anyMatch(chart ->
                        Objects.equals(chart.datasetId(), row.get("datasetId")) && !targets.containsKey(chart.id())))
                    return true;
            }
        }
        return false;
    }

    // Resolve aliases against the post-edit layer. A list is an explicit scope, never
    // permission to substitute all charts when one of its mappings is invalid.
    void expandTargets(JsonNode changes, Function<String,String> datasetAlias, Function<String,String> chartAlias) {
        var charts = currentCharts(List.of());
        var available = new LinkedHashMap<String, Component>();
        for (var chart : charts) available.put(chartAlias.apply(chart.id()), chart);
        Set<String> added = opening.nativeEdit() == null || opening.nativeEdit().items() == null
                ? Set.of() : opening.nativeEdit().items().stream()
                .filter(NativeQueryReuse::added).map(NativeItem::id).collect(Collectors.toSet());
        for (var change : changes) {
            var conditions = change.path("values").path(CONDITIONS);
            if (!conditions.isArray()) continue;
            for (var row : conditions) {
                if (!(row instanceof ObjectNode condition) || !row.has("targets")) continue;
                var requested = row.path("targets");
                if (requested.isObject()) continue;
                String field = row.path("fieldId").textValue();
                String dataset = row.path("datasetId").textValue();
                if (field == null || dataset == null || row.has("index")) throw targetError();
                var targets = condition.objectNode();
                if (requested.isArray()) {
                    if (requested.isEmpty() || requested.size() > 128) throw targetError();
                    for (var item : requested) {
                        String alias = item.isTextual() ? item.textValue() : item.path("id").textValue();
                        var chart = available.get(alias);
                        if (alias == null || chart == null || targets.has(alias)) throw targetError();
                        if (item.isTextual()) {
                            if (!dataset.equals(datasetAlias.apply(chart.datasetId()))) throw targetError();
                            targets.put(alias, field);
                        } else {
                            if (item.size() != 2 || !item.path("fieldId").isTextual()) throw targetError();
                            targets.put(alias, item.get("fieldId").textValue());
                        }
                    }
                } else {
                    boolean newOnly = "new".equals(requested.textValue());
                    if (!newOnly && !"all".equals(requested.textValue())) throw targetError();
                    for (var entry : available.entrySet()) {
                        var chart = entry.getValue();
                        if (newOnly && !added.contains(chart.id())) continue;
                        if (entry.getKey() == null || !dataset.equals(datasetAlias.apply(chart.datasetId())))
                            throw new InvalidAnswer("跨数据集时须逐图提供字段映射，保留要求的范围，不能用 targets 为 all 或 new。");
                        targets.put(entry.getKey(), field);
                    }
                }
                if (targets.isEmpty()) throw targetError();
                condition.set("targets", targets);
            }
        }
    }

    private static InvalidAnswer targetError() {
        return new InvalidAnswer("请将 /conditions 的 targets 写成图表别名到字段别名的映射，例如 {\"c8\":\"f5\"}。"
                + "只用 filterTarget=true 的图表，保留指定的目标和默认值。仅控制本轮新图可用 new，不能改成 all。");
    }

    private List<Candidate> candidates(List<NativeChange> changes, boolean includeMeasures, QueryIntent intent) {
        var chartsInScope = currentCharts(changes);
        if ("listed".equals(intent.scope()) && !chartsInScope.stream().map(Component::id).collect(Collectors.toSet()).containsAll(intent.charts()))
            throw new InvalidAnswer("The requested filter targets must remain available after the other changes.");
        var groups = chartsInScope.stream()
                .filter(c -> !"new".equals(intent.scope()) && (!"listed".equals(intent.scope()) || intent.charts().contains(c.id())))
                .collect(Collectors.groupingBy(Component::datasetId));
        var future = intent.allowsNew() ? NativeChartBindings.newChartBindings(changes) : List.<Map<?, ?>>of();
        return rankedCandidates(groups, future, includeMeasures, intent.datasetId());
    }

    private List<Component> currentCharts(List<NativeChange> changes) {
        var excluded = new HashSet<String>();
        for (var change : changes) if (NativeStructureEdits.DELETE.equals(change.op())
                || "canvasViewInfo".equals(change.scope()) && change.values() != null && change.values().containsKey("/tableId")
                || "componentData".equals(change.scope()) && change.values() != null && Boolean.FALSE.equals(change.values().get("/isShow"))) {
            excluded.add(change.id());
        }
        return Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream()
                .filter(this::eligible).filter(c -> !excluded.contains(c.id())).toList();
    }

    private List<Candidate> rankedCandidates(Map<String, List<Component>> groups, List<Map<?, ?>> future,
                                             boolean includeMeasures, String datasetId) {
        var options = new ArrayList<Candidate>();
        for (var ds : datasets) {
            if (datasetId != null && !datasetId.equals(ds.id())) continue;
            var charts = groups.getOrDefault(ds.id(), List.of());
            var additions = future.stream().filter(binding -> ds.id().equals(binding.get("datasetId"))).toList();
            if (charts.isEmpty() && additions.isEmpty()) continue;
            var targetIds = charts.stream().map(Component::id).sorted().toList();
            var uses = new HashMap<String, Integer>();
            var groupings = new HashMap<String, Integer>();
            for (var addition : additions) {
                for (var axis : ((Map<?, ?>)addition.get("axes")).values()) {
                    if (axis instanceof List<?> refs)
                        for (var fieldId : refs) if (fieldId instanceof String id) uses.put(id, 1);
                }
            }
            for (var chart : charts) {
                if (chart.fieldIds() == null) continue;
                var bound = new HashSet<>(chart.fieldIds());
                bound.forEach(id -> uses.merge(id, 1, Integer::sum));
                // A dimension used as a distinct count is a measure in that chart. Prefer
                // actual grouping fields for an unspecified filter, regardless of field ID.
                if (chart.axes() == null) continue;
                var grouped = new HashSet<String>();
                for (var axis : chart.axes().entrySet()) {
                    if (!NativeChartBindings.axisPaths().contains(axis.getKey()) || "/sortPriority".equals(axis.getKey())) continue;
                    for (var slot : VisualizationPlanValidator.items(axis.getValue(), 64)) {
                        if (bound.contains(slot.fieldId()) && (slot.aggregation() == null || slot.aggregation().isBlank()))
                            grouped.add(slot.fieldId());
                    }
                }
                grouped.forEach(id -> groupings.merge(id, 1, Integer::sum));
            }
            for (var field : ds.fields()) {
                if (!NativeChartBindings.queryField(field) || !includeMeasures && !"d".equalsIgnoreCase(field.groupType())
                        || field.name() == null || field.name().isBlank() || field.name().length() > 128
                        || field.deType() < 0 || field.deType() > 4) continue;
                var choice = new FilterChoice(field.name()+" · "+ds.name(), ds.id(), field.id(), targetIds);
                options.add(new Candidate(choice, field, uses.getOrDefault(field.id(), 0), groupings.getOrDefault(field.id(), 0)));
            }
        }
        // Rank only authorized candidates. Existing query fields are a preference, never
        // an extra source of bindings. Explicitly selected fields remain available.
        var bound = boundFields();
        options.sort(Comparator.comparing((Candidate c) -> bound.contains(key(c.choice())))
                .thenComparing(Comparator.comparingInt(Candidate::groupings).reversed())
                .thenComparing(Comparator.comparingInt(Candidate::uses).reversed())
                .thenComparing(Comparator.comparingInt((Candidate c) -> c.choice().targetIds().size()).reversed())
                .thenComparing(c -> c.choice().datasetId()).thenComparing(c -> c.choice().fieldId()));
        return options;
    }

    private Set<FilterField> boundFields() {
        var bound = new HashSet<FilterField>();
        if (opening.components() != null) for (var item : opening.components()) {
            if ("VQuery".equals(item.type()) && !denied.contains(item.id()) && item.queryFields() != null)
                bound.addAll(item.queryFields());
        }
        // Some drafts only carry the native condition directory. Use the field references
        // to exclude duplicates, never to expand the list of authorized candidates.
        var edit = opening.nativeEdit();
        if (edit != null && edit.items() != null) for (var item : edit.items()) {
            var values = item.values();
            if (!"VQuery".equals(item.kind()) || denied.contains(item.id()) || values == null
                    || !(values.get(CONDITIONS) instanceof List<?> rows)) continue;
            for (int i = 0; i < rows.size(); i++) {
                String prefix = "/propValue/" + i + "/";
                if (!Boolean.FALSE.equals(values.get(prefix + "visible"))
                        && values.get(prefix + "dataset/id") instanceof String dataset
                        && values.get(prefix + "field/id") instanceof String field)
                    bound.add(new FilterField(dataset, field));
            }
        }
        return bound;
    }

    // These are model-facing suggestions, not commands. Offer "all" only where it
    // can be expanded to the same authorized field on every current chart.
    List<Map<String, Object>> appendCandidates(java.util.function.Function<String, String> dataset,
                                               java.util.function.Function<String, String> field) {
        int total = currentCharts(List.of()).size();
        if (total == 0) return List.of();
        var bound = boundFields();
        return candidates(List.of(), false, QueryIntent.DEFAULT).stream()
                .filter(c -> c.choice().targetIds().size() == total && !bound.contains(key(c.choice())))
                .limit(4).map(c -> Map.<String, Object>of("datasetId", dataset.apply(c.choice().datasetId()),
                        "fieldId", field.apply(c.field().id()), "name", c.field().name(),
                        "displayType", condition(c, null, null).get("displayType"), "targets", "all")).toList();
    }

    List<Map<String, Object>> modelDirectory(java.util.function.Function<String, String> dataset,
                                            java.util.function.Function<String, String> field) {
        return candidates(List.of(), false, QueryIntent.DEFAULT).stream().limit(DIRECTORY_LIMIT).map(c -> Map.<String, Object>of("name", c.field().name(),
                "datasetId", dataset.apply(c.choice().datasetId()), "fieldId", field.apply(c.field().id()),
                "targetCount", c.choice().targetIds().size(), "boundChartCount", c.uses(), "groupingChartCount", c.groupings())).toList();
    }

    /** Normalize the generic VQuery factory only on newly decoded model answers; older receipts keep their exact shape. */
    Intent normalize(JsonNode object, Function<String, String> datasetId, Function<String, String> chartId) {
        var queries = new ArrayList<QueryIntent>();
        var changes = object.path("changes").isArray() ? object.get("changes") : List.of(object);
        for (var entry : changes) {
            if (!(entry instanceof ObjectNode change) || !(change.get("values") instanceof ObjectNode values)) continue;
            if (NativeComponentAdditions.OP.equals(change.path("op").asText()) && "VQuery".equals(values.path("/component").asText())
                    && "VQuery".equals(values.path("/innerType").asText())) {
                change.put("op", ADD_QUERY);
                values.remove(List.of("/component", "/innerType"));
            }
            if (!ADD_QUERY.equals(change.path("op").asText())) continue;
            if (values.has(NativeChartBindings.INCLUDE_NEW))
                throw new InvalidAnswer("Use /targetScope to select filter targets. /includeNewCharts is assigned by the editor.");
            boolean automatic = "auto".equals(values.path("/bindingMode").textValue());
            String mode = option(values.remove("/bindingMode"), Set.of("auto", "blank", "choose"), "auto");
            var targets = values.remove("/targetCharts");
            var requestedScope = values.remove("/targetScope");
            String scope = targets == null && requestedScope != null && "all".equals(requestedScope.textValue())
                    ? "compatible" : option(requestedScope, Set.of("compatible", "existing", "new", "listed"),
                    targets == null ? "compatible" : "listed");
            var source = values.remove("/sourceDataset");
            String dataset = source == null ? null : reference(source, datasetId);
            if (targets == null ? "listed".equals(scope) : !targets.isArray() || targets.isEmpty() || targets.size() > 128)
                throw new InvalidAnswer("Use /targetScope listed with a nonempty array of current chart references in /targetCharts.");
            var charts = new LinkedHashSet<String>();
            if (targets != null) {
                for (var target : targets) charts.add(reference(target, chartId));
                var eligible = Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream().filter(this::eligible)
                        .map(Component::id).collect(Collectors.toSet());
                if (!eligible.containsAll(charts)) throw new InvalidAnswer("Choose only available filter target charts on the current layer.");
                // "existing" plus an exact enumeration is redundant. Never drop a subset
                // or expand a list to future charts while normalizing a model answer.
                if ("existing".equals(scope) && eligible.equals(charts)) scope = "listed";
                if (!"listed".equals(scope))
                    throw new InvalidAnswer("仅指定部分现有图表时用 /targetScope=listed 并提供 /targetCharts。其他范围省略 /targetCharts。");
            }
            if (dataset != null && datasets.stream().noneMatch(ds -> dataset.equals(ds.id())))
                throw new InvalidAnswer("Choose an authorized dataset reference from the field directory.");
            var named = values.remove("/requestedFields");
            var single = values.remove("/requestedField");
            if (named != null && (single != null || !named.isArray() || named.isEmpty() || named.size() > 64))
                throw new InvalidAnswer("Use /requestedFields with one to 64 separate field names.");
            var names = new LinkedHashSet<String>();
            if (named != null) for (var name : named) names.add(fieldName(name));
            if (single != null) names.add(fieldName(single));
            if (!values.has(CONDITIONS)) values.putArray(CONDITIONS);
            if (values.has("/emptyRequest"))
                throw new InvalidAnswer("Use /bindingMode blank to create a filter without conditions.");
            var rows = values.path(CONDITIONS);
            if ("blank".equals(mode) && (!rows.isArray() || !rows.isEmpty() || !names.isEmpty() || source != null || !"compatible".equals(scope)))
                throw new InvalidAnswer("A blank filter has no conditions, field or target selection.");
            var multi = values.remove("/multiple");
            if (multi != null && (!multi.isBoolean() || "blank".equals(mode)))
                throw new InvalidAnswer("查询条件的 /multiple 只能用布尔值。空白查询栏请省略。");
            var intent = new QueryIntent(mode, scope, dataset, Set.copyOf(charts), List.copyOf(names),
                    multi == null ? null : multi.booleanValue());
            for (var row : rows) {
                if (intent.allowsNew() && row.path("targets").isObject() && row.path("targets").isEmpty()) {
                    // Provisional only. NativeChartBindings must find an authorized same-batch data chart for this row.
                    values.put(NativeChartBindings.INCLUDE_NEW, true);
                }
                if (automatic && opening.nativeEdit() == null && intent.charts().isEmpty()
                        && !"new".equals(scope)) alignAutomaticTargets(row, datasetId);
                var code = row.path("displayType");
                if (row instanceof ObjectNode condition && code.isIntegralNumber() && code.canConvertToInt()
                        && CONTROL_CODES.contains(code.intValue())) condition.put("displayType", code.asText());
                // This default is applied only to newly proposed dropdowns.
                // Receipts, saved conditions and explicit single choices retain their exact semantics.
                if (row instanceof ObjectNode condition && !condition.has("multiple")
                        && Set.of("0", "2").contains(code.asText())
                        && (multi != null || opening.plan() == null && !condition.has("defaults")))
                    condition.put("multiple", multi == null || multi.booleanValue());
            }
            queries.add(intent);
        }
        return new Intent(List.copyOf(queries));
    }

    // In an automatic, single-source query a model sometimes points each
    // condition at the chart's displayed measure. Repair only an incompatible
    // binding, and only if every visible target and every field already resolves.
    // Never infer chart IDs, widen a subset, or change an explicit field mapping.
    private void alignAutomaticTargets(JsonNode row, Function<String, String> resolve) {
        if (!(row.path("targets") instanceof ObjectNode targets) || targets.isEmpty()
                || !row.path("fieldId").isTextual() || !row.path("datasetId").isTextual()) return;
        String source = resolve.apply(row.get("datasetId").textValue());
        if (source == null) return;
        var fieldId = resolve.apply(row.get("fieldId").textValue());
        var fields = new HashMap<String, Field>();
        for (var ds : datasets) if (source.equals(ds.id()))
            for (var field : ds.fields()) if (NativeChartBindings.queryField(field)) fields.put(field.id(), field);
        var field = fields.get(fieldId);
        if (field == null || !Objects.equals(field.name(), row.path("name").textValue())) return;
        var charts = currentCharts(List.of());
        if (charts.size() != targets.size()) return;
        var fixes = new ArrayList<String>();
        for (var chart : charts) {
            var alias = targets.path(chart.id());
            if (!source.equals(chart.datasetId()) || !alias.isTextual()) return;
            var target = fields.get(resolve.apply(alias.textValue()));
            if (target == null) return;
            if (target.id().equals(fieldId)) continue;
            if (NativeChartBindings.compatible(field.deType(), target.deType()) || chart.fieldIds() == null
                    || !chart.fieldIds().contains(target.id())) return;
            fixes.add(chart.id());
        }
        for (String id : fixes) targets.put(id, row.get("fieldId").textValue());
    }

    private static String option(JsonNode node, Set<String> allowed, String fallback) {
        if (node == null) return fallback;
        if (!node.isTextual() || !allowed.contains(node.textValue()))
            throw new InvalidAnswer("Use one of the declared filter modes or target scopes.");
        return node.textValue();
    }

    private static String reference(JsonNode node, Function<String, String> resolve) {
        String result = node.isTextual() ? resolve.apply(node.textValue()) : null;
        if (result == null || result.isBlank()) throw new InvalidAnswer("Use a current chart or authorized dataset reference.");
        return result;
    }

    private static String fieldName(JsonNode node) {
        if (!node.isTextual() || node.textValue().isBlank() || node.textValue().length() > 128
                || node.textValue().chars().anyMatch(Character::isISOControl))
            throw new InvalidAnswer("Use one field name per entry in /requestedFields.");
        return node.textValue().strip();
    }

    Plan bind(Plan plan, Intent intent, Plan pending) {
        if (plan.changes() == null || plan.changes().stream().noneMatch(c -> ADD_QUERY.equals(c.op()))) return plan;
        var changes = new ArrayList<>(plan.changes());
        long queryCount = changes.stream().filter(change -> ADD_QUERY.equals(change.op())).count();
        if (!intent.queries().isEmpty() && intent.queries().size() != queryCount)
            throw new InvalidAnswer("Filter selection must correspond to a query addition in this batch.");
        List<?> previousRows = List.of();
        if (queryCount == 1 && pending != null && pending.changes() != null && pending.questions().isEmpty()) {
            var previous = pending.changes().stream().filter(c -> ADD_QUERY.equals(c.op())).toList();
            if (previous.size() == 1 && previous.getFirst().values().get(CONDITIONS) instanceof List<?> bound)
                previousRows = bound;
        }
        int queryIndex = 0;
        List<Candidate> offered = List.of();
        List<String> questions = plan.questions();
        var eligible = currentCharts(changes).stream().map(Component::id).collect(Collectors.toSet());
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!ADD_QUERY.equals(change.op())) continue;
            var rows = (List<?>)change.values().get(CONDITIONS);
            var selection = intent.query(queryIndex++);
            if ("new".equals(selection.scope()) && newSources(changes).isEmpty())
                throw new InvalidAnswer("本批没有新增数据图，/targetScope=new 没有可绑定的图。"
                        + "新增查询栏不等于新增图表。全页联动请用 compatible，指定已有图表用 listed 和 /targetCharts。"
                        + "若确实只筛选尚不存在的图，请询问作者，不扩大范围。");
            var names = selection.fieldNames();
            var available = candidates(changes, true, selection);
            var scoped = available.stream()
                    .filter(c -> "d".equalsIgnoreCase(c.field().groupType()) || names.stream().anyMatch(c.field().name()::equalsIgnoreCase))
                    .toList();
            String requested = names.isEmpty() ? null : String.join("、", names);
            if ("blank".equals(selection.mode())) continue;
            // A routed request has already resolved whether the author asked to choose.
            boolean choosing = opening.route() == null ? "choose".equals(selection.mode())
                    : "chooseFields".equals(opening.route().delivery());
            if (choosing) {
                if (queryCount != 1) throw new InvalidAnswer("Offer a field choice for one filter at a time.");
                questions = List.of(Translator.get("i18n_ai_filter_select_fields"));
            }
            if (selection.equals(QueryIntent.DEFAULT) && rows.isEmpty() && change.values().containsKey("/placement") && !previousRows.isEmpty()) {
                rows = previousRows;
                changes.set(i, withRows(change, rows));
            }
            for (var row : rows) {
                if (!(row instanceof Map<?, ?> fields) || fields.containsKey("retainIndex") || !(fields.get("targets") instanceof Map<?, ?> targets)
                        || !eligible.containsAll(targets.keySet()) || "listed".equals(selection.scope()) && !selection.charts().containsAll(targets.keySet())
                        || "new".equals(selection.scope()) && !targets.isEmpty() || selection.datasetId() != null && !selection.datasetId().equals(fields.get("datasetId")))
                    throw new InvalidAnswer("Use only authorized fields and visible charts in the declared filter source and target scope.");
            }
            if (requested == null) {
                if (rows.isEmpty()) {
                    if (scoped.isEmpty()) return new Plan(plan.name(), "keep", "keep", List.of(), List.of(),
                            List.of(Translator.get("i18n_ai_filter_no_match")), List.of(), null);
                    rows = List.of(condition(scoped.getFirst(), null, selection.multiple()));
                    changes.set(i, withRows(change, rows));
                }
                // Re-selecting same-dataset candidates would discard explicit cross-dataset targets and defaults.
                if (opening.route() == null || !"filters".equals(opening.route().specialist()))
                    offered = choicesForRows(scoped, rows, choosing);
                includeNewTargets(changes, i, selection, available);
                continue;
            }

            var bound = new ArrayList<Object>();
            var ambiguous = new ArrayList<Candidate>();
            // A follow-up may explicitly add one field while returning already authenticated unchanged conditions.
            for (var row : rows) {
                if (names.stream().anyMatch(name -> namesField(row, name))) continue;
                if (!previousRows.contains(row)) return clarify(plan, requested);
                bound.add(row);
            }
            for (var name : names) {
                var matching = scoped.stream().filter(c -> c.field().name().equalsIgnoreCase(name)).toList();
                var supplied = rows.stream().filter(row -> namesField(row, name)).toList();
                if (matching.isEmpty()) return clarify(plan, name);
                if (supplied.stream().anyMatch(r -> matching.stream().noneMatch(c -> inScope(r, c))))
                    return clarify(plan, name);
                if (matching.size() > 1 && !matching.stream().allMatch(c -> supplied.stream().anyMatch(r -> inScope(r, c)))) {
                    if (queryCount != 1) return clarify(plan, name);
                    ambiguous.addAll(matching);
                }
                if (supplied.isEmpty()) bound.add(condition(matching.getFirst(), null, selection.multiple()));
                else bound.addAll(supplied);
            }
            if (bound.size() > 64) throw new InvalidAnswer("Return at most 64 filter conditions.");
            if (!bound.equals(rows)) changes.set(i, withRows(change, bound));
            includeNewTargets(changes, i, selection, available);
            if (ambiguous.isEmpty()) {
                offered = choicesForRows(scoped, bound, choosing);
            } else {
                // Keep the other requested conditions in the authenticated template while the author picks the source.
                offered = choicesForRows(ambiguous, bound, true);
                questions = List.of(Translator.get("i18n_ai_filter_choose_source", requested));
            }
        }
        var choices = queryCount == 1 && (offered.size() > 1 || !questions.isEmpty() && !offered.isEmpty()) ? offered.stream().map(Candidate::choice).toList() : null;
        return withChanges(plan, changes, choices, questions);
    }

    private static void includeNewTargets(List<NativeChange> changes, int index, QueryIntent intent, List<Candidate> options) {
        var change = changes.get(index);
        if (!intent.allowsNew() || !(change.values().get(CONDITIONS) instanceof List<?> rows) || rows.isEmpty()) return;
        var newSources = newSources(changes);
        boolean include = rows.stream().anyMatch(row -> newSources.contains(((Map<?, ?>)row).get("datasetId")))
                && rows.stream().allMatch(row -> options.stream().anyMatch(c -> matches(row, c)));
        if (!include && rows.stream().anyMatch(row -> ((Map<?, ?>)((Map<?, ?>)row).get("targets")).isEmpty()))
            throw new InvalidAnswer("A condition with no current targets requires a matching new data chart and a consistent target scope.");
        if (include == Boolean.TRUE.equals(change.values().get(NativeChartBindings.INCLUDE_NEW))) return;
        var values = new LinkedHashMap<>(change.values());
        if (include) values.put(NativeChartBindings.INCLUDE_NEW, true);
        else values.remove(NativeChartBindings.INCLUDE_NEW);
        changes.set(index, new NativeChange(change.op(), change.scope(), change.id(), values, change.relativeTo(), change.place()));
    }

    private static Set<Object> newSources(List<NativeChange> changes) {
        return NativeChartBindings.newChartBindings(changes).stream().map(binding -> (Object)binding.get("datasetId"))
                .collect(Collectors.toSet());
    }

    private static boolean sameField(Object row, Candidate candidate) {
        return row instanceof Map<?, ?> r && candidate.choice().datasetId().equals(r.get("datasetId"))
                && candidate.field().id().equals(r.get("fieldId"));
    }

    private static boolean inScope(Object row, Candidate candidate) {
        return sameField(row, candidate) && ((Map<?, ?>)row).get("targets") instanceof Map<?, ?> targets
                && targets.isEmpty() == candidate.choice().targetIds().isEmpty()
                && candidate.choice().targetIds().containsAll(targets.keySet());
    }

    private static List<Candidate> choicesForRows(List<Candidate> options, List<?> rows, boolean choosing) {
        var selected = new ArrayList<Candidate>();
        var additional = new ArrayList<Candidate>();
        for (var candidate : options) {
            var related = rows.stream().filter(r -> sameField(r, candidate)).toList();
            if (related.isEmpty()) {
                additional.add(candidate);
                continue;
            }
            var row = (Map<?, ?>)related.getFirst();
            if (!(row.get("targets") instanceof Map<?, ?> targets) || !inScope(row, candidate)
                    || !targets.values().stream().allMatch(candidate.field().id()::equals)
                    || related.stream().anyMatch(r -> !targets.equals(((Map<?, ?>)r).get("targets"))))
                continue;
            // A checkbox represents exactly one source and target mapping. Retain a chart-specific mapping verbatim.
            var c = candidate.choice();
            var ids = c.targetIds().stream().filter(targets::containsKey).toList();
            selected.add(candidate.withChoice(new FilterChoice(c.label(), c.datasetId(), c.fieldId(), ids)));
        }
        // Authors who ask to choose should see the same candidate range as the model.
        // Automatic suggestions stay compact. Keep existing selections in either mode.
        int limit = choosing ? DIRECTORY_LIMIT : ALTERNATIVE_LIMIT;
        additional.stream().limit(Math.max(0, limit - selected.size())).forEach(selected::add);
        return selected;
    }

    private boolean namesField(Object row, String requested) {
        return row instanceof Map<?, ?> condition && datasets.stream().filter(ds -> ds.id().equals(condition.get("datasetId")))
                .flatMap(ds -> ds.fields().stream()).anyMatch(f -> f.id().equals(condition.get("fieldId")) && requested.equalsIgnoreCase(f.name()));
    }

    private static Plan clarify(Plan p, String fieldName) {
        return new Plan(p.name(), "keep", "keep", List.of(), List.of(), List.of(Translator.get("i18n_ai_filter_unresolved", fieldName)), List.of(), null);
    }

    private static boolean matches(Object row, Candidate candidate) {
        return row instanceof Map<?, ?> r && candidate.choice().datasetId().equals(r.get("datasetId"))
                && candidate.field().id().equals(r.get("fieldId")) && r.get("targets") instanceof Map<?, ?> targets
                && targets.size() == candidate.choice().targetIds().size() && candidate.choice().targetIds().stream()
                .allMatch(id -> candidate.field().id().equals(targets.get(id)));
    }

    static List<FilterField> selectionFields(FilterSelection selection) {
        List<FilterField> input = selection.fields();
        if (input == null) {
            input = List.of(new FilterField(selection.datasetId(), selection.fieldId()));
        } else if (selection.datasetId() != null || selection.fieldId() != null || input.isEmpty() || input.size() > 64) {
            throw AiErrors.error("invalid");
        }
        var fields = new LinkedHashSet<FilterField>();
        for (var field : input) {
            if (field == null || field.datasetId() == null || field.datasetId().isBlank()
                    || field.fieldId() == null || field.fieldId().isBlank()) throw AiErrors.error("invalid");
            fields.add(field);
        }
        return List.copyOf(fields);
    }

    private static FilterField key(FilterChoice choice) {
        return new FilterField(choice.datasetId(), choice.fieldId());
    }

    Plan selected(Plan previous, FilterSelection selection) {
        var fields = selectionFields(selection);
        if (previous.filterChoices() == null || previous.changes() == null || previous.questions() == null
                || previous.questions().size() > 1 || previous.changes().stream().filter(c -> ADD_QUERY.equals(c.op())).count() != 1)
            throw AiErrors.error("scope_changed");
        var options = candidates(previous.changes(), true, QueryIntent.DEFAULT).stream().collect(Collectors.toMap(c -> key(c.choice()), c -> c));
        var newTargets = previous.changes().stream().anyMatch(c -> ADD_QUERY.equals(c.op()) && Boolean.TRUE.equals(c.values().get(NativeChartBindings.INCLUDE_NEW)))
                ? newSources(previous.changes()) : Set.of();
        var offers = new LinkedHashMap<FilterField, Candidate>();
        for (var offer : previous.filterChoices()) {
            var field = key(offer);
            var current = options.get(field);
            if (current == null || !current.choice().label().equals(offer.label())
                    || offer.targetIds().isEmpty() && !newTargets.contains(offer.datasetId())
                    || !current.choice().targetIds().containsAll(offer.targetIds()) || offers.containsKey(field))
                throw AiErrors.error("scope_changed");
            offers.put(field, current.withChoice(offer));
        }
        if (!offers.keySet().containsAll(fields)) throw AiErrors.error("scope_changed");
        var changes = new ArrayList<>(previous.changes());
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!ADD_QUERY.equals(change.op())) continue;
            var old = (List<?>)change.values().get(CONDITIONS);
            var rows = new ArrayList<Object>();
            for (var key : fields) {
                var candidate = offers.get(key);
                var existing = old.stream().filter(r -> matches(r, candidate)).toList();
                if (!existing.isEmpty()) {
                    rows.addAll(existing);
                } else {
                    // Legacy single-field substitutions can inherit a compatible custom control and label.
                    var template = fields.size() == 1 && old.size() == 1 && offers.values().stream().anyMatch(c -> matches(old.getFirst(), c))
                            ? old.getFirst() : null;
                    rows.add(condition(candidate, template instanceof Map<?, ?> prior ? prior : null, null));
                }
            }
            for (var row : old) {
                if (offers.values().stream().noneMatch(option -> matches(row, option))) rows.add(row);
            }
            if (rows.size() > 64) throw AiErrors.error("invalid");
            changes.set(i, withRows(change, rows));
        }
        return withChanges(previous, changes, previous.filterChoices(), List.of());
    }

    private Map<String, Object> condition(Candidate candidate, Map<?, ?> old, Boolean multiple) {
        var f = candidate.field();
        var targets = new LinkedHashMap<String, String>();
        candidate.choice().targetIds().forEach(id -> targets.put(id, f.id()));
        String display = f.deType() == 1 ? "7" : Set.of(2, 3, 4).contains(f.deType()) ? "2" : "0";
        String name = f.name();
        if (old != null) {
            if (old.get("name") instanceof String oldName && !namesField(old, oldName)) name = oldName;
            var compatible = f.deType() == 1 ? Set.of("1", "7") : Set.of(2, 3, 4).contains(f.deType()) ? Set.of("2", "5", "22") : Set.of("0", "8");
            if (old.get("displayType") instanceof String previous && compatible.contains(previous)) display = previous;
        }
        var condition = new LinkedHashMap<String, Object>();
        condition.put("name", name);
        condition.put("datasetId", candidate.choice().datasetId());
        condition.put("fieldId", f.id());
        condition.put("displayType", display);
        condition.put("targets", targets);
        if (Set.of("0", "2").contains(display)) {
            if (old == null) condition.put("multiple", !Boolean.FALSE.equals(multiple));
            else if (old.get("multiple") instanceof Boolean value) condition.put("multiple", value);
        }
        return condition;
    }

    private static NativeChange withRows(NativeChange change, List<?> rows) {
        var values = new LinkedHashMap<>(change.values());
        values.put(CONDITIONS, List.copyOf(rows));
        return new NativeChange(change.op(), change.scope(), change.id(), values, change.relativeTo(), change.place());
    }

    private static Plan withChanges(Plan p, List<NativeChange> changes, List<FilterChoice> choices, List<String> questions) {
        return new Plan(p.name(), p.layout(), p.theme(), p.charts(), p.queries(), questions, p.advice(), p.fontSize(),
                p.placements(), List.copyOf(changes), p.contextReads(), choices);
    }
}
