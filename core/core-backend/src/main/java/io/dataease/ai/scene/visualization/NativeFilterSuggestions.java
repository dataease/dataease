package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.i18n.Translator;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.NativeChartBindings.ADD_QUERY;
import static io.dataease.ai.scene.visualization.NativeChartBindings.CONDITIONS;

/** Candidate identities come from authorized metadata and the current editor layer. No business rows are needed. */
final class NativeFilterSuggestions {
    private static final Pattern TARGET_RESTRICTION = Pattern.compile("仅|僅|只对|只對|只筛|只篩|只作用|只绑定|只綁定|只关联|只關聯|只控制|现有图|現有圖|已有图|已有圖|指定图表|指定圖表|作用于|作用於|排除|除了|\\bonly\\b|\\bexisting charts?\\b|\\bexcept\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEW_TARGET_ONLY = Pattern.compile(
            "(?iu)(?:只对|只對|仅对|僅對|(?:只|仅|僅)(?:绑定|綁定|关联|關聯|控制)|(?:只|仅|僅)?作用[于於])(?:本次|同批|刚刚?|剛剛?)?"
                    + "(?:新建|新增|添加|创建|創建|新)(?:的|的这张|的這張)?(?:数据|資料)?(?:图表|圖表|图|圖)"
                    + "|\\bonly\\s+(?:to\\s+)?(?:the\\s+)?(?:new|newly (?:added|created)) chart\\b");
    private static final Set<Integer> CONTROL_CODES = Set.of(0, 1, 2, 5, 7, 8, 22);
    private static final Set<String> STATIC = Set.of("rich-text", "picture-group", "VQuery");
    private static final Pattern BLANK = Pattern.compile("空(?:白|的)?(?:过滤|筛选|查询|過濾|篩選|查詢)(?:器|组件|組件|控件)|(?:先|暂时|暂|先暂时|暫時|暫)?不(?:绑定|綁定|配置|设置|設置)(?:任何)?(?:筛选|过滤|查询|篩選|過濾|查詢)?(?:字段|条件|欄位|條件)|\\b(?:empty|blank|unbound)\\s+(?:filter|query)(?:\\s+control)?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NEGATED_BLANK = Pattern.compile("不要(?:添加|新增|创建|一个|一個|是|用)?(?:一个|一個)?空|不(?:要|是|想|需要).*?(?:空白|空的)|(?:not|don't|do not|never)\\b.{0,22}\\b(?:blank|empty|unbound)\\b", Pattern.CASE_INSENSITIVE);
    // A guard against silently substituting a filter for an explicitly named field after a model drops its bindings.
    private static final Pattern NAMED_FIELD = Pattern.compile("(?:按(?:照)?|依據|依据)\\s*[「“《‘]?([\\p{L}\\p{N}_ 、，,&-]{1,128}?)[」”》’]?\\s*(?:进行|進行|来|來|做)?(?:过滤|過濾|筛选|篩選)");
    record Intent(Set<Integer> blanks, Map<Integer, List<String>> fieldNames) { }
    private record Candidate(FilterChoice choice, Field field, int uses) { }
    private final Open opening;
    private final List<Dataset> datasets;
    private final Set<String> denied;
    private final Set<String> nativeTargets;

    NativeFilterSuggestions(Open opening, List<Dataset> datasets, List<String> denied) {
        this.opening = opening;
        this.datasets = datasets;
        this.denied = Set.copyOf(denied);
        this.nativeTargets = opening.nativeEdit() == null || opening.nativeEdit().items() == null ? null : opening.nativeEdit().items().stream()
                .filter(item -> "UserView".equals(item.kind()) && !STATIC.contains(Objects.toString(item.chartType(), ""))
                        && (item.values() == null || !Boolean.FALSE.equals(item.values().get("/isShow"))))
                .map(NativeItem::id).collect(Collectors.toSet());
    }

    boolean eligible(Component c) {
        return (nativeTargets == null || nativeTargets.contains(c.id())) && !denied.contains(c.id()) && !Boolean.FALSE.equals(c.filterTarget())
                && c.datasetId() != null
                && !c.datasetId().isBlank() && !STATIC.contains(Objects.toString(c.type(), ""))
                && (Boolean.TRUE.equals(c.filterTarget()) || c.fieldIds() != null && !c.fieldIds().isEmpty());
    }

    private List<Candidate> candidates(List<NativeChange> changes, boolean includeMeasures) {
        // Bind the dataset that will exist when the proposal is applied.
        var excluded = new HashSet<String>();
        for (var change : changes) if (NativeStructureEdits.DELETE.equals(change.op())
                || "canvasViewInfo".equals(change.scope()) && change.values() != null && change.values().containsKey("/tableId")
                || "componentData".equals(change.scope()) && change.values() != null && Boolean.FALSE.equals(change.values().get("/isShow"))) {
            excluded.add(change.id());
        }
        var groups = Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream()
                .filter(this::eligible).filter(c -> !excluded.contains(c.id())).collect(Collectors.groupingBy(Component::datasetId));
        var future = futureBinding(changes);
        var options = new ArrayList<Candidate>();
        for (var ds : datasets) {
            var charts = groups.get(ds.id());
            if (charts == null && !ds.id().equals(future.get("datasetId"))) continue;
            if (charts == null) charts = List.of();
            var targetIds = charts.stream().map(Component::id).sorted().toList();
            var uses = new HashMap<String, Integer>();
            if (ds.id().equals(future.get("datasetId")) && future.get("axes") instanceof Map<?, ?> axes) {
                for (var axis : axes.values()) {
                    if (axis instanceof List<?> refs)
                        for (var fieldId : refs) if (fieldId instanceof String id) uses.put(id, 1);
                }
            }
            for (var chart : charts) if (chart.fieldIds() != null)
                new HashSet<>(chart.fieldIds()).forEach(id -> uses.merge(id, 1, Integer::sum));
            for (var field : ds.fields()) {
                if (!NativeChartBindings.queryField(field) || !includeMeasures && !"d".equalsIgnoreCase(field.groupType())
                        || field.name() == null || field.name().isBlank() || field.name().length() > 128
                        || field.deType() < 0 || field.deType() > 4) continue;
                options.add(new Candidate(new FilterChoice(field.name()+" · "+ds.name(), ds.id(), field.id(), targetIds), field, uses.getOrDefault(field.id(), 0)));
            }
        }
        // Prefer dimensions already used across charts, then the greatest number of compatible targets.
        options.sort(Comparator.comparingInt(Candidate::uses).reversed()
                .thenComparing(Comparator.comparingInt((Candidate c) -> c.choice().targetIds().size()).reversed())
                .thenComparing(c -> c.choice().datasetId()).thenComparing(c -> c.choice().fieldId()));
        return options;
    }

    List<Map<String, Object>> modelDirectory(java.util.function.Function<String, String> dataset,
                                            java.util.function.Function<String, String> field) {
        return candidates(List.of(), false).stream().limit(12).map(c -> Map.<String, Object>of("name", c.field().name(),
                "datasetId", dataset.apply(c.choice().datasetId()), "fieldId", field.apply(c.field().id()),
                "targetCount", c.choice().targetIds().size(), "boundChartCount", c.uses())).toList();
    }

    /** Normalize the generic VQuery factory only on newly decoded model answers; older receipts keep their exact shape. */
    Intent normalize(JsonNode object) {
        var keepBlank = new HashSet<Integer>();
        var fieldNames = new HashMap<Integer, List<String>>();
        var changes = object.has("changes") && object.get("changes").isArray() ? object.get("changes") : List.of(object);
        int index = 0;
        for (var entry : changes) {
            if (entry instanceof ObjectNode change && change.get("values") instanceof ObjectNode values) {
                if (NativeComponentAdditions.OP.equals(change.path("op").asText()) && "VQuery".equals(values.path("/component").asText())
                        && "VQuery".equals(values.path("/innerType").asText())) {
                    change.put("op", ADD_QUERY);
                    values.remove(List.of("/component", "/innerType"));
                    if (!values.has(CONDITIONS)) values.putArray(CONDITIONS);
                }
                if (!ADD_QUERY.equals(change.path("op").asText())) continue;
                if (values.has(NativeChartBindings.INCLUDE_NEW))
                    throw new InvalidAnswer("Query target capabilities are calculated by the editor.");
                var named = values.remove("/requestedFields");
                var single = values.remove("/requestedField");
                if (named != null) {
                    if (single != null || !named.isArray() || named.isEmpty() || named.size() > 64)
                        throw new InvalidAnswer("Use /requestedFields with one to 64 field names quoted from this request.");
                    var names = new LinkedHashSet<String>();
                    for (var name : named) names.add(quotedField(name));
                    fieldNames.put(index, List.copyOf(names));
                } else if (single != null) {
                    fieldNames.put(index, requestedNames(quotedField(single)));
                }
                if (fieldNames.containsKey(index) && !values.has(CONDITIONS)) values.putArray(CONDITIONS);
                if (values.path(CONDITIONS).isArray()) {
                    for (var row : values.path(CONDITIONS)) {
                        if ((opening.components() == null || opening.components().isEmpty())
                                && !restrictsFutureTargets()
                                && row.path("targets").isObject() && row.path("targets").isEmpty()) {
                            // This permits only a provisional row. Batch validation still requires a real same-source data chart.
                            values.put(NativeChartBindings.INCLUDE_NEW, true);
                        }
                        var code = row.path("displayType");
                        if (row instanceof ObjectNode condition && code.isIntegralNumber() && code.canConvertToInt()
                                && CONTROL_CODES.contains(code.intValue())) condition.put("displayType", code.asText());
                    }
                }
                if (values.has("/emptyRequest")) {
                    JsonNode quote = values.remove("/emptyRequest");
                    if (!fieldNames.containsKey(index) && quote.isTextual() && explicitBlank(quote.textValue()) && values.path(CONDITIONS).isArray()
                            && values.path(CONDITIONS).isEmpty()) keepBlank.add(index);
                    else throw new InvalidAnswer("Use /emptyRequest only with an exact phrase explicitly requesting a blank or unbound filter. Otherwise omit it and supply the requested conditions or automatic matching.");
                }
                index++;
            }
        }
        if (index == 1) {
            var name = NAMED_FIELD.matcher(Objects.toString(opening.purpose(), ""));
            if (name.find()) {
                var names = requestedNames(name.group(1).strip());
                if (!fieldNames.containsKey(0) || names.containsAll(fieldNames.get(0))) fieldNames.put(0, names);
            }
        }
        return new Intent(keepBlank, fieldNames);
    }

    private String quotedField(JsonNode name) {
        if (!name.isTextual() || name.textValue().isBlank() || name.textValue().length() > 128
                || !Objects.toString(opening.purpose(), "").contains(name.textValue()))
            throw new InvalidAnswer("Quote each filter field name exactly as it appears in the author's request.");
        return name.textValue();
    }

    private boolean explicitBlank(String quote) {
        String request = Objects.toString(opening.purpose(), "");
        return !quote.isBlank() && quote.length() <= 200 && request.contains(quote)
                && BLANK.matcher(quote).find() && !NEGATED_BLANK.matcher(request).find();
    }

    Plan bind(Plan plan, Intent intent, Plan pending) {
        if (plan.changes() == null || plan.changes().stream().noneMatch(c -> ADD_QUERY.equals(c.op()))) return plan;
        var options = candidates(plan.changes(), !intent.fieldNames().isEmpty());
        var changes = new ArrayList<>(plan.changes());
        long queryCount = changes.stream().filter(change -> ADD_QUERY.equals(change.op())).count();
        List<?> previousRows = List.of();
        if (queryCount == 1 && pending != null && pending.changes() != null && pending.questions().isEmpty()) {
            var previous = pending.changes().stream().filter(c -> ADD_QUERY.equals(c.op())).toList();
            if (previous.size() == 1 && previous.getFirst().values().get(CONDITIONS) instanceof List<?> bound)
                previousRows = bound;
        }
        int queryIndex = 0;
        List<Candidate> offered = List.of();
        List<String> questions = plan.questions();
        var eligible = Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream()
                .filter(this::eligible).map(Component::id).collect(Collectors.toSet());
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!ADD_QUERY.equals(change.op())) continue;
            var rows = (List<?>)change.values().get(CONDITIONS);
            var names = intent.fieldNames().getOrDefault(queryIndex, List.of());
            String requested = names.isEmpty() ? null : String.join("、", names);
            if (intent.blanks().contains(queryIndex++) && rows.isEmpty()) continue;
            if (requested == null && rows.isEmpty() && change.values().containsKey("/placement") && !previousRows.isEmpty()) {
                rows = previousRows;
                changes.set(i, withRows(change, rows));
            }
            for (var row : rows) if (!(row instanceof Map<?, ?> fields) || !(fields.get("targets") instanceof Map<?, ?> targets)
                    || !eligible.containsAll(targets.keySet()))
                throw new InvalidAnswer("Use an authorized, visible data chart on the current editor layer as a filter target.");
            var scoped = scopedCandidates(options, requested).stream()
                    .filter(c -> "d".equalsIgnoreCase(c.field().groupType()) || names.stream().anyMatch(c.field().name()::equalsIgnoreCase))
                    .toList();
            if (requested == null) {
                if (rows.isEmpty()) {
                    if (scoped.isEmpty()) return new Plan(plan.name(), "keep", "keep", List.of(), List.of(),
                            List.of(Translator.get("i18n_ai_filter_no_match")), List.of(), null);
                    rows = List.of(condition(scoped.getFirst(), null));
                    changes.set(i, withRows(change, rows));
                }
                offered = choicesForRows(scoped, rows);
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
                if (supplied.isEmpty()) bound.add(condition(matching.getFirst(), null));
                else bound.addAll(supplied);
            }
            if (bound.size() > 64) throw new InvalidAnswer("Return at most 64 filter conditions.");
            if (!bound.equals(rows)) changes.set(i, withRows(change, bound));
            if (ambiguous.isEmpty()) {
                offered = choicesForRows(scoped, bound);
            } else {
                // Keep the other requested conditions in the authenticated template while the author picks the source.
                offered = choicesForRows(ambiguous, bound);
                questions = List.of(Translator.get("i18n_ai_filter_choose_source", requested));
            }
        }
        includeNewTargets(changes, options);
        var choices = queryCount == 1 && offered.size() > 1 ? offered.stream().map(Candidate::choice).toList() : null;
        return withChanges(plan, changes, choices, questions);
    }

    private void includeNewTargets(List<NativeChange> changes, List<Candidate> options) {
        String request = Objects.toString(opening.purpose(), "");
        if (restrictsFutureTargets()
                || Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream().filter(this::eligible)
                .anyMatch(c -> c.title() != null && !c.title().isBlank() && request.contains(c.title()))) return;
        for (int i = 0; i < changes.size(); i++) {
            var change = changes.get(i);
            if (!ADD_QUERY.equals(change.op()) || !(change.values().get(CONDITIONS) instanceof List<?> rows) || rows.isEmpty()) continue;
            // The late-created chart has no component ID yet. Only extend exact, whole-dataset mappings.
            if (!rows.stream().allMatch(row -> options.stream().anyMatch(c -> matches(row, c)))
                    || rows.stream().noneMatch(row -> hasNewChart(changes, (String)((Map<?, ?>)row).get("datasetId")))) continue;
            var values = new LinkedHashMap<>(change.values());
            values.put(NativeChartBindings.INCLUDE_NEW, true);
            changes.set(i, new NativeChange(change.op(), change.scope(), change.id(), values, change.relativeTo(), change.place()));
        }
    }

    private boolean restrictsFutureTargets() {
        if (opening.filterChoice() != null) return false; // The source receipt has already fixed the offered target scope.
        String text = Objects.toString(opening.purpose(), "");
        if (!TARGET_RESTRICTION.matcher(text).find()) return false;
        if (opening.components() != null && !opening.components().isEmpty()) return true;
        // Remove only a positive reference to the newly created chart. Any additional limitation stays in force.
        var named = NEW_TARGET_ONLY.matcher(text);
        return !named.find() || TARGET_RESTRICTION.matcher(named.replaceFirst("")).find();
    }

    private Map<?, ?> futureBinding(List<NativeChange> changes) {
        if (opening.components() != null && !opening.components().isEmpty()
                || restrictsFutureTargets()) return Map.of();
        return NativeChartBindings.soleChartBinding(changes);
    }

    private static boolean hasNewChart(List<NativeChange> changes, String dataset) {
        return changes.stream().anyMatch(c -> NativeComponentAdditions.OP.equals(c.op()) && c.values() != null
                && "UserView".equals(c.values().get("/component"))
                && c.values().get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> binding
                && dataset.equals(binding.get("datasetId")) && binding.get("axes") instanceof Map<?, ?> axes && !axes.isEmpty());
    }

    private List<String> requestedNames(String text) {
        if (datasets.stream().flatMap(ds -> ds.fields().stream()).anyMatch(f -> text.equalsIgnoreCase(f.name())))
            return List.of(text);
        var names = Arrays.stream(text.split("(?:、|，|,|以及|和|与|與|及|&|(?i:\\band\\b))"))
                .map(String::strip).filter(name -> !name.isEmpty()).distinct().toList();
        return names.isEmpty() ? List.of(text) : names;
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

    private static List<Candidate> choicesForRows(List<Candidate> options, List<?> rows) {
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
            selected.add(new Candidate(new FilterChoice(c.label(), c.datasetId(), c.fieldId(), ids), candidate.field(), candidate.uses()));
        }
        // Keep every selected entry representable even when the regular five suggestions are full.
        additional.stream().limit(Math.max(0, 5 - selected.size())).forEach(selected::add);
        return selected;
    }

    private boolean namesField(Object row, String requested) {
        return row instanceof Map<?, ?> condition && datasets.stream().filter(ds -> ds.id().equals(condition.get("datasetId")))
                .flatMap(ds -> ds.fields().stream()).anyMatch(f -> f.id().equals(condition.get("fieldId")) && requested.equalsIgnoreCase(f.name()));
    }

    private List<Candidate> scopedCandidates(List<Candidate> options, String name) {
        String request = Objects.toString(opening.purpose(), "");
        var charts = Objects.requireNonNullElse(opening.components(), List.<Component>of()).stream().filter(this::eligible)
                .filter(c -> c.title() != null && !c.title().isBlank() && !c.title().equalsIgnoreCase(name) && request.contains(c.title()))
                .map(Component::id).collect(Collectors.toSet());
        var namedSources = datasets.stream().filter(ds -> ds.name() != null && !ds.name().isBlank()
                && !ds.name().equalsIgnoreCase(name) && request.contains(ds.name())).map(Dataset::id).collect(Collectors.toSet());
        var matching = new ArrayList<Candidate>();
        for (var candidate : options) {
            var c = candidate.choice();
            if (!namedSources.isEmpty() && !namedSources.contains(c.datasetId())) continue;
            if (charts.isEmpty()) matching.add(candidate);
            else {
                var targets = c.targetIds().stream().filter(charts::contains).toList();
                if (!targets.isEmpty()) matching.add(new Candidate(new FilterChoice(c.label(), c.datasetId(), c.fieldId(), targets), candidate.field(), candidate.uses()));
            }
        }
        return matching;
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
        var options = candidates(previous.changes(), true).stream().collect(Collectors.toMap(c -> key(c.choice()), c -> c));
        var offers = new LinkedHashMap<FilterField, Candidate>();
        for (var offer : previous.filterChoices()) {
            var field = key(offer);
            var current = options.get(field);
            if (current == null || !current.choice().label().equals(offer.label())
                    || offer.targetIds().isEmpty() && (!current.choice().targetIds().isEmpty()
                    || !offer.datasetId().equals(futureBinding(previous.changes()).get("datasetId"))
                    || previous.changes().stream().noneMatch(c -> ADD_QUERY.equals(c.op()) && Boolean.TRUE.equals(c.values().get(NativeChartBindings.INCLUDE_NEW))))
                    || !current.choice().targetIds().containsAll(offer.targetIds()) || offers.containsKey(field))
                throw AiErrors.error("scope_changed");
            offers.put(field, new Candidate(offer, current.field(), current.uses()));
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
                    rows.add(condition(candidate, template));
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

    private Map<String, Object> condition(Candidate candidate, Object template) {
        var f = candidate.field();
        var targets = new LinkedHashMap<String, String>();
        candidate.choice().targetIds().forEach(id -> targets.put(id, f.id()));
        String display = f.deType() == 1 ? "7" : Set.of(2, 3, 4).contains(f.deType()) ? "2" : "0";
        String name = f.name();
        if (template instanceof Map<?, ?> old) {
            if (old.get("name") instanceof String oldName && !namesField(old, oldName)) name = oldName;
            var compatible = f.deType() == 1 ? Set.of("1", "7") : Set.of(2, 3, 4).contains(f.deType()) ? Set.of("2", "5", "22") : Set.of("0", "8");
            if (old.get("displayType") instanceof String previous && compatible.contains(previous)) display = previous;
        }
        return Map.of("name", name, "datasetId", candidate.choice().datasetId(), "fieldId", f.id(),
                "displayType", display, "targets", targets);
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
