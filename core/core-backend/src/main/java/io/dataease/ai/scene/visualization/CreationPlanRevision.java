package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Reconstruct a creation follow-up before normal binding, permission and proposal validation. */
final class CreationPlanRevision {
    private static final Set<String> PLAN_FIELDS = Arrays.stream(Plan.class.getRecordComponents())
            .map(RecordComponent::getName).collect(Collectors.toUnmodifiableSet());
    private static final Set<String> PRESENTATION = Set.of("name", "layout", "theme", "fontSize", "advice");

    private CreationPlanRevision() { }

    // A reuse reply with only prose leaves the preview unchanged. Ask the design
    // specialist for the actual patch without inferring intent from the author's words.
    static boolean needsDesign(ObjectNode reply, Plan plan, Plan previous) {
        if (reply.path("redesign").asBoolean(false) || reply.path("materialName").isTextual()
                || reply.path("cardMaterials").isObject() || reply.path("visualBrief").isContainerNode()) return true;
        return previous != null && reply.path("reuseContent").asBoolean(false)
                && Objects.equals(plan.name(), previous.name()) && Objects.equals(plan.theme(), previous.theme())
                && Objects.equals(plan.layout(), previous.layout()) && Objects.equals(plan.fontSize(), previous.fontSize());
    }

    static void describeChartTypes(ObjectNode data, Plan previous) {
        if (previous == null || previous.design() == null || previous.design().marks() == null) return;
        if (previous.design().report() != null && data.get("previousPlan") instanceof ObjectNode plan)
            plan.set("report", com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.pojoNode(previous.design().report()));
        for (var chart : data.path("previousPlan").path("charts")) {
            if (!(chart instanceof ObjectNode item)) continue;
            String mark = previous.design().marks().get(item.path("key").asText(""));
            String type = item.path("type").asText("");
            if ("bar".equals(type) && "horizontal".equals(mark)) item.put("type", "bar-horizontal");
            if ("pie".equals(type) && "donut".equals(mark)) item.put("type", "pie-donut");
        }
    }

    /** Editor turns use typed receipts (an empty list on the first turn). The directory wizard uses session continuation. */
    static boolean inEditor(Open open) {
        return "create".equals(open.action()) && open.dialogue() != null;
    }

    static void requireBlankEditor(Open open) {
        VisualizationPlanValidator.text(open.draftRevision(), 160);
        VisualizationPlanValidator.check(open.components() != null && open.components().isEmpty()
                && open.targetId() == null && open.nativeEdit() == null && open.dashboardGrid() == null
                && open.addableComponents() == null && open.route() == null);
    }

    // Some proposals spell out the two native axes as zero-based indexes.
    // Only the exact left/right pair has an unambiguous native equivalent.
    static void generatedAxes(ObjectNode content, Open open) {
        if (!CreationBrief.initial(open) || CreationBrief.placed(open)) return;
        for (var chart : content.path("charts")) {
            if (!(chart instanceof ObjectNode item)
                    || !Set.of("line", "bar", "dual").contains(item.path("type").asText(""))
                    || !item.path("dimensions").isArray() || item.path("dimensions").size() != 1) continue;
            var metrics = item.path("metrics");
            if (!metrics.isArray() || metrics.size() != 2 || !(metrics.get(0) instanceof ObjectNode left)
                    || !(metrics.get(1) instanceof ObjectNode right)
                    || !right.path("yAxis").isInt() || right.get("yAxis").intValue() != 1
                    || left.has("yAxis") && (!left.get("yAxis").isInt() || left.get("yAxis").intValue() != 0)) continue;
            item.put("type", "dual");
            left.remove("yAxis");
            right.remove("yAxis");
        }
    }

    /** Keep the native choice by chart key. Field validation uses the corresponding base chart. */
    static ObjectNode nativeTypes(ObjectNode content) {
        var types = content.objectNode();
        for (var chart : content.path("charts")) {
            if (!(chart instanceof ObjectNode item) || !chart.path("key").isTextual()) continue;
            String type = item.path("type").asText("");
            String base = switch (type) {
                case "bar-horizontal", "bar" -> "bar";
                case "pie-donut", "pie" -> "pie";
                default -> null;
            };
            if (base != null) {
                types.put(item.get("key").textValue(), type);
                item.put("type", base);
            }
        }
        return types;
    }

    // A model default at page level otherwise disables the native responsive type
    // hierarchy for every KPI, axis and title. A user-specified value stays authoritative.
    static void globalFont(ObjectNode answer, Open open) {
        var quote = answer.remove("fontSizeQuote");
        var literal = answer.remove("fontSizeLiteral");
        var size = answer.get("fontSize");
        if (size == null || !size.isIntegralNumber()) return;
        String excerpt = quote == null ? "" : quote.asText("");
        if (excerpt.length() <= 128 && open.purpose() != null && open.purpose().contains(excerpt)
                && quotedSize(excerpt, size.asText(), literal == null ? "" : literal.asText(""))) return;
        if (open.plan() != null && open.plan().fontSize() != null) answer.put("fontSize", open.plan().fontSize());
        else answer.remove("fontSize");
    }

    // Check numeric evidence, not the language used to ask for the edit. Quoting an
    // unrelated sentence, or "2024" for 24px, must not flatten all responsive sizes.
    private static boolean quotedSize(String excerpt, String size, String literal) {
        var digits = new StringBuilder();
        boolean numeric = false;
        for (int i = 0; i <= excerpt.length(); i++) {
            int digit = i == excerpt.length() ? -1 : Character.digit(excerpt.charAt(i), 10);
            if (digit >= 0) {
                digits.append(digit);
                numeric = true;
            } else if (!digits.isEmpty()) {
                if (size.contentEquals(digits)) return true;
                digits.setLength(0);
            }
        }
        // For a number written out in words the model supplies both verbatim spans.
        return !numeric && !literal.isBlank() && literal.length() <= 32 && literal.length() < excerpt.length()
                && excerpt.contains(literal);
    }

    static Plan read(ObjectMapper mapper, ObjectNode answer, String target, Plan prior) throws JsonProcessingException {
        return read(mapper, answer, CreationSurface.of(target, null), prior);
    }

    // The editor owns the design surface. Echoing its orientation supplies no
    // analytical layout change. A conflicting direction still needs correction.
    private static void presentation(ObjectNode answer, CreationSurface surface, Plan prior) {
        var layout = answer.path("layout").asText("");
        boolean sameOrientation = "landscape".equals(layout) && surface.width() > surface.height()
                || "portrait".equals(layout) && surface.height() > surface.width();
        if (sameOrientation) {
            answer.put("layout", prior == null ? "keep" : prior.layout());
        } else if (!layout.isBlank() && !VisualizationPlanValidator.LAYOUTS.contains(layout)) {
            throw new InvalidAnswer("layout 描述分析布局，只能用 keep、overview、comparison 或 trend。"
                    + "画布方向由编辑器决定。没有指定分析布局时用 keep，保留已确定的数据绑定和查询条件。");
        }
        var theme = answer.path("theme").asText("");
        if (!theme.isBlank() && !VisualizationPlanValidator.CREATION_THEMES.contains(theme))
            throw new InvalidAnswer("theme 只能用 keep、business、teal、light 或 dark。请保留原图表、数据和筛选。");
    }

    static Plan read(ObjectMapper mapper, ObjectNode answer, CreationSurface surface, Plan prior) throws JsonProcessingException {
        presentation(answer, surface, prior);
        // Presentation and material references are bound by the design pass, never by content JSON.
        answer.remove(List.of("design", "visualBrief", "materialName", "cardMaterials",
                "headerIllustration", "backdrop", "drawing"));
        var template = answer.remove("templateName");
        var redesign = answer.remove("redesign");
        var requested = answer.remove("reflow");
        var rows = answer.remove("authorRows");
        if (requested != null && !requested.isBoolean()) throw new InvalidAnswer("reflow 必须是布尔值。");
        if (redesign != null && !redesign.isBoolean()) throw new InvalidAnswer("redesign 必须是布尔值。");
        boolean reflow = requested != null && requested.booleanValue() || rows != null && !rows.isEmpty()
                || template != null && template.isTextual();

        var reuse = answer.remove("reuseContent");
        if (reuse != null && !reuse.isBoolean()) throw new InvalidAnswer("reuseContent 必须是布尔值。");
        if (reuse != null && reuse.booleanValue()) {
            if (!CreationLayoutAgent.eligible(prior)) throw new InvalidAnswer("当前没有可复用的完整页面，请返回完整方案。");
            answer.fieldNames().forEachRemaining(key -> {
                if (!PRESENTATION.contains(key))
                    throw new InvalidAnswer("复用内容时只返回要修改的页面属性。更换组件或绑定时请返回完整方案。");
            });
            if (!answer.has("name")) answer.put("name", prior.name());
            if (!answer.has("layout")) answer.put("layout", prior.layout());
            if (!answer.has("theme")) answer.put("theme", prior.theme());
            if (!answer.has("fontSize") && prior.fontSize() != null) answer.put("fontSize", prior.fontSize());
            answer.set("charts", mapper.valueToTree(prior.charts()));
            answer.set("queries", mapper.valueToTree(prior.queries()));
        }

        // Only the layout agent can introduce placements. Preserve known ones by key for local edits.
        for (var chart : answer.path("charts")) if (chart instanceof ObjectNode node) node.remove("slot");
        for (var query : answer.path("queries")) if (query instanceof ObjectNode node) node.remove("row");
        // Empty extensions occasionally accompany a complete content plan. Do not spend
        // another model turn regenerating it. Keep all nested and populated fields strict.
        answer.remove(answer.properties().stream().filter(e -> !PLAN_FIELDS.contains(e.getKey()))
                .filter(e -> e.getValue().isNull() || e.getValue().isContainerNode() && e.getValue().isEmpty()
                        || e.getValue().isTextual() && e.getValue().textValue().isBlank())
                .map(Map.Entry::getKey).toList());
        var content = mapper.treeToValue(answer, Plan.class);
        return reflow || prior == null ? content : CreationLayoutAgent.reusePositions(surface, content, prior);
    }

    // Some models echo the read-only selection alongside a complete page. Accept only
    // an exact echo. It must never redefine the scope or the meaning of “the first dataset”.
    static void removeSelectionEcho(ObjectNode answer, List<String> selected, Map<String, String> aliases) {
        var echo = answer.remove("selectedDatasetIds");
        if (echo == null || echo.isNull() || echo.isArray() && echo.isEmpty()) return;
        var expected = selected == null ? List.<String>of() : selected.stream().distinct().toList();
        if (!echo.isArray() || echo.size() != expected.size())
            throw new InvalidAnswer("selectedDatasetIds 是只读输入，不要在方案中返回或修改。");
        for (int i = 0; i < echo.size(); i++) {
            var key = echo.get(i).asText();
            if (key.contains("F") || !expected.get(i).equals(aliases.get(key)))
                throw new InvalidAnswer("请按输入中所选数据集的原始顺序理解作者的指代，切勿重新选择或排序。");
        }
    }

    // Compare model references before decoding aliases, never field display names or database IDs.
    static Set<String> normalizeBindings(ObjectNode answer, Map<String, String> aliases) {
        for (var chart : answer.path("charts")) {
            if (!(chart instanceof ObjectNode node)) continue;
            // Ignore a duplicate spelling only when it repeats the exact same
            // authorized dataset alias. Conflicting sources remain invalid.
            String dataset = chart.path("datasetId").textValue();
            if (dataset != null && dataset.equals(chart.path("dataset_id").textValue())
                    && aliases.containsKey(dataset)) node.remove("dataset_id");
            for (String axis : List.of("dimensions", "metrics", "filters")) {
                for (var binding : chart.path(axis)) {
                    if (!(binding instanceof ObjectNode field)) continue;
                    normalizeFieldAlias(field, dataset, aliases);
                    if ("metrics".equals(axis) && field.has("recordCount")) normalizeCount(field, dataset, aliases);
                }
            }
            if (chart.get("sort") instanceof ObjectNode sort) normalizeFieldAlias(sort, dataset, aliases);
            normalizeSort(node);
            if (node.hasNonNull("limit")) {
                var limit = node.get("limit");
                if (!limit.isIntegralNumber() || !limit.canConvertToInt())
                    throw new InvalidAnswer("图表 limit 需要填写整数。");
            }
        }
        var allTargets = new HashSet<String>();
        // $query addresses the entire query bar in layout instructions. If a
        // model copies it to individual controls, assign unused local keys
        // before resolving targets. Never rewrite chart keys or authorRows.
        var used = new HashSet<String>();
        for (String list : List.of("charts", "queries"))
            for (var item : answer.path(list)) used.add(item.path("key").asText("").strip());
        int index = 0;
        for (var query : answer.path("queries")) {
            if (!(query instanceof ObjectNode field)) continue;
            if ("$query".equals(field.path("key").textValue())) {
                String key;
                do {
                    key = "query_" + ++index;
                } while (!used.add(key));
                field.put("key", key);
            }
            String dataset = query.path("datasetId").textValue();
            normalizeFieldAlias(field, dataset, aliases);
            // Only the explicit all shorthand may expand. Never widen a list, guess a
            // cross-source mapping or put the shorthand into an application receipt.
            if (!"all".equals(query.path("targets").textValue())) continue;
            if (dataset == null || !aliases.containsKey(dataset))
                throw new InvalidAnswer("查询条件需指定当前已授权的数据集别名。");
            if (query.path("key").isTextual()) allTargets.add(query.get("key").textValue().strip());
            var targets = field.putArray("targets");
            for (var chart : answer.path("charts")) {
                if (dataset.equals(chart.path("datasetId").textValue()) && chart.path("key").isTextual())
                    targets.add(chart.get("key"));
            }
            if (targets.isEmpty()) throw new InvalidAnswer("查询条件没有同源图表，请核对数据集和图表来源。");
        }
        return allTargets;
    }

    // A model may put a JSON closing delimiter inside a quoted alias. Only repair
    // an exact field token from this dataset in the current authorized directory.
    // The field directory uses recordCount as a descriptive flag. Some
    // providers copy the flag in place of the corresponding field token.
    // Resolve only a unique authorised row counter on this very dataset.
    private static void normalizeCount(ObjectNode metric, String dataset, Map<String, String> aliases) {
        String token = null;
        if (dataset != null && !dataset.contains("F") && aliases.containsKey(dataset)) {
            for (var item : aliases.entrySet()) {
                if (!item.getKey().startsWith(dataset + "F") || !"-1".equals(item.getValue())) continue;
                if (token != null) throw new InvalidAnswer("当前来源行数口径不唯一，请核对目录中用于行数统计的 fieldId。");
                token = item.getKey();
            }
        }
        if (token == null || !metric.path("recordCount").isBoolean() || !metric.path("recordCount").booleanValue()
                || !"count".equals(metric.path("aggregation").textValue())
                || metric.hasNonNull("fieldId") && !token.equals(metric.path("fieldId").textValue()))
            throw new InvalidAnswer("recordCount 是字段目录标记。行数用同源系统行数字段的 fieldId 和 count，"
                    + "业务对象数用对应标识的 fieldId 和 count_distinct，指标中不要添加 recordCount。");
        metric.put("fieldId", token);
        metric.remove("recordCount");
    }

    private static void normalizeFieldAlias(ObjectNode field, String dataset, Map<String, String> aliases) {
        String raw = field.path("fieldId").textValue();
        if (raw == null || dataset == null || !aliases.containsKey(dataset)) return;
        // Some system fields have the same native ID in every dataset. A cross-source
        // alias must be rejected before decoding loses the identity of its source.
        if (aliases.containsKey(raw)) {
            if (!raw.startsWith(dataset + "F"))
                throw new InvalidAnswer("字段 " + raw + " 不属于 " + dataset + "。请核对该图或查询条件的来源，只引用同一数据集的字段别名。");
            return;
        }
        String token = raw.strip();
        if (token.endsWith("}") || token.endsWith("]")) token = token.substring(0, token.length() - 1).stripTrailing();
        if (token.startsWith(dataset + "F") && aliases.containsKey(token)) field.put("fieldId", token);
    }

    private static void normalizeSort(ObjectNode chart) {
        var sort = chart.remove("sort");
        if (sort == null || sort.isNull()) return;
        String id = sort.path(sort.has("fieldId") ? "fieldId" : "field").textValue();
        String order = sort.path("order").textValue();
        if (sort.size() != 2 || id == null || order == null || !VisualizationPlanValidator.SORTS.contains(order))
            throw new InvalidAnswer("请把 sort 写在需要排序的维度或指标中，值为 asc、desc 或 none。");
        ObjectNode target = null;
        for (String group : Set.of("dimensions", "metrics")) {
            for (var binding : chart.path(group)) {
                if (binding instanceof ObjectNode field && id.equals(field.path("fieldId").textValue())) {
                    if (target != null || field.hasNonNull("sort") && !order.equals(field.path("sort").textValue()))
                        throw new InvalidAnswer("排序字段有多个口径，请将 sort 直接写入目标字段。");
                    target = field;
                }
            }
        }
        if (target == null) throw new InvalidAnswer("只能按本图已绑定的维度或指标排序。");
        target.put("sort", order);
    }
}
