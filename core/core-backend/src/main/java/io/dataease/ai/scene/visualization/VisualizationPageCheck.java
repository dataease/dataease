package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;

import java.util.*;
import java.util.stream.Collectors;

import static io.dataease.ai.scene.visualization.VisualizationPlanValidator.*;

/** Evidence and editorial recommendations for a read-only check on the current draft. */
final class VisualizationPageCheck {
    private static final Set<String> FOCUS = Set.of("all", "font", "unit", "data", "layout", "style");
    private static final Map<String, String> RULE_KINDS = Map.ofEntries(
            Map.entry("bounds", "required"), Map.entry("source", "required"), Map.entry("fields", "required"),
            Map.entry("binding", "required"), Map.entry("small", "recommended"), Map.entry("unit", "recommended"),
            Map.entry("emptyQuery", "recommended"), Map.entry("title", "recommended"), Map.entry("colors", "recommended"), Map.entry("business", "unchecked"),
            Map.entry("query", "unchecked"), Map.entry("catalog", "unchecked"));
    private final Map<String, Component> components = new LinkedHashMap<>();
    private final Map<String, String> aliases = new HashMap<>();
    private final List<String> denied = new ArrayList<>();
    private final Map<String, Set<String>> evidence = new HashMap<>();
    private final Map<String, Object> metadata = new LinkedHashMap<>();

    VisualizationPageCheck(Open open, List<Dataset> datasets) {
        check(open.nativeEdit() == null && open.dashboardGrid() == null && open.addableComponents() == null
                && open.nativeReads() == null && open.targetId() == null && open.routeContext() == null);
        var all = items(open.components(), 128);
        unique(all, Component::id);
        var fields = new HashMap<String, Set<String>>();
        for (var ds : datasets) fields.put(ds.id(), ds.fields().stream().map(Field::id).collect(Collectors.toSet()));
        var display = new ArrayList<Map<String, Object>>();
        for (var component : all) {
            var id = key(component.id());
            var binding = items(component.fieldIds(), 64);
            var dataset = component.datasetId();
            var allowed = fields.get(dataset);
            // This includes extension axes that may not occur in the four primary field IDs.
            var axes = component.axes();
            boolean hasAxes = axes != null && !axes.isEmpty();
            if (dataset != null && !dataset.isBlank()
                    ? allowed == null || !allowed.containsAll(binding) || hasAxes && axes.values().stream()
                    .flatMap(axis -> items(axis, 64).stream()).anyMatch(f -> !allowed.contains(f.fieldId()))
                    : !binding.isEmpty() || hasAxes) {
                denied.add(id);
                continue;
            }
            String alias = "c" + (components.size() + 1);
            aliases.put(id, alias);
            components.put(alias, component);
            var row = new LinkedHashMap<String, Object>();
            row.put("id", alias);
            String title = optional(component.title(), 100);
            if (title != null) {
                row.put("title", title);
                evidence.computeIfAbsent(alias, ignored -> new HashSet<>()).add("visibleTitle");
            }
            String type = optional(component.type(), 64);
            if (type != null) row.put("type", type);
            display.add(row);
        }
        var facts = new ArrayList<Map<String, Object>>();
        var ids = all.stream().map(Component::id).collect(Collectors.toSet());
        for (var finding : items(open.checkFindings(), 512)) {
            String reason = finding.reason();
            check(reason != null && finding.kind() != null && finding.kind().equals(RULE_KINDS.get(reason)));
            check(finding.size() == null || "small".equals(reason) && finding.size().doubleValue() > 0
                    && finding.size().doubleValue() < 12);
            var fact = new LinkedHashMap<String, Object>();
            if (finding.componentId() == null) {
                check("unchecked".equals(finding.kind()));
            } else {
                check(ids.contains(finding.componentId()));
                String alias = aliases.get(finding.componentId());
                if (alias == null) continue;
                fact.put("id", alias);
                evidence.computeIfAbsent(alias, ignored -> new HashSet<>()).add(reason);
            }
            fact.put("kind", finding.kind());
            fact.put("reason", reason);
            if (finding.size() != null) fact.put("sizePx", finding.size());
            facts.add(fact);
        }
        metadata.put("canvasType", open.canvasType());
        metadata.put("components", display);
        metadata.put("rulesSupplied", open.checkFindings() != null);
        metadata.put("findings", facts);
    }

    List<String> denied() { return List.copyOf(denied); }
    Map<String, Object> context() { return metadata; }

    Plan answer(JsonNode model, String name) {
        require(model.isObject() && only(model, Set.of("checkFocus", "readingSuggestions", "summary")),
                "顶层只能返回 checkFocus、readingSuggestions、summary。rulesSupplied 等输入字段不能写回应答，本轮仅检查页面。");
        String focus = model.path("checkFocus").asText("");
        require(FOCUS.contains(focus), "checkFocus 只能取 all、font、unit、data、layout 或 style。");
        var rows = model.path("readingSuggestions");
        require(rows.isArray() && rows.size() <= 24, "readingSuggestions 必须是数组，最多 24 条建议，每条都要对应具体组件。没有依据时返回 []。");
        var suggestions = new ArrayList<ReadingSuggestion>();
        var seen = new HashSet<List<String>>();
        for (var row : rows) {
            require(row.isObject() && only(row, Set.of("componentId", "basis", "reason", "impact", "action")),
                    "每条建议只能包含 componentId、basis、reason、impact 和 action。");
            String alias = row.path("componentId").asText("");
            String basis = row.path("basis").asText("");
            require(components.containsKey(alias) && evidence.getOrDefault(alias, Set.of()).contains(basis)
                            && relevant(focus, basis) && seen.add(List.of(alias, basis)),
                    "使用当前可见组件的别名，basis 必须是该组件在本轮范围内已有的依据；同一组件和依据最多返回一条建议。");
            suggestions.add(new ReadingSuggestion(components.get(alias).id(), prose(row, "reason", 420),
                    prose(row, "impact", 420), prose(row, "action", 420), basis));
        }
        String summary = prose(model, "summary", 1000);
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), List.of(summary), null,
                null, null, null, null, null, null, List.copyOf(suggestions), focus);
    }

    private static boolean relevant(String focus, String basis) {
        if ("all".equals(focus)) return true;
        return switch (basis) {
            case "small" -> "font".equals(focus);
            case "unit" -> "unit".equals(focus);
            case "source", "binding", "fields", "emptyQuery", "catalog", "query", "business" -> "data".equals(focus);
            case "bounds" -> "layout".equals(focus);
            case "visibleTitle", "title", "colors" -> "style".equals(focus);
            default -> false;
        };
    }

    private static String prose(JsonNode row, String key, int limit) {
        var value = row.path(key);
        require(value.isTextual() && !value.asText().isBlank() && value.asText().length() <= limit
                        && value.asText().chars().noneMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t'),
                key + " 需要本轮回答语言的非空简短文字，最多 " + limit + " 个字符。");
        return value.asText().strip();
    }

    private static boolean only(JsonNode object, Set<String> allowed) {
        for (var it = object.fieldNames(); it.hasNext();) if (!allowed.contains(it.next())) return false;
        return true;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new InvalidAnswer(reason);
    }
}
