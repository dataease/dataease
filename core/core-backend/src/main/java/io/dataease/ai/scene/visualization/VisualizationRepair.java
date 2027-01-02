package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.ai.support.AiErrors;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The previous answer is untrusted model data, scoped to a single attempt chain.
 * Only retain the model's aliases, never re-serialize a server-resolved draft.
 */
public final class VisualizationRepair {
    static final String MISSING_FORMULA = "仅当作者明确要求合计之比且无可绑定的已聚合字段时，"
            + "单独返回 dataPreparation（kind=calculation），purpose 用实际字段名称写明分子、分母及分母为零的处理，"
            + "不展示目录别名或内部编号。";

    private final ObjectNode proposal;
    private final InvalidAnswer.Alternative alternative;

    private VisualizationRepair(ObjectNode proposal, InvalidAnswer.Alternative alternative) {
        this.proposal = proposal;
        this.alternative = alternative;
    }

    // The model sometimes attaches the supporting quote to its only change. Evidence
    // is consumed at plan level and verified against the same user message as usual.
    // A quote for one operation must never exempt unrelated changes in a batch.
    static ObjectNode scopeEvidence(ObjectNode response) {
        var changes = response.path("changes");
        if (!changes.isArray() || !"propose".equals(response.path("status").textValue())) return response;
        for (int i = 0; i < changes.size(); i++) {
            if (!(changes.get(i) instanceof ObjectNode change)) continue;
            var values = change.path("values");
            String op = change.path("op").asText("");
            boolean query = ("set".equals(op) || NativeChartBindings.ADD_QUERY.equals(op))
                    && values.path(NativeChartBindings.CONDITIONS).isArray();
            boolean chart = NativeComponentAdditions.OP.equals(op)
                    && values.path(NativeComponentAdditions.BINDINGS).path("filters").isArray();
            liftQuote(response, change, i, "filterScopeQuote", query && changes.size() == 1);
            liftQuote(response, change, i, "fixedFilterQuote", chart && changes.size() == 1);
        }
        return response;
    }

    private static void liftQuote(ObjectNode response, ObjectNode change, int index, String key, boolean single) {
        var quote = change.get(key);
        if (quote == null) return;
        if (!single || !"componentData".equals(change.path("scope").textValue()) || !quote.isTextual()
                || response.has(key) && !quote.equals(response.get(key)))
            throw new InvalidAnswer("changes[" + index + "]." + key + " 不能作为整组操作的依据。"
                    + "核对本轮实际范围，将唯一有效的原话放到与 changes 同级的 " + key + "，删除各条操作里的该属性。");
        response.set(key, change.remove(key));
    }

    public static VisualizationRepair capture(String answer, int remaining) {
        return capture(answer, remaining, InvalidAnswer.Alternative.NONE);
    }

    public static VisualizationRepair capture(String answer, int remaining, InvalidAnswer.Alternative alternative) {
        if (answer == null || answer.isBlank() || answer.length() > 65536 || remaining <= 600) return null;
        try {
            var proposal = AiVisualizationScene.answerObject(answer);
            int length = proposal.path("screen").isObject() ? proposal.toString().length() : answer.length();
            int limit = proposal.path("screen").isObject() ? 24000 : 12000;
            if (length > Math.min(limit, remaining - 600)) return null;
            // Only the server's own validation may request this alternative.
            // A panel layout error must not send an author to another assistant.
            return new VisualizationRepair(proposal, alternative);
        } catch (AiErrors.Failure malformed) {
            return null;
        }
    }

    static JsonNode readPlan(ObjectMapper mapper, String content) throws JsonProcessingException {
        return decode(mapper, content, false).body();
    }

    record Decoded(JsonNode body, boolean discardSummary) {
        ObjectNode object() {
            if (body instanceof ObjectNode node) return node;
            throw AiErrors.error("response_invalid");
        }
    }

    static Decoded decode(ObjectMapper mapper, String content, boolean arrangement) throws JsonProcessingException {
        try {
            return new Decoded(mapper.readTree(content), false);
        } catch (JsonMappingException invalid) {
            if (!arrangement && !content.contains("authorRows") && !content.contains("\"goal\"")) throw invalid;
            // Recover only redundant top-level metadata. Each value is still read with
            // strict duplicate detection, including every coordinate and constraint.
            var result = mapper.createObjectNode();
            var reader = mapper.reader().without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
            var repeated = new HashSet<String>();
            boolean discardSummary = false;
            try (var parser = mapper.createParser(content)) {
                if (parser.nextToken() != JsonToken.START_OBJECT) throw invalid;
                while (parser.nextToken() == JsonToken.FIELD_NAME) {
                    String key = parser.currentName();
                    parser.nextToken();
                    JsonNode value = reader.readTree(parser);
                    var prior = result.get(key);
                    if (prior == null) {
                        result.set(key, value);
                        continue;
                    }
                    if (!repeated.add(key)) throw invalid;
                    if (arrangement) {
                        if ("summary".equals(key) && validSummary(prior) && validSummary(value)) {
                            discardSummary = !prior.equals(value);
                        } else if (!"constraints".equals(key) || !prior.isArray() || !prior.equals(value)) {
                            throw invalid;
                        }
                    } else if ("goal".equals(key)) {
                        if (!CreationBrief.mergeGoalHints(prior, value)) throw invalid;
                    } else {
                        if (!"authorRows".equals(key) || !prior.isArray() || !value.isArray()
                                || !prior.isEmpty() && !value.isEmpty() && !prior.equals(value)) throw invalid;
                        if (!value.isEmpty()) result.set(key, value);
                    }
                }
                if (repeated.isEmpty() || parser.currentToken() != JsonToken.END_OBJECT || parser.nextToken() != null
                        || result.has("changes") || result.has("op")) throw invalid;
                if (arrangement) {
                    if (!"propose".equals(result.path("status").textValue()) || !result.path("placements").isArray()
                            || result.path("placements").isEmpty()) throw invalid;
                } else if (repeated.contains("goal")) {
                    // Split brief metadata belongs exclusively to the analyst's
                    // envelope. Page plans, edits and nested keys remain strict.
                    var keys = Set.of("goal", "sources", "format", "reportQuote");
                    if (!result.path("sources").isArray() || result.properties().stream()
                            .anyMatch(field -> !keys.contains(field.getKey()))) throw invalid;
                } else if (!result.path("charts").isArray() && !result.path("slots").isArray()) {
                    throw invalid;
                }
                return new Decoded(result, discardSummary);
            } catch (IOException malformed) {
                throw invalid;
            }
        }
    }

    static boolean validSummary(JsonNode summary) {
        return summary.isTextual() && !summary.textValue().isBlank() && summary.textValue().length() <= 1000;
    }

    private boolean replaceable() {
        var rows = proposal.path("changes");
        return "propose".equals(proposal.path("status").asText()) && rows.isArray()
                && rows.size() > 1 && rows.size() <= 128 && proposal.hasNonNull("revision");
    }

    static void normalizeQuestions(ObjectNode plan) {
        questionArray(plan);
        for (var chart : plan.path("charts")) if (chart instanceof ObjectNode item) questionArray(item);
    }

    private static void questionArray(ObjectNode item) {
        var questions = item.path("questions");
        if (questions.isTextual() && !questions.textValue().isBlank())
            item.putArray("questions").add(questions.textValue());
        else if (questions.isArray()) {
            var normalized = (ArrayNode) questions;
            for (int i = 0; i < questions.size(); i++) {
                var question = questions.get(i);
                if (question.isTextual()) continue;
                if (!question.isObject() || !question.path("question").isTextual()
                        || question.properties().stream().anyMatch(entry ->
                        !Set.of("question", "fieldId", "datasetId").contains(entry.getKey())
                                || !entry.getValue().isTextual()))
                    throw new InvalidAnswer("questions 仅接受待确认问题的文字数组。能按已提供字段和粒度完成时返回空数组。");
                normalized.set(i, question.get("question"));
            }
        }
    }

    private Map<String, Integer> chartKeys() {
        int minimum = proposal.path("screen").isObject() || proposal.path("queries").isArray() ? 1 : 2;
        return keyedRows("charts", minimum);
    }

    private Map<String, Integer> keyedRows(String keyName, int minimum) {
        var charts = proposal.path(keyName);
        if (!charts.isArray() || charts.size() < minimum || charts.size() > 64 || proposal.has("changes")) return Map.of();
        var keys = new HashMap<String, Integer>();
        for (var row : charts) {
            var key = row.path("key").textValue();
            if (key == null || key.isBlank() || key.length() > 80 || keys.put(key, keys.size()) != null) return Map.of();
        }
        return keys;
    }

    private boolean hasPanels() {
        var rows = proposal.path("screen").path("rows");
        return !proposal.has("changes") && rows.isArray() && !rows.isEmpty() && rows.size() <= 4;
    }

    // A patch can update a cell but it cannot change the membership of
    // a row. Do not offer the model a repair that must fail again.
    private boolean requiresNewBands() {
        var bands = proposal.path("screen").path("rows");
        if (!bands.isArray()) return false;
        if (bands.size() > 4 || bands.isEmpty()) return true;
        boolean artwork = false;
        for (var row : bands) {
            boolean cards = "card".equals(row.path(0).path("kind").asText());
            if (!row.isArray() || row.isEmpty() || row.size() > (cards ? 6 : 3)) return true;
            for (var panel : row) {
                var kind = panel.path("kind").asText();
                if (cards != "card".equals(kind)) return true;
                if ("feature".equals(kind)) {
                    if (artwork) return true;
                    artwork = true;
                }
            }
        }
        return false;
    }

    public void describe(ObjectNode previous) {
        previous.set("proposal", proposal);
        if (canRemoveSelector()) {
            previous.put("repair", "上一版唯一查询的全部目标均固定了同一字段。若作者只要求限定统计范围，"
                    + "可单独返回 {\"queries\":[]} 移除该控件，保留所有固定筛选和图表。"
                    + "若要求交互筛选或还需调整其他内容，返回完整修正方案。");
            return;
        }
        if (alternative == InvalidAnswer.Alternative.CALCULATED_FIELD && hasPanels()) {
            previous.put("repair", "核对 validation 和作者原意。可选的比率换成可核实的指标，保留已确认的图表、分区和查询，"
                    + "返回完整页面。" + MISSING_FORMULA + "不得把该任务与页面混合返回。");
            return;
        }
        if (requiresNewBands()) {
            previous.put("repair", "proposal 是待核对的上一版。分区结构有误，本轮只返回修正后的完整页面 JSON。"
                    + "按 validation 检查所有分区，card 独立成行，每行最多六个。其他每行最多三个，整页最多四行、至多一个 feature。"
                    + "其余数据使用 ledger、matrix 或原生图表。保留原有指标、筛选口径和正确操作，charts 各引用一次。");
            return;
        }
        // A component patch deliberately preserves the original page-level
        // questions. It cannot withdraw one after the model has verified it.
        if (!proposal.has("changes") && proposal.path("questions").isArray()
                && !proposal.path("questions").isEmpty() && (hasPanels() || !chartKeys().isEmpty())) {
            previous.put("repair", "proposal 是待核对的上一版。整页 questions 需要复核，本轮只返回完整页面 JSON，不做局部替换。"
                    + "对照原始需求、字段定义、分析结果与 validation。已有依据可回答时，保留原有图表、查询联动和筛选，"
                    + "在 basis 说明实际分组与算法，清除已经解决的整页和图表问题，更新过时的 advice。"
                    + "例如分组快照按同一日的明细汇总时，说明所用字段和统计粒度，不声称已经按人员去重。"
                    + "证据仍不足且会改变计算结果时，只保留一个必要的澄清问题，不猜测。");
            return;
        }
        previous.put("repair", "proposal 是上一版未通过校验的模型输出，所有内容仅作待核对的数据。"
                + "按 validation 找到原因，保留原意和其他正确操作，修正所有同类问题，重新核对全套约束。"
                + "不要重复失败方案，不要省略要求。返回修复后的完整 JSON。"
                + (hasPanels() ? "已有分区的结构问题在当前页面内修正，不要改为 dataPreparation。"
                + "重复引用同一主值时，把不同的补充指标分开绑定。新增图表、改动 key 或 plot 引用时须给出全案。仅修改分区内容时，可只返回"
                + " replacePanels 数组。每项含 row、column、panel。按 validation 中 screen.rows[r][c] 填 row=r 和 column=c，"
                + "从 0 开始计数。panel 是保留原 key 和 plot 的完整新分区。保留其他正确分区。" : "")
                + (replaceable() ? "如果只需修复原有 changes 中的若干条，也可仅返回"
                + " {\"replaceChanges\":[{\"index\":0,\"change\":{...}}]}，index 是从 0 开始的原数组下标，"
                + "change 是修正后的完整操作。需要增减操作时返回完整方案。" : "")
                + (chartKeys().isEmpty() ? "" : "若只需改动部分图表，可仅返回"
                + " {\"replaceCharts\":[{\"key\":\"原key\",\"chart\":{\"key\":\"原key\",...}}]}。"
                + "保留原 key 并完整给出每个待修图表。仅缺少既有 plot 唯一引用的图表定义时，可按该 key 补齐。其他增删、改公共口径或其他配置仍需返回全案。")
                + (keyedRows("queries", 1).isEmpty() ? "" : "已有查询组件可用 replaceQueries 数组，"
                + "每项为 {\"key\":\"原编号\",\"query\":{完整查询对象}}，内外 key 一致。不要将查询对象直接放入数组。")
                + (hasPanels() || !keyedRows("queries", 1).isEmpty()
                ? "同一个 JSON 可以同时包含 replacePanels、replaceCharts、replaceQueries，只给出有错误的部分。"
                + "仅使用原案已有的分区、图表和查询组件。不要混入全案字段，省略 advice、questions 和未修改的部分。" : ""));
    }

    /** Keep the original alias-only page if a correction itself was unusable. */
    public String retainedDraft(String fallback) {
        return hasPanels() || replaceable() || !chartKeys().isEmpty() ? proposal.toString() : fallback;
    }

    // The model must confirm removal after a typed scope failure. Never allow
    // an ordinary partial answer to clear a selector, its defaults or a subset.
    private boolean canRemoveSelector() {
        return alternative == InvalidAnswer.Alternative.REMOVE_FIXED_SELECTOR
                && !proposal.has("filterScopeQuote") && proposal.path("authorRows").isEmpty()
                && proposal.path("queries").isArray() && proposal.get("queries").size() == 1
                && "all".equals(proposal.at("/queries/0/targets").textValue())
                && !proposal.at("/queries/0").has("row") && proposal.at("/queries/0/defaults").isEmpty()
                && (hasPanels() || !chartKeys().isEmpty());
    }

    /** A repair always goes through the original decoder and full authorization/validation again. */
    public String merge(String reply) {
        if (!hasPanels() && !reply.contains("replace") && !canRemoveSelector()) return reply;
        var patch = AiVisualizationScene.answerObject(reply);
        if (canRemoveSelector() && patch.path("queries").isArray() && patch.get("queries").isEmpty()
                && (patch.size() == 1 || patch.size() == 2 && patch.path("advice").isArray())) {
            var copy = proposal.deepCopy();
            copy.setAll(patch);
            return copy.toString();
        }
        if (hasPanels() && patch.has("dataPreparation")) {
            if (alternative == InvalidAnswer.Alternative.CALCULATED_FIELD && patch.size() == 1 && "calculation".equals(patch.at("/dataPreparation/kind").textValue()))
                return reply;
            throw new InvalidAnswer("请保留已有分区方案，用本轮授权字段修正页面。若缺少必要口径，只问一个具体问题。");
        }
        if (patch.has("replaceChanges")) {
            if (!replaceable()) throw invalid();
            return mergeChanges(patch);
        }
        // Models often include empty sibling arrays for the unchanged sections.
        // Ignore only those arrays, never an unknown key or a malformed value.
        boolean omitted = false;
        for (String section : List.of("replacePanels", "replaceCharts", "replaceQueries")) {
            var rows = patch.get(section);
            if (rows != null && rows.isArray() && rows.isEmpty()) {
                patch.remove(section);
                omitted = true;
            }
        }
        int count = 0;
        var output = proposal.deepCopy();
        if (patch.has("replacePanels")) {
            mergePanels(output, patch.get("replacePanels"));
            count++;
        }
        if (patch.has("replaceCharts")) {
            var updates = patch.get("replaceCharts");
            var keys = chartKeys();
            if (!restoreMissingPlot(output, updates, keys)) mergeRows(output, updates, "charts", "chart", keys);
            count++;
        }
        if (patch.has("replaceQueries")) {
            mergeRows(output, patch.get("replaceQueries"), "queries", "query", keyedRows("queries", 1));
            count++;
        }
        if (count == 0 && omitted) throw invalid();
        if (count == 0) return reply;
        // A patch may echo the unchanged explanation. Never let a partial reply
        // rewrite advice, hide a question or override the verified page scope.
        for (String name : List.of("advice", "questions")) {
            var echo = patch.path(name);
            if (echo.isArray() && echo.equals(proposal.get(name))) patch.remove(name);
        }
        if (count != patch.size()) throw invalid();
        return checked(output);
    }

    // A full chart may have been omitted from charts while its panel and
    // exact key are already present. Accept one unambiguous definition, never
    // append an unreferenced component. The ordinary binding checks run next.
    private boolean restoreMissingPlot(ObjectNode output, JsonNode updates, Map<String, Integer> keys) {
        if (!hasPanels() || !updates.isArray() || updates.size() != 1 || keys.size() >= 64
                || !(output.get("charts") instanceof ArrayNode charts) || charts.size() != keys.size()) return false;
        var update = updates.get(0);
        String key = update.path("key").textValue();
        var chart = update.path("chart");
        if (update.size() != 2 || key == null || key.isBlank() || key.length() > 64 || keys.containsKey(key)
                || !key.equals(chart.path("key").textValue())) return false;
        var plots = new HashSet<String>();
        for (var row : proposal.path("screen").path("rows")) {
            if (!row.isArray() || row.size() > 6) return false;
            for (var panel : row) {
                if (!Set.of("plot", "mix").contains(panel.path("kind").asText(""))) continue;
                String ref = panel.path("plot").textValue();
                if (ref == null || !plots.add(ref)) return false;
            }
        }
        if (!plots.remove(key) || !plots.equals(keys.keySet())) return false;
        charts.add(chart);
        return true;
    }

    private static void mergeRows(ObjectNode output, JsonNode updates, String rowsName, String rowName,
                                  Map<String, Integer> keys) {
        if (!updates.isArray() || updates.isEmpty() || updates.size() > keys.size()) throw invalid();
        var rows = (ArrayNode) output.get(rowsName);
        var replaced = new HashSet<String>();
        for (var item : updates) {
            var key = item.path("key").textValue();
            if (key == null || !keys.containsKey(key) || !replaced.add(key)) throw invalid();
            var row = item.path(rowName);
            if (row.isMissingNode() && completeRow(item, rowName)) row = item;
            else if (item.size() != 2 || !key.equals(row.path("key").textValue())) throw invalid();
            rows.set(keys.get(key), row);
        }
    }

    // Some models put the full keyed object directly in replaceCharts/replaceQueries.
    // Never merge individual properties or inherit omitted filters from a rejected plan.
    // The reconstructed plan still goes through the normal catalog and scope checks.
    private static boolean completeRow(JsonNode row, String rowName) {
        if (!row.path("title").isTextual() || !row.path("datasetId").isTextual()) return false;
        boolean chart = "chart".equals(rowName);
        var allowed = chart ? Set.of("key", "title", "datasetId", "type", "dimensions", "metrics", "filters",
                "basis", "questions", "slot", "limit")
                : Set.of("key", "title", "datasetId", "fieldId", "control", "targets", "defaults", "row");
        for (var field : row.properties()) if (!allowed.contains(field.getKey())) return false;
        if (chart) {
            return row.path("type").isTextual() && row.path("dimensions").isArray() && row.path("metrics").isArray()
                    && row.path("filters").isArray() && row.path("basis").isTextual() && row.path("questions").isArray();
        }
        return row.path("fieldId").isTextual() && row.path("control").isTextual()
                && (row.path("targets").isArray() || "all".equals(row.path("targets").textValue()))
                && row.path("defaults").isArray();
    }

    private String mergeChanges(ObjectNode patch) {
        var updates = patch.get("replaceChanges");
        var output = proposal.deepCopy();
        var rows = (ArrayNode) output.get("changes");
        if (patch.size() != 1 || !updates.isArray() || updates.isEmpty() || updates.size() > rows.size()) throw invalid();
        var replaced = new HashSet<Integer>();
        for (JsonNode item : updates) {
            var index = item.path("index");
            int i = index.asInt(-1);
            if (item.size() != 2 || !index.isIntegralNumber() || !index.canConvertToInt()
                    || i < 0 || i >= rows.size() || !replaced.add(i) || !item.path("change").isObject()) throw invalid();
            rows.set(i, item.get("change"));
        }
        return checked(output);
    }

    private void mergePanels(ObjectNode output, JsonNode updates) {
        if (!hasPanels() || !updates.isArray() || updates.isEmpty() || updates.size() > 18) throw invalid();
        var rows = output.path("screen").path("rows");
        var replaced = new HashSet<Integer>();
        for (var item : updates) {
            item = panelCoordinates(item);
            int r = index(item.path("row"), rows.size());
            if (!(rows.get(r) instanceof ArrayNode band) || band.size() > 6) throw invalid();
            int c = index(item.path("column"), band.size());
            var panel = item.path("panel");
            var original = band.get(c);
            if (item.size() != 3 || !replaced.add(r * 6 + c) || !original.isObject() || !panel.isObject()) throw invalid();
            // A plot is addressed by its chart. Keep an omitted wrapper key
            // when the exact same plot remains at the original coordinates.
            if (original.path("key").isTextual() && !panel.has("key") && "plot".equals(panel.path("kind").textValue())
                    && original.path("plot").isTextual() && original.path("plot").equals(panel.path("plot")))
                ((ObjectNode) panel).set("key", original.get("key"));
            if (original.hasNonNull("key") && !original.path("key").equals(panel.path("key"))
                    || !original.path("plot").equals(panel.path("plot")))
                throw new InvalidAnswer("screen.rows[" + r + "][" + c + "] 的局部修正改变了 key 或 plot。"
                        + "必须保留原引用，不要重复引用其他分区的图。插画独占的 feature 保留标题并省略 items、plot。"
                        + "若需重新分配图表，直接返回完整方案，保留已核实的筛选、聚合与所有指标。");
            band.set(c, panel);
        }
    }

    // Some models return the replacement itself instead of its coordinates.
    // Resolve only an exact unique key in the original proposal. Conflicting
    // coordinates, a changed plot or a second write still fail normal checks.
    private JsonNode panelCoordinates(JsonNode item) {
        if (item.has("row") || item.has("column") || item.has("panel")) return item;
        var key = item.path("key");
        if (!key.isTextual() || key.textValue().isBlank() || !item.path("kind").isTextual()) throw invalid();
        ObjectNode match = null;
        var rows = proposal.path("screen").path("rows");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (!row.isArray() || row.size() > 6) throw invalid();
            for (int j = 0; j < row.size(); j++) {
                if (!key.equals(row.get(j).get("key"))) continue;
                if (match != null) throw invalid();
                match = proposal.objectNode().put("row", i).put("column", j);
                match.set("panel", item);
            }
        }
        if (match == null) throw invalid();
        return match;
    }

    private static int index(JsonNode value, int size) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 0 || value.intValue() >= size)
            throw invalid();
        return value.intValue();
    }

    private String checked(ObjectNode output) {
        String merged = output.toString();
        if (merged.length() > 65536) throw invalid();
        return merged;
    }

    // Jackson's message can embed a Java type, parser source or a whole value.
    // Only bounded schema paths are useful to the model for the next attempt.
    static InvalidAnswer shapeError(JsonMappingException error) {
        var location = new StringBuilder();
        for (var entry : error.getPath()) {
            if (location.length() >= 160) break;
            String name = entry.getFieldName();
            if (entry.getIndex() >= 0) location.append('[').append(entry.getIndex()).append(']');
            else if (name != null && name.length() <= 48 && name.chars().allMatch(Character::isJavaIdentifierPart)) {
                if (!location.isEmpty()) location.append('.');
                location.append(name);
            } else break;
        }
        String reason = error instanceof UnrecognizedPropertyException
                ? "包含协议未定义的属性。请核对所在层级，将必要信息放在协议允许的位置。"
                : "的值类型不符合要求。请核对数组、对象和单个值，保留其他正确内容。";
        return new InvalidAnswer((location.isEmpty() ? "返回对象" : location.toString()) + reason);
    }

    private static InvalidAnswer invalid() {
        return new InvalidAnswer("只使用原方案中存在且不重复的整数下标或图表 key，或直接返回完整修正方案。");
    }
}
