package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;

import java.util.*;
import java.util.function.Function;

/** Bounded, typed form of the native chart filter editor. Literals are never fetched from analytical rows. */
final class NativeFilterTree {
    private static final Set<String> TERMS = Set.of("eq", "not_eq", "lt", "le", "gt", "ge", "like", "not like",
            "null", "not_null", "empty", "not_empty", "in", "not in");

    // Reuse the bounded projection to identify restrictions already present on a staged
    // chart. No predicate literal is needed by the specialist that builds query controls.
    static Set<String> fixedFields(Object tree) {
        var ids = new LinkedHashSet<String>();
        if (tree != null) convert(tree, value -> {
            if (value instanceof String id) {
                ids.add(id);
                return id;
            }
            return null;
        }, true);
        return ids;
    }

    static Object convert(Object tree, Function<Object,String> field, boolean project) {
        if (tree == null) return null;
        return node(tree, field, project, 0, new int[]{0});
    }

    private static Map<String,Object> node(Object raw, Function<Object,String> field, boolean project, int depth, int[] count) {
        if (!(raw instanceof Map<?,?> item) || ++count[0] > 128 || depth > 8) throw invalid();
        if (item.get("items") instanceof List<?> children) {
            if (!item.keySet().equals(Set.of("logic","items")) || !Set.of("and","or").contains(Objects.toString(item.get("logic"), ""))) throw invalid();
            return Map.of("logic", item.get("logic"), "items", children.stream().map(c -> node(c, field, project, depth + 1, count)).toList());
        }
        if (depth == 0) throw invalid();
        if (item.get("keep") instanceof List<?> keep) {
            if (keep.isEmpty() || keep.size() > 8 || keep.stream().anyMatch(x -> !(x instanceof Integer n) || n < 0 || n >= 128)) throw invalid();
            var result = new LinkedHashMap<String,Object>();
            result.put("keep", keep);
            if (project && item.get("fieldId") != null) {
                var ref = field.apply(item.get("fieldId"));
                if (ref != null) result.put("fieldId", ref);
                if (TERMS.contains(Objects.toString(item.get("term"), ""))) result.put("term", item.get("term"));
            }
            return result;
        }
        var id = field.apply(item.get("fieldId"));
        if (id == null) throw invalid();
        if (item.get("enumValue") instanceof List<?> values) {
            if (!item.keySet().equals(Set.of("fieldId","enumValue")) || values.isEmpty() || values.size() > 128
                    || values.stream().anyMatch(v -> !(v instanceof String s) || s.length() > 512)) throw invalid();
            return Map.of("fieldId", id, "enumValue", values);
        }
        var term = item.get("term");
        if (item.get("dynamicTimeSetting") instanceof Map<?,?> setting) {
            if (!item.keySet().equals(Set.of("fieldId","term","dynamicTimeSetting")) ||
                    !Set.of("eq","not_eq","gt","ge","lt","le").contains(Objects.toString(term, ""))) throw invalid();
            return Map.of("fieldId", id, "term", term, "dynamicTimeSetting", dynamicTime(setting));
        }
        if (!TERMS.contains(Objects.toString(term, "")) || !Set.of("fieldId","term","value").containsAll(item.keySet())) throw invalid();
        Object value = item.get("value");
        if (value == null && Set.of("null","not_null","empty","not_empty").contains(term)) value = "";
        if (!(value instanceof String text) || text.length() > 512) throw invalid();
        return Map.of("fieldId", id, "term", term, "value", value);
    }

    private static Map<String,Object> dynamicTime(Map<?,?> setting) {
        if (!Set.of("relativeToCurrent","timeGranularity","timeNum","relativeToCurrentType","around","arbitraryTime").containsAll(setting.keySet()))
            throw invalid();
        String relative = Objects.toString(setting.get("relativeToCurrent"), "");
        if (!Set.of("thisYear","lastYear","thisMonth","lastMonth","today","yesterday","monthBeginning","yearBeginning","custom").contains(relative))
            throw invalid();
        var result = new LinkedHashMap<String,Object>();
        result.put("relativeToCurrent", relative);
        if (!relative.equals("custom")) return result;
        if (!(setting.get("timeNum") instanceof Integer n) || n < 0 || n > 10000
                || !Set.of("year","month","date","datetime").contains(Objects.toString(setting.get("timeGranularity"), ""))
                || !Set.of("year","month","date").contains(Objects.toString(setting.get("relativeToCurrentType"), ""))
                || !Set.of("f","b").contains(Objects.toString(setting.get("around"), ""))) throw invalid();
        for (String key : List.of("timeNum","timeGranularity","relativeToCurrentType","around")) result.put(key, setting.get(key));
        if (setting.get("arbitraryTime") instanceof String time) {
            if (!time.matches("[0-9T: Z+./-]{1,35}")) throw invalid();
            result.put("arbitraryTime", time);
        }
        return result;
    }

    static void validate(Object tree, Object original, Function<Object,String> authorized, Function<Object,Integer> types, boolean sameDataset) {
        convert(tree, authorized, false);
        validateReferences(tree, original, types, sameDataset);
    }

    private static void validateReferences(Object raw, Object original, Function<Object,Integer> types, boolean sameDataset) {
        var item = (Map<?,?>) raw;
        if (item.get("keep") instanceof List<?> indices) {
            if (!sameDataset) throw invalid();
            Object cursor = original;
            for (var part : indices) {
                int index = (Integer) part;
                if (!(cursor instanceof Map<?,?> group) || !(group.get("items") instanceof List<?> items) || index >= items.size()) throw invalid();
                cursor = items.get(index);
            }
            if (!(cursor instanceof Map<?,?> leaf) || !indices.equals(leaf.get("keep"))) throw invalid();
        } else if (item.get("items") instanceof List<?> children) {
            children.forEach(child -> validateReferences(child, original, types, sameDataset));
        } else if (item.get("fieldId") != null) {
            Integer type = types.apply(item.get("fieldId"));
            if (type == null || item.containsKey("dynamicTimeSetting") && type != 1) throw invalid();
            String term = Objects.toString(item.get("term"), "");
            boolean text = Set.of(0,5,7).contains(type);
            if (text && Set.of("gt","ge","lt","le").contains(term)
                    || !text && Set.of("like","not like","empty","not_empty").contains(term)) throw invalid();
        }
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("原图 /customFilter 须用 logic=and 或 or 及 items 数组。条件使用本图授权 fieldId、"
                + "匹配字段类型的 term 和字符串 value，多选用 fieldId 和 enumValue 字符串数组。"
                + "保留原条件仅给 keep 下标路径。不要写新图的 operator、values 或查询栏条件。");
    }
    private NativeFilterTree() { }
}
