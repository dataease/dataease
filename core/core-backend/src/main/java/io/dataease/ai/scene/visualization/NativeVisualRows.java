package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.util.*;
import java.util.function.Function;

/** A retained index preserves the full native row, including its original authorized field binding. */
final class NativeVisualRows {
    private static final String ASSIST = "/senior/assistLineCfg/assistLine";
    private static final Set<String> TERMS = Set.of("eq", "not_eq", "lt", "le", "gt", "ge", "between", "like", "not like", "null", "not_null", "default");
    private static final Set<String> DYNAMIC = Set.of("dynamicField", "dynamicMinField", "dynamicMaxField");
    private static final Map<String, Object> LINE = Map.of(
            "name", "", "field", "0", "value", "0", "followField", false, "axis", "y", "yAxisType", "left",
            "lineType", "solid", "color", "#ff0000", "fontSize", 10);
    private static final Map<String, Object> RULE = Map.of(
            "field", "0", "type", "fixed", "term", "eq", "value", "0", "min", "0", "max", "1",
            "color", "#ff0000ff", "backgroundColor", "#ffffff00");

    private NativeVisualRows() { }

    static boolean indices(Object value) {
        if (!(value instanceof List<?> list) || list.size() > 128) return false;
        for (int i = 0; i < list.size(); i++) if (!Integer.valueOf(i).equals(list.get(i))) return false;
        return true;
    }

    static List<?> normalize(String path, Object original, Object value) {
        if (!indices(original) || !(value instanceof List<?> list) || list.size() > 128) throw invalid();
        if (("/tabs".equals(path) && list.isEmpty()) || ("/propValue/urlList".equals(path) && list.size() > 10)) throw invalid();
        int size = ((List<?>) original).size();
        boolean line = ASSIST.equals(path);
        var result = new ArrayList<>();
        var seen = new HashSet<Integer>();
        for (Object row : list) {
            if (row instanceof Integer i && i >= 0 && i < size && seen.add(i)) {
                result.add(i);
                continue;
            }
            if (!(row instanceof Map<?, ?> fields)) throw invalid();
            if ("/tabs".equals(path)) {
                if (!Set.of("title", "hidden").containsAll(fields.keySet())
                        || !(fields.get("title") instanceof String title) || title.isBlank() || title.length() > 128
                        || fields.containsKey("hidden") && !(fields.get("hidden") instanceof Boolean)) throw invalid();
                result.add(fields);
                continue;
            }
            if (grouped(path)) {
                if (!fields.keySet().equals(Set.of("fieldId", "conditions")) || !(fields.get("fieldId") instanceof String id)
                        || !(fields.get("conditions") instanceof List<?> rules) || rules.isEmpty()) throw invalid();
                result.add(Map.of("fieldId", id, "conditions", normalize(path + "/conditions", List.of(), rules)));
                continue;
            }
            if ("/propValue/urlList".equals(path)) {
                if (!Set.of("name", "url").containsAll(fields.keySet()) || !fields.containsKey("url")
                        || (!NativeVisualEdit.safeLocation(fields.get("url"), true) && !NativeMaterialSelection.resolved(fields.get("url"))) || "".equals(fields.get("url"))) throw invalid();
                Object name = fields.containsKey("name") ? fields.get("name") : "";
                if (!(name instanceof String text) || text.length() > 128) throw invalid();
                result.add(Map.of("name", text, "url", fields.get("url")));
                continue;
            }
            var complete = new LinkedHashMap<>(line ? LINE : RULE);
            if (line) {
                if (!fields.containsKey("value") && !"1".equals(fields.get("field"))) throw invalid();
            } else if (!fields.containsKey("term")) throw invalid();
            for (var entry : fields.entrySet()) {
                if (!(entry.getKey() instanceof String key)) throw invalid();
                Object item = entry.getValue();
                boolean valid = switch (key) {
                    case "color" -> NativeVisualEdit.color(item);
                    case "backgroundColor" -> !line && NativeVisualEdit.color(item);
                    case "term" -> !line && item instanceof String term && TERMS.contains(term);
                    case "name" -> line && item instanceof String text && text.length() <= 128;
                    case "value" -> decimal(item) || !line && item instanceof String text && text.length() <= 2048;
                    case "min", "max" -> !line && decimal(item);
                    case "lineType" -> line && Set.of("solid", "dashed", "dotted").contains(Objects.toString(item));
                    case "yAxisType" -> line && Set.of("left", "right").contains(Objects.toString(item));
                    case "fontSize" -> line && item instanceof Integer n && n >= 10 && n <= 60 && n % 2 == 0;
                    case "summary" -> line && Set.of("avg", "min", "max", "last_item").contains(Objects.toString(item));
                    case "followField" -> line && item instanceof Boolean;
                    case "field" -> "0".equals(item) || line && "1".equals(item);
                    case "axis" -> line && "y".equals(item);
                    case "fieldId", "boundFieldId" -> line && item instanceof String id && !id.isBlank();
                    case "type" -> !line && ("fixed".equals(item) || "dynamic".equals(item));
                    case "target" -> !line && Set.of("self", "total_row", "custom").contains(Objects.toString(item));
                    case "targetFieldId" -> !line && item instanceof String id && !id.isBlank();
                    case "applyTo" -> !line && item instanceof List<?> scopes && !scopes.isEmpty() && scopes.size() <= 3
                            && Set.of("detail", "subtotal", "total").containsAll(scopes);
                    case "url" -> !line && NativeVisualEdit.safeLocation(item, true);
                    case "dynamicField", "dynamicMinField", "dynamicMaxField" -> !line && item instanceof Map<?, ?> ref
                            && ref.keySet().equals(Set.of("fieldId", "summary")) && ref.get("fieldId") instanceof String
                            && Set.of("value", "avg", "min", "max").contains(Objects.toString(ref.get("summary")));
                    default -> false;
                };
                if (!valid) throw invalid();
                complete.put(key, item);
            }
            boolean between = "between".equals(complete.get("term"));
            if (line && "1".equals(complete.get("field"))) {
                if (!complete.containsKey("fieldId")) throw invalid();
                complete.putIfAbsent("summary", "avg");
            } else if ("dynamic".equals(complete.get("type"))) {
                if (!path.contains("/tableThreshold/") || (between
                        ? !(complete.containsKey("dynamicMinField") && complete.containsKey("dynamicMaxField"))
                        : !complete.containsKey("dynamicField"))) throw invalid();
            } else if (between && number(complete.get("min")) > number(complete.get("max"))) throw invalid();
            if ("custom".equals(complete.get("target")) && !complete.containsKey("targetFieldId")) throw invalid();
            result.add(complete);
        }
        return result;
    }

    static boolean grouped(String path) {
        return "/senior/threshold/tableThreshold".equals(path) || "/senior/threshold/lineThreshold".equals(path);
    }

    static boolean chartRows(String path) {
        return ASSIST.equals(path) || grouped(path) || path.equals("/senior/threshold/labelThreshold")
                || path.equals("/senior/threshold/textLabelThreshold")
                || path.matches("/senior/threshold/(?:tableThreshold|lineThreshold)/[0-9]+/conditions");
    }

    /** Translate only declared references; canonical native field metadata is supplied by the editor. */
    static List<?> mapReferences(Object value, Function<Object, String> field) {
        return mapReferences(value, field, false);
    }

    private static List<?> mapReferences(Object value, Function<Object, String> field, boolean nested) {
        if (!(value instanceof List<?> rows) || rows.size() > 128) throw invalid();
        var result = new ArrayList<>();
        for (Object row : rows) {
            if (row instanceof Integer) {
                result.add(row);
            } else if (row instanceof Map<?, ?> item) {
                var out = new LinkedHashMap<String, Object>();
                for (var entry : item.entrySet()) {
                    if (!(entry.getKey() instanceof String key)) throw invalid();
                    Object v = entry.getValue();
                    if ("conditions".equals(key)) {
                        if (nested) throw invalid();
                        v = mapReferences(v, field, true);
                    }
                    else if (DYNAMIC.contains(key)) {
                        if (!(v instanceof Map<?, ?> ref) || !ref.keySet().equals(Set.of("fieldId", "summary"))) throw invalid();
                        v = Map.of("fieldId", field.apply(ref.get("fieldId")), "summary", Objects.toString(ref.get("summary")));
                    } else if (Set.of("fieldId", "boundFieldId", "targetFieldId").contains(key)) v = field.apply(v);
                    out.put(key, v);
                }
                result.add(out);
            } else throw invalid();
        }
        return result;
    }

    private static boolean decimal(Object value) {
        if (!(value instanceof Number || value instanceof String text && text.length() <= 64)) return false;
        try { return Double.isFinite(number(value)); }
        catch (NumberFormatException ignored) { return false; }
    }

    private static double number(Object value) {
        return Double.parseDouble(value.toString());
    }
    static InvalidAnswer invalid() {
        return new InvalidAnswer("Use each retained row index once, or supply a new entry using the declared properties. "
                + "Change the collection or its indexed fields in one proposal, not both.");
    }
}
