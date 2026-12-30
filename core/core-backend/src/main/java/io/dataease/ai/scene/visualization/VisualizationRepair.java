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
    private final ObjectNode proposal;

    private VisualizationRepair(ObjectNode proposal) {
        this.proposal = proposal;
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
        if (answer == null || answer.isBlank() || answer.length() > 65536 || remaining <= 600) return null;
        try {
            var proposal = AiVisualizationScene.answerObject(answer);
            int length = proposal.path("screen").isObject() ? proposal.toString().length() : answer.length();
            int limit = proposal.path("screen").isObject() ? 24000 : 12000;
            if (length > Math.min(limit, remaining - 600)) return null;
            return new VisualizationRepair(proposal);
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
            for (var question : questions) if (!question.isTextual()) throw invalid();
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

    public void describe(ObjectNode previous) {
        previous.set("proposal", proposal);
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
                + "保留原 key 并完整给出每个待修图表。增删、改公共口径或其他配置仍需返回全案。")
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

    /** A repair always goes through the original decoder and full authorization/validation again. */
    public String merge(String reply) {
        if (!hasPanels() && !reply.contains("replace")) return reply;
        var patch = AiVisualizationScene.answerObject(reply);
        if (hasPanels() && patch.has("dataPreparation"))
            throw new InvalidAnswer("请保留已有分区方案，用本轮授权字段修正页面。若缺少必要口径，只问一个具体问题。");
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
            mergeRows(output, patch.get("replaceCharts"), "charts", "chart", chartKeys());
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

    private static void mergeRows(ObjectNode output, JsonNode updates, String rowsName, String rowName,
                                  Map<String, Integer> keys) {
        if (!updates.isArray() || updates.isEmpty() || updates.size() > keys.size()) throw invalid();
        var rows = (ArrayNode) output.get(rowsName);
        var replaced = new HashSet<String>();
        for (var item : updates) {
            var key = item.path("key").textValue();
            var row = item.path(rowName);
            if (item.size() != 2 || key == null || !keys.containsKey(key) || !replaced.add(key)
                    || !key.equals(row.path("key").textValue())) throw invalid();
            rows.set(keys.get(key), row);
        }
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
            int r = index(item.path("row"), rows.size());
            if (!(rows.get(r) instanceof ArrayNode band) || band.size() > 6) throw invalid();
            int c = index(item.path("column"), band.size());
            var panel = item.path("panel");
            var original = band.get(c);
            if (item.size() != 3 || !replaced.add(r * 6 + c) || !original.isObject() || !panel.isObject()
                    || original.hasNonNull("key") && !original.path("key").equals(panel.path("key"))
                    || !original.path("plot").equals(panel.path("plot"))) throw invalid();
            band.set(c, panel);
        }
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
