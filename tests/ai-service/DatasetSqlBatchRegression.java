package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.api.ai.config.AiConfigDtos.Recovery;
import io.dataease.api.ai.config.AiConfigDtos.SettingsChange;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Exercise providers that stream several calls despite parallel_tool_calls=false. */
final class DatasetSqlBatchRegression {
    private record Call(String id, String name, String key, String value) {
        String arguments() throws Exception { return JSON.writeValueAsString(Map.of(key, value)); }
    }
    private static final Call REGISTERED = new Call("registered", "search_registered_tables", "terms", "用户,用户表,user");
    private static final Call PHYSICAL = new Call("physical", "search_physical_tables", "terms", "用户,user");
    private static final Call FIELDS = new Call("fields", "get_table_fields", "table", "per_user");
    private static final Call INVALID_FIELDS = new Call(FIELDS.id(), FIELDS.name(), "wrong_key", "per_user");
    private static final Call GUIDE = new Call("guide", "read_sql_guide", "topic", "projection");
    private static final Call OFFER = new Call("early", "propose_sql", "sql", "SELECT id FROM per_user");
    private static final Call CONSTANT = new Call("constant", "propose_sql", "sql", "SELECT 1 AS id");
    private static final String DAILY = "SELECT DATE_FORMAT(d, '%Y-%m') AS m, COUNT(*) AS n "
            + "FROM (SELECT '2025-01-01' AS d) t GROUP BY d";
    private static final String MONTHLY = DAILY.replace("GROUP BY d", "GROUP BY DATE_FORMAT(d, '%Y-%m')");
    private static final String EXPLANATION = "已按月汇总并通过预览。";

    private static String fragments(List<Call> calls) throws Exception {
        var starts = new ArrayList<Map<String, Object>>();
        var ends = new ArrayList<Map<String, Object>>();
        for (int index = 0; index < calls.size(); index++) {
            var call = calls.get(index);
            String args = call.arguments();
            int split = args.length() / 2;
            starts.add(Map.of("index", index, "id", call.id(), "type", "function",
                    "function", Map.of("name", call.name(), "arguments", args.substring(0, split))));
            ends.addFirst(Map.of("index", index, "function", Map.of("arguments", args.substring(split))));
        }
        return frame(Map.of("tool_calls", starts), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                + frame(Map.of("tool_calls", ends), "tool_calls");
    }

    private static List<Call> calls(String mode) {
        return switch (mode) {
            case "batch-reversed" -> List.of(PHYSICAL, REGISTERED);
            case "batch-read" -> List.of(FIELDS, GUIDE);
            case "batch-early", "batch-resubmit" -> List.of(OFFER, FIELDS);
            case "batch-correct" -> List.of(INVALID_FIELDS, GUIDE);
            case "batch-reuse-executed", "batch-reuse-malformed" -> List.of(FIELDS, GUIDE);
            case "batch-stop" -> List.of(REGISTERED, PHYSICAL, GUIDE);
            case "batch-duplicate-id" -> List.of(FIELDS, new Call(FIELDS.id(), GUIDE.name(), GUIDE.key(), GUIDE.value()));
            default -> throw new IllegalArgumentException(mode);
        };
    }

    static String respond(String mode, JsonNode body) throws Exception {
        var messages = body.path("messages");
        var last = messages.get(messages.size() - 1);
        if (mode.startsWith("batch-proposal-")) {
            String scenario = mode.substring("batch-proposal-".length());
            String prior = last.path("tool_call_id").asText();
            if (prior.isEmpty())
                return call("first", "propose_sql", JSON.writeValueAsString(Map.of("sql",
                        scenario.equals("revise") ? DAILY : MONTHLY, "followUp", true)));
            if (Set.of("return", "layout").contains(scenario) && prior.equals("first"))
                return call("other", "propose_sql", JSON.writeValueAsString(Map.of("sql", MONTHLY.replace("%Y-%m", "%Y - %m"), "followUp", true)));
            if (scenario.equals("layout") && prior.equals("other"))
                return call("wrapped", "propose_sql", JSON.writeValueAsString(Map.of("sql", MONTHLY.replace(" FROM ", "\nFROM "), "followUp", true)));
            if (prior.equals("wrapped")) return frame(Map.of("content", EXPLANATION), "stop");
            var args = new LinkedHashMap<String, Object>();
            args.put("sql", scenario.equals("return") ? MONTHLY.replace(", ", ",\n  ") : MONTHLY);
            if (!scenario.equals("omitted")) args.put("followUp", scenario.equals("continue"));
            String text = Set.of("repeat", "omitted").contains(scenario)
                    ? frame(Map.of("content", EXPLANATION), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null") : "";
            return text + call(scenario.equals("same-id") ? "first" : "last", "propose_sql", JSON.writeValueAsString(args));
        }
        if ("batch-table-scope".equals(mode)) {
            return switch (last.path("tool_call_id").asText()) {
                case "" -> call("search", REGISTERED.name(), "{\"terms\":\"per user\"}");
                case "search" -> fragments(List.of(
                        new Call("outside", FIELDS.name(), "table", "old_orders"),
                        new Call("foreign", FIELDS.name(), "table", "\"other\".\"per_user\""),
                        new Call("roles", FIELDS.name(), "table", "per_user_role"), FIELDS));
                case "fields" -> call(OFFER.id(), OFFER.name(), OFFER.arguments());
                default -> frame(Map.of("content", "已核对当前数据源的字段。"), "stop");
            };
        }
        if ("batch-budget-proposal".equals(mode)) return call(CONSTANT.id(), CONSTANT.name(), CONSTANT.arguments());
        if (Set.of("batch-budget-explain", "batch-budget-retry-candidate").contains(mode))
            return call(CONSTANT.id(), CONSTANT.name(), JSON.writeValueAsString(Map.of("sql", CONSTANT.value(), "followUp", true)));
        if ("batch-budget-read".equals(mode)) return fragments(List.of(GUIDE));
        if (mode.startsWith("batch-budget-")) return frame(Map.of("content", "已完成。"), "stop");
        if ("batch-twelve-reads".equals(mode)) {
            int prior = messages.findValues("tool_call_id").size();
            if (prior < 12) {
                var searches = new ArrayList<Call>();
                for (int i = prior; i < prior + 6; i++)
                    searches.add(new Call("read-" + i, "search_registered_tables", "terms", "catalog-term-" + i));
                return fragments(searches);
            }
            if (prior == 12) return call(CONSTANT.id(), CONSTANT.name(), CONSTANT.arguments());
            return frame(Map.of("content", "SQL 已准备好。"), "stop");
        }
        if ("user".equals(last.path("role").asText())) {
            if ("batch-history".equals(mode)) return lookupStep("1.1", "*");
            return fragments(calls(mode));
        }
        String lastId = last.path("tool_call_id").asText();
        if ("batch-resubmit".equals(mode) && FIELDS.id().equals(lastId))
            return call(OFFER.id(), OFFER.name(), OFFER.arguments());
        if ("batch-correct".equals(mode) && GUIDE.id().equals(lastId))
            return call(FIELDS.id(), FIELDS.name(), FIELDS.arguments());
        if ("batch-reuse-executed".equals(mode) && GUIDE.id().equals(lastId))
            return call(FIELDS.id(), PHYSICAL.name(), PHYSICAL.arguments());
        if ("batch-reuse-malformed".equals(mode) && GUIDE.id().equals(lastId))
            return call(FIELDS.id(), FIELDS.name(), "{}");
        return frame(Map.of("content", "已核对本轮工具结果。"), "stop");
    }

    private static JsonNode openEditor(MockMvc mvc, String editor) throws Exception {
        return JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", editor, "sql", ""))))
                .andReturn().getResponse().getContentAsString());
    }

    static void verifyBudget(MockMvc mvc, AiConfigurationManage config, AtomicReference<String> mode, List<JsonNode> sent) throws Exception {
        var settings = config.setting();
        var originalRetries = new Recovery(settings.getRecoveryStepRetries(), settings.getRecoveryAttemptRetries(),
                settings.getRecoveryInitialDelayMillis());
        try {
            for (String scenario : List.of("text", "proposal", "explain", "read", "retry-exhausted", "retry-success", "retry-disabled", "retry-candidate")) {
                int limit = Set.of("retry-success", "retry-disabled", "retry-candidate").contains(scenario) ? 2 : 1;
                var retries = scenario.equals("retry-disabled") ? new Recovery(0, 0, 100) : new Recovery(1, 1, 100);
                saveLimit(config, limit, retries);
                sent.clear();
                mode.set("batch-budget-" + scenario);
                var session = openEditor(mvc, scenario);
                try {
                    String executions = "/ai/conversations/" + session.path("sessionId").asText() + "/executions";
                    var turn = JSON.writeValueAsBytes(Map.of("text", scenario, "contextVersion", session.path("contextVersion").asText(),
                            "submissionKey", "budget-" + scenario));
                    var accepted = JSON.readTree(mvc.perform(post(executions).contentType(MediaType.APPLICATION_JSON)
                            .content(turn)).andReturn().getResponse().getContentAsString());
                    String path = executions + "/" + accepted.path("executionId").asText();
                    var page = terminal(mvc, path);
                    var events = page.path("events");
                    var end = events.get(events.size() - 1);
                    String expectedError = switch (scenario) {
                        case "read", "explain", "retry-exhausted", "retry-candidate" -> "step_limit";
                        case "retry-disabled" -> "provider_unavailable";
                        default -> null;
                    };
                    int expectedSends = scenario.equals("retry-success") || scenario.equals("retry-candidate") ? 2 : 1;
                    if (sent.size() != expectedSends || end.path("modelRequests").asInt() != expectedSends
                            || end.path("maxModelRequests").asInt() != limit
                            || !(expectedError == null ? "COMPLETED" : "FAILED").equals(end.path("type").asText())
                            || !Objects.equals(expectedError, end.path("error").asText(null))
                            || scenario.equals("proposal") && !CONSTANT.value().equals(page.at("/result/sql").asText())
                            || scenario.equals("read") && events.findParents("callId").stream().noneMatch(tool -> "SUCCEEDED".equals(tool.path("status").asText())))
                        throw new AssertionError("Incorrect terminal delivery or request count for " + scenario + ": " + page);
                    if (Set.of("explain", "retry-candidate").contains(scenario)) {
                        var candidates = page.path("suggestions");
                        if (page.hasNonNull("result") || candidates.size() != 1 || !candidates.get(0).hasNonNull("candidateId"))
                            throw new AssertionError("The earlier SQL candidate must survive an interrupted last send: " + page);
                        var checked = mvc.perform(post(path + "/check-application").contentType(MediaType.APPLICATION_JSON)
                                .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                                        "draftVersion", session.path("draftVersion").asText(),
                                        "candidateId", candidates.get(0).path("candidateId").asText())))).andReturn().getResponse();
                        if (checked.getStatus() != 200 || sent.size() != expectedSends
                                || !CONSTANT.value().equals(JSON.readTree(checked.getContentAsByteArray()).path("sql").asText()))
                            throw new AssertionError("Earlier SQL candidate must remain applicable without another model send");
                    }
                    if (scenario.equals("read")) {
                        saveLimit(config, 2, retries);
                        var replay = JSON.readTree(mvc.perform(post(executions).contentType(MediaType.APPLICATION_JSON)
                                .content(turn)).andReturn().getResponse().getContentAsString());
                        if (!accepted.path("executionId").equals(replay.path("executionId")) || !page.equals(terminal(mvc, path)) || sent.size() != 1)
                            throw new AssertionError("Replaying the submission and its events must preserve its execution and counter");
                        mode.set("batch-budget-text");
                        var retried = JSON.readTree(mvc.perform(post(path + "/retry").contentType(MediaType.APPLICATION_JSON)
                                .content(JSON.writeValueAsBytes(Map.of("retryKey", "larger-budget", "expectedAttemptId", accepted.path("attemptId").asText()))))
                                .andReturn().getResponse().getContentAsString());
                        var retryPage = terminal(mvc, executions + "/" + retried.path("executionId").asText());
                        var retryEnd = retryPage.path("events").path(retryPage.path("events").size() - 1);
                        if (!"COMPLETED".equals(retryEnd.path("type").asText()) || retryEnd.path("modelRequests").asInt() != 1
                                || retryEnd.path("maxModelRequests").asInt() != 2 || sent.size() != 2
                                || accepted.path("attemptId").equals(retried.path("attemptId")))
                            throw new AssertionError("A manual retry must start a fresh counter with the new accepted limit: " + retryPage);
                    }
                } finally { mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText())); }
            }
        } finally {
            saveLimit(config, settings.getMaxModelRequests(), originalRetries);
            sent.clear();
        }
        System.out.println("PASS SQL N=1 final text, applicable candidate and retained read; 503 sends 1/1 or 2/2, last failed send preserves earlier candidate, disabled technical retry sends 1/2");
    }

    private static void saveLimit(AiConfigurationManage config, int limit, Recovery retries) {
        var s = config.setting();
        config.saveSettings(new SettingsChange(s.getRowVersion(), s.getEnabled(), s.getDefaultModelId(), s.getAllowSamples(),
                60, s.getMaxInputChars(), s.getMaxOutputTokens(), 5, 2, null, null, retries, null, java.math.BigDecimal.valueOf(limit)));
    }

    private static Map<String, JsonNode> results(JsonNode request, List<Call> expected) throws Exception {
        var messages = request.path("messages");
        if (messages.size() != 3 + expected.size() || !"assistant".equals(messages.get(2).path("role").asText()))
            throw new AssertionError("A single assistant message must carry the entire batch: " + messages);
        var offered = messages.get(2).path("tool_calls");
        if (offered.size() != expected.size()) throw new AssertionError("Incomplete batch replay: " + offered);
        var results = new HashMap<String, JsonNode>();
        for (int i = 0; i < expected.size(); i++) {
            var call = expected.get(i);
            var replay = offered.get(i);
            if (!call.id().equals(replay.path("id").asText()) || !call.name().equals(replay.at("/function/name").asText())
                    || !call.arguments().equals(replay.at("/function/arguments").asText()))
                throw new AssertionError("Interleaved arguments or provider IDs lost their index: " + replay);
            var result = messages.get(3 + i);
            if (!"tool".equals(result.path("role").asText()) || results.put(result.path("tool_call_id").asText(),
                    JSON.readTree(result.path("content").asText())) != null) throw new AssertionError("Invalid tool result: " + result);
        }
        if (!results.keySet().equals(new HashSet<>(expected.stream().map(Call::id).toList())))
            throw new AssertionError("Each provider call needs exactly one corresponding result: " + results);
        return results;
    }

    private static void verifyFinalProposals(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> sent) throws Exception {
        for (String scenario : List.of("repeat", "omitted", "layout", "revise", "return", "continue", "same-id")) {
            mode.set("batch-proposal-" + scenario);
            sent.clear();
            var session = openEditor(mvc, mode.get());
            var page = terminal(mvc, start(mvc, session, "按月汇总并说明结果"));
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            boolean revise = scenario.equals("revise");
            boolean earlier = scenario.equals("return");
            boolean layout = scenario.equals("layout");
            int cards = revise || earlier || layout ? 2 : 1;
            var candidates = page.path("suggestions");
            var outcomes = page.path("events").findParents("callId").stream()
                    .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText())).map(tool -> tool.path("outcome").asText()).toList();
            var expected = Collections.nCopies(cards, "PREVIEW_PASS");
            int requests = layout ? 4 : earlier ? 3 : 2;
            if (sent.size() != requests || candidates.size() != cards || !outcomes.equals(expected))
                throw new AssertionError("Unexpected proposal executions for " + scenario + ": " + page);
            if (scenario.equals("continue") || scenario.equals("same-id")) {
                if (!"FAILED".equals(page.path("status").asText()) || !page.toString().contains("duplicate_tool_call"))
                    throw new AssertionError("Duplicate guard lost for " + scenario + ": " + page);
                continue;
            }
            var candidate = candidates.get(revise ? 1 : 0);
            if (!"COMPLETED".equals(page.path("status").asText()) || !MONTHLY.equals(page.at("/result/sql").asText())
                    || !(earlier || revise ? "" : EXPLANATION).equals(page.at("/result/text").asText())
                    || !candidate.hasNonNull("candidateId") || !candidate.path("candidateId").equals(page.at("/result/candidateId"))
                    || revise && !DAILY.equals(candidates.get(0).path("sql").asText()))
                throw new AssertionError("Wrong final proposal for " + scenario + ": " + page);
        }
        System.out.println("PASS final SQL reuse with false or omitted followUp, daily to monthly revision, earlier candidate and duplicate guards");
    }

    static void verify(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> sent, List<String> reads,
                       AtomicReference<CountDownLatch> entered, AtomicReference<CountDownLatch> release) throws Exception {
        verifyFinalProposals(mvc, mode, sent);
        mode.set("batch-twelve-reads");
        sent.clear();
        var manyReads = openEditor(mvc, mode.get());
        var finalPage = terminal(mvc, start(mvc, manyReads, "核对目录后生成常量列 id"));
        var ids = finalPage.path("events").findParents("callId").stream()
                .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText())).map(tool -> tool.path("callId").asText()).toList();
        var expectedSteps = new ArrayList<String>();
        var expectedProviderIds = new ArrayList<String>();
        for (int index = 0; index < 12; index++) {
            expectedSteps.add(Integer.toString(index + 1));
            expectedProviderIds.add("read-" + index);
        }
        expectedSteps.add("13");
        if (!expectedSteps.equals(ids) || !CONSTANT.value().equals(finalPage.at("/result/sql").asText())
                || !expectedProviderIds.equals(sent.getLast().path("messages").findValuesAsText("tool_call_id")))
            throw new AssertionError("Twelve distinct metadata reads must retain their provider IDs and lead to a checked suggestion: " + finalPage);
        mvc.perform(delete("/ai/conversations/" + manyReads.path("sessionId").asText()));
        for (String scenario : List.of("batch-reversed", "batch-read", "batch-early", "batch-resubmit", "batch-duplicate-id")) {
            sent.clear(); reads.clear(); mode.set(scenario);
            var session = openEditor(mvc, scenario);
            var expected = calls(scenario);
            boolean discover = expected.contains(PHYSICAL);
            String run = start(mvc, session, discover ? "查询所有用户" : "查询 per_user 的 id");
            var page = terminal(mvc, run);
            var terminalEvent = page.path("events").get(page.path("events").size() - 1);
            if (terminalEvent.path("modelRequests").asInt(-1) != sent.size()
                    || terminalEvent.path("maxModelRequests").asInt(-1) != 30)
                throw new AssertionError("Terminal event must report actual provider requests and the accepted limit: " + terminalEvent);
            if (!sent.getFirst().path("parallel_tool_calls").isBoolean() || sent.getFirst().get("parallel_tool_calls").asBoolean())
                throw new AssertionError("The request must retain the existing provider setting");
            if ("batch-duplicate-id".equals(scenario)) {
                if (!"FAILED".equals(page.path("status").asText()) || !reads.isEmpty() || sent.size() != 1)
                    throw new AssertionError("Duplicate provider IDs must fail before metadata reads: " + page);
            } else {
                boolean resubmit = "batch-resubmit".equals(scenario);
                if (!"COMPLETED".equals(page.path("status").asText()))
                    throw new AssertionError(scenario + " did not complete the batch: " + page);
                var results = results(sent.get(1), expected);
                if (discover) {
                    if (!results.get("registered").findValuesAsText("table").containsAll(List.of("per_user", "per_user_role"))
                            || !results.get("physical").path("candidates").isEmpty()
                            || results.get("physical").path("previouslyReturned").asInt() != 2
                            || reads.stream().anyMatch(read -> !"tables".equals(read)))
                        throw new AssertionError("Physical search must identify the two prior registered hits, even in a reversed batch: " + results);
                } else {
                    if (!"id".equals(results.get("fields").at("/fields/0/name").asText()) || !reads.equals(List.of("tables", "per_user")))
                        throw new AssertionError("Named-table lookup must use current authorized fields: " + results + " " + reads);
                    if (expected.contains(GUIDE) && !"projection".equals(results.get("guide").path("topic").asText()))
                        throw new AssertionError("Guide result belongs to its own ID: " + results);
                    if (expected.contains(OFFER) && (!"DEFERRED".equals(results.get("early").path("status").asText())
                            || (resubmit ? !OFFER.value().equals(page.at("/result/sql").asText()) : !page.at("/result/sql").isNull())))
                        throw new AssertionError("Only a separate model proposal after the reads can produce SQL: " + page);
                }
            }
            if ("batch-resubmit".equals(scenario)) {
                mode.set("batch-table-scope");
                sent.clear(); reads.clear();
                var repaired = terminal(mvc, start(mvc, session, "查询 per user 所有数据"));
                var observed = new HashMap<String, JsonNode>();
                for (var message : sent.getLast().path("messages")) {
                    if ("tool".equals(message.path("role").asText()))
                        observed.put(message.path("tool_call_id").asText(), JSON.readTree(message.path("content").asText()));
                }
                if (!OFFER.value().equals(repaired.at("/result/sql").asText())
                        || !observed.get("search").findValuesAsText("table").containsAll(List.of("per_user", "per_user_role"))
                        || !"每个用户一行".equals(observed.get("fields").path("grain").asText())
                        || !"每项授权一行".equals(observed.get("roles").path("grain").asText())
                        || !observed.get("roles").findValuesAsText("name").contains("role_id")
                        || repaired.at("/result/evidence").toString().contains("per_user_role"))
                    throw new AssertionError("Compare both live structures and cite only the selected table: " + observed);
                var outsideTask = observed.get("outside");
                var missingTable = observed.get("foreign");
                if (!"table_outside_task".equals(outsideTask.path("code").asText()) || outsideTask.has("fields")
                        || !"table_not_found".equals(missingTable.path("code").asText()) || missingTable.has("fields")
                        || !OFFER.value().equals(terminal(mvc, run).at("/result/sql").asText()))
                    throw new AssertionError("Out-of-scope reads must keep fields private and preserve the previous suggestion");
            }
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }

        for (String scenario : List.of("batch-correct", "batch-reuse-executed", "batch-reuse-malformed")) {
            sent.clear(); reads.clear(); mode.set(scenario);
            var session = openEditor(mvc, scenario);
            var page = terminal(mvc, start(mvc, session, "查询 per_user 的 id"));
            boolean correction = "batch-correct".equals(scenario);
            if (sent.size() != (correction ? 3 : 2) || !reads.equals(List.of("tables", "per_user")))
                throw new AssertionError("Only the valid field read should execute: " + scenario + " " + reads + " " + page);
            var first = results(sent.get(1), calls(scenario)).get(FIELDS.id());
            var executed = page.path("events").findParents("callId").stream()
                    .filter(t -> FIELDS.name().equals(t.path("name").asText()) && "STARTED".equals(t.path("status").asText())).toList();
            if (executed.size() != 1 || !numberedStep(executed.getFirst(), correction ? 2 : 1))
                throw new AssertionError("The author must see exactly one numbered field read: " + executed);
            if (correction) {
                var messages = sent.getLast().path("messages");
                var corrected = messages.get(messages.size() - 1);
                if (!"INVALID".equals(first.path("status").asText()) || !"COMPLETED".equals(page.path("status").asText())
                        || !FIELDS.id().equals(corrected.path("tool_call_id").asText())
                        || !"id".equals(JSON.readTree(corrected.path("content").asText()).at("/fields/0/name").asText()))
                    throw new AssertionError("Corrected arguments can reuse the unexecuted provider ID: " + page);
            } else if (!"id".equals(first.at("/fields/0/name").asText()) || !"FAILED".equals(page.path("status").asText())
                    || !page.toString().contains("duplicate_tool_call")) {
                throw new AssertionError("An already executed ID cannot be assigned to another tool: " + page);
            }
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }

        sent.clear(); reads.clear(); mode.set("batch-stop");
        entered.set(new CountDownLatch(1)); release.set(new CountDownLatch(1));
        var session = openEditor(mvc, "batch-stop");
        String run = start(mvc, session, "查询所有用户");
        try {
            if (!entered.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("Physical metadata was never reached");
            mvc.perform(post(run + "/stop"));
        } finally { release.get().countDown(); }
        var stopped = terminal(mvc, run);
        var steps = stopped.path("events").findParents("callId");
        if (!"CANCELLED".equals(stopped.path("status").asText()) || sent.size() != 1
                || steps.stream().noneMatch(t -> numberedStep(t, 1) && REGISTERED.name().equals(t.path("name").asText())
                        && "SUCCEEDED".equals(t.path("status").asText()))
                || steps.stream().noneMatch(t -> numberedStep(t, 2) && PHYSICAL.name().equals(t.path("name").asText())
                        && "CANCELLED".equals(t.path("status").asText()))
                || steps.stream().anyMatch(t -> GUIDE.name().equals(t.path("name").asText())))
            throw new AssertionError("Stop must preserve completed steps and suppress the rest of the batch: " + stopped);
        sent.clear(); reads.clear(); mode.set("batch-history");
        var history = terminal(mvc, start(mvc, session, "第一次回答的步骤 1 完成了吗？"));
        var messages = sent.getLast().path("messages");
        var historical = JSON.readTree(messages.get(messages.size() - 1).path("content").asText());
        if (!"COMPLETED".equals(history.path("status").asText()) || !"SUCCEEDED".equals(historical.path("status").asText())
                || historical.path("stepNumber").asInt() != 1 || !reads.isEmpty() || sent.size() != 2)
            throw new AssertionError("A completed member of a stopped batch must be available by its step number: " + historical);
        mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        sent.clear(); reads.clear();
        System.out.println("PASS multi-call dataset SQL discovery, named-table fields and guide, serial steps, correlated continuations, same-ID correction and deferred proposals, executed-ID rejection, stop and history");
    }

    private static boolean numberedStep(JsonNode tool, int step) {
        return tool.path("stepNumber").asInt() == step && Integer.toString(step).equals(tool.path("callId").asText());
    }
}
