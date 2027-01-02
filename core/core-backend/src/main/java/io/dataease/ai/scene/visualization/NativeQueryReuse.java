package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Component;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeItem;

import java.util.*;

import static io.dataease.ai.scene.visualization.NativeChartBindings.CONDITIONS;

/** Extending a filter to more charts must not create a second control or reset the original one. */
final class NativeQueryReuse {
    private NativeQueryReuse() { }

    // Hint only. An old partial mapping or different dataset must never turn into an
    // unrestricted "all" mapping. Only the model can request expansion and each
    // resulting binding still goes through the current layer's authorization checks.
    static boolean added(NativeItem item) {
        return item != null && item.view() != null && Boolean.TRUE.equals(item.view().get("addedInBatch"));
    }

    static Map<String, List<Integer>> pageWideBeforeAdd(Map<String, NativeItem> items, Collection<Component> targets) {
        var before = new HashSet<String>();
        String dataset = null;
        for (var chart : targets) {
            if (dataset == null) dataset = chart.datasetId();
            if (dataset == null || !dataset.equals(chart.datasetId())) return Map.of();
            if (!added(items.get(chart.id()))) before.add(chart.id());
        }
        if (before.isEmpty() || before.size() == targets.size()) return Map.of();
        var hints = new LinkedHashMap<String, List<Integer>>();
        for (var query : items.values()) {
            var values = query.values();
            if (!"VQuery".equals(query.kind()) || values == null || !(values.get(CONDITIONS) instanceof List<?> rows)) continue;
            for (int i = 0; i < rows.size(); i++) {
                String prefix = "/propValue/" + i + "/";
                if (dataset.equals(values.get(prefix + "dataset/id"))
                        && values.get(prefix + "field/id") instanceof String field
                        && values.get(prefix + "checkedFieldsMap") instanceof Map<?, ?> mappings
                        && before.equals(mappings.keySet()) && mappings.values().stream().allMatch(field::equals))
                    hints.computeIfAbsent(query.id(), unused -> new ArrayList<>()).add(i);
            }
        }
        return hints;
    }

    // A named query can already exist but cover only part of the current page.
    // Ask the model to reconcile it with the request, never widen it from geometry alone.
    static List<Integer> retainedPartial(NativeItem query, List<?> rows, Collection<Component> charts) {
        if (query == null || !"VQuery".equals(query.kind()) || query.values() == null || charts.size() < 2)
            return List.of();
        var incomplete = new ArrayList<Integer>();
        for (var row : rows) {
            if (!(row instanceof Map<?, ?> kept) || !(kept.get("index") instanceof Integer index)) continue;
            String prefix = "/propValue/" + index + "/";
            var original = query.values();
            if (!(original.get(prefix + "dataset/id") instanceof String dataset)
                    || !(original.get(prefix + "field/id") instanceof String field)
                    || !(original.get(prefix + "checkedFieldsMap") instanceof Map<?, ?> targets)
                    || targets.isEmpty() || targets.size() >= charts.size()
                    || !targets.values().stream().allMatch(field::equals)) continue;
            var current = new HashSet<String>();
            for (var chart : charts) {
                if (!dataset.equals(chart.datasetId())) return List.of();
                current.add(chart.id());
            }
            if (current.containsAll(targets.keySet())) incomplete.add(index);
        }
        return List.copyOf(incomplete);
    }

    // A target-only edit occasionally follows the native property directory. Translate
    // only exact, already projected paths. Other edits still go through the specialist contract.
    static void normalizeTargetMaps(JsonNode values, NativeItem query) {
        if (!(values instanceof ObjectNode patch) || query == null || !"VQuery".equals(query.kind())
                || patch.isEmpty() || patch.has(CONDITIONS) || query.values() == null
                || !(query.values().get(CONDITIONS) instanceof List<?> before) || before.size() > 64) return;
        var conditions = patch.arrayNode();
        int copied = 0;
        for (int i = 0; i < before.size(); i++) {
            var target = conditions.addObject().put("index", i);
            String path = "/propValue/" + i + "/checkedFieldsMap";
            if (patch.has(path) && query.values().containsKey(path)) {
                target.set("targets", patch.get(path));
                copied++;
            }
        }
        if (copied == patch.size()) patch.removeAll().set(CONDITIONS, conditions);
    }

    // Expand before the usual all-target resolver, so it sees only the current authorized aliases.
    static void expand(JsonNode rows, NativeItem query, NativeChartBindings bindings) {
        if (!rows.isArray()) return;
        for (var node : rows) {
            if (!node.has("index") || !node.has("targets")) continue;
            var index = node.get("index");
            if (!(node instanceof ObjectNode row) || row.size() != 2 || !index.isIntegralNumber() || !index.canConvertToInt()
                    || (!"all".equals(row.path("targets").textValue()) && !row.path("targets").isObject()
                        && !row.path("targets").isArray())
                    || query == null || query.values() == null || !"VQuery".equals(query.kind()))
                throw invalid();
            var original = query.values();
            String prefix = "/propValue/" + index.asInt() + "/";
            if (!(original.get(prefix + "dataset/id") instanceof String dataset)
                    || !(original.get(prefix + "field/id") instanceof String field)
                    || !(original.get(prefix + "displayType") instanceof String type)
                    || !(original.get(prefix + "name") instanceof String name)
                    || bindings.datasetAlias(dataset) == null || bindings.fieldAlias(field) == null) throw invalid();
            row.remove("index");
            row.put("retainIndex", index.asInt());
            row.put("datasetId", bindings.datasetAlias(dataset));
            row.put("fieldId", bindings.fieldAlias(field));
            row.put("displayType", type);
            row.put("name", name);
            if (Set.of("0", "2").contains(type) && original.get(prefix + "multiple") instanceof Boolean multiple)
                row.put("multiple", multiple);
        }
    }

    // A native set replaces the whole list. A newly chosen field without the old
    // indexes can accidentally delete controls, including their defaults and scope.
    static boolean replacesFields(NativeItem query, List<?> rows) {
        if (query == null || !"VQuery".equals(query.kind()) || query.values() == null
                || !(query.values().get(CONDITIONS) instanceof List<?> before) || before.isEmpty()) return false;
        var kept = new HashSet<Integer>();
        boolean added = false;
        for (var value : rows) {
            if (!(value instanceof Map<?, ?> row)) continue;
            if (row.get("index") instanceof Integer index) kept.add(index);
            else if (row.get("retainIndex") instanceof Integer index) kept.add(index);
            else {
                boolean existing = false;
                for (int i = 0; i < before.size(); i++) {
                    if (sameField(query, i, row)) {
                        kept.add(i);
                        existing = true;
                    }
                }
                if (!existing) added = true;
            }
        }
        return added && kept.size() < before.size();
    }

    static boolean sameField(NativeItem query, int index, Map<?, ?> row) {
        String prefix = "/propValue/" + index + "/";
        return row.get("fieldId") != null && row.get("fieldId").equals(query.values().get(prefix + "field/id"))
                && Objects.equals(row.get("datasetId"), query.values().get(prefix + "dataset/id"));
    }

    // Also accept a retained index followed by the very same condition with a larger target set.
    // Do not coalesce distinct controls (different scopes, defaults, names or control types).
    static NativeChange merge(NativeChange change, NativeItem query) {
        if (query == null || query.values() == null || !"VQuery".equals(query.kind()) || !"set".equals(change.op())
                || change.values().size() != 1 || !(change.values().get(CONDITIONS) instanceof List<?> rows)) return change;
        var result = new ArrayList<Object>(rows);
        var removed = new HashSet<Integer>();
        for (int i = 0; i < rows.size(); i++) {
            if (!(rows.get(i) instanceof Map<?, ?> kept) || !(kept.get("index") instanceof Integer index)) continue;
            for (int j = 0; j < rows.size(); j++) {
                if (removed.contains(j) || !(rows.get(j) instanceof Map<?, ?> proposed) || proposed.containsKey("retainIndex")
                        || !matches(query.values(), index, proposed)) continue;
                if (!result.get(i).equals(kept)) throw invalid();
                var extended = new LinkedHashMap<Object, Object>(proposed);
                extended.put("retainIndex", index);
                result.set(i, extended);
                removed.add(j);
            }
        }
        if (removed.isEmpty()) return change;
        var merged = new ArrayList<Object>();
        for (int i = 0; i < result.size(); i++) if (!removed.contains(i)) merged.add(result.get(i));
        return new NativeChange("set", "componentData", query.id(), Map.of(CONDITIONS, merged), null, null);
    }

    static boolean matches(Map<String, Object> original, int index, Map<?, ?> proposed) {
        String prefix = "/propValue/" + index + "/";
        return proposed.get("targets") instanceof Map<?, ?> targets
                && original.get(prefix + "checkedFieldsMap") instanceof Map<?, ?> before
                && targets.entrySet().containsAll(before.entrySet())
                && Objects.equals(original.get(prefix + "field/id"), proposed.get("fieldId"))
                && Objects.equals(original.get(prefix + "dataset/id"), proposed.get("datasetId"))
                && Objects.equals(original.get(prefix + "name"), proposed.get("name"))
                && Objects.equals(original.get(prefix + "displayType"), proposed.get("displayType"))
                && (!proposed.containsKey("multiple") || Objects.equals(original.get(prefix + "multiple"), proposed.get("multiple")))
                && !proposed.containsKey("defaults") && !proposed.containsKey("relativeRange");
    }

    static InvalidAnswer invalid() {
        return new InvalidAnswer("扩展已有条件时只写原行 index 和 targets（all 或完整字段映射）。保留原数据源、字段、设置和映射，同一行只能引用一次。");
    }
}
