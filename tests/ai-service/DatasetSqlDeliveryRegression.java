package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiConversationDtos;
import io.dataease.api.ai.task.AiTaskDtos;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.exception.ErrorResponses;
import io.dataease.permission.util.V3UserUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Author text is independent of the verified suggestions and projected tool events. */
final class DatasetSqlDeliveryRegression {
    private static final String FREE_SQL = "SELECT unsubmitted_value FROM outside_scope";
    private static final String DENIED_SQL = "DELETE FROM outside_scope WHERE rejected_value = 1";
    private static final String PROPOSED_SQL = "SELECT `ID` FROM `AI_PROBE`";
    private static final String EXPANDED_SQL = "SELECT `ID` AS `订单编号`, `ORDER_NOTE` AS `说明` FROM `AI_PROBE`";

    static String respond(String mode, JsonNode request) throws Exception {
        var messages = request.path("messages");
        var last = messages.get(messages.size() - 1);
        return switch (mode) {
            case "sql-delivery-text", "sql-delivery-permission-conflict" -> chunks();
            case "sql-delivery-echo" -> frame(Map.of("content", "Example: synthetic-"), "")
                    .replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                    + frame(Map.of("content", "key. Values"), "stop");
            case "sql-delivery-across-requests", "sql-delivery-short" -> "user".equals(last.path("role").asText())
                    ? frame(Map.of("content", "Example: synthetic-"), "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                        + call("malformed", "get_table_fields", "{}")
                    : frame(Map.of("content", mode.equals("sql-delivery-short") ? "s" : "key. Values"), "stop");
            case "sql-delivery-explain" -> frame(Map.of("content", messages.toString().contains("sales_count")
                    ? "sales_count counts the matching rows" : "LEFT JOIN preserves every row on the left"), "stop");
            case "sql-delivery-rejected" -> "user".equals(last.path("role").asText())
                    ? call("provider_call_id", "propose_sql", JSON.writeValueAsString(Map.of("sql", DENIED_SQL)))
                    : chunks();
            case "sql-delivery-terminal-read", "sql-delivery-terminal-references", "sql-delivery-terminal-shape",
                 "sql-delivery-terminal-generic", "sql-delivery-terminal-preview", "sql-delivery-terminal-table-scope" -> {
                long corrections = messages.findValuesAsText("role").stream().filter("tool"::equals).count();
                String callId = "provider_call_id" + corrections;
                if (mode.equals("sql-delivery-terminal-table-scope")) {
                    String table = "unchecked_tool_argument";
                    yield switch ((int) corrections) {
                        case 0 -> call(callId, "get_named_table_fields", JSON.writeValueAsString(Map.of("table", table, "fields", "ID")));
                        case 1 -> call(callId, "read_relations", JSON.writeValueAsString(Map.of("fromTable", table, "toTable", "AI_PROBE")));
                        default -> call(callId, "get_table_fields", JSON.writeValueAsString(Map.of("table", table)));
                    };
                }
                String sql = switch (mode) {
                    case "sql-delivery-terminal-read" -> DENIED_SQL;
                    case "sql-delivery-terminal-references" -> FREE_SQL + corrections;
                    case "sql-delivery-terminal-preview" -> "SELECT " + corrections + " AS PREVIEW_ERROR";
                    case "sql-delivery-terminal-shape" -> "SELECT " + "(".repeat(161) + corrections + ")".repeat(161);
                    default -> "SELECT " + corrections + " FROM WHERE";
                };
                yield call(callId, "propose_sql", JSON.writeValueAsString(Map.of("sql", sql)));
            }
            case "sql-delivery-history" -> "user".equals(last.path("role").asText())
                    ? lookupStep("2.1", "*") : chunks();
            case "sql-delivery-metadata" -> "user".equals(last.path("role").asText())
                    ? call("metadata", "get_named_table_fields", JSON.writeValueAsString(
                            Map.of("table", "AI_PROBE", "fields", "SELECT unchecked_tool_argument FROM outside_scope")))
                    : chunks();
            case "sql-delivery-accepted" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> call("checked", "propose_sql", JSON.writeValueAsString(Map.of("sql", PROPOSED_SQL, "followUp", true)));
                default -> frame(Map.of("content", "只读取需要的 ID 列。\n\n```sql\n" + PROPOSED_SQL + "\n```"), "stop");
            };
            case "sql-delivery-outside-task", "sql-delivery-business-label", "sql-delivery-ambiguous" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("discovery", "search_physical_tables", JSON.writeValueAsString(Map.of(
                        "terms", mode.equals("sql-delivery-outside-task") ? "发票" : "Probe table")));
                case "discovery" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> {
                    if (!mode.equals("sql-delivery-ambiguous"))
                        yield call("outside", "propose_sql", JSON.writeValueAsString(Map.of("sql", PROPOSED_SQL)));
                    var first = JSON.readTree(last.path("content").asText());
                    yield first.path("fields").findValuesAsText("name").equals(List.of("ID"))
                            ? call("second", "get_table_fields", "{\"table\":\"AI_PROBE2\"}")
                            : frame(Map.of("content", "Missing first structure"), "stop");
                }
                case "second" -> {
                    var second = JSON.readTree(last.path("content").asText());
                    yield second.path("fields").findValuesAsText("name").equals(List.of("ID"))
                            ? frame(Map.of("content", "Both tables contain ID. Do you mean AI_PROBE or AI_PROBE2?"), "stop")
                            : frame(Map.of("content", "Missing second structure"), "stop");
                }
                default -> chunks();
            };
            case "sql-delivery-new-output" -> switch (last.path("tool_call_id").asText("")) {
                case "" -> call("read", "get_table_fields", "{\"table\":\"AI_PROBE\"}");
                case "read" -> call("unchecked", "propose_sql", JSON.writeValueAsString(Map.of("sql",
                        EXPANDED_SQL.replace("`ORDER_NOTE`", "`MISSING_COLUMN`"))));
                case "unchecked" -> call("corrected", "propose_sql", JSON.writeValueAsString(Map.of("sql", EXPANDED_SQL)));
                default -> chunks();
            };
            default -> throw new AssertionError(mode);
        };
    }

    private static String chunks() throws Exception {
        return frame(Map.of("content", "可直接运行：\nSEL", "reasoning_content", "private_reasoning"), "")
                .replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                + frame(Map.of("content", FREE_SQL.substring(3)), "")
                .replace("\"finish_reason\":\"\"", "\"finish_reason\":null")
                + frame(Map.of("content", "\n已通过预览。"), "stop");
    }

    private static String streamedText(JsonNode page) {
        var text = new StringBuilder();
        for (var event : page.path("events"))
            if ("TEXT".equals(event.path("type").asText())) text.append(event.path("text").asText());
        return text.toString();
    }

    private static void safe(JsonNode page) {
        String delivery = page.toString();
        if (List.of("private_reasoning", "rejected_value", "provider_call_id", "unchecked_tool_argument").stream()
                .anyMatch(delivery::contains))
            throw new AssertionError("Private tool or reasoning content reached the author: " + delivery);
    }

    record BeforeModel(CountDownLatch entered, CountDownLatch release, Thread caller, AtomicBoolean rejectRead) {
        BeforeModel() { this(new CountDownLatch(1), new CountDownLatch(1), Thread.currentThread(), new AtomicBoolean()); }

        boolean deniesCaller() { return rejectRead.get() && caller == Thread.currentThread(); }

        void hold() {
            entered.countDown();
            try {
                if (!release.await(15, TimeUnit.SECONDS)) throw new AssertionError("The SQL test did not release authorization");
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }
    }

    static void verifyCancellationAudit(MockMvc mvc, MockMvc lookupMvc, AiConversationManage conversations, AtomicReference<String> mode, List<JsonNode> requests,
                                        AtomicReference<BeforeModel> beforeModel, AtomicBoolean resourceAllowed, AiAdmission admission) throws Exception {
        mode.set("sql-delivery-text");
        int before = requests.size();
        String stoppedSessionPath = null;
        try {
            for (String action : List.of("stop", "close", "new", "revoke")) {
                var session = openForAudit(mvc, action);
                String sessionPath = "/ai/conversations/" + session.path("sessionId").asText();
                var gate = new BeforeModel();
                beforeModel.set(gate);
                try {
                    var accepted = submitForAudit(mvc, sessionPath, session);
                    String execution = acceptedExecution(accepted);
                    String run = sessionPath + "/executions/" + execution;
                    if (!gate.entered().await(5, TimeUnit.SECONDS)) throw new AssertionError("SQL READ did not reach the model worker");
                    var cancellation = switch (action) {
                        case "stop" -> post(run + "/stop");
                        case "close" -> delete(sessionPath);
                        case "new" -> delete(sessionPath).param("userInitiated", "true");
                        case "revoke" -> get(run + "/events").header(ErrorResponses.CONTRACT, "2");
                        default -> throw new AssertionError(action);
                    };
                    boolean revoke = action.equals("revoke");
                    gate.rejectRead().set(revoke);
                    var reply = mvc.perform(cancellation).andReturn().getResponse();
                    gate.rejectRead().set(false);
                    if (revoke) assertUnauditedForbidden(mvc, reply, "i18n_ai_forbidden");
                    if (!revoke && reply.getStatus() != 200)
                        throw new AssertionError("The SQL execution was not cancelled by " + action);
                    var byExecution = lookup(mvc, execution);
                    String reason = action.equals("close") || revoke ? "SESSION_INVALIDATED" : "USER_CANCELLED";
                    var result = byExecution.path(0);
                    if (byExecution.size() != 1 || !execution.equals(result.path("executionId").asText())
                            || !"CANCELLED".equals(result.path("status").asText()) || !reason.equals(result.path("cancellationReason").asText())
                            || result.hasNonNull("failureCode") || result.path("startedAt").asLong() <= 0
                            || result.path("runStartedAt").asLong() < result.path("startedAt").asLong()
                            || result.at("/tokenUsage/modelRequests").asInt(-1) != 0 || result.path("modelCount").asInt(-1) != 0
                            || result.path("lastSequence").asInt(-1) != 0 || requests.size() != before
                            || !lookup(mvc, accepted.getHeader(ErrorResponses.REQUEST_ID)).equals(byExecution))
                        throw new AssertionError("Incorrect audit classification or unexpected model work after " + action + ": " + byExecution);
                    if (action.equals("stop")) {
                        stoppedSessionPath = sessionPath;
                        if (mvc.perform(get(run + "/events")).andReturn().getResponse().getStatus() != 200)
                            throw new AssertionError("Stopping an execution must keep its events readable");
                    }
                    if (action.equals("close") || revoke) {
                        var deniedRead = mvc.perform(get(run + "/events").header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
                        assertUnauditedForbidden(mvc, deniedRead, "i18n_ai_session_invalidated");
                        if (!lookup(mvc, execution).equals(byExecution))
                            throw new AssertionError("Reading an invalidated session changed the execution audit");
                    }
                    if (action.equals("close")) {
                        var wrongPair = mvc.perform(get(stoppedSessionPath + "/executions/" + execution + "/events")
                                .header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
                        assertUnauditedForbidden(mvc, wrongPair, "i18n_ai_forbidden");
                        verifyEvictedMarker(mvc, conversations, session.path("sessionId").asText(), execution);
                        if (!lookup(mvc, execution).equals(byExecution))
                            throw new AssertionError("Progress reads after marker eviction changed the execution audit");
                    }
                    if (action.equals("new")) {
                        var deniedRead = mvc.perform(get(run + "/events").header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
                        assertUnauditedForbidden(mvc, deniedRead, "i18n_ai_forbidden");
                    }
                } finally {
                    beforeModel.set(null);
                    gate.release().countDown();
                    mvc.perform(delete(sessionPath));
                }
            }
            verifyInvalidatedRefusals(mvc, lookupMvc, conversations, mode);
            verifyQueueFailure(mvc, admission);
            verifyEditorTurnLimit(mvc, lookupMvc);
            if (requests.size() != before) throw new AssertionError("A refused or pre-dispatch SQL operation reached the model");
            verifyAcceptedStartupFailure(mvc, lookupMvc, requests);
            verifyCompletedProgressAudit(mvc, resourceAllowed);
        } finally {
            mode.set("general");
            requests.clear();
        }
        System.out.println("PASS SQL audit retains accepted executions and actual outcomes after denied submissions and progress reads");
    }

    private static MockHttpServletRequestBuilder submission(String path, Map<String, String> body) throws Exception {
        return post(path).header(ErrorResponses.CONTRACT, "2").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(body));
    }

    private static void verifyInvalidatedRefusals(MockMvc mvc, MockMvc lookupMvc, AiConversationManage conversations,
                                                  AtomicReference<String> mode) throws Exception {
        String previous = mode.get();
        for (String check : List.of("read-denied", "editor-access-unavailable")) {
            for (boolean retry : List.of(false, true)) {
                String stage = retry ? "RETRY" : "START";
                String key = check + "-" + stage;
                var session = openForAudit(mvc, key);
                String path = "/ai/conversations/" + session.path("sessionId").asText();
                String executions = path + "/executions";
                String context = session.path("contextVersion").asText();
                try {
                    var source = retry ? assertStartupFailure(mvc, lookupMvc, executions, "", Map.of(
                            "contextVersion", context, "submissionKey", key + "-source", "text", "问".repeat(30000))) : null;
                    String endpoint = retry ? executions + "/" + source.path("executionId").asText() + "/retry" : executions;
                    var body = retry ? Map.of("retryKey", key, "expectedAttemptId", source.path("attemptId").asText())
                            : Map.of("submissionKey", key, "contextVersion", context, "text", "查询");
                    var request = submission(endpoint, body);
                    mode.set(check);
                    var original = mvc.perform(request).andReturn().getResponse();
                    mode.set(previous);
                    String code = "read-denied".equals(check) ? "forbidden" : "permission_unconfirmed";
                    String number = assertRefused(mvc, original, code, stage);
                    for (var client : List.of(lookupMvc, mvc)) {
                        var replay = client.perform(request).andReturn().getResponse();
                        if (!number.equals(assertRefused(mvc, replay, code, stage)) || replay.getContentAsString().contains("private-")
                                || !lookup(mvc, replay.getHeader(ErrorResponses.REQUEST_ID)).isEmpty())
                            throw new AssertionError("A lost permission refusal must recover only its original safe receipt");
                    }
                    var changed = new java.util.HashMap<>(body);
                    changed.put(retry ? "expectedAttemptId" : "text", "changed");
                    var differentKey = new java.util.HashMap<>(body);
                    differentKey.put(retry ? "retryKey" : "submissionKey", key + "-other");
                    for (var mismatch : List.of(changed, differentKey))
                        assertUnauditedForbidden(mvc, lookupMvc.perform(submission(endpoint, mismatch)).andReturn().getResponse(), "i18n_ai_forbidden");
                    if (retry) {
                        var events = get(executions + "/" + source.path("executionId").asText() + "/events").header(ErrorResponses.CONTRACT, "2");
                        assertUnauditedForbidden(mvc, mvc.perform(events).andReturn().getResponse(), "i18n_ai_forbidden");
                    }
                    MockHttpServletResponse other;
                    Long actor = V3UserUtil.getUid();
                    try {
                        V3UserUtil.clear(); V3UserUtil.setUid(2L);
                        other = lookupMvc.perform(request).andReturn().getResponse();
                    } finally {
                        V3UserUtil.clear(); V3UserUtil.setUid(actor);
                    }
                    assertUnauditedForbidden(mvc, other, "i18n_ai_forbidden");
                    // Expire the original receipt without waiting for the 30-minute cleanup pass.
                    var refusals = (Map<?, ?>) ReflectionTestUtils.getField(conversations, "refusals");
                    for (var binding : refusals.values())
                        if (ReflectionTestUtils.getField(binding, "refusal") instanceof AiErrors.Refusal refusal && number.equals(refusal.diagnosticId()))
                            ReflectionTestUtils.setField(binding, "expiresAt", 0L);
                    assertUnauditedForbidden(mvc, lookupMvc.perform(request).andReturn().getResponse(), "i18n_ai_forbidden");
                } finally {
                    mode.set(previous);
                    mvc.perform(delete(path));
                }
            }
        }
    }

    private static void verifyQueueFailure(MockMvc mvc, AiAdmission admission) throws Exception {
        var session = openForAudit(mvc, "queue-failure");
        String path = "/ai/conversations/" + session.path("sessionId").asText();
        var polled = new CountDownLatch(1);
        var coordinator = new StringRedisTemplate() {
            @Override public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
                return script.getResultType().cast(switch (args[0].toString()) {
                    case "state" -> "ACTIVE:" + args[1];
                    case "enter" -> "WAIT:epoch:" + System.currentTimeMillis();
                    case "poll" -> { polled.countDown(); throw new IllegalStateException("coordinator unavailable"); }
                    case "release" -> "OK";
                    default -> throw new AssertionError("Unexpected queue operation " + args[0]);
                });
            }
        };
        var local = ReflectionTestUtils.getField(admission, "redis");
        var cluster = ReflectionTestUtils.getField(admission, "cluster");
        try {
            ReflectionTestUtils.setField(admission, "redis", coordinator);
            ReflectionTestUtils.setField(admission, "cluster", true);
            var accepted = submitForAudit(mvc, path, session);
            String execution = acceptedExecution(accepted);
            if (!polled.await(5, TimeUnit.SECONDS)) throw new AssertionError("The queued execution did not poll its coordinator");
            var events = terminal(mvc, path + "/executions/" + execution);
            var rows = lookup(mvc, execution);
            if (!"FAILED".equals(events.path("status").asText()) || !execution.equals(events.path("diagnosticId").asText())
                    || rows.size() != 1 || !"FAILED".equals(rows.at("/0/status").asText())
                    || !"policy_blocked".equals(rows.at("/0/failureCode").asText()) || !"QUEUE".equals(rows.at("/0/taskDiagnostics/stage").asText())
                    || rows.path(0).hasNonNull("runStartedAt") || rows.at("/0/tokenUsage/modelRequests").asInt(-1) != 0
                    || !rows.equals(lookup(mvc, accepted.getHeader(ErrorResponses.REQUEST_ID))))
                throw new AssertionError("A failed promotion must retain the accepted execution and queue stage: " + rows);
        } finally {
            ReflectionTestUtils.setField(admission, "cluster", cluster);
            ReflectionTestUtils.setField(admission, "redis", local);
            mvc.perform(delete(path));
        }
    }

    private static void verifyEditorTurnLimit(MockMvc mvc, MockMvc lookupMvc) throws Exception {
        var session = openForAudit(mvc, "turn-limit");
        String path = "/ai/conversations/" + session.path("sessionId").asText();
        String executions = path + "/executions";
        String context = session.path("contextVersion").asText();
        try {
            JsonNode last = null;
            for (int i = 1; i <= 50; i++) {
                var turn = submission(executions, Map.of("contextVersion", context, "submissionKey", "limit-" + i, "text", "问".repeat(30000)));
                var execution = acceptedExecution(mvc.perform(turn).andReturn().getResponse());
                last = terminal(mvc, executions + "/" + execution);
                if (!"FAILED".equals(last.path("status").asText()) || !"input_limit".equals(last.at("/events/0/error").asText()))
                    throw new AssertionError("Expected a pre-dispatch input failure on turn " + i);
            }
            String source = last.path("executionId").asText();
            var before = lookup(mvc, source);
            var next = submission(executions, Map.of("contextVersion", context, "submissionKey", "limit-51", "text", "查询"));
            var retry = submission(executions + "/" + source + "/retry", Map.of(
                    "retryKey", "limit-retry", "expectedAttemptId", last.path("attemptId").asText()));
            for (var request : List.of(next, retry)) {
                String stage = request == next ? "START" : "RETRY";
                var refused = mvc.perform(request).andReturn().getResponse();
                var replay = lookupMvc.perform(request).andReturn().getResponse();
                String number = assertRefused(mvc, refused, "conversation_turn_limit", stage);
                if (refused.getStatus() != 409 || JSON.readTree(refused.getContentAsByteArray()).path("code").asInt() != 50005
                        || !number.equals(assertRefused(mvc, replay, "conversation_turn_limit", stage)))
                    throw new AssertionError("The editor limit must replay as a session conflict");
            }
            if (!before.equals(lookup(mvc, source))) throw new AssertionError("A turn-limit refusal changed the original execution");
        } finally {
            mvc.perform(delete(path));
        }
    }

    private static void verifyAcceptedStartupFailure(MockMvc mvc, MockMvc lookupMvc, List<JsonNode> requests) throws Exception {
        var session = openForAudit(mvc, "startup-failure");
        String path = "/ai/conversations/" + session.path("sessionId").asText();
        int before = requests.size();
        try {
            String executions = path + "/executions";
            String oversized = "问".repeat(30001);
            for (var input : Map.of("sql", oversized, "sqlVariableDetails", "x".repeat(131073)).entrySet()) {
                var draft = post("/ai/conversations").header(ErrorResponses.CONTRACT, "2").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "editorId", "oversize", "resourceId", "11",
                                "openKey", "oversize-" + input.getKey(), input.getKey(), input.getValue())));
                var draftError = mvc.perform(draft).andReturn().getResponse();
                assertOversized(draftError);
                assertRefused(mvc, draftError, "request_input_limit", "OPEN");
            }
            var legacyTurn = post(path + "/turns").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(), "text", oversized)));
            assertOversized(mvc.perform(legacyTurn).andReturn().getResponse());
            var question = post(executions).header(ErrorResponses.CONTRACT, "2").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(),
                            "submissionKey", "oversize-question", "text", oversized)));
            var questionError = mvc.perform(question).andReturn().getResponse();
            assertOversized(questionError);
            var refused = assertRefused(mvc, questionError, "request_input_limit", "START");
            var replay = lookupMvc.perform(question).andReturn().getResponse();
            assertOversized(replay);
            if (!refused.equals(assertRefused(mvc, replay, "request_input_limit", "START")))
                throw new AssertionError("An oversized question must replay the original refusal");
            // The question fits admission, but the complete model payload exceeds the configured input limit.
            var first = assertStartupFailure(mvc, lookupMvc, executions, "", Map.of(
                    "contextVersion", session.path("contextVersion").asText(), "submissionKey", "startup", "text", "问".repeat(30000)));
            String original = first.path("executionId").asText();
            var retry = assertStartupFailure(mvc, lookupMvc, executions, "/" + original + "/retry", Map.of(
                    "retryKey", "startup-retry", "expectedAttemptId", first.path("attemptId").asText()));
            if (original.equals(retry.path("executionId").asText()) || requests.size() != before)
                throw new AssertionError("Retry must have its own execution ID and neither attempt should reach the model");
            var originalAudit = lookup(mvc, original);
            var stale = post(executions + "/" + original + "/retry").header(ErrorResponses.CONTRACT, "2")
                    .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(Map.of(
                            "retryKey", "stale-retry", "expectedAttemptId", first.path("attemptId").asText())));
            var miss = lookupMvc.perform(stale).andReturn().getResponse();
            if (!lookup(mvc, miss.getHeader(ErrorResponses.REQUEST_ID)).isEmpty())
                throw new AssertionError("An unbound retry lookup cannot create a refusal");
            var rejected = mvc.perform(stale).andReturn().getResponse();
            String number = assertRefused(mvc, rejected, "conflict", "RETRY");
            for (MockMvc client : List.of(lookupMvc, mvc)) {
                if (!number.equals(assertRefused(mvc, client.perform(stale).andReturn().getResponse(), "conflict", "RETRY")))
                    throw new AssertionError("Retry lookups must find only the original refusal");
            }
            if (!lookup(mvc, original).equals(originalAudit) || requests.size() != before)
                throw new AssertionError("A rejected manual retry changed the original request");
        } finally {
            mvc.perform(delete(path));
        }
        System.out.println("PASS accepted SQL startup failures retain execution IDs, failure reasons and replay links on submit and retry");
    }

    private static void assertOversized(MockHttpServletResponse response) throws Exception {
        var error = JSON.readTree(response.getContentAsByteArray());
        if (response.getStatus() != 400 || error.path("code").asInt() != 10001
                || !error.path("msg").asText().replace(",", "").contains("30000"))
            throw new AssertionError("The 30,000 character request limit must retain HTTP 400 / 10001: " + error);
    }

    private static JsonNode assertStartupFailure(MockMvc mvc, MockMvc lookupMvc, String executions, String suffix, Map<String, String> body) throws Exception {
        var request = submission(executions + suffix, body);
        var miss = lookupMvc.perform(request).andReturn().getResponse();
        String missedId = miss.getHeader(ErrorResponses.REQUEST_ID);
        if (miss.getStatus() != 409 || !miss.getContentAsString().contains("i18n_ai_editor_disconnected")
                || missedId == null || miss.getHeader("X-DE-AI-Audit-Request") != null || !lookup(mvc, missedId).isEmpty())
            throw new AssertionError("An early lookup must not admit an attempt or link a diagnostic");
        var accepted = mvc.perform(request).andReturn().getResponse();
        String execution = acceptedExecution(accepted);
        var events = terminal(mvc, executions + "/" + execution);
        if (!"FAILED".equals(events.path("status").asText()) || !events.path("retryEligible").asBoolean()
                || !execution.equals(events.path("diagnosticId").asText()) || !"input_limit".equals(events.at("/events/0/error").asText()))
            throw new AssertionError("Expected a readable input limit failure before model dispatch");
        var replay = lookupMvc.perform(request).andReturn().getResponse();
        var audit = lookup(mvc, execution);
        if (!execution.equals(acceptedExecution(replay)) || !lookup(mvc, missedId).isEmpty()
                || accepted.getHeader(ErrorResponses.REQUEST_ID).equals(replay.getHeader(ErrorResponses.REQUEST_ID))
                || audit.size() != 1 || !"FAILED".equals(audit.at("/0/status").asText())
                || !"input_limit".equals(audit.at("/0/failureCode").asText())
                || !audit.equals(lookup(mvc, accepted.getHeader(ErrorResponses.REQUEST_ID)))
                || !audit.equals(lookup(mvc, replay.getHeader(ErrorResponses.REQUEST_ID))))
            throw new AssertionError("Submission and replay must both locate the same failed execution");
        return events;
    }

    private static void verifyEvictedMarker(MockMvc mvc, AiConversationManage conversations, String session, String execution) throws Exception {
        // Simulate eviction without opening thousands of unrelated editors.
        if (!(ReflectionTestUtils.getField(conversations, "offlineExpiry") instanceof Map<?, ?> markers)
                || !Boolean.FALSE.equals(markers.remove(session)))
            throw new AssertionError("Expected a local marker for the invalidated editor");
        String path = "/ai/conversations/" + session + "/executions/";
        var confirmed = mvc.perform(get(path + execution + "/events").header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
        assertUnauditedForbidden(mvc, confirmed, "i18n_ai_session_invalidated");
        var unknown = mvc.perform(get(path + "unknown/events").header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
        var otherEndpoint = mvc.perform(get(path + execution + "/events").header(ErrorResponses.CONTRACT, "2")
                .with(request -> { request.setLocalPort(request.getLocalPort() + 1); return request; })).andReturn().getResponse();
        for (var reply : List.of(unknown, otherEndpoint)) {
            var error = JSON.readTree(reply.getContentAsByteArray());
            if (reply.getStatus() != 502 || !"i18n_ai_execution_route_unavailable".equals(error.path("messageKey").asText()))
                throw new AssertionError("Unconfirmed progress must retain the route error: " + error);
        }
    }

    private static void verifyCompletedProgressAudit(MockMvc mvc, AtomicBoolean resourceAllowed) throws Exception {
        var session = openForAudit(mvc, "completed");
        String sessionPath = "/ai/conversations/" + session.path("sessionId").asText();
        try {
            var accepted = submitForAudit(mvc, sessionPath, session);
            String execution = acceptedExecution(accepted);
            String run = sessionPath + "/executions/" + execution;
            if (!"COMPLETED".equals(terminal(mvc, run).path("status").asText()))
                throw new AssertionError("SQL must finish before READ permission is revoked");
            var original = lookup(mvc, execution);
            if (original.size() != 1 || !"COMPLETED".equals(original.at("/0/status").asText())
                    || !original.at("/0/failureCode").isNull())
                throw new AssertionError("Expected a successful SQL execution audit: " + original);

            resourceAllowed.set(false);
            var denied = mvc.perform(get(run + "/events").header(ErrorResponses.CONTRACT, "2")).andReturn().getResponse();
            resourceAllowed.set(true);
            assertUnauditedForbidden(mvc, denied, "i18n_ai_forbidden");
            if (!lookup(mvc, execution).equals(original) || !lookup(mvc, accepted.getHeader(ErrorResponses.REQUEST_ID)).equals(original))
                throw new AssertionError("A denied progress read changed the completed audit or its accepted request association");
        } finally {
            resourceAllowed.set(true);
            mvc.perform(delete(sessionPath));
        }
    }

    private static JsonNode openForAudit(MockMvc mvc, String action) throws Exception {
        var reply = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "sql-audit-" + action, "sql", ""))))
                .andReturn().getResponse();
        if (reply.getStatus() != 200) throw new AssertionError("SQL test conversation did not open");
        return JSON.readTree(reply.getContentAsByteArray());
    }

    private static MockHttpServletResponse submitForAudit(MockMvc mvc, String path, JsonNode session) throws Exception {
        return mvc.perform(post(path + "/executions").header(ErrorResponses.CONTRACT, "2").locale(Locale.SIMPLIFIED_CHINESE)
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(Map.of(
                        "contextVersion", session.path("contextVersion").asText(), "text", "查询"))))
                .andReturn().getResponse();
    }

    private static String acceptedExecution(MockHttpServletResponse response) throws Exception {
        String execution = JSON.readTree(response.getContentAsByteArray()).path("executionId").asText();
        String requestId = response.getHeader(ErrorResponses.REQUEST_ID);
        if (response.getStatus() != 200 || execution.isBlank() || requestId == null || !requestId.matches("[0-9a-f]{32}"))
            throw new AssertionError("Expected an accepted SQL execution and its HTTP request identifier");
        return execution;
    }

    private static String assertRefused(MockMvc mvc, MockHttpServletResponse reply, String code, String stage) throws Exception {
        var error = JSON.readTree(reply.getContentAsByteArray());
        String id = error.at("/data/diagnosticId").asText();
        if (reply.getStatus() < 400 || !("i18n_ai_" + code).equals(error.path("messageKey").asText())
                || !id.matches("[0-9a-f]{32}"))
            throw new AssertionError("Expected a confirmed refusal and a retained request number: " + error);
        var result = lookup(mvc, id);
        var summary = result.path(0);
        if (result.size() != 1 || !"REJECTED".equals(summary.path("status").asText())
                || !"dataset-sql".equals(summary.path("feature").asText()) || !code.equals(summary.path("failureCode").asText())
                || !stage.equals(summary.at("/taskDiagnostics/stage").asText()) || !summary.hasNonNull("actorId")
                || summary.hasNonNull("resourceReference") || summary.hasNonNull("attemptId") || summary.hasNonNull("taskId")
                || summary.path("startedAt").asLong() <= 0 || summary.path("lastSequence").asInt(-1) != 0
                || summary.at("/tokenUsage/modelRequests").asInt(-1) != 0 || summary.path("modelCount").asInt(-1) != 0)
            throw new AssertionError("Expected only a safe request summary without execution or usage: " + result);
        return id;
    }

    private static void assertUnauditedForbidden(MockMvc mvc, MockHttpServletResponse reply, String messageKey) throws Exception {
        var error = JSON.readTree(reply.getContentAsByteArray());
        String requestId = error.path("requestId").asText();
        if (reply.getStatus() != 403 || error.path("code").asInt() != 70001 || !messageKey.equals(error.path("messageKey").asText())
                || !requestId.matches("[0-9a-f]{32}") || !requestId.equals(reply.getHeader(ErrorResponses.REQUEST_ID)))
            throw new AssertionError("Expected a real 403 with one matching request identifier: " + error);
        var refused = lookup(mvc, requestId);
        if (error.at("/data/diagnosticId").isTextual() || error.at("/data/admission").isTextual()
                || reply.getHeader("X-DE-AI-Audit-Request") != null || !refused.isArray() || !refused.isEmpty()
                || mvc.perform(get("/ai/audit/" + requestId + "/summary")).andReturn().getResponse().getStatus() != 403)
            throw new AssertionError("A 403 request identifier must have no execution association or summary: " + refused);
    }

    private static JsonNode lookup(MockMvc mvc, String number) throws Exception {
        var reply = mvc.perform(get("/ai/audit/lookup").param("number", number)).andReturn().getResponse();
        if (reply.getStatus() != 200) throw new AssertionError("SQL audit lookup failed");
        return JSON.readTree(reply.getContentAsByteArray());
    }

    static void verifyPermissionConflict(MockMvc mvc, AiConversationManage conversations, AtomicReference<String> mode,
                                         List<JsonNode> requests, ThreadLocal<Integer> permissionConflicts,
                                         CountDownLatch releaseReply, AtomicBoolean resourceAllowed) throws Exception {
        mode.set("sql-delivery-permission-conflict");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"sql-delivery-conflict\",\"sql\":\"\"}"))
                .andReturn().getResponse().getContentAsByteArray());
        String sessionId = session.path("sessionId").asText();
        int before = requests.size();
        try {
            String run = start(mvc, session, "查询");
            String executionId = run.substring(run.lastIndexOf('/') + 1);
            var delivery = subscribe(conversations, sessionId, executionId, "sql-delivery-conflict", 0);
            var active = CompletableFuture.supplyAsync(() -> {
                try {
                    permissionConflicts.set(2);
                    try {
                        delivery.read(0, true, () -> true);
                        throw new AssertionError("Delivery must withhold events while READ authorization is still conflicting");
                    } catch (DEException failure) {
                        if (failure.getCategory() != ErrorCategory.CONFLICT || !"i18n_error_conflict".equals(failure.getMessageKey())
                                || permissionConflicts.get() != 0)
                            throw new AssertionError("A permission-version conflict must survive one recheck as a conflict", failure);
                    }
                    permissionConflicts.set(1);
                    var page = delivery.read(0, true, () -> true);
                    if (permissionConflicts.get() != 0) throw new AssertionError("Delivery did not recheck READ permission");
                    return page;
                } finally { permissionConflicts.remove(); }
            }).get(5, TimeUnit.SECONDS);
            if (!"RUNNING".equals(active.status()) || !executionId.equals(active.executionId()))
                throw new AssertionError("Delivery must resume the original active SQL execution after a transient conflict");

            releaseReply.countDown();
            var answer = terminal(mvc, run);
            if (!"COMPLETED".equals(answer.path("status").asText()) || !sessionId.equals(answer.path("sessionId").asText())
                    || !executionId.equals(answer.path("executionId").asText()) || requests.size() != before + 1)
                throw new AssertionError("A permission-version conflict must preserve the session and complete the original model request");

            resourceAllowed.set(false);
            denied(mvc, run);
            resourceAllowed.set(true);
            denied(mvc, run);
        } finally {
            releaseReply.countDown();
            resourceAllowed.set(true);
            mvc.perform(delete("/ai/conversations/" + sessionId));
            mode.set("general");
            requests.clear();
        }
        System.out.println("PASS SQL delivery retries a permission-version conflict while keeping the original execution, and revokes on actual READ denial");
    }

    private static AiConversationManage.Delivery subscribe(AiConversationManage conversations, String sessionId,
                                                            String executionId, String editor, long after) {
        var previousRequest = RequestContextHolder.getRequestAttributes();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            return conversations.subscribe(sessionId, executionId, editor, 1L, after);
        } finally { RequestContextHolder.setRequestAttributes(previousRequest); }
    }

    private static void verifyTaskOrigin(AiConversationManage conversations) {
        var previousRequest = RequestContextHolder.getRequestAttributes();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            String parameters = """
                    [{"variableName":"id","defaultValue":"42"}]
                    """;
            for (String variables : List.of("[]", "[ ]", parameters)) {
                var session = conversations.open(new AiConversationDtos.Open("dataset-sql", "11", "origin", PROPOSED_SQL,
                        null, null, false, List.of(), null, null, null, null, null, variables));
                var origin = new AiTaskDtos.Origin(session.sessionId(), session.contextVersion());
                var input = new AiTaskDtos.Submit("key", "dataset-sql.assist", "dataset-sql", "11", "origin", PROPOSED_SQL, "query", origin);
                var context = new AiConversationScene.Context("11", session.resourceName(), session.resourceVersion(), "");
                try {
                    conversations.validateTaskOrigin(origin, input, context);
                    if (variables.equals(parameters)) throw new AssertionError("A SQL-only task cannot bind a parameter snapshot");
                } catch (AiErrors.Failure denied) {
                    if (!variables.equals(parameters) || !"scope_changed".equals(denied.safeCode())) throw denied;
                } finally {
                    conversations.close(session.sessionId());
                }
            }
        } finally { RequestContextHolder.setRequestAttributes(previousRequest); }
    }

    private static List<JsonNode> modelInputs(List<JsonNode> requests) {
        return requests.stream().map(request -> {
            // The two independent first turns may straddle midnight.
            JsonNode copy = request.deepCopy();
            var system = (ObjectNode) copy.at("/messages/0");
            system.put("content", system.path("content").asText().replaceAll(
                    "\"serverDate\":\"[0-9]{4}-[0-9]{2}-[0-9]{2}\"", "\"serverDate\":\"today\""));
            return copy;
        }).toList();
    }

    private static void verifyGeneration(AiConversationManage conversations, AtomicReference<String> mode,
                                         List<JsonNode> requests) throws Exception {
        var service = ConversationSocketRegression.editorServer(conversations);
        try (var http = new ConversationSocketRegression.ConnectedEditorHttp()) {
            service.start();
            String base = "http://127.0.0.1:" + service.getPort() + "/de2api/ai";
            record Example(String mode, String question, int cards) {}
            for (var example : List.of(
                    new Example("sql-delivery-business-label", "Show ID from the Probe table", 1),
                    new Example("sql-delivery-new-output", "查询 AI_PROBE 的订单说明字段", 1),
                    new Example("batch-proposal-return", "按月汇总并说明结果", 2))) {
                mode.set(example.mode());
                var session = http.ok("POST", base + "/conversations", Map.of("scene", "dataset-sql", "resourceId", "11",
                        "editorId", "blank", "isCross", false, "sql", "", "sqlVariableDetails", "[]", "systemVariableNames", List.of()));
                String path = base + "/conversations/" + session.path("sessionId").asText();
                int first = requests.size();
                var run = http.ok("POST", path + "/executions", Map.of("contextVersion", session.path("contextVersion").asText(),
                        "text", example.question(), "generationBasis", Map.of("kind", "NONE", "matchesDraft", true)));
                var editor = http.follow(path, session, run.path("executionId").asText());
                if (!"COMPLETED".equals(editor.path("status").asText()) || editor.path("suggestions").size() != example.cards()
                        || !editor.at("/suggestions/0/sql").equals(editor.at("/result/sql"))
                        || !"PREVIEW_PASS".equals(editor.at("/result/sqlValidation").asText()))
                    throw new AssertionError("Blank editor did not deliver its first previewed suggestion for " + example.mode());
                int second = requests.size();
                var generated = http.ok("POST", base + "/sql/generate", Map.of("datasourceId", "11", "question", example.question()));
                if (!"SUCCESS".equals(generated.path("status").asText()) || !editor.at("/result/sql").equals(generated.path("sql"))
                        || !editor.at("/result/sqlValidation").equals(generated.path("sqlValidation"))
                        || generated.path("executionId").asText().isBlank() || editor.path("executionId").equals(generated.path("executionId")))
                    throw new AssertionError("Generation must independently deliver the editor's selected SQL and validation for " + example.mode());
                if (first == second || !modelInputs(requests.subList(first, second)).equals(modelInputs(requests.subList(second, requests.size()))))
                    throw new AssertionError("Generation changed the editor's model requests for " + example.mode());
                http.ok("DELETE", path, null);
            }
            System.out.println("PASS blank HTTP/STOMP editor and SQL generation agree on model inputs, discovery, correction and earlier proposal");
        } finally {
            mode.set("general");
            service.stop();
            service.destroy();
        }
    }

    static void verify(MockMvc mvc, AiConversationManage conversations, AtomicReference<String> mode,
                       List<JsonNode> requests) throws Exception {
        verifyGeneration(conversations, mode, requests);
        verifyTaskOrigin(conversations);
        verifyArgumentValues(mvc, mode, requests);
        verifyValidationFailures(mvc, mode, requests);
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"sql-delivery\",\"sql\":\"\"}"))
                .andReturn().getResponse().getContentAsByteArray());
        String sessionId = session.path("sessionId").asText();
        try {
            mode.set("sql-delivery-text");
            var unsubmitted = terminal(mvc, start(mvc, session, "能举个完整查询例子吗？"));
            String streamed = streamedText(unsubmitted);
            safe(unsubmitted);
            if (!"COMPLETED".equals(unsubmitted.path("status").asText()) || !streamed.contains(FREE_SQL)
                    || !unsubmitted.at("/result/text").asText().contains(FREE_SQL)
                    || unsubmitted.at("/result").hasNonNull("sql") || !unsubmitted.path("suggestions").isEmpty())
                throw new AssertionError("The author should receive the full example without a suggestion");

            mode.set("sql-delivery-rejected");
            String rejected = start(mvc, session, "查询当前数据源的业务记录");
            var initial = terminal(mvc, rejected);
            safe(initial);
            if (!initial.at("/result/text").asText().contains("已通过预览") || initial.at("/result").hasNonNull("sql") || !initial.path("suggestions").isEmpty()
                    || initial.path("events").findParents("callId").stream()
                    .noneMatch(tool -> "INVALID".equals(tool.path("outcome").asText())))
                throw new AssertionError("Rejected SQL needs a visible verdict without SQL: " + initial);

            // A new connection starts from a retained cursor, through the same delivery path as WebSocket replay.
            String execution = rejected.substring(rejected.lastIndexOf('/') + 1);
            var delivery = subscribe(conversations, sessionId, execution, "sql-delivery", 1L);
            var restored = JSON.valueToTree(CompletableFuture.supplyAsync(() -> delivery.read(1L, true, () -> true))
                    .get(5, TimeUnit.SECONDS));
            safe(restored);
            if (!restored.path("result").equals(initial.path("result")) || restored.path("events").isEmpty())
                throw new AssertionError("Reconnected delivery must retain the verified outcome");

            mode.set("sql-delivery-history");
            requests.clear();
            safe(terminal(mvc, start(mvc, session, "第二次回答的第 1 步结果是什么？")));
            var historyResult = requests.stream().flatMap(request -> request.path("messages").findParents("tool_call_id").stream())
                    .filter(message -> "history-step".equals(message.path("tool_call_id").asText())).findFirst().orElseThrow();
            if (!"INVALID".equals(JSON.readTree(historyResult.path("content").asText()).at("/evidence/status").asText()))
                throw new AssertionError("The history tool needs the rejection outcome for the original step");
            safe(terminal(mvc, rejected));

            mode.set("sql-delivery-echo");
            var echoed = terminal(mvc, start(mvc, session, "Show a short example."));
            String visible = streamedText(echoed);
            if (visible.contains("synthetic-key") || !visible.endsWith("Values") || !visible.equals(echoed.at("/result/text").asText()))
                throw new AssertionError("An echoed connection key split across frames must stay out of events and the final answer");

            mode.set("sql-delivery-across-requests");
            var continued = terminal(mvc, start(mvc, session, "Continue the example."));
            String joined = streamedText(continued);
            if (joined.contains("synthetic-key") || !joined.startsWith("Example: ") || !joined.endsWith("Values"))
                throw new AssertionError("A correction without a visible step must not join credential fragments in author text");

            mode.set("sql-delivery-short");
            var shortReply = terminal(mvc, start(mvc, session, "Finish with one letter."));
            if (!"Example: synthetic-s".equals(streamedText(shortReply)))
                throw new AssertionError("Release an unmatched prefix and a short final answer exactly once");

            mode.set("sql-delivery-metadata");
            safe(terminal(mvc, start(mvc, session, "核对 AI_PROBE 的列")));

            mode.set("sql-delivery-outside-task");
            var outside = terminal(mvc, start(mvc, session, "查询发票的 ID 列"));
            safe(outside);
            if (outside.at("/result").hasNonNull("sql") || !outside.path("suggestions").isEmpty()
                    || !outside.toString().contains("table_outside_task"))
                throw new AssertionError("A table absent from the search result must remain outside the task: " + outside);

            mode.set("sql-delivery-business-label");
            var label = terminal(mvc, start(mvc, session, "Show ID from the Probe table", Locale.US));
            safe(label);
            if (!PROPOSED_SQL.equals(label.at("/result/sql").asText()))
                throw new AssertionError("A verified unique business label can ground the physical table: " + label);

            mode.set("sql-delivery-ambiguous");
            var ambiguous = terminal(mvc, start(mvc, session, "Show ID from the Probe table", Locale.US));
            safe(ambiguous);
            if (!"COMPLETED".equals(ambiguous.path("status").asText()) || ambiguous.at("/result").hasNonNull("sql")
                    || !ambiguous.path("suggestions").isEmpty()
                    || !ambiguous.at("/result/text").asText().contains("Do you mean AI_PROBE or AI_PROBE2?"))
                throw new AssertionError("After inspecting indistinguishable candidates, ask which one the author wants: " + ambiguous);

            mode.set("sql-delivery-accepted");
            int before = requests.size();
            var accepted = terminal(mvc, start(mvc, session, "只查 AI_PROBE 的 ID 列，解释一下这样写的好处"));
            safe(accepted);
            if (!PROPOSED_SQL.equals(accepted.at("/result/sql").asText())
                    || !PROPOSED_SQL.equals(accepted.at("/suggestions/0/sql").asText())
                    || !accepted.at("/result/text").asText().contains(PROPOSED_SQL))
                throw new AssertionError("Keep the explanation and example even when they match the card: " + accepted);
            var candidate = accepted.path("suggestions").get(0);
            String acceptedId = accepted.path("executionId").asText();
            var apply = post("/ai/conversations/" + sessionId + "/executions/" + acceptedId + "/check-application")
                    .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsBytes(Map.of(
                            "contextVersion", session.path("contextVersion").asText(), "draftVersion", session.path("draftVersion").asText(),
                            "candidateId", candidate.path("candidateId").asText())));
            var application = mvc.perform(apply).andReturn().getResponse();
            if (application.getStatus() != 200 || !PROPOSED_SQL.equals(JSON.readTree(application.getContentAsByteArray()).path("sql").asText()))
                throw new AssertionError("The normal apply check must return the candidate that was verified");
            var audit = JSON.readTree(mvc.perform(get("/ai/audit/" + acceptedId + "/entries"))
                    .andReturn().getResponse().getContentAsByteArray());
            var entries = audit.path("items");
            var executed = accepted.path("events").findValues("tool").stream()
                    .filter(tool -> "SUCCEEDED".equals(tool.path("status").asText()))
                    .map(tool -> tool.path("name").asText()).sorted().toList();
            var recorded = entries.findParents("kind").stream().filter(entry -> "TOOL".equals(entry.path("kind").asText()))
                    .map(entry -> entry.path("toolName").asText()).sorted().toList();
            if (Collections.frequency(entries.findValuesAsText("kind"), "MODEL") != requests.size() - before
                    || executed.isEmpty() || !recorded.equals(executed))
                throw new AssertionError("Audit must cover every actual model request and executed tool: " + recorded);

            mode.set("editor-access-unavailable");
            try {
                mvc.perform(apply);
                throw new AssertionError("Application succeeded without verifying datasource READ");
            } catch (jakarta.servlet.ServletException unavailable) {
                if (!(unavailable.getCause() instanceof DEException failure)
                        || !"i18n_ai_permission_unconfirmed".equals(failure.getMessageKey())
                        || failure.getErrorData() != null || failure.getMessage().contains("private-read-error"))
                    throw new AssertionError("An inconclusive READ check cannot assert revocation", unavailable);
            }

        } finally {
            mvc.perform(delete("/ai/conversations/" + sessionId));
            mode.set("general");
            requests.clear();
        }
        verifyNewOutputs(mvc, mode);
        verifyExplanation(mvc, mode);
        requests.clear();
        System.out.println("PASS formal SQL author text and tool privacy, rejected steps, reconnect, historical lookup, verified cards and direct delivery of renamed and expanded projections");
    }

    private static void verifyArgumentValues(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests) throws Exception {
        for (var test : Map.of("list_dialect_topics", Map.of("query", "*", "offset", "abc"),
                "search_physical_tables", Map.of("terms", "a".repeat(513))).entrySet()) {
            var session = openForAudit(mvc, test.getKey());
            int before = requests.size();
            try {
                mode.set("protocol:" + call("bad-value", test.getKey(), JSON.writeValueAsString(test.getValue())));
                String run = start(mvc, session, "Find a table");
                var answer = terminal(mvc, run);
                var events = answer.path("events");
                var summary = lookup(mvc, answer.path("executionId").asText()).path(0);
                if (requests.size() != before + 1 || answer.at("/recovery/corrections").asInt(-1) != 0
                        || !"tool_arguments_invalid".equals(events.path(events.size() - 1).path("error").asText())
                        || !"tool_arguments_invalid".equals(summary.path("failureCode").asText())
                        || !"TOOL_VALIDATION".equals(summary.at("/taskDiagnostics/stage").asText())
                        || !"value".equals(summary.at("/taskDiagnostics/reason").asText()))
                    throw new AssertionError("Invalid tool values must not report a configuration error or retry: "
                            + test.getKey() + " " + summary.path("failureCode") + " " + summary.path("taskDiagnostics"));
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
    }

    private static void verifyValidationFailures(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests) throws Exception {
        record Rejection(String scenario, String toolCode, String failureCode) { }
        for (var expected : List.of(new Rejection("read", "read_query", "sql_read_query_required"),
                new Rejection("references", "table_unchecked", "sql_references_unverified"),
                new Rejection("shape", "unsupported_shape", "sql_unsupported_shape"),
                new Rejection("generic", "parse", "sql_validation_failed"),
                new Rejection("preview", "preview_failed", "tool_execution_failed"),
                new Rejection("table-scope", "table_outside_task", "table_outside_task"))) {
            var session = openForAudit(mvc, "proposal-" + expected.scenario());
            int before = requests.size();
            try {
                mode.set("sql-delivery-terminal-" + expected.scenario());
                String run = start(mvc, session, "Show the records in the current data source", Locale.US);
                String execution = run.substring(run.lastIndexOf('/') + 1);
                var answer = terminal(mvc, run);
                safe(answer);
                var events = answer.path("events");
                var terminal = events.path(events.size() - 1);
                var failedTool = events.findParents("tool").stream()
                        .filter(event -> "FAILED".equals(event.at("/tool/status").asText())).findFirst().orElseThrow();
                var rejected = events.findParents("outcome").stream()
                        .filter(tool -> "INVALID".equals(tool.path("outcome").asText())).toList();
                int corrections = answer.at("/recovery/corrections").asInt(-1);
                if ("table-scope".equals(expected.scenario())) {
                    for (var tool : rejected) {
                        var result = JSON.readTree(tool.path("result").asText());
                        if (!result.path("message").asText().contains("find or confirm the table"))
                            throw new AssertionError("The author needs a safe, localized reason for a rejected table read: " + result);
                    }
                }
                if (!"FAILED".equals(answer.path("status").asText()) || !execution.equals(answer.path("executionId").asText())
                        || corrections != 2 || rejected.size() != corrections
                        || rejected.stream().map(tool -> tool.path("result").asText())
                        .anyMatch(result -> !result.contains("\"code\":\"" + expected.toolCode() + "\""))
                        || !expected.failureCode().equals(terminal.path("error").asText())
                        || !expected.failureCode().equals(failedTool.path("error").asText())
                        || failedTool.at("/tool/result").isTextual()
                        || terminal.path("modelRequests").asInt(-1) != requests.size() - before
                        || !answer.path("suggestions").isEmpty())
                    throw new AssertionError("Expected a bounded SQL rejection on the original run " + expected + ": " + answer);

                var audit = lookup(mvc, execution);
                var evidence = audit.path(0);
                if (audit.size() != 1 || !execution.equals(evidence.path("executionId").asText())
                        || !"FAILED".equals(evidence.path("status").asText())
                        || !expected.failureCode().equals(evidence.path("failureCode").asText()))
                    throw new AssertionError("Expected the original execution to record " + expected.failureCode() + ": " + audit);
                var stepsResponse = mvc.perform(get("/ai/audit/" + execution + "/entries"))
                        .andReturn().getResponse();
                var steps = JSON.readTree(stepsResponse.getContentAsByteArray()).path("items");
                var refusedTools = steps.findParents("validationFailed").stream()
                        .filter(step -> step.path("validationFailed").asBoolean()).toList();
                if (stepsResponse.getStatus() != 200 || refusedTools.size() != rejected.size() + 1
                        || steps.findValuesAsText("status").stream().anyMatch(status -> !"SUCCEEDED".equals(status))
                        || refusedTools.stream().anyMatch(step -> !"TOOL".equals(step.path("kind").asText())))
                    throw new AssertionError("Expected the audit to include every rejection, including the one that exhausted the budget: " + steps);
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                mode.set("general");
            }
        }
        System.out.println("PASS bounded SQL proposal failures and matching audit reasons on the original execution");
    }

    private static void verifyExplanation(MockMvc mvc, AtomicReference<String> mode) throws Exception {
        mode.set("sql-delivery-explain");
        for (var example : List.of(List.of("", "", "What is a LEFT JOIN?", "every row"),
                List.of("", "SELECT COUNT(*) AS sales_count FROM orders WHERE amount > 0",
                        "Explain this SQL", "sales_count"),
                List.of("11", "SELECT COUNT(*) AS sales_count FROM orders WHERE amount > 0",
                        "Explain this SQL", "sales_count"))) {
            var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", example.get(0),
                            "editorId", "dataset-sql-explanation", "sql", example.get(1))))).andReturn().getResponse().getContentAsByteArray());
            try {
                var answer = terminal(mvc, start(mvc, session, example.get(2), Locale.US));
                safe(answer);
                if (answer.at("/result").hasNonNull("sql") || !answer.path("suggestions").isEmpty()
                        || !answer.at("/result/text").asText().contains(example.get(3)))
                    throw new AssertionError("Explain the draft or requested concept without a suggestion: " + answer);
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        mode.set("general");
    }

    private static void verifyNewOutputs(MockMvc mvc, AtomicReference<String> mode) throws Exception {
        var opening = Map.of("scene", "dataset-sql", "resourceId", "11",
                "editorId", "new-output", "sql", "SELECT ID AS `old.column` FROM AI_PROBE");
        var session = JSON.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(opening))).andReturn().getResponse().getContentAsByteArray());
        try {
            mode.set("sql-delivery-new-output");
            var answer = terminal(mvc, start(mvc, session, "查询订单说明字段", Locale.SIMPLIFIED_CHINESE));
            safe(answer);
            if (!answer.path("events").toString().contains("column_unchecked") || answer.path("suggestions").size() != 1
                    || !EXPANDED_SQL.equals(answer.at("/result/sql").asText())
                    || !EXPANDED_SQL.equals(answer.at("/suggestions/0/sql").asText())
                    || !answer.at("/result/text").asText().isEmpty() || !streamedText(answer).isEmpty())
                throw new AssertionError("Reject columns refused by the engine and deliver only the corrected projection, without closing prose: " + answer);
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            mode.set("general");
        }
    }
}
