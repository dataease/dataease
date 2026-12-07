package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeRead;
import io.dataease.api.visualization.dto.VisualizationOuterParamsDTO;
import io.dataease.api.visualization.dto.VisualizationOuterParamsInfoDTO;
import io.dataease.api.visualization.vo.VisualizationOuterParamsTargetViewInfoVO;
import io.dataease.utils.JsonUtil;

import java.util.*;
import java.util.function.Function;

final class NativeOuterParameters {
    static final String PATH = "/outerParams";
    static final NativeRead READ = new NativeRead("canvasStyleData", null, "outerParams");
    private static final Set<String> ROW_KEYS = Set.of("existing", "remove", "name", "enabled", "required", "useDefault",
            "defaultValue", "targets", "removeTargets");

    private NativeOuterParameters() { }

    static InvalidAnswer invalid() {
        return new InvalidAnswer("Use declared outerParams operations on unique current parameter names and accessible native targets.");
    }

    static Object selected(List<NativeChange> changes) {
        if (changes == null) return null;
        for (var change : changes) if (READ.scope().equals(change.scope()) && change.values() != null
                && change.values().containsKey(PATH)) {
            if (changes.size() != 1 || change.values().size() != 1) throw invalid();
            return change.values().get(PATH);
        }
        return null;
    }

    static Map<String,Object> convert(Object value, Function<Object,String> chart, Function<Object,String> field) {
        if (!(value instanceof Map<?,?> raw) || raw.isEmpty() || !Set.of("enabled","edits").containsAll(raw.keySet())) throw invalid();
        var result = new LinkedHashMap<String,Object>();
        if (raw.containsKey("enabled")) result.put("enabled", bool(raw.get("enabled")));
        if (!raw.containsKey("edits")) return result;
        if (!(raw.get("edits") instanceof List<?> changes) || changes.size() > 128 || changes.isEmpty()) throw invalid();
        var edits = new ArrayList<Map<String,Object>>();
        var seen = new HashSet<String>();
        for (Object change : changes) {
            if (!(change instanceof Map<?,?> row) || !ROW_KEYS.containsAll(row.keySet())) throw invalid();
            var edit = new LinkedHashMap<String,Object>();
            for (var entry : row.entrySet()) {
                String key = (String) entry.getKey();
                Object v = entry.getValue();
                switch (key) {
                    case "existing", "name" -> {
                        if (!(v instanceof String text) || text.isBlank() || text.length() > ("name".equals(key) ? 25 : 255)) throw invalid();
                        if ("name".equals(key) && text.length() < 2) throw invalid();
                    }
                    case "enabled", "useDefault", "required", "remove" -> bool(v);
                    case "defaultValue" -> {
                        if (v != null && (!(v instanceof List<?> list) || !safeList(list,0))) throw invalid();
                    }
                    case "targets", "removeTargets" -> {
                        if (!(v instanceof List<?> list) || list.size() > 128) throw invalid();
                        var targets = new ArrayList<Map<String,Object>>();
                        for (var element : list) {
                            if (!(element instanceof Map<?,?> target)) throw invalid();
                            var normalized = new LinkedHashMap<String,Object>();
                            boolean removing = key.equals("removeTargets");
                            if (target.keySet().equals(removing ? Set.of("chart") : Set.of("chart","field"))) {
                                normalized.put("chart", required(chart.apply(target.get("chart"))));
                                if (!removing) normalized.put("field", required(field.apply(target.get("field"))));
                            } else if (target.keySet().equals(removing ? Set.of("filter") : Set.of("filter","condition","mode"))) {
                                normalized.put("filter", required(chart.apply(target.get("filter"))));
                                if (!removing) {
                                    if (!(target.get("condition") instanceof Integer n) || n < 0 || n > 127
                                            || !Set.of("self","filter").contains(Objects.toString(target.get("mode")))) throw invalid();
                                    normalized.put("condition", n);
                                    normalized.put("mode", target.get("mode"));
                                }
                            } else throw invalid();
                            targets.add(normalized);
                        }
                        v = targets;
                    }
                    default -> throw invalid();
                }
                edit.put(key,v);
            }
            String existing = (String)edit.get("existing");
            if ((existing == null && !edit.containsKey("name")) || existing != null && !seen.add(existing)
                    || edit.size() == 1 && existing != null
                    || edit.containsKey("remove") && !(Boolean.TRUE.equals(edit.get("remove")) && existing != null && edit.size() == 2)) throw invalid();
            edits.add(edit);
        }
        result.put("edits",edits);
        return result;
    }

    private static String required(String value) {
        if (value == null || value.isBlank()) throw invalid();
        return value;
    }

    private static Boolean bool(Object value) {
        if (!(value instanceof Boolean b)) throw invalid();
        return b;
    }

    private static boolean safeList(List<?> list, int depth) {
        if (depth > 2 || list.size() > 128) return false;
        return list.stream().allMatch(v -> v == null || v instanceof Boolean || v instanceof String s && s.length() <= 2048
                || v instanceof Number n && Double.isFinite(n.doubleValue()) || v instanceof List<?> nested && safeList(nested, depth + 1));
    }

    static void validateSnapshot(Map<String,Object> snapshot,Object change) {
        if (!(snapshot.get("parameters") instanceof List<?> stored))
            throw new InvalidAnswer("Read canvasStyleData outerParams to load the current external parameters and query conditions first.");
        if (!(change instanceof Map<?,?> patch) || !(patch.get("edits") instanceof List<?> edits)) return;
        var names = new HashSet<String>();
        for (Object item : stored) if (item instanceof Map<?,?> row && row.get("name") instanceof String name) names.add(name);
        Map<?,?> queries = snapshot.get("queryChoices") instanceof Map<?,?> map ? map : Map.of();
        for (Object item : edits) {
            var row = (Map<?,?>)item;
            String existing = (String)row.get("existing");
            if (existing != null && !names.remove(existing)) throw invalid();
            if (Boolean.TRUE.equals(row.get("remove"))) continue;
            if (!names.add(row.get("name") instanceof String name ? name : existing)) throw invalid();
            if (!(row.get("targets") instanceof List<?> targets)) continue;
            for (Object value : targets) {
                var target = (Map<?,?>)value;
                if (!target.containsKey("filter")) continue;
                if (!(queries.get(target.get("filter")) instanceof List<?> choices) || !(target.get("condition") instanceof Integer index)
                        || index >= choices.size() || !(choices.get(index) instanceof Map<?,?> choice)
                        || "filter".equals(target.get("mode")) && !Boolean.TRUE.equals(choice.get("filterMode"))) throw invalid();
            }
        }
    }

    interface Bindings {
        VisualizationOuterParamsTargetViewInfoVO target(Map<?,?> requested);
    }

    static Map<String,Object> summary(VisualizationOuterParamsDTO doc) {
        return summarize(doc, false);
    }

    static Map<String,Object> summarize(VisualizationOuterParamsDTO doc, boolean editorPreview) {
        var rows = new ArrayList<Map<String,Object>>();
        for (var row : doc.getOuterParamsInfoArray()) {
            if (row.getParamName() == null) continue;
            var value = new LinkedHashMap<String,Object>();
            value.put("name",row.getParamName());
            value.put("enabled",Boolean.TRUE.equals(row.getChecked()));
            value.put("required",Boolean.TRUE.equals(row.getRequired()));
            value.put("useDefault",Boolean.TRUE.equals(row.getEnabledDefault()));
            value.put("hasDefault",row.getDefaultValue() != null && !row.getDefaultValue().isBlank());
            value.put("targetCount",row.getTargetViewInfoList().size());
            if (editorPreview) {
                value.put("defaultValue",row.getDefaultValue());
            }
            value.put("targets", row.getTargetViewInfoList().stream().map(target -> {
                    if ("empty".equals(target.getTargetFieldId())) return Map.of("filter",Objects.toString(target.getTargetDsId(),""),
                            "conditionId",Objects.toString(target.getTargetViewId(),""),"mode",Objects.toString(target.getMatchMode(),"self"));
                    return Map.of("chart",Objects.toString(target.getTargetViewId(),""),"field",Objects.toString(target.getTargetFieldId(),""));
                }).sorted(Comparator.comparing(Object::toString)).toList());
            rows.add(value);
        }
        rows.sort(Comparator.comparing(row -> (String)row.get("name")));
        return Map.of("enabled",Boolean.TRUE.equals(doc.getChecked()),"parameters",rows);
    }

    static Map<String,Object> modelSummary(Map<String,Object> snapshot, Function<String,String> component,
                                           Function<String,String> field) {
        if (!(snapshot.get("parameters") instanceof List<?> rows)) return Map.of();
        var conditions = new HashMap<String,List<String>>();
        var filterChoices = new ArrayList<Map<String,Object>>();
        if (snapshot.get("queryChoices") instanceof Map<?,?> choices) choices.forEach((key,val) -> {
            if (!(key instanceof String id) || component.apply(id) == null || !(val instanceof List<?> items)) return;
            var ids = new ArrayList<String>();
            var selectable = new ArrayList<Map<String,Object>>();
            for (Object item : items) {
                if (!(item instanceof Map<?,?> row)) continue;
                ids.add(Objects.toString(row.get("id"),""));
                selectable.add(Map.of("condition",row.get("index"),"name",row.get("name"),"modes",
                        Boolean.TRUE.equals(row.get("filterMode")) ? List.of("self","filter") : List.of("self")));
            }
            conditions.put(id, ids);
            filterChoices.add(Map.of("filter",component.apply(id),"conditions",selectable));
        });
        var projected = new ArrayList<Map<String,Object>>();
        for (Object entry : rows) {
            if (!(entry instanceof Map<?,?> row)) continue;
            var safe = new LinkedHashMap<String,Object>();
            for (String key : List.of("name","enabled","required","useDefault","hasDefault","targetCount")) safe.put(key,row.get(key));
            var targets = new ArrayList<Map<String,Object>>();
            if (row.get("targets") instanceof List<?> list) for (Object v : list) {
                if (!(v instanceof Map<?,?> target)) continue;
                if (target.get("chart") instanceof String id && target.get("field") instanceof String ref) {
                    String c = component.apply(id), f = field.apply(ref);
                    if (c != null && f != null) targets.add(Map.of("chart",c,"field",f));
                } else if (target.get("filter") instanceof String id && component.apply(id) != null) {
                    var index = conditions.getOrDefault(id,List.of()).indexOf(target.get("conditionId"));
                    var display = new LinkedHashMap<String,Object>();
                    display.put("filter",component.apply(id));
                    display.put("mode",target.get("mode"));
                    if (index >= 0) display.put("condition",index);
                    targets.add(display);
                }
            }
            safe.put("targets",targets);
            projected.add(safe);
        }
        return Map.of("enabled",snapshot.get("enabled"),"parameters",projected,"queryChoices",filterChoices);
    }

    static void apply(VisualizationOuterParamsDTO doc, Map<String,Object> patch, Bindings bindings) {
        if (patch.containsKey("enabled")) doc.setChecked((Boolean)patch.get("enabled"));
        var rows = new LinkedHashMap<String,VisualizationOuterParamsInfoDTO>();
        for (var row : doc.getOuterParamsInfoArray()) if (row.getParamName() != null) rows.put(row.getParamName(),row);
        for (Object raw : (List<?>)patch.getOrDefault("edits",List.of())) {
            var edit = (Map<?,?>) raw;
            String existing = (String) edit.get("existing");
            String name = (String)edit.get("name");
            var row = existing == null ? new VisualizationOuterParamsInfoDTO() : rows.remove(existing);
            if (row == null) throw invalid();
            if (Boolean.TRUE.equals(edit.get("remove"))) continue;
            if (existing == null) {
                row.setChecked(true);
                row.setEnabledDefault(false);
                row.setRequired(false);
            }
            if (name != null) row.setParamName(name);
            if (rows.putIfAbsent(row.getParamName(),row) != null) throw invalid();
            if (edit.containsKey("enabled")) row.setChecked((Boolean)edit.get("enabled"));
            if (edit.containsKey("required")) row.setRequired((Boolean)edit.get("required"));
            if (edit.containsKey("useDefault")) row.setEnabledDefault((Boolean)edit.get("useDefault"));
            if (edit.containsKey("defaultValue")) row.setDefaultValue(edit.get("defaultValue") == null ? null : (String)JsonUtil.toJSONString(edit.get("defaultValue")));
            var targets = new ArrayList<>(row.getTargetViewInfoList());
            for (String prop : List.of("removeTargets","targets")) {
                if (!(edit.get(prop) instanceof List<?> changes)) continue;
                for (Object item : changes) {
                    var requested = (Map<?,?>) item;
                    var target = bindings.target(requested);
                    targets.removeIf(old -> requested.containsKey("chart") ? Objects.equals(old.getTargetViewId(),target.getTargetViewId())
                            : Objects.equals(old.getTargetDsId(),target.getTargetDsId()));
                    if (prop.equals("targets")) targets.add(target);
                }
            }
            if (edit.containsKey("targets")) {
                var datasetFields = new HashMap<String,String>();
                for (var target : targets) {
                    if ("empty".equals(target.getTargetFieldId())) continue;
                    String previous = datasetFields.putIfAbsent(target.getTargetDsId(),target.getTargetFieldId());
                    if (previous != null && !previous.equals(target.getTargetFieldId()))
                        throw new InvalidAnswer("For each parameter, choose one field per dataset across its selected charts.");
                }
            }
            row.setTargetViewInfoList(targets);
        }
        doc.setOuterParamsInfoArray(new ArrayList<>(rows.values()));
    }
}
