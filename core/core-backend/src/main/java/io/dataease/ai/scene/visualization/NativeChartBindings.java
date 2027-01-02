package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Binding identifiers come from the current authorization snapshot, never from model-supplied field objects. */
final class NativeChartBindings {
    private static final Set<String> AXES = Set.of("/xAxis", "/xAxisExt", "/yAxis", "/yAxisExt", "/extStack",
            "/extBubble", "/extLabel", "/extTooltip", "/drillFields", "/extColor", "/flowMapStartName", "/flowMapEndName", "/sortPriority");
    static Set<String> axisPaths() { return AXES; }
    Map<String,Object> sourceAxes(io.dataease.api.ai.conversation.AiVisualizationDtos.Component component) {
        return sources.stream().filter(ds -> ds.id().equals(component.datasetId())).findFirst()
                .map(ds -> NativeChartSpec.sourceAxes(component,ds,this::fieldAlias)).orElseGet(Map::of);
    }

    List<Dataset> sources() { return sources; }
    String datasetAlias(String id) { return datasets.get(id); }
    String nativeDataset(String alias) { return translate(alias, datasets, false); }
    String nativeField(String alias) { return translate(alias, fields, false); }

    private static final Pattern QUERY = Pattern.compile("/propValue/(?:0|[1-9][0-9]*)/(dataset/id|field/id|displayId|sortId|treeDatasetId|treeFieldList|checkedFields|checkedFieldsMap(?:ArrNum|Arr|StartNum|EndNum|Start|End)?)");
    private final Map<String, String> datasets = new LinkedHashMap<>();
    private final Map<String, String> fields = new LinkedHashMap<>();
    private final Map<String, String> ids = new HashMap<>();
    private final Map<String, Set<String>> allowed = new HashMap<>();
    private final Map<String,Integer> fieldTypes = new HashMap<>();
    private final List<Dataset> sources;
    private final Set<String> unavailableQueryFields = new HashSet<>();

    // Mirrors the native VQuery field picker. These fields remain available for ordinary chart bindings.
    static boolean queryField(io.dataease.api.ai.conversation.AiVisualizationDtos.Field field) {
        return !"-1".equals(field.id()) && !field.agg() && !field.parameterized();
    }

    NativeChartBindings(List<Dataset> sources) {
        this.sources = sources;
        for (var source : sources) {
            String token = "d" + (datasets.size() + 1);
            datasets.put(source.id(), token);
            ids.put(token, source.id());
            var members = new HashSet<String>();
            for (var field : source.fields()) {
                String alias = fields.computeIfAbsent(field.id(), ignored -> "f" + (fields.size() + 1));
                ids.put(alias, field.id());
                members.add(field.id());
                fieldTypes.put(field.id(), field.deType());
                if (!queryField(field)) unavailableQueryFields.add(field.id());
            }
            allowed.put(source.id(), members);
        }
    }

    private final Map<String,String> externalVariables = new LinkedHashMap<>();
    private final Map<String,String> variableSources = new HashMap<>();
    private final List<Map<String,String>> variableNames = new ArrayList<>();

    void externalParameters(Map<String,Object> snapshot) {
        if (!(snapshot.get("variables") instanceof List<?> list)) return;
        for (Object item : list) {
            if (!(item instanceof Map<?,?> v) || !(v.get("dataset") instanceof String ds) || !datasets.containsKey(ds)
                    || !(v.get("id") instanceof String id) || externalVariables.containsKey(id)) continue;
            String alias = "p" + (1+externalVariables.size());
            externalVariables.put(id,alias);
            variableSources.put(id,ds);
            ids.put(alias,id);
            variableNames.add(Map.of("id",alias,"dataset",datasets.get(ds),"name",Objects.toString(v.get("name"),"")));
        }
    }

    List<Map<String,String>> externalVariableNames() { return variableNames; }
    String fieldAlias(String id) { return fields.getOrDefault(id,externalVariables.get(id)); }

    List<?> directory() {
        return sources.stream().map(source -> Map.of("id", datasets.get(source.id()), "name", source.name(),
                "fields", source.fields().stream().map(field -> {
                    var hint = new LinkedHashMap<String, Object>();
                    hint.put("id", fields.get(field.id()));
                    hint.put("name", field.name());
                    hint.put("role", Objects.toString(field.groupType(), ""));
                    hint.put("type", field.deType());
                    if ("-1".equals(field.id())) hint.put("recordCount", true);
                    if (field.agg()) hint.put("aggregate", true);
                    return hint;
                }).toList())).toList();
    }

    private static String key(String scope, String path) {
        if ("canvasStyleData".equals(scope) && NativeOuterParameters.PATH.equals(path)) return "outerParams";
        if ("canvasViewInfo".equals(scope)) {
            if (NativePivotFormulas.PATH.equals(path)) return "pivotFormulas";
            if ("/tableId".equals(path)) return "dataset";
            if (NativeVisualRows.chartRows(path)) return "ruleRows";
            if ("/customFilter".equals(path)) return "filterTree";
            if ("/linkages".equals(path)) return "linkages";
            if ("/linkageActive".equals(path)) return "linkageActive";
            if (AXES.contains(path)) return "axis";
        }
        if ("componentData".equals(scope)) {
            if ("/conditions".equals(path)) return "conditions";
            var match = QUERY.matcher(path);
            if (match.matches()) return match.group(1);
        }
        return "";
    }

    Object convert(String scope, String path, Object value, boolean encode, Function<String, String> component) {
        String kind = key(scope, path);
        if (kind.isEmpty() || value == null) return value;
        Function<Object,String> dataset = v -> translate(v, datasets, encode);
        Function<Object,String> field = v -> translate(v, fields, encode);
        Function<Object,String> chart = v -> v instanceof String s ? component.apply(s) : null;
        try {
            return switch (kind) {
                case "dataset" -> "".equals(value) ? "" : required(dataset.apply(value));
                case "dataset/id", "treeDatasetId" -> required(dataset.apply(value));
                case "field/id", "displayId", "sortId" -> required(field.apply(value));
                case "axis", "treeFieldList", "checkedFields" -> {
                    if (!(value instanceof List<?> list)) throw invalid();
                    yield list.stream().map(v -> required(("checkedFields".equals(kind) ? chart : field).apply(v))).toList();
                }
                case "outerParams" -> NativeOuterParameters.convert(value,chart, v -> {
                    String normal = field.apply(v);
                    return normal == null ? translate(v,externalVariables,encode) : normal;
                });
                case "pivotFormulas" -> NativePivotFormulas.convert(value,field,encode);
                case "ruleRows" -> NativeVisualRows.mapReferences(value, id -> required(field.apply(id)));
                case "linkages" -> linkages(value, chart, field);
                case "linkageActive" -> value;
                case "filterTree" -> NativeFilterTree.convert(value, field, encode);
                case "conditions" -> queryConditions(value, dataset, field, chart);
                case "checkedFieldsMapArr", "checkedFieldsMapArrNum" -> {
                    if (!(value instanceof Map<?,?> map) || map.size() > 128) throw invalid();
                    var result = new LinkedHashMap<String, List<String>>();
                    map.forEach((k,v) -> {
                        if (!(v instanceof List<?> ids) || ids.size() > 64) throw invalid();
                        result.put(required(chart.apply(k)), ids.stream().map(id -> required(field.apply(id))).toList());
                    });
                    yield result;
                }
                case "checkedFieldsMap", "checkedFieldsMapStart", "checkedFieldsMapEnd", "checkedFieldsMapStartNum", "checkedFieldsMapEndNum" -> {
                    yield references(value, chart, field);
                }
                default -> throw invalid();
            };
        } catch (InvalidAnswer unavailable) {
            if (encode) return null;
            throw unavailable;
        }
    }

    static final String ADD_QUERY = "addQuery";
    static final String INCLUDE_NEW = "/includeNewCharts";
    static final String CONDITIONS = "/conditions";

    static Map<?, ?> soleChartBinding(List<NativeChange> changes) {
        var bindings = newChartBindings(changes);
        return bindings.size() == 1 ? bindings.getFirst() : Map.of();
    }

    static List<Map<?, ?>> newChartBindings(List<NativeChange> changes) {
        var bindings = new ArrayList<Map<?, ?>>();
        for (var change : changes) {
            var values = change.values();
            if (!NativeComponentAdditions.OP.equals(change.op()) || values == null || !"UserView".equals(values.get("/component"))
                    || Set.of("rich-text", "picture-group").contains(Objects.toString(values.get("/innerType"), ""))
                    || !(values.get(NativeComponentAdditions.BINDINGS) instanceof Map<?, ?> binding)
                    || !(binding.get("datasetId") instanceof String) || !(binding.get("axes") instanceof Map<?, ?> axes)
                    || axes.values().stream().noneMatch(refs -> refs instanceof List<?> list && !list.isEmpty())) continue;
            bindings.add(binding);
        }
        return bindings;
    }

    static void requireQueryAddition(NativeChange change) {
        if (!ADD_QUERY.equals(change.op()) || !"componentData".equals(change.scope()) || change.id() != null
                || change.place() != null || change.relativeTo() != null || change.values() == null
                || !Set.of(CONDITIONS,NativeStructureEdits.PLACEMENT,"/name",INCLUDE_NEW).containsAll(change.values().keySet())
                || change.values().containsKey(INCLUDE_NEW) && !Boolean.TRUE.equals(change.values().get(INCLUDE_NEW))
                || change.values().containsKey("/name") && !(change.values().get("/name") instanceof String name && !name.isBlank() && name.length()<=100 && name.chars().noneMatch(Character::isISOControl))
                || !(change.values().get(CONDITIONS) instanceof List<?>))
            throw new InvalidAnswer("Use addQuery with scope componentData and values containing /conditions. To insert at the top, set /placement to top in values. Use the editor's automatic sizing; omit raw grid coordinates and IDs.");
        NativeStructureEdits.placement(change.values());
    }

    static List<Map<?,?>> queryConditions(Object value, Function<Object,String> dataset, Function<Object,String> field,
                                          Function<Object,String> chart) {
        if (!(value instanceof List<?> list) || list.size() > 64) throw invalid();
        var result = new ArrayList<Map<?,?>>();
        for (var entry : list) {
            if (!(entry instanceof Map<?,?> item)) throw invalid();
            if (item.keySet().equals(Set.of("index")) && item.get("index") instanceof Integer) {
                result.add(item);
            } else {
                if (!Set.of("name", "displayType", "datasetId", "fieldId", "targets", "multiple", "defaults", "relativeRange", "retainIndex").containsAll(item.keySet())
                        || !(item.get("name") instanceof String name) || name.isBlank() || name.length() > 128
                        || !(item.get("displayType") instanceof String type) || type.length() > 3) throw invalid();
                var row = new LinkedHashMap<String,Object>();
                row.put("name", name);
                row.put("displayType", type);
                row.put("datasetId", required(dataset.apply(item.get("datasetId"))));
                row.put("fieldId", required(field.apply(item.get("fieldId"))));
                row.put("targets", references(item.get("targets"), chart, field));
                NativeQueryDefaults.copy(item, type, row);
                if (item.containsKey("retainIndex")) {
                    if (!(item.get("retainIndex") instanceof Integer index) || index < 0) throw NativeQueryReuse.invalid();
                    row.put("retainIndex", index);
                }
                result.add(row);
            }
        }
        return result;
    }

    private List<Map<String,Object>> linkages(Object value, Function<Object,String> chart, Function<Object,String> field) {
        if (!(value instanceof List<?> list) || list.size() > 128) throw invalid();
        var result = new ArrayList<Map<String,Object>>();
        var targets = new HashSet<String>();
        for (var item : list) {
            if (!(item instanceof Map<?,?> row) || !row.keySet().equals(Set.of("targetId", "active", "fields"))
                    || !(row.get("active") instanceof Boolean active) || !(row.get("fields") instanceof List<?> pairs)
                    || pairs.size() > 64 || active && pairs.isEmpty()) throw invalid();
            String target = required(chart.apply(row.get("targetId")));
            if (!targets.add(target)) throw invalid();
            var mapped = new ArrayList<Map<String,String>>();
            for (var pair : pairs) {
                if (!(pair instanceof Map<?,?> fields) || !fields.keySet().equals(Set.of("sourceField", "targetField"))) throw invalid();
                var entry = Map.of("sourceField", required(field.apply(fields.get("sourceField"))),
                        "targetField", required(field.apply(fields.get("targetField"))));
                if (mapped.contains(entry)) throw invalid();
                mapped.add(entry);
            }
            result.add(Map.of("targetId", target, "active", active, "fields", mapped));
        }
        return result;
    }

    private static Map<String,String> references(Object value, Function<Object,String> chart, Function<Object,String> field) {
        if (!(value instanceof Map<?,?> map) || map.size() > 128) throw invalid();
        var result = new LinkedHashMap<String,String>();
        map.forEach((k,v) -> result.put(required(chart.apply(k)), "".equals(v) ? "" : required(field.apply(v))));
        return result;
    }

    private String translate(Object value, Map<String,String> domain, boolean encode) {
        if (!(value instanceof String key)) return null;
        if (encode) return domain.get(key);
        String id = ids.get(key);
        return id != null && key.equals(domain.get(id)) ? id : null;
    }

    void validate(List<NativeChange> changes, Map<String, String> chartSources, Map<String, String> chartTypes,
                  Map<String, Map<String, Object>> conditionValues, Map<String,Object> originalFilters) {
        NativeOuterParameters.selected(changes);
        var newTargetSources = new HashSet<Object>();
        boolean targetsAdditions = changes.stream().anyMatch(c -> ADD_QUERY.equals(c.op()) && Boolean.TRUE.equals(c.values().get(INCLUDE_NEW)));
        for (var binding : targetsAdditions ? newChartBindings(changes) : List.<Map<?, ?>>of()) {
            var source = binding.get("datasetId");
            var fields = allowed.get(source);
            var axes = (Map<?, ?>) binding.get("axes");
            if (fields == null || !axisPaths().containsAll(axes.keySet())
                    || axes.values().stream().anyMatch(ids -> !(ids instanceof List<?> refs) || !fields.containsAll(refs))) throw invalid();
            newTargetSources.add(source);
        }
        var targetSources = new HashMap<>(chartSources);
        var conditions = new HashMap<String, Map<String, Object>>();
        var finalTypes = new HashMap<>(chartTypes);
        for (var change : changes) {
            if ("canvasViewInfo".equals(change.scope()) && change.values() != null && change.values().get("/type") instanceof String type)
                finalTypes.put(change.id(), type);
        }
        for (var change : changes) {
            if (change.values() == null) continue;
            if ("canvasViewInfo".equals(change.scope()) && change.values().containsKey("/tableId")) {
                String id = Objects.toString(change.values().get("/tableId"), "");
                if (!allowed.containsKey(id) && !(id.isEmpty() && Set.of("rich-text","picture-group").contains(Objects.toString(finalTypes.get(change.id()), "")))) throw invalid();
                targetSources.put(change.id(), id);
            } else if ("componentData".equals(change.scope()) && !ADD_QUERY.equals(change.op())) {
                conditions.computeIfAbsent(change.id(), ignored -> new HashMap<>()).putAll(change.values());
            }
        }
        for (var change : changes) {
            if (change.values() == null) continue;
            for (var entry : change.values().entrySet()) {
                String path = entry.getKey();
                String kind = key(change.scope(), path);
                Object value = entry.getValue();
                if ("axis".equals(kind)) {
                    if (!(value instanceof List<?> list)) throw invalid();
                    for (var id : list) verifyField(targetSources.get(change.id()), id);
                } else if ("outerParams".equals(kind)) {
                    var entries = ((Map<?,?>)value).get("edits");
                    if (entries instanceof List<?> edits) for (Object row : edits) {
                        for (String operation : List.of("targets","removeTargets")) {
                            if (!(((Map<?,?>)row).get(operation) instanceof List<?> targets)) continue;
                            for (Object item : targets) {
                                var target = (Map<?,?>)item;
                                if (target.get("chart") instanceof String id) {
                                    if (chartSources.get(id) == null || !allowed.containsKey(chartSources.get(id))) throw invalid();
                                    if (target.containsKey("field") && !Objects.equals(chartSources.get(id),variableSources.get(target.get("field"))))
                                        verifyField(chartSources.get(id),target.get("field"));
                                } else if (!(target.get("filter") instanceof String filter) || !conditionValues.containsKey(filter)) throw invalid();
                            }
                        }
                    }
                } else if ("ruleRows".equals(kind)) {
                    String source = targetSources.get(change.id());
                    NativeVisualRows.mapReferences(value, id -> {
                        verifyField(source, id);
                        return (String) id;
                    });
                    if (!Objects.equals(source, chartSources.get(change.id())) && ((List<?>) value).stream().anyMatch(Integer.class::isInstance)) {
                        throw invalid();
                    }
                } else if ("linkages".equals(kind) || "linkageActive".equals(kind)) {
                    NativeJumpRules.requireInteractions(changes);
                    if ("linkageActive".equals(kind)) continue;
                    for (var row : linkages(value, id -> id instanceof String s && chartSources.containsKey(s) ? s : null,
                            id -> id instanceof String s && fields.containsKey(s) ? s : null)) {
                        if (change.id().equals(row.get("targetId"))) throw invalid();
                        for (Object pair : (List<?>) row.get("fields")) {
                            Map<?,?> mapping = (Map<?,?>) pair;
                            verifyField(chartSources.get(change.id()), mapping.get("sourceField"));
                            verifyField(chartSources.get(row.get("targetId")), mapping.get("targetField"));
                            if (!compatible(fieldTypes.get(mapping.get("sourceField")), fieldTypes.get(mapping.get("targetField"))))
                                throw new InvalidAnswer("联动的来源字段和目标字段类型不兼容，请核对数据集与字段类型。");
                        }
                    }
                } else if ("filterTree".equals(kind)) {
                    String source = targetSources.get(change.id());
                    NativeFilterTree.validate(value, originalFilters.get(change.id()), id -> {
                        verifyField(source, id);
                        return (String) id;
                    }, fieldTypes::get, Objects.equals(source, chartSources.get(change.id())));
                } else if ("conditions".equals(kind)) {
                    boolean added = ADD_QUERY.equals(change.op());
                    if (!added && conditions.get(change.id()).keySet().stream().anyMatch(p -> p.startsWith("/propValue/"))) throw invalid();
                    var original = added ? List.of() : conditionValues.getOrDefault(change.id(), Map.of()).get(CONDITIONS);
                    if (!(value instanceof List<?> rows) || !(original instanceof List<?> old)) throw invalid();
                    var kept = new HashSet<Integer>();
                    for (var row : rows) {
                        if (!(row instanceof Map<?,?> item)) throw invalid();
                        if (item.get("index") instanceof Integer index) {
                            if (index < 0 || index >= old.size() || !kept.add(index)) throw invalid();
                        } else {
                            verifyField(item.get("datasetId"), item.get("fieldId"));
                            if (item.containsKey("retainIndex") && (added || !(item.get("retainIndex") instanceof Integer index)
                                    || index < 0 || index >= old.size() || !kept.add(index)
                                    || !NativeQueryReuse.matches(conditionValues.get(change.id()), index, item)))
                                throw NativeQueryReuse.invalid();
                            if (!(item.get("targets") instanceof Map<?,?> targets)) throw invalid();
                            targets.forEach((chart,field) -> verifyField(targetSources.get(chart), field));
                            verifyNewCondition(item, targets, added && Boolean.TRUE.equals(change.values().get(INCLUDE_NEW))
                                    && newTargetSources.contains(item.get("datasetId")));
                        }
                    }
                } else if ("checkedFields".equals(kind)) {
                    if (!(value instanceof List<?> list) || !targetSources.keySet().containsAll(list)) throw invalid();
                } else if (kind.startsWith("checkedFieldsMap")) {
                    if (!(value instanceof Map<?,?> map)) throw invalid();
                    map.forEach((chart,field) -> {
                        if (!targetSources.containsKey(chart)) throw invalid();
                        if (field instanceof List<?> refs) refs.forEach(id -> verifyField(targetSources.get(chart), id));
                        else if (!"".equals(field)) verifyField(targetSources.get(chart), field);
                    });
                } else if (Set.of("field/id","displayId","sortId","dataset/id","treeDatasetId","treeFieldList").contains(kind)) {
                    String prefix = path.substring(0, path.length() - kind.length());
                    var patch = conditions.get(change.id());
                    var current = conditionValues.getOrDefault(change.id(), Map.of());
                    String sourcePath = prefix + (kind.startsWith("tree") ? "treeDatasetId" : "dataset/id");
                    Object source = patch.getOrDefault(sourcePath, current.get(sourcePath));
                    if (!allowed.containsKey(source)) throw invalid();
                    if ("treeFieldList".equals(kind)) {
                        if (!(value instanceof List<?> ids)) throw invalid();
                        ids.forEach(id -> verifyField(source, id));
                    } else if (!kind.equals("dataset/id") && !kind.equals("treeDatasetId")) verifyField(source, value);
                }
            }
        }
    }

    // Keep newly constructed rows compatible with the native query editor's field/control combinations.
    private void verifyNewCondition(Map<?,?> condition, Map<?,?> targets, boolean hasFutureTarget) {
        if (unavailableQueryFields.contains(condition.get("fieldId")) || !Collections.disjoint(unavailableQueryFields, targets.values()))
            throw new InvalidAnswer("Choose a selectable filter field without required parameters or aggregation for the source and targets.");
        int type = fieldTypes.get(condition.get("fieldId"));
        var numeric = Set.of(2, 3, 4);
        var controls = type == 1 ? Set.of("1", "7") : numeric.contains(type) ? Set.of("2", "5", "22") : Set.of("0", "8");
        if (targets.isEmpty() && !hasFutureTarget || !controls.contains(condition.get("displayType"))) throw invalid();
        for (Object field : targets.values()) {
            int targetType = fieldTypes.get(field);
            if (!compatible(type, targetType)) throw new InvalidAnswer("查询条件与目标字段的类型不兼容。"
                    + "同一数据集用条件的 fieldId 关联各目标图表，不要改成图上的度量或时间字段。"
                    + "跨数据集按业务含义选择类型相容的字段，保留原有目标范围与默认值。");
        }
    }

    static boolean compatible(Integer source, Integer target) {
        var numeric = Set.of(2, 3, 4);
        return source != null && target != null && (source.equals(target) || numeric.contains(source) && numeric.contains(target));
    }

    private void verifyField(Object dataset, Object field) {
        if (!allowed.getOrDefault(dataset, Set.of()).contains(field)) throw invalid();
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("Use a dataset and its authorized field identifiers from the bindings section.");
    }

    private static String required(String value) {
        if (value == null) throw invalid();
        return value;
    }
}
