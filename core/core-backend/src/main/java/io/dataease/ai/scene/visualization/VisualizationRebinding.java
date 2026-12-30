package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Compile a dataset-level matching decision to native axis and query setters. No physical IDs from the model. */
final class VisualizationRebinding {
    private static final Pattern QUERY = Pattern.compile("/propValue/[0-9]+/(dataset/id|field/id|treeDatasetId|treeFieldList|sortId|displayId|checkedFieldsMap(?:Arr|Start|End)?(?:Num)?)");
    private final NativeChartBindings bindings;
    private final Map<String, Dataset> datasets = new LinkedHashMap<>();
    private final Map<String, Set<String>> required = new LinkedHashMap<>();
    private final Map<String, Map<String,String>> replacements = new HashMap<>();
    private final Map<String, Map<String,Object>> slots = new LinkedHashMap<>();
    private final Map<String, NativeItem> items;
    private final Map<String, Component> components;
    private final Predicate<String> writable;

    VisualizationRebinding(NativeChartBindings bindings, Map<String, NativeItem> items,
                           Map<String, Component> components, Predicate<String> writable) {
        this.bindings = bindings;
        this.items = items;
        this.components = components;
        this.writable = writable;
        for (var dataset : bindings.sources()) datasets.put(dataset.id(), dataset);
        for (var item : items.values()) {
            var values = new LinkedHashMap<String,Object>();
            var source = components.get(item.id()).datasetId();
            if ("UserView".equals(item.kind()) && datasets.containsKey(source) && item.view() != null) {
                values.put("/tableId", source);
                for (var path : NativeChartBindings.axisPaths()) {
                    if (item.view().get(path) instanceof List<?> ids && !ids.isEmpty()) values.put(path, ids);
                }
            } else if ("VQuery".equals(item.kind()) && item.values() != null) {
                item.values().forEach((path, value) -> {
                    if (value != null && !"".equals(value) && QUERY.matcher(path).matches()) values.put(path, value);
                });
            }
            if (!values.isEmpty()) slots.put(item.id(), values);
        }
        for (var item : items.values()) {
            if (!"UserView".equals(item.kind()) || item.view() == null) continue;
            collectFilter(components.get(item.id()).datasetId(), item.view().get("/customFilter"));
            if (item.view().get("/linkages") instanceof List<?> targets) {
                for (var target : targets) {
                    if (!(target instanceof Map<?,?> t) || !(t.get("fields") instanceof List<?> fields)) continue;
                    var other = components.get(t.get("targetId"));
                    if (other == null) continue;
                    for (var pair : fields) if (pair instanceof Map<?,?> p) {
                        collect(components.get(item.id()).datasetId(), p.get("sourceField"));
                        collect(other.datasetId(), p.get("targetField"));
                    }
                }
            }
        }
        // Resolve each occurrence in its own dataset, including the opposite side of a filter.
        project((ds, id) -> {
            collect(ds, id);
            return id == null ? ds : id;
        }, false);
    }

    private void collect(String dataset, Object field) {
        if (field instanceof String id && !"-1".equals(id) && datasets.containsKey(dataset) && bindings.fieldAlias(id) != null)
            required.computeIfAbsent(dataset, ignored -> new LinkedHashSet<>()).add(id);
    }

    private void collectFilter(String dataset, Object value) {
        if (!(value instanceof Map<?,?> filter)) return;
        collect(dataset, filter.get("fieldId"));
        if (filter.get("items") instanceof List<?> children)
            for (Object child : children) collectFilter(dataset, child);
    }

    List<NativeChange> withVerifiedFields(List<NativeChange> changes) {
        return changes.stream().map(change -> {
            if (!change.values().containsKey("/tableId")) return change;
            var refs = replacements.get(components.get(change.id()).datasetId());
            return new NativeChange(change.op(),change.scope(),change.id(),change.values(),null,null,Map.copyOf(refs));
        }).toList();
    }

    Map<String,Object> context(Map<String,Object> data, Function<String,String> alias) {
        var directory = new ArrayList<Map<String,Object>>();
        for (var id : slots.keySet()) {
            if (alias.apply(id) == null) continue;
            var c = components.get(id);
            var info = new LinkedHashMap<String,Object>();
            info.put("id", alias.apply(id));
            info.put("title", VisualizationPlanValidator.optional(c.title(), 100));
            info.put("kind", items.get(id).kind());
            info.put("locked", !writable.test(id));
            if (c.datasetId() != null) {
                info.put("dataset", bindings.datasetAlias(c.datasetId()));
                info.put("axes", bindings.sourceAxes(c));
            }
            directory.add(info);
        }
        var fields = new LinkedHashMap<String,List<String>>();
        required.forEach((ds, ids) -> fields.put(bindings.datasetAlias(ds), ids.stream().map(bindings::fieldAlias).toList()));
        data.put("items", directory);
        data.put("required", fields);
        data.put("datasets", bindings.directory());
        return data;
    }

    List<NativeChange> changes(JsonNode node) {
        var mappings = node.path("mappings");
        require(node.size() == 4 && mappings.isArray() && !mappings.isEmpty() && mappings.size() <= required.size());
        var sources = new HashMap<String,String>();
        for (var row : mappings) {
            String from = bindings.nativeDataset(row.path("from").asText(""));
            String to = bindings.nativeDataset(row.path("to").asText(""));
            require(from != null && to != null && !from.equals(to) && required.containsKey(from)
                    && sources.putIfAbsent(from, to) == null && row.size() == 3);
            var pairs = row.path("fields");
            require(pairs.isObject() && pairs.size() == required.get(from).size());
            var result = new LinkedHashMap<String,String>();
            var used = new HashSet<String>();
            for (String old : required.get(from)) {
                var replacement = bindings.nativeField(pairs.path(bindings.fieldAlias(old)).asText(""));
                Field before = field(from, old), after = field(to, replacement);
                require(used.add(replacement) && NativeChartBindings.compatible(before.deType(), after.deType())
                        && before.agg() == after.agg() && Objects.equals(before.groupType(), after.groupType())
                        && Objects.equals(before.percentPoints(), after.percentPoints())
                        && !after.parameterized());
                result.put(old, replacement);
            }
            replacements.put(from, result);
        }
        return project((ds, id) -> {
            if (id == null) return sources.getOrDefault(ds, ds);
            if (!sources.containsKey(ds) || "-1".equals(id) || id.isEmpty()) return id;
            String mapped = replacements.get(ds).get(id);
            require(mapped != null);
            return mapped;
        }, true);
    }

    private Field field(String source, String id) {
        return datasets.get(source).fields().stream().filter(f -> f.id().equals(id)).findFirst()
                .orElseThrow(() -> new InvalidAnswer("字段不在对应的授权数据集中，请核对源和目标。"));
    }

    private interface Mapper { String map(String source, String field); }

    private List<NativeChange> project(Mapper mapper, boolean validate) {
        var result = new ArrayList<NativeChange>();
        slots.forEach((id, values) -> {
            boolean chart = "UserView".equals(items.get(id).kind());
            String source = components.get(id).datasetId();
            var writes = new LinkedHashMap<String,Object>();
            values.forEach((path, value) -> {
                Object next;
                if (chart) {
                    next = "/tableId".equals(path) ? mapper.map(source, null) : map(mapper, source, value);
                } else if (value instanceof Map<?,?> targets) {
                    var associations = new LinkedHashMap<String,Object>();
                    targets.forEach((key, ref) -> {
                        var target = components.get(key);
                        if (target == null) associations.put(key.toString(), ref);
                        else associations.put(key.toString(), map(mapper, target.datasetId(), ref));
                    });
                    next = associations;
                } else {
                    String prefix = path.substring(0, path.indexOf('/', "/propValue/".length()) + 1);
                    String dataset = (String) values.get(prefix + (path.endsWith("treeFieldList") ? "treeDatasetId" : "dataset/id"));
                    next = path.endsWith("/dataset/id") || path.endsWith("/treeDatasetId")
                            ? mapper.map(value.toString(), null) : map(mapper, dataset, value);
                }
                if (!Objects.equals(value, next)) writes.put(path, next);
            });
            if (writes.isEmpty()) return;
            if (validate) {
                require(writable.test(id));
                if (chart) {
                    var c = components.get(id);
                    require(c.axes() != null
                            && c.axes().entrySet().stream().filter(e -> !e.getValue().isEmpty())
                            .allMatch(e -> values.containsKey(e.getKey())));
                }
            }
            result.add(new NativeChange("set", chart ? "canvasViewInfo" : "componentData", id, writes, null, null));
        });
        return result;
    }

    private static Object map(Mapper mapper, String dataset, Object value) {
        if (value instanceof List<?> list) return list.stream().map(v -> mapper.map(dataset, v.toString())).toList();
        return mapper.map(dataset, value.toString());
    }

    private static void require(boolean ok) {
        if (!ok) throw new InvalidAnswer("逐一覆盖 required，使用同角色、同口径且类型兼容的目标字段。锁定组件或无法迁移的过滤条件应说明并请求确认，禁止部分替换。");
    }
}
