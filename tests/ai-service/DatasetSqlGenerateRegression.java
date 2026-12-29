package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.api.ai.config.AiConfigDtos.SettingsChange;
import io.dataease.constant.AuthConstant;
import io.dataease.exception.ErrorResponses;
import io.dataease.license.bo.F2CLicResult;
import io.dataease.license.utils.CommonBeanFactory;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.ServletUtils;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static io.dataease.ai.ToolConversationRegression.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

final class DatasetSqlGenerateRegression {
    static final int CONCURRENT_GENERATIONS = 9;
    private static final String QUESTION = "只查 AI_PROBE 的 ID 列，解释一下这样写的好处";
    private static final String EMPTY_SQL = "SELECT 1 AS id\nWHERE 1 = 0";
    private static volatile CountDownLatch arrived, release;

    static String reply(JsonNode body, String mode) throws Exception {
        if ("generate-ask".equals(mode)) return DatasetSqlDeliveryRegression.respond("sql-delivery-accepted", body);
        if ("generate-held".equals(mode) || "generate-capacity".equals(mode)) {
            var messages = body.path("messages");
            String target = JSON.readTree(messages.path(1).path("content").asText()).at("/currentTarget/resourceId").asText();
            if (messages.size() != 2 || !List.of("11", "12").contains(target)) throw new AssertionError("Expected one fresh target");
            arrived.countDown();
            if (!release.await(20, TimeUnit.SECONDS)) throw new AssertionError("Model response was never released");
            if ("generate-capacity".equals(mode)) return frame(Map.of("content", "请确认统计口径。"), "stop");
            return call("selected", "propose_sql", JSON.writeValueAsString(Map.of("sql", "SELECT " + target + " AS id")));
        }
        if ("generate-persisted".equals(mode)) return call("empty", "propose_sql", JSON.writeValueAsString(Map.of("sql", EMPTY_SQL)));
        return switch (body.path("messages").findValues("tool_call_id").size()) {
            case 0 -> call("first", "propose_sql", "{\"sql\":\"SELECT 1 AS id\",\"followUp\":true}");
            case 1 -> call("invalid", "propose_sql", "{\"sql\":\"SELECT 1; SELECT 2\"}");
            default -> frame(Map.of("content", "请确认统计口径。"), "stop");
        };
    }

    private static MockHttpServletRequestBuilder request(Object id, Object question) throws Exception {
        return post("/ai/sql/generate").locale(Locale.SIMPLIFIED_CHINESE).header(ErrorResponses.CONTRACT, "2")
                .header(ErrorResponses.REQUEST_ID, "1".repeat(32)).contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("datasourceId", id, "question", question)));
    }

    // AuthFilter has already authenticated the gateway's user token when the controller is called.
    private static MockHttpServletRequestBuilder exchangedAsk() throws Exception {
        return request("11", QUESTION).header(AuthConstant.ASK_TOKEN_KEY, "synthetic-ask")
                .header(AuthConstant.TOKEN_KEY, "synthetic-exchanged");
    }

    private static void verifyAsk(MockMvc mvc, JsonNode login, AtomicReference<String> mode,
                                  List<JsonNode> requests, AtomicBoolean canRead) throws Exception {
        var previousContext = CommonBeanFactory.getApplicationContext();
        if (previousContext == null) new CommonBeanFactory().setApplicationContext(new StaticApplicationContext());
        var previousLicense = LicenseUtil.get();
        var previousActor = V3UserUtil.getUid();
        var previousMode = mode.get();
        boolean previousRead = canRead.get();
        var license = new F2CLicResult();
        requests.clear();
        try {
            license.setStatus(F2CLicResult.Status.no_record);
            LicenseUtil.set(license);
            if (mvc.perform(exchangedAsk()).andReturn().getResponse().getStatus() != 403)
                throw new AssertionError("Community login must not enable ASK");
            license.setStatus(F2CLicResult.Status.valid);
            for (var denied : List.of(request("11", QUESTION).header(AuthConstant.ASK_TOKEN_KEY, "unexchanged"),
                    request("11", QUESTION).header(AuthConstant.ASK_TOKEN_KEY, " ").header(AuthConstant.TOKEN_KEY, "login"),
                    request("11", QUESTION).header(AuthConstant.EMBEDDED_TOKEN_KEY, "embedded"),
                    request("11", QUESTION).header(AuthConstant.LINK_TOKEN_KEY, "share"),
                    request("11", QUESTION).with(req -> { ServletUtils.markEmbeddedRequest(req); return req; }),
                    exchangedAsk().header(AuthConstant.EMBEDDED_TOKEN_KEY, "embedded"),
                    exchangedAsk().header(AuthConstant.LINK_TOKEN_KEY, "share"),
                    exchangedAsk().with(req -> { ServletUtils.markEmbeddedRequest(req); return req; }))) {
                if (mvc.perform(denied).andReturn().getResponse().getStatus() != 403)
                    throw new AssertionError("Unexchanged ASK, embedded and share requests must be rejected");
            }
            V3UserUtil.setUid(2L);
            if (mvc.perform(exchangedAsk()).andReturn().getResponse().getStatus() != 403 || !requests.isEmpty())
                throw new AssertionError("ASK must not bypass AI usage authorization");
            mode.set("generate-ask");
            canRead.set(false);
            var refused = mvc.perform(exchangedAsk()).andReturn().getResponse();
            if (refused.getStatus() != 403 || !requests.isEmpty())
                throw new AssertionError("ASK must not bypass datasource READ or start a model on refusal");
            canRead.set(true);
            var response = mvc.perform(exchangedAsk()).andReturn().getResponse();
            V3UserUtil.setUid(previousActor);
            var generated = audited(mvc, response, "COMPLETED");
            var summary = JSON.readTree(mvc.perform(get("/ai/audit/{id}/summary", generated.path("executionId").asText()))
                    .andReturn().getResponse().getContentAsByteArray());
            if (!"2".equals(summary.path("actorId").asText()) || requests.isEmpty()
                    || generated.path("executionId").equals(login.path("executionId"))
                    || !generated.path("status").equals(login.path("status"))
                    || !generated.path("sql").equals(login.path("sql"))
                    || !generated.path("sqlValidation").equals(login.path("sqlValidation")))
                throw new AssertionError("ASK must use its authenticated owner and the same SQL pipeline as login");
        } finally {
            mode.set(previousMode);
            canRead.set(previousRead);
            V3UserUtil.setUid(previousActor);
            LicenseUtil.set(previousLicense);
            if (previousContext == null) new CommonBeanFactory().setApplicationContext(null);
        }
        System.out.println("PASS SQL generation accepts authenticated ASK owners with READ and preserves identity boundaries");
    }

    private static JsonNode audited(MockMvc mvc, MockHttpServletResponse response, String status) throws Exception {
        var body = JSON.readTree(response.getContentAsByteArray());
        String number = response.getHeader(ErrorResponses.REQUEST_ID);
        if (number == null || number.equals("1".repeat(32))) throw new AssertionError("Expected a server-owned request ID");
        var records = JSON.readTree(mvc.perform(get("/ai/audit/lookup").param("number", number))
                .andReturn().getResponse().getContentAsByteArray());
        var summary = records.path(0);
        boolean rejected = "REJECTED".equals(status);
        if (records.size() != 1 || !status.equals(summary.path("status").asText())
                || !(rejected ? "dataset-sql".equals(summary.path("feature").asText())
                : summary.path("resourceReference").asText().startsWith("dataset-sql:")))
            throw new AssertionError("Expected one " + status + " record, got " + records + " for " + body);
        if ("COMPLETED".equals(status)) {
            if (response.getStatus() != 200 || body.size() != 4 || !summary.path("executionId").equals(body.path("executionId")))
                throw new AssertionError("Completion must identify the real attempt, got " + body);
        } else {
            String diagnostic = rejected ? number : summary.path("executionId").asText();
            if (response.getStatus() < 400 || !diagnostic.equals(body.at("/data/diagnosticId").asText())
                    || rejected != "REJECTED".equals(body.at("/data/admission").asText()) || body.toString().contains("private-"))
                throw new AssertionError("Expected a safe diagnostic for " + status + ", got " + body);
        }
        return body;
    }

    public static final class ReviseOnCompletion extends org.h2.tools.TriggerAdapter {
        @Override public void fire(java.sql.Connection connection, java.sql.ResultSet before, java.sql.ResultSet after) throws java.sql.SQLException {
            if (!"COMPLETED".equals(after.getString("status"))) return;
            try (var update = connection.createStatement()) {
                update.executeUpdate("update core_datasource set update_time=2 where id=11");
            }
        }
    }

    static void verify(MockMvc mvc, AtomicReference<String> mode, List<JsonNode> requests, AiConversationManage conversations,
                       AiConfigurationManage config, AiAdmission admission, AtomicBoolean canRead, JdbcTemplate jdbc) throws Exception {
        mode.set("sql-delivery-accepted");
        var result = audited(mvc, mvc.perform(request("11", QUESTION).header(AuthConstant.LINK_TOKEN_KEY, ""))
                .andReturn().getResponse(), "COMPLETED");
        if (!"SUCCESS".equals(result.path("status").asText()) || result.path("executionId").asText().isBlank()
                || !"SELECT `ID` FROM `AI_PROBE`".equals(result.path("sql").asText())
                || !"PREVIEW_PASS".equals(result.path("sqlValidation").asText()))
            throw new AssertionError("Expected the previewed primary SQL only, got " + result);
        verifyAsk(mvc, result, mode, requests, canRead);
        jdbc.execute("create table core_datasource (id bigint primary key,name varchar,description varchar,type varchar,pid bigint,"
                + "edit_type varchar,configuration varchar,create_time bigint,update_time bigint,update_by bigint,create_by varchar,"
                + "status varchar,qrtz_instance varchar,task_status varchar,enable_data_fill boolean)");
        jdbc.update("insert into core_datasource(id,update_time) values (11,1)");
        mode.set("generate-persisted");
        var empty = audited(mvc, mvc.perform(request("11", "返回空样本")).andReturn().getResponse(), "COMPLETED");
        if (!"SUCCESS".equals(empty.path("status").asText()) || !EMPTY_SQL.equals(empty.path("sql").asText())
                || !"NO_PREVIEW_ROWS".equals(empty.path("sqlValidation").asText()))
            throw new AssertionError("Empty samples preserve the validated SQL, got " + empty);
        // Change the resource after the worker's final authorization, before the HTTP thread delivers its SQL.
        jdbc.execute("create trigger revise_source after update on core_ai_audit_execution for each row call \"" + ReviseOnCompletion.class.getName() + "\"");
        try {
            var response = mvc.perform(request("11", QUESTION)).andReturn().getResponse();
            var body = JSON.readTree(response.getContentAsByteArray());
            if (response.getStatus() < 400 || !"i18n_ai_scope_changed".equals(body.path("messageKey").asText()) || body.has("sql"))
                throw new AssertionError("Datasource changed before HTTP delivery: " + body);
            var records = JSON.readTree(mvc.perform(get("/ai/audit/lookup").param("number", response.getHeader(ErrorResponses.REQUEST_ID)))
                    .andReturn().getResponse().getContentAsByteArray());
            if (records.size() != 1 || !"COMPLETED".equals(records.at("/0/status").asText())
                    || !records.at("/0/executionId").equals(body.at("/data/diagnosticId")))
                throw new AssertionError("A denied delivery must still identify the completed execution");
        } finally {
            jdbc.execute("drop trigger revise_source");
        }
        System.out.println("PASS SQL generation rechecks the datasource version at delivery with Open EntityManager in View");
        for (String scenario : List.of("sql-delivery-text", "sql-delivery-ambiguous", "generate-clarify")) {
            mode.set(scenario);
            requests.clear();
            var none = audited(mvc, mvc.perform(request("11", "Show ID from the Probe table")).andReturn().getResponse(), "COMPLETED");
            if (!"NO_SUGGESTION".equals(none.path("status").asText()) || !none.path("sql").isNull() || !none.path("sqlValidation").isNull()
                    || "generate-clarify".equals(scenario) && (requests.size() != 3 || !requests.get(1).toString().contains("PREVIEW_PASS")))
                throw new AssertionError("Neither a text example nor a superseded suggestion is the primary result: " + none);
        }
        requests.clear();
        for (var invalid : List.of(request(11, QUESTION), request("11", 123), request("", QUESTION),
                request("11", "  "), request("-1", QUESTION), request("9223372036854775808", QUESTION))) {
            if (mvc.perform(invalid).andReturn().getResponse().getStatus() != 400)
                throw new AssertionError("Expected strictly typed parameters and a positive decimal ID");
        }
        mode.set("read-denied");
        audited(mvc, mvc.perform(request("11", QUESTION)).andReturn().getResponse(), "REJECTED");
        mode.set("sql-delivery-text");
        audited(mvc, mvc.perform(request("11", "问".repeat(30001))).andReturn().getResponse(), "REJECTED");
        audited(mvc, mvc.perform(request("11", "问".repeat(30000))).andReturn().getResponse(), "FAILED");
        if (!requests.isEmpty()) throw new AssertionError("Rejected input or a failed startup must not send model requests");
        System.out.println("PASS SQL generation preview, empty samples, clarification, superseded suggestion, validation and admission audit");
        var original = config.setting();
        try {
            verifySharedCapacity(mvc, config, mode, requests);
            capacity(config, 2, 30, 10, 10);
            verifyIsolation(mvc, mode, canRead);
            requests.clear();
            capacity(config, 1, 1, 1, 10);
            mode.set("batch-budget-explain");
            audited(mvc, mvc.perform(request("11", QUESTION)).andReturn().getResponse(), "FAILED");
            if (requests.size() != 1) throw new AssertionError("Do not send another request or deliver a candidate on exhausted budget");
            mode.set("sql-delivery-text");
            requests.clear();
            try (var occupied = admission.enter(config.setting())) {
                var timeout = audited(mvc, mvc.perform(request("11", QUESTION)).andReturn().getResponse(), "FAILED");
                if (!"i18n_ai_interactive_queue_timeout".equals(timeout.path("messageKey").asText()) || !requests.isEmpty())
                    throw new AssertionError("A queued timeout must not dispatch: " + timeout);
            }
            capacity(config, 1, 2, 10, 10);
            verifyDelayedAudit(mvc, config, admission, requests);
            requests.clear();
            capacity(config, 1, 30, 10, 10);
            verifyEditorPromotion(mvc, config, admission, requests);
            requests.clear();
            try (var occupied = admission.enter(config.setting())) {
                var pending = submitConcurrentGenerations(mvc);
                awaitQueued(mvc, pending.size());
                if (!requests.isEmpty()) throw new AssertionError("Queued generations must not send model requests");
                var interrupted = pending.removeFirst();
                interrupted.worker().interrupt();
                audited(mvc, interrupted.response(), "CANCELLED");
                pending.add(submit(mvc, 1));
                awaitQueued(mvc, pending.size());
                enableService(config, false);
                occupied.close();
                for (var run : pending) audited(mvc, run.response(), "COMPLETED");
                if (requests.size() != pending.size()) throw new AssertionError("Only already accepted attempts should run after disablement");
                var disabled = audited(mvc, mvc.perform(request("11", QUESTION)).andReturn().getResponse(), "REJECTED");
                if (!"i18n_ai_disabled".equals(disabled.path("messageKey").asText()) || requests.size() != pending.size())
                    throw new AssertionError("Expected a service-disabled refusal without another model request, got " + disabled);
            } finally {
                enableService(config, true);
            }
            requests.clear();
            mode.set("generate-persisted");
            for (String reason : List.of("revoke", "revision", "revision-while-waiting", "shutdown")) {
                try (var occupied = admission.enter(config.setting())) {
                    var pending = submit(mvc, 1);
                    awaitQueued(mvc, 1);
                    if ("revoke".equals(reason)) canRead.set(false);
                    if (reason.startsWith("revision")) jdbc.update("update core_datasource set update_time=update_time+1 where id=11");
                    if ("shutdown".equals(reason)) conversations.destroy();
                    if (!"revision-while-waiting".equals(reason)) occupied.close();
                    var response = pending.result().get(5, TimeUnit.SECONDS);
                    audited(mvc, response, "CANCELLED");
                    if ("revoke".equals(reason) && response.getStatus() != 403)
                        throw new AssertionError("READ revoked while queued must retain the permission refusal");
                } finally {
                    canRead.set(true);
                }
            }
            if (!requests.isEmpty()) throw new AssertionError("Cancelled and invalidated attempts must not run later");
        } finally {
            capacity(config, original.getInteractiveConcurrency(), original.getInteractiveMaxWaitSeconds(),
                    original.getMaxModelRequests(), original.getInteractiveTimeoutSeconds());
            mode.set("general");
            requests.clear();
        }
        System.out.println("PASS SQL generation queue, promotion, interruption, disablement, timeout, shutdown and resource invalidation");
    }

    private static void verifyDelayedAudit(MockMvc mvc, AiConfigurationManage config, AiAdmission admission,
                                           List<JsonNode> requests) throws Exception {
        var editor = openEditor(mvc, "later-editor");
        try (var occupied = admission.enter(config.setting())) {
            // All four calls have a ticket before the editor, but finish their audit inserts after it.
            var gate = new DatasetSqlDeliveryRegression.BeforeModel(new CountDownLatch(4), new CountDownLatch(1),
                    Thread.currentThread(), new AtomicBoolean());
            var pending = new ArrayList<Pending>();
            String later;
            try {
                ConversationRegression.delayedAudit = gate::hold;
                for (int i = 0; i < 4; i++) pending.add(submit(mvc, 1));
                if (!gate.entered().await(5, TimeUnit.SECONDS)) throw new AssertionError("Missing queued audit inserts");
                ConversationRegression.delayedAudit = null;
                later = start(mvc, editor, "later question");
            } finally {
                ConversationRegression.delayedAudit = null;
                gate.release().countDown();
            }
            occupied.close();
            for (var run : pending) audited(mvc, run.response(), "COMPLETED");
            awaitQueued(mvc, 0);
            if (!"COMPLETED".equals(terminal(mvc, later).path("status").asText())
                    || requests.size() != 5 || !requests.getLast().toString().contains("later question"))
                throw new AssertionError("The editor must follow all earlier generations in admission order");
        } finally {
            mvc.perform(delete("/ai/conversations/" + editor.path("sessionId").asText()));
        }
        System.out.println("PASS delayed SQL generation audits preserve foreground queue order with a later editor");
    }

    private static void verifyEditorPromotion(MockMvc mvc, AiConfigurationManage config, AiAdmission admission,
                                              List<JsonNode> requests) throws Exception {
        var editor = openEditor(mvc, "earlier-editor");
        try (var occupied = admission.enter(config.setting())) {
            var earlier = start(mvc, editor, "earlier question");
            awaitQueued(mvc, 1);
            var gate = new DatasetSqlDeliveryRegression.BeforeModel();
            Pending later;
            try {
                ConversationRegression.delayedAudit = gate::hold;
                later = submit(mvc, 1);
                if (!gate.entered().await(5, TimeUnit.SECONDS)) throw new AssertionError("Missing later audit insert");
                ConversationRegression.delayedAudit = null;
                // Keep the later insert blocked across a full session expiry scan.
                Thread.sleep(1200);
                occupied.close();
                awaitQueued(mvc, 0);
                if (!"COMPLETED".equals(terminal(mvc, earlier).path("status").asText())
                        || requests.size() != 1 || !requests.getFirst().toString().contains("earlier question"))
                    throw new AssertionError("A delayed SQL generation audit must not block an earlier editor");
            } finally {
                ConversationRegression.delayedAudit = null;
                gate.release().countDown();
            }
            audited(mvc, later.response(), "COMPLETED");
        } finally {
            mvc.perform(delete("/ai/conversations/" + editor.path("sessionId").asText()));
        }
        System.out.println("PASS earlier editor completes while a later SQL generation audit is blocked");
    }

    private static JsonNode openEditor(MockMvc mvc, String editorId) throws Exception {
        var reply = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("scene", "dataset-sql", "resourceId", "11",
                        "editorId", editorId, "sql", "SELECT 9")))).andReturn().getResponse();
        if (reply.getStatus() != 200) throw new AssertionError("Cannot open the SQL editor");
        return JSON.readTree(reply.getContentAsByteArray());
    }

    private static void verifySharedCapacity(MockMvc mvc, AiConfigurationManage config, AtomicReference<String> mode,
                                             List<JsonNode> requests) throws Exception {
        capacity(config, CONCURRENT_GENERATIONS, 0, 10, 30);
        mode.set("generate-capacity");
        arrived = new CountDownLatch(CONCURRENT_GENERATIONS);
        release = new CountDownLatch(1);
        List<Pending> pending;
        try {
            pending = submitConcurrentGenerations(mvc);
            if (!arrived.await(5, TimeUnit.SECONDS)) throw new AssertionError("One user must be able to use all configured slots");
            rejectWhileEditorAuthorizes(mvc, config);
            if (requests.size() != pending.size()) throw new AssertionError("Refused or queued requests must not reach the model");
        } finally {
            release.countDown();
        }
        for (var run : pending) audited(mvc, run.response(), "COMPLETED");
        System.out.println("PASS nine same-user SQL generations share configured capacity and queue policy with the editor");
    }

    private static void rejectWhileEditorAuthorizes(MockMvc mvc, AiConfigurationManage config) throws Exception {
        var session = openEditor(mvc, "held-read");
        var gate = new DatasetSqlDeliveryRegression.BeforeModel();
        var editor = new FutureTask<>(() -> {
            V3UserUtil.setUid(1L);
            heldEditorRead.set(gate);
            try { return start(mvc, session, QUESTION); }
            finally { heldEditorRead.remove(); V3UserUtil.clear(); }
        });
        Thread.ofPlatform().daemon().start(editor);
        try {
            try {
                if (!gate.entered().await(5, TimeUnit.SECONDS)) throw new AssertionError("Editor did not check READ");
                var busy = submit(mvc, 1).result().get(5, TimeUnit.SECONDS);
                var rejected = audited(mvc, busy, "REJECTED");
                if (busy.getStatus() != 409 || !"i18n_ai_interactive_queue_full".equals(rejected.path("messageKey").asText()))
                    throw new AssertionError("Expected a foreground refusal with waiting disabled, got " + rejected);
                // Keep every slot occupied and enable queuing before the editor reaches admission.
                capacity(config, CONCURRENT_GENERATIONS, 30, 10, 30);
            } finally {
                gate.release().countDown();
            }
            var answer = terminal(mvc, editor.get(5, TimeUnit.SECONDS));
            if (!"QUEUED".equals(answer.path("status").asText()))
                throw new AssertionError("An editor question must still enter the foreground queue");
        } finally {
            mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
        }
    }

    private static void verifyIsolation(MockMvc mvc, AtomicReference<String> mode, AtomicBoolean canRead) throws Exception {
        mode.set("generate-held");
        var editors = new ArrayList<String>();
        try {
            for (int i = 0; i < 4; ++i) {
                editors.add("/ai/conversations/" + openEditor(mvc, "retained-" + i).path("sessionId").asText());
            }
            arrived = new CountDownLatch(2);
            release = new CountDownLatch(1);
            var first = submit(mvc, 1);
            var other = submit(mvc, 2);
            if (!arrived.await(5, TimeUnit.SECONDS)) throw new AssertionError("Generation waited for an editor slot or a global lock");
            release.countDown();
            for (var run : List.of(first, other)) {
                var result = audited(mvc, run.response(), "COMPLETED");
                String expected = run == first ? "SELECT 11 AS id" : "SELECT 12 AS id";
                if (!expected.equals(result.path("sql").asText())) throw new AssertionError("Concurrent requests exchanged results");
            }
            for (int i = 0; i < editors.size(); i++) {
                if (mvc.perform(get(editors.get(i) + "/status").param("editorId", "retained-" + i)).andReturn().getResponse().getStatus() != 200)
                    throw new AssertionError("An active generation evicted an editor");
            }
            for (boolean revoked : List.of(true, false)) {
                arrived = new CountDownLatch(1);
                release = new CountDownLatch(1);
                var run = submit(mvc, 1);
                if (!arrived.await(5, TimeUnit.SECONDS)) throw new AssertionError("Model did not receive the request");
                if (revoked) canRead.set(false);
                var response = run.response();
                if (response.getStatus() != (revoked ? 403 : 504)) throw new AssertionError("Expected READ refusal or execution timeout");
                release.countDown();
                canRead.set(true);
                audited(mvc, response, revoked ? "CANCELLED" : "FAILED");
            }
        } finally {
            if (release != null) release.countDown();
            canRead.set(true);
            for (var path : editors) mvc.perform(delete(path));
        }
    }

    private static void capacity(AiConfigurationManage config, int running, int waiting, int modelRequests, int timeout) {
        var s = config.setting();
        config.saveSettings(new SettingsChange(s.getRowVersion(), true, s.getDefaultModelId(), false, null, 30000,
                4096, null, null, null, null, null, null, BigDecimal.valueOf(modelRequests),
                null, timeout, null, waiting, null, null, running));
    }

    private record Pending(Thread worker, FutureTask<MockHttpServletResponse> result) {
        MockHttpServletResponse response() throws Exception { return result.get(15, TimeUnit.SECONDS); }
    }

    private static List<Pending> submitConcurrentGenerations(MockMvc mvc) {
        var pending = new ArrayList<Pending>();
        for (int i = 0; i < CONCURRENT_GENERATIONS; i++) pending.add(submit(mvc, 1));
        return pending;
    }

    private static Pending submit(MockMvc mvc, long actor) {
        var future = new FutureTask<>(() -> {
            V3UserUtil.setUid(actor);
            try { return mvc.perform(request(actor == 1 ? "11" : "12", QUESTION)).andReturn().getResponse(); }
            finally { V3UserUtil.clear(); }
        });
        return new Pending(Thread.ofPlatform().daemon().start(future), future);
    }

    private static void awaitQueued(MockMvc mvc, int count) throws Exception {
        for (int i = 0; i < 100; i++) {
            var page = mvc.perform(get("/ai/audit").param("status", "QUEUED")).andReturn().getResponse();
            if (JSON.readTree(page.getContentAsByteArray()).path("total").asInt() == count) return;
            Thread.sleep(40);
        }
        throw new AssertionError("Expected " + count + " queued attempts in the audit");
    }
}
