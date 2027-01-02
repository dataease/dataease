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
    private static final Set<String> PEER_RULES = Set.of("peerStyle", "peerStyleDifference", "peerAxisUnit", "peerAlignment");
    private static final Map<String, String> RULE_KINDS = Map.ofEntries(
            Map.entry("bounds", "required"), Map.entry("source", "required"), Map.entry("fields", "required"),
            Map.entry("binding", "required"), Map.entry("small", "recommended"), Map.entry("unit", "recommended"),
            Map.entry("emptyQuery", "recommended"), Map.entry("title", "recommended"), Map.entry("colors", "recommended"), Map.entry("business", "unchecked"),
            Map.entry("peerStyle", "recommended"), Map.entry("peerAlignment", "recommended"),
            Map.entry("peerStyleDifference", "recommended"), Map.entry("peerAxisUnit", "recommended"),
            Map.entry("query", "unchecked"), Map.entry("catalog", "unchecked"));
    private final Map<String, Component> components = new LinkedHashMap<>();
    private final Map<String, String> aliases = new HashMap<>();
    private final List<String> denied = new ArrayList<>();
    private final Map<String, Set<String>> evidence = new HashMap<>();
    private final Map<String, Set<String>> fontComparisons = new HashMap<>();
    private final Map<String, Object> metadata = new LinkedHashMap<>();
    private final VisualizationCheckLayout layout;
    private final boolean modelFirst;
    private final VisualizationRenderReview renderReview;

    VisualizationPageCheck(Open open, List<Dataset> datasets) {
        check(open.nativeEdit() == null && open.dashboardGrid() == null && open.addableComponents() == null
                && open.nativeReads() == null && open.targetId() == null && open.routeContext() == null);
        modelFirst = open.checkLayout() != null && Boolean.TRUE.equals(open.checkLayout().modelFirst());
        check(!modelFirst || open.checkFindings() == null || open.checkFindings().isEmpty());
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
                if (Boolean.TRUE.equals(component.titleEditable()) || !modelFirst && component.titleEditable() == null)
                    evidence.computeIfAbsent(alias, ignored -> new HashSet<>()).add("visibleTitle");
            }
            if (component.titleEditable() != null) row.put("titleEditable", component.titleEditable());
            if (modelFirst && Boolean.TRUE.equals(component.titleEditable()) && component.fontSize() != null
                    && component.fontSize() > 0 && component.fontSize() <= 300) row.put("titleFontSizePx", component.fontSize());
            String type = optional(component.type(), 64);
            if (type != null) row.put("type", type);
            display.add(row);
        }
        var facts = new ArrayList<Map<String, Object>>();
        var byId = all.stream().collect(Collectors.toMap(Component::id, c -> c));
        var ids = byId.keySet();
        renderReview = open.checkLayout() != null && open.checkLayout().render() != null
                ? new VisualizationRenderReview(open, aliases, components) : null;
        layout = new VisualizationCheckLayout(open.checkLayout(), open.canvasType(), aliases, byId);
        if (open.checkLayout() != null) metadata.put("checkLayout", layout.context());
        for (var finding : items(open.checkFindings(), 512)) {
            String reason = finding.reason();
            check(reason != null && finding.kind() != null && finding.kind().equals(RULE_KINDS.get(reason)));
            check(finding.size() == null || "small".equals(reason) && finding.size().doubleValue() > 0
                    && finding.size().doubleValue() < 12);
            boolean observed = "peerAxisUnit".equals(reason) || "peerStyleDifference".equals(reason);
            boolean comparison = PEER_RULES.contains(reason);
            var peer = finding.peer();
            check(comparison == (peer != null));
            var fact = new LinkedHashMap<String, Object>();
            if (peer != null) {
                var refs = items(peer.references(), 128);
                check(finding.componentId() != null && refs.size() >= (observed ? 1 : 2) && !refs.contains(finding.componentId())
                        && new HashSet<>(refs).size() == refs.size() && ids.containsAll(refs));
                if (!aliases.keySet().containsAll(refs)) continue;
                fact.put("references", refs.stream().map(aliases::get).toList());
                fact.put("property", text(peer.property(), 160));
                fact.put("current", text(peer.before(), 160));
                fact.put(observed ? "referenceValue" : "suggested", text(peer.after(), 160));
                if (Boolean.TRUE.equals(peer.fontSize())) {
                    check("peerStyle".equals(reason) || "peerStyleDifference".equals(reason));
                    fact.put("fontSize", true);
                }
            }
            if (finding.componentId() == null) {
                check("unchecked".equals(finding.kind()));
            } else {
                check(ids.contains(finding.componentId()));
                String alias = aliases.get(finding.componentId());
                if (alias == null) continue;
                fact.put("id", alias);
                if (peer != null && Boolean.TRUE.equals(peer.fontSize()))
                    fontComparisons.computeIfAbsent(alias, ignored -> new HashSet<>()).add(reason);
                evidence.computeIfAbsent(alias, ignored -> new HashSet<>()).add(reason);
            }
            fact.put("kind", finding.kind());
            fact.put("reason", reason);
            if (finding.size() != null) fact.put("sizePx", finding.size());
            facts.add(fact);
        }
        metadata.put("canvasType", open.canvasType());
        metadata.put("components", display);
        if (!modelFirst) {
            metadata.put("rulesSupplied", open.checkFindings() != null);
            metadata.put("findings", facts);
        }
    }

    List<String> denied() { return List.copyOf(denied); }
    Map<String, Object> context() { return renderReview == null ? metadata : renderReview.context(); }

    Plan answer(JsonNode model, String name) {
        if (renderReview != null) return renderReview.answer(model, name);
        require(model.isObject() && only(model, modelFirst ? Set.of("checkFocus", "readingSuggestions", "layoutSuggestions", "summary", "stylePeerGroups")
                        : Set.of("checkFocus", "readingSuggestions", "layoutSuggestions", "summary")),
                "请按本轮页面审阅协议返回分组、建议和摘要。");
        String focus = model.path("checkFocus").asText("");
        require(FOCUS.contains(focus), "checkFocus 只能取 all、font、unit、data、layout 或 style。");
        var rows = model.path("readingSuggestions");
        require(rows.isArray() && rows.size() <= 24, "readingSuggestions 必须是数组，最多 24 条建议，每条都要对应具体组件。没有依据时返回 []。");
        var suggestions = new ArrayList<ReadingSuggestion>();
        var layoutSuggestions = layout.suggestions(model.path("layoutSuggestions"), focus);
        var suggestedTargets = layout.suggestedTargets(layoutSuggestions);
        var seen = new HashSet<List<String>>();
        var offeredLayouts = model.path("layoutSuggestions");
        boolean summaryGrounded = !modelFirst || offeredLayouts.isMissingNode() ||
                offeredLayouts.isArray() && offeredLayouts.size() == (layoutSuggestions == null ? 0 : layoutSuggestions.size());
        for (var row : rows) {
            require(row.isObject() && only(row, Set.of("componentId", "basis", "reason", "impact", "action", "suggestedTitle")),
                    "阅读建议使用 componentId、basis、reason、impact、action；改写可编辑标题时另提供 suggestedTitle。");
            String alias = row.path("componentId").asText("");
            String basis = row.path("basis").asText("");
            require(!modelFirst || "layoutGeometry".equals(basis) || "visibleTitle".equals(basis),
                    "本轮基于原始草稿评审，仅可使用 layoutGeometry 或 visibleTitle。");
            require(components.containsKey(alias), "componentId 必须使用当前可见组件的别名。");
            String id = components.get(alias).id();
            boolean supported = "layoutGeometry".equals(basis) ? layout.hasGeometry(id) : evidence.getOrDefault(alias, Set.of()).contains(basis);
            boolean editableTitle = Boolean.TRUE.equals(components.get(alias).titleEditable());
            boolean titleReview = "visibleTitle".equals(basis) || "title".equals(basis);
            String suggestedTitle = null;
            // The peer style check owns font differences. A model-first review
            // sometimes labels them as a title rewrite without offering any new
            // wording. Discard that row and its summary, not valid layout fixes.
            if (modelFirst && "visibleTitle".equals(basis) && editableTitle
                    && (row.path("suggestedTitle").asText("").isBlank()
                    || row.path("suggestedTitle").asText("").strip().equals(
                    Objects.toString(components.get(alias).title(), "").strip()))) {
                summaryGrounded = false;
                continue;
            }
            if (row.has("suggestedTitle") || editableTitle && "visibleTitle".equals(basis)) {
                require(editableTitle && titleReview, "只有可编辑图表标题的建议可以提供 suggestedTitle。");
                suggestedTitle = prose(row, "suggestedTitle", 100);
                require(suggestedTitle.chars().noneMatch(Character::isISOControl)
                                && !suggestedTitle.equals(Objects.toString(components.get(alias).title(), "").strip()),
                        "suggestedTitle 必须是与当前标题不同的单行标题。");
            }
            var suggestion = new ReadingSuggestion(id, prose(row, "reason", 420),
                    prose(row, "impact", 420), prose(row, "action", 420), basis, suggestedTitle);
            if (PEER_RULES.contains(basis)) {
                // Native cards identify each property and its references. A model row only identifies the rule.
                if (!supported) summaryGrounded = false;
                else require(relevant(focus, basis, alias), "同组比较必须属于本轮检查范围。");
                continue;
            }
            require(supported && relevant(focus, basis, alias) && seen.add(List.of(alias, basis)),
                    "basis 必须是该组件在本轮范围内已有的依据；同一组件和依据最多返回一条建议。");
            if (!"layoutGeometry".equals(basis) || !suggestedTargets.contains(id)) suggestions.add(suggestion);
        }
        var summary = model.path("summary");
        boolean hasVerifiedResult = !suggestions.isEmpty() || layoutSuggestions != null && !layoutSuggestions.isEmpty();
        boolean summaryAbsent = summary.isMissingNode() || summary.isNull() || summary.isTextual() && summary.textValue().isBlank();
        List<String> advice = List.of();
        if (!(modelFirst && hasVerifiedResult && summaryAbsent)) {
            String text = prose(model, "summary", 1000);
            if (summaryGrounded) advice = List.of(text);
        }
        return new Plan(name, "keep", "keep", List.of(), List.of(), List.of(), advice, null,
                null, null, null, null, null, null, List.copyOf(suggestions), focus, layoutSuggestions,
                layout.verifiedGridCandidateIds(focus), layout.verifiedLayoutComponentIds(focus), stylePeerGroups(model.path("stylePeerGroups"), focus));
    }

    private List<StylePeerGroup> stylePeerGroups(JsonNode rows, String focus) {
        if (!modelFirst || !Set.of("all", "style", "font").contains(focus) || !rows.isArray() || rows.size() > 16) return null;
        var groups = new ArrayList<StylePeerGroup>();
        var assigned = new HashSet<String>();
        for (var group : rows) {
            var members = group.path("members");
            var reason = group.path("reason");
            if (!group.isObject() || !only(group, Set.of("members", "reason")) || !members.isArray()
                    || members.size() < 3 || members.size() > 32 || !reason.isTextual()
                    || reason.textValue().isBlank() || reason.textValue().length() > 240
                    || reason.textValue().chars().anyMatch(Character::isISOControl)) continue;
            var ids = new LinkedHashSet<String>();
            for (var alias : members) {
                var member = alias.isTextual() ? components.get(alias.textValue()) : null;
                if (member != null) ids.add(member.id());
            }
            var ordered = List.copyOf(ids);
            if (ordered.size() != members.size() || !Collections.disjoint(assigned, ids) || !layout.sameBand(ordered)) continue;
            assigned.addAll(ids);
            groups.add(new StylePeerGroup(ordered, reason.textValue().strip()));
        }
        return groups.isEmpty() ? null : List.copyOf(groups);
    }

    private boolean relevant(String focus, String basis, String alias) {
        if ("all".equals(focus)) return true;
        return switch (basis) {
            case "small" -> "font".equals(focus);
            case "unit" -> "unit".equals(focus);
            case "source", "binding", "fields", "emptyQuery", "catalog", "query", "business" -> "data".equals(focus);
            case "bounds", "peerAlignment", "layoutGeometry" -> "layout".equals(focus);
            case "peerAxisUnit" -> "unit".equals(focus) || "style".equals(focus);
            case "peerStyle", "peerStyleDifference" -> "style".equals(focus)
                    || "font".equals(focus) && fontComparisons.getOrDefault(alias, Set.of()).contains(basis);
            case "visibleTitle", "title", "colors" -> "style".equals(focus);
            default -> false;
        };
    }

    static String prose(JsonNode row, String key, int limit) {
        var value = row.path(key);
        require(value.isTextual() && !value.asText().isBlank() && value.asText().length() <= limit
                        && value.asText().chars().noneMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t'),
                key + " 需要本轮回答语言的非空简短文字，最多 " + limit + " 个字符。");
        return value.asText().strip();
    }

    static boolean only(JsonNode object, Set<String> allowed) {
        for (var it = object.fieldNames(); it.hasNext();) if (!allowed.contains(it.next())) return false;
        return true;
    }

    static void require(boolean ok, String reason) {
        if (!ok) throw new InvalidAnswer(reason);
    }
}
