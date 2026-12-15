package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.repository.CoreAiOrgPolicyRepository;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.dataease.api.ai.config.AiConfigDtos.*;
import io.dataease.api.ai.runtime.AiFeature;
import io.dataease.permission.util.V3UserUtil;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.*;
import static io.dataease.ai.ToolConversationRegression.frame;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

/** Public dialogue HTTP + real controlled model HTTP; only the business scene is synthetic. */
public final class ConversationRegression {
    private static final ThreadLocal<AtomicInteger> settingSql = ThreadLocal.withInitial(AtomicInteger::new);
    private static final ThreadLocal<AtomicInteger> organizationSql = ThreadLocal.withInitial(AtomicInteger::new);
    private static final AtomicInteger scheduledSettingSql = new AtomicInteger();
    static int settingsReads() { return settingSql.get().get(); }
    static int organizationReads() { return organizationSql.get().get(); }
    static String inspectSettingSql(String sql) {
        String normalized = sql.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("select ") && normalized.contains(" from core_ai_setting ")) {
            settingSql.get().incrementAndGet();
            if ("de-ai-sessions".equals(Thread.currentThread().getName())) scheduledSettingSql.incrementAndGet();
        }
        if (normalized.startsWith("select ") && normalized.contains(" from core_ai_org_policy ")) organizationSql.get().incrementAndGet();
        return sql;
    }
    private static void deny(MockMvc mvc, String path, String version, String text) throws Exception {
        try {
            var response = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                    .content(new ObjectMapper().writeValueAsBytes(Map.of("contextVersion", version, "text", text))))
                    .andReturn().getResponse();
            if (response.getStatus() >= 400) return;
        } catch (jakarta.servlet.ServletException failure) {
            if (failure.getCause() instanceof AiErrors.Failure) return;
            throw failure;
        }
        throw new AssertionError("denied conversation returned a complete answer");
    }
    private static com.fasterxml.jackson.databind.JsonNode open(MockMvc mvc, ObjectMapper json, String editor) throws Exception {
        var result = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", editor, "sql", "select 1"))))
                .andReturn().getResponse();
        if (result.getStatus() != 200) throw new AssertionError("temporary context capacity is available");
        return json.readTree(result.getContentAsString());
    }
    private static void denyGet(MockMvc mvc, String path) throws Exception {
        try {
            if (mvc.perform(get(path)).andReturn().getResponse().getStatus() >= 400) return;
        } catch (jakarta.servlet.ServletException failure) {
            if (failure.getCause() instanceof AiErrors.Failure) return;
            throw failure;
        }
        throw new AssertionError("revoked event request returned protected buffered output");
    }
    private static String chunk(String text, String finish) {
        return "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"" + text + "\"},\"finish_reason\":"
                + (finish == null ? "null" : "\"" + finish + "\"") + "}]}\n\n";
    }
    private static String part(Object delta) throws Exception {
        return ToolConversationRegression.frame(delta, "").replace("\"finish_reason\":\"\"", "\"finish_reason\":null");
    }
    private static void responseSignals(MockMvc mvc, ObjectMapper json, AtomicReference<String> reply, AtomicBoolean unknownTool,
                                        AtomicInteger writes, List<com.fasterxml.jackson.databind.JsonNode> sent) throws Exception {
        var calls = List.of(Map.of("index", 0, "id", "pending", "type", "function",
                "function", Map.of("name", "controlled_write", "arguments", "{}")));
        var modern = Map.of("tool_calls", calls);
        var legacy = Map.of("function_call", Map.of("name", "controlled_write"));
        var refusal = Map.of("refusal", "private-refusal");
        record Failure(String code, String frames) {}
        var failures = List.of(
                new Failure("response_empty", frame(Map.of("reasoning", "private-thought"), "stop")),
                new Failure("response_empty", ": keepalive\n\n" + frame(Map.of(), "stop")),
                new Failure("response_empty", frame(Map.of("provider", "private-extension"), "stop")),
                new Failure("response_empty", frame(Map.of("content", " \t", "tool_calls", List.of()), "stop")),
                new Failure("response_finish_invalid", frame(Map.of("tool_calls", List.of()), "tool_calls")),
                new Failure("tool_call_invalid", frame(Map.of("tool_calls", Map.of()), "stop")),
                new Failure("response_content_invalid", frame(Map.of("reasoning", 42, "content", List.of()), "stop")),
                new Failure("tool_unavailable", frame(Map.of("tool_calls", List.of(Map.of("index", 0, "id", "missing", "type", "function",
                        "function", Map.of("name", "unavailable", "arguments", "{}")))), "tool_calls")),
                new Failure("model_refusal", frame(refusal, "stop")),
                new Failure("model_refusal", frame(Map.of("tool_calls", calls, "refusal", "private-refusal"), "tool_calls")),
                new Failure("model_refusal", part(modern) + frame(refusal, "tool_calls")),
                new Failure("content_filter", frame(Map.of(), "content_filter")),
                new Failure("content_filter", frame(modern, "content_filter")),
                new Failure("content_filter", part(modern) + frame(Map.of(), "content_filter")),
                new Failure("legacy_function_call", frame(legacy, "stop")),
                new Failure("legacy_function_call", frame(Map.of("function_call", Map.of("arguments", "{}")), "stop")),
                new Failure("legacy_function_call", frame(Map.of(), "function_call")),
                new Failure("mixed_tool_protocols", frame(Map.of("tool_calls", calls, "function_call", legacy.get("function_call")), "tool_calls")),
                new Failure("mixed_tool_protocols", part(modern) + frame(legacy, "function_call")),
                new Failure("mixed_tool_protocols", part(legacy) + frame(modern, "tool_calls")));
        for (boolean tools : List.of(false, true)) {
            unknownTool.set(tools);
            var session = open(mvc, json, "signals");
            try {
                reply.set(part(Map.of("function_call", Map.of())) + part(Map.of("function_call", List.of()))
                        + frame(Map.of("content", "I cannot answer.", "refusal", " \t\n",
                        "function_call", Map.of("name", " ", "arguments", "")), "stop"));
                var page = ToolConversationRegression.terminal(mvc, ToolConversationRegression.start(mvc, session, "Respond"));
                if (!"COMPLETED".equals(page.path("status").asText()) || !page.toString().contains("I cannot answer."))
                    throw new AssertionError("Blank refusal and empty legacy calls must not suppress an ordinary answer: " + page);
                sent.clear();
                var answer = frame(Map.of("content", "A regular answer"), "stop");
                var extended = ": keepalive\n\n" + part(Map.of()) + part(Map.of("provider", "private-extension"))
                        + frame(Map.of("content", "A regular answer", "metadata", Map.of("value", "private-extension"),
                        "tool_calls", List.of()), "stop")
                        + "data: {\"choices\":[],\"usage\":{\"completion_tokens\":2}}\n\n";
                var malformedReasoning = frame(Map.of("reasoning", Map.of("text", "private-extension"),
                        "reasoning_content", 42, "content", "A regular answer"), "stop");
                for (String response : List.of(answer, extended, malformedReasoning, answer)) {
                    reply.set(response);
                    page = ToolConversationRegression.terminal(mvc, ToolConversationRegression.start(mvc, session, "Explain"));
                    if (!"COMPLETED".equals(page.path("status").asText()) || !"A regular answer".equals(page.at("/result/text").asText())
                            || page.toString().contains("private-extension") || writes.get() != 0)
                        throw new AssertionError("Only the visible answer should be delivered (tools=" + tools + "): " + page);
                }
                if (sent.size() != 4 || sent.toString().contains("private-extension")
                        || Collections.frequency(sent.getLast().path("messages").findValuesAsText("content"), "A regular answer") != 3)
                    throw new AssertionError("Only visible answers belong in subsequent requests");
                for (var failure : failures) {
                    sent.clear();
                    boolean empty = "response_empty".equals(failure.code());
                    reply.set((empty ? "" : chunk("partial", null)) + failure.frames());
                    var run = ToolConversationRegression.start(mvc, session, "Observe signal");
                    page = ToolConversationRegression.terminal(mvc, run);
                    var events = page.path("events");
                    if (!"FAILED".equals(page.path("status").asText()) || !failure.code().equals(events.path(events.size() - 1).path("error").asText())
                            || (!empty && !events.findValuesAsText("text").contains("partial")) || page.toString().contains("private-")
                            || page.hasNonNull("result") || !page.path("suggestions").isEmpty()
                            || sent.size() != 1 || sent.getFirst().hasNonNull("tools") != tools || writes.get() != 0
                            || page.at("/recovery/technicalRetries").asInt(-1) != 0 || page.at("/recovery/corrections").asInt(-1) != 0)
                        throw new AssertionError(failure.code() + " (tools=" + tools + ") must stop before tool execution: " + page);
                }
            } finally {
                mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
            }
        }
        unknownTool.set(false); sent.clear();
        System.out.println("PASS text and tool streams ignore metadata, reject empty answers and incompatible calls, preserve prior text and execute no tools");
    }
    private static String start(MockMvc mvc, ObjectMapper json, String path, com.fasterxml.jackson.databind.JsonNode session, String text) throws Exception {
        var response = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(), "text", text))))
                .andReturn().getResponse();
        if (response.getStatus() != 200) throw new AssertionError("execution start HTTP");
        return path + "/" + json.readTree(response.getContentAsString()).path("executionId").asText();
    }
    private static com.fasterxml.jackson.databind.JsonNode await(MockMvc mvc, ObjectMapper json, String path, String status, String content) throws Exception {
        com.fasterxml.jackson.databind.JsonNode result = null;
        for (int attempt = 0; attempt < 700; attempt++) {
            result = json.readTree(mvc.perform(get(path).param("after", "0")).andReturn().getResponse().getContentAsString());
            if (status.equals(result.path("status").asText()) && result.toString().contains(content)) return result;
            Thread.sleep(20);
        }
        throw new AssertionError("expected stream " + status + " containing " + content + ", got " + result);
    }
    private static void queuePolicy(MockMvc mvc, ObjectMapper json, int waitSeconds, int executionSeconds) throws Exception {
        var current = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        current.put("expectedVersion", current.path("rowVersion").asLong()).put("interactiveMaxWaitSeconds", waitSeconds).put("interactiveTimeoutSeconds", executionSeconds);
        if (mvc.perform(post("/ai/settings").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(current))).andReturn().getResponse().getStatus() != 200)
            throw new AssertionError("Authorized queue policy save");
    }
    private static void recovery(MockMvc mvc, ObjectMapper json, int step, int attempt) throws Exception {
        var current = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        current.put("expectedVersion", current.path("rowVersion").asLong());
        current.set("recovery", json.valueToTree(Map.of("stepRetries", step, "attemptRetries", attempt, "initialDelayMillis", 1000)));
        if (mvc.perform(post("/ai/settings").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(current))).andReturn().getResponse().getStatus() != 200)
            throw new AssertionError("authorized recovery policy save");
    }
    private static com.fasterxml.jackson.databind.JsonNode continueContext(MockMvc mvc, ObjectMapper json,
            com.fasterxml.jackson.databind.JsonNode previous, String resource, String sql, String openKey) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("scene", "sql"); body.put("resourceId", resource); body.put("editorId", "continuous-context");
        body.put("sql", sql); body.put("openKey", openKey);
        if (previous != null) body.put("previousSessionId", previous.path("sessionId").asText());
        var response = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body))).andReturn().getResponse();
        if (response.getStatus() != 200) throw new AssertionError("continuing an authorized conversation opens successfully: " + response.getStatus());
        return json.readTree(response.getContentAsString());
    }
    private static void continuity(MockMvc mvc, ObjectMapper json, List<com.fasterxml.jackson.databind.JsonNode> sent) throws Exception {
        var initial = continueContext(mvc, json, null, "", "", "continuity-empty");
        await(mvc, json, start(mvc, json, "/ai/conversations/" + initial.path("sessionId").asText() + "/executions", initial, "查看所有表") + "/events", "COMPLETED", "多字节");
        var bound = continueContext(mvc, json, initial, "11", "", "continuity-bind");
        await(mvc, json, start(mvc, json, "/ai/conversations/" + bound.path("sessionId").asText() + "/executions", bound, "现在呢") + "/events", "COMPLETED", "多字节");
        var messages = sent.get(sent.size() - 1).path("messages");
        var latestQuestion = json.readTree(messages.get(3).path("content").asText());
        if (messages.size() != 4 || !messages.get(1).path("content").asText().equals("查看所有表")
                || !latestQuestion.path("userMessage").asText().equals("现在呢")
                || !latestQuestion.path("currentTarget").path("resourceId").asText().equals("11"))
            throw new AssertionError("first datasource binding must carry the original question into the actual model request");
        var edited = continueContext(mvc, json, bound, "11", "select 2", "continuity-edit");
        await(mvc, json, start(mvc, json, "/ai/conversations/" + edited.path("sessionId").asText() + "/executions", edited, "继续解释") + "/events", "COMPLETED", "多字节");
        messages = sent.get(sent.size() - 1).path("messages");
        if (messages.size() != 6 || !messages.get(0).path("content").asText().contains("select 2") || !messages.get(1).path("content").asText().equals("查看所有表"))
            throw new AssertionError("SQL draft refresh preserves history and uses the new system context");
        if (edited.path("expiresAt").asLong() != initial.path("expiresAt").asLong()) throw new AssertionError("context refresh cannot extend the conversation lifetime");
        var repeated = continueContext(mvc, json, bound, "11", "select 2", "continuity-edit");
        if (!repeated.path("sessionId").equals(edited.path("sessionId"))) throw new AssertionError("continuation is idempotent even after the original context retires");
        var switched = continueContext(mvc, json, edited, "12", "select 2", "continuity-cross-resource");
        await(mvc, json, start(mvc, json, "/ai/conversations/" + switched.path("sessionId").asText() + "/executions", switched, "切换后继续") + "/events", "COMPLETED", "多字节");
        messages = sent.get(sent.size() - 1).path("messages");
        if (messages.size() != 8 || !messages.get(1).path("content").asText().equals("查看所有表"))
            throw new AssertionError("datasource switching preserves the continuous dialogue");
        var unbound = continueContext(mvc, json, switched, "", "", "continuity-clear");
        await(mvc, json, start(mvc, json, "/ai/conversations/" + unbound.path("sessionId").asText() + "/executions", unbound, "只聊概念") + "/events", "COMPLETED", "多字节");
        messages = sent.get(sent.size() - 1).path("messages");
        if (messages.size() != 10 || !messages.get(1).path("content").asText().equals("查看所有表"))
            throw new AssertionError("clearing the datasource keeps dialogue history");
        var synchronous = mvc.perform(post(pathFor(unbound)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("contextVersion", unbound.path("contextVersion").asText(), "text", "同步继续解释"))))
                .andReturn().getResponse();
        messages = sent.get(sent.size() - 1).path("messages");
        if (synchronous.getStatus() != 200 || messages.size() != 12
                || !messages.get(0).path("content").asText().contains("本轮应用状态")
                || !messages.get(0).path("content").asText().contains("\"selection\":\"NONE\""))
            throw new AssertionError("synchronous continuation preserves history and current state in the leading system message");
        mvc.perform(delete("/ai/conversations/" + unbound.path("sessionId").asText()));
        System.out.println("PASS first datasource binding and SQL edits preserve server-owned conversation history with fresh scope and bounded lifetime");
    }
    private static String pathFor(com.fasterxml.jackson.databind.JsonNode session) {
        return "/ai/conversations/" + session.path("sessionId").asText() + "/turns";
    }
    private static void enable(AiConfigurationManage configuration, boolean enabled) {
        var settings = configuration.setting();
        configuration.saveSettings(new SettingsChange(settings.getRowVersion(), enabled, settings.getDefaultModelId(), settings.getAllowSamples(),
                60, settings.getMaxInputChars(), settings.getMaxOutputTokens(),
                5, 2,
                configuration.impact("SETTINGS", settings.getDefaultModelId() + ":" + enabled).token()));
    }
    private static void idleMaintenance(MockMvc mvc, ObjectMapper json, AiConfigurationManage configuration,
                                        AtomicInteger identityChecks, AtomicBoolean identityAllowed) throws Exception {
        var field = AiConfigurationManage.class.getDeclaredField("em"); field.setAccessible(true);
        var em = (jakarta.persistence.EntityManager) field.get(configuration);
        var statistics = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean statisticsEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        var retained = new ArrayList<String>();
        try {
            var session = continueContext(mvc, json, null, "11", "select 1", "idle-initial");
            retained.add(session.path("sessionId").asText());
            String events = null;
            for (int turn = 0; turn < 3; turn++) {
                events = start(mvc, json, "/ai/conversations/" + session.path("sessionId").asText() + "/executions", session, "Idle regression turn " + turn) + "/events";
                await(mvc, json, events, "COMPLETED", "多字节");
                if (turn < 2) {
                    session = continueContext(mvc, json, session, "11", "select " + (turn + 2), "idle-context-" + turn);
                    retained.add(session.path("sessionId").asText());
                }
            }
            var button = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "idle-button", "sql", "select 1", "text", "Idle one-shot"))))
                    .andReturn().getResponse().getContentAsString());
            retained.add(button.path("sessionId").asText());
            await(mvc, json, "/ai/conversations/" + button.path("sessionId").asText() + "/executions/" + button.path("executionId").asText() + "/events", "COMPLETED", "多字节");
            retained.add(open(mvc, json, "idle-unstarted").path("sessionId").asText());
            long queries = statistics.getPrepareStatementCount();
            int checks = identityChecks.get();
            Thread.sleep(2200);
            long idleQueries = statistics.getPrepareStatementCount() - queries;
            int idleChecks = identityChecks.get() - checks;
            if (idleQueries != 0 || idleChecks != 0)
                throw new AssertionError("idle, completed and retired conversations must not poll storage/identity: SQL=" + idleQueries + ", identity=" + idleChecks);
            identityAllowed.set(false);
            await(mvc, json, events, "COMPLETED", "多字节");
            deny(mvc, "/ai/conversations/" + session.path("sessionId").asText() + "/executions", session.path("contextVersion").asText(), "Disabled user cannot submit another question");
            identityAllowed.set(true);
            System.out.println("PASS idle/unstarted, completed, retired and one-shot conversations: 0 SQL and 0 identity checks over 2.2s; accepted result remains readable but disabled user cannot start another question");
        } finally {
            identityAllowed.set(true);
            for (String id : retained) mvc.perform(delete("/ai/conversations/" + id));
            statistics.setStatisticsEnabled(statisticsEnabled);
        }
    }
    // The controlled provider interprets only the fixed questions in the browser scenario. Its
    // reply exposes whether the actual request contains the locale, scope rules and original turns.
    private static String languageReply(com.fasterxml.jackson.databind.JsonNode messages, ObjectMapper json) throws java.io.IOException {
        String system = messages.path(0).path("content").asText();
        String conversation = system.contains("本轮界面语言：zh-CN") ? "字段说明"
                : system.contains("本轮界面语言：zh-TW") ? "欄位說明"
                : system.contains("本轮界面语言：en-US") ? "Field description" : "missing UI language";
        String topic = null, once = null;
        String current = messages.get(messages.size() - 1).path("content").asText();
        var questions = new ArrayList<String>();
        if (current.startsWith("{")) {
            var envelope = json.readTree(current);
            for (var turn : envelope.path("earlierDialogue")) questions.add(turn.path("author").asText());
            current = envelope.path("userMessage").asText();
        }
        questions.add(current);
        for (String user : questions) {
            once = null;
            switch (user) {
                case "接下来都用英文。解释 paid_at" -> { conversation = "Field description"; topic = null; }
                case "用简体中文回答。怎样筛选日期？" -> topic = "字段说明";
                case "这次用繁体中文。请举例" -> once = "欄位說明";
                case "换个话题，解释客户数" -> topic = null;
                default -> { }
            }
        }
        return (once != null ? once : topic != null ? topic : conversation) + " · paid_at";
    }

    public static void run(AiConfigurationManage configuration, CoreAiOrgPolicyRepository policies,
                           AiSecrets keys, AiAdmission admission, AiAccess access) throws Exception {
        var json = new ObjectMapper();
        var sent = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
        var allowed = new AtomicBoolean(true);
        var identityAllowed = new AtomicBoolean(true);
        var identityChecks = new AtomicInteger();
        var requestIdentityChecks = new AtomicInteger();
        var scheduledIdentityChecks = new AtomicInteger();
        var requestThread = Thread.currentThread();
        var revokeIdentityOnRead = new AtomicBoolean();
        var changePolicyOnRead = new AtomicReference<Runnable>();
        var sceneLatencyMillis = new AtomicInteger();
        var revokeDuringCall = new AtomicBoolean();
        var streamFirst = new CountDownLatch(1);
        var streamFinish = new CountDownLatch(1);
        var streamRelease = new AtomicReference<CountDownLatch>(streamFinish);
        var truncated = new AtomicBoolean();
        var reasoning = new AtomicBoolean();
        var beforeFirst = new AtomicBoolean();
        var protocol = new AtomicReference<String>("1".equals(System.getenv("AI_EDITOR_LANGUAGE_BROWSER")) ? "editor-language" : "normal");
        var temporaryFailures = new AtomicInteger();
        var unknownTool = new AtomicBoolean();
        var signalReply = new AtomicReference<String>();
        var uncertainWrites = new AtomicInteger();
        var firstChunk = new AtomicReference<CountDownLatch>(new CountDownLatch(1));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var providerWorkers = Boolean.getBoolean("ai.test.conversationSocket") ? Executors.newVirtualThreadPerTaskExecutor() : Executors.newFixedThreadPool(4, task -> { Thread thread = new Thread(task, "synthetic-provider"); thread.setDaemon(true); return thread; });
        server.setExecutor(providerWorkers);
        server.createContext("/v1/chat/completions", exchange -> {
            var body = json.readTree(exchange.getRequestBody());
            synchronized (sent) { sent.add(body); }
            for (int index = 1; index < body.path("messages").size(); index++) {
                if (!"system".equals(body.path("messages").get(index).path("role").asText())) continue;
                byte[] rejected = "{\"error\":{\"code\":\"invalid_request\",\"message\":\"System message must be at the beginning.\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(400, rejected.length);
                exchange.getResponseBody().write(rejected); exchange.close(); return;
            }
            if (temporaryFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) {
                exchange.sendResponseHeaders(503, -1); exchange.close(); return;
            }
            if (body.path("stream").asBoolean() && "private-unattended".equals(protocol.get())) {
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, 0);
                try {
                    for (int frame = 0; frame < 400; frame++) {
                        exchange.getResponseBody().write(": heartbeat\n\ndata: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning\":\"private-unattended\"}}]}\n\n".getBytes(StandardCharsets.UTF_8));
                        exchange.getResponseBody().flush();
                        Thread.sleep(100);
                    }
                } catch (InterruptedException failure) { Thread.currentThread().interrupt(); }
                finally { exchange.close(); }
                return;
            }
            if (body.path("stream").asBoolean() && !"normal".equals(protocol.get())) {
                String kind = protocol.get();
                String content = switch (kind) {
                    case "step-status" -> {
                        var messages = body.path("messages");
                        var last = messages.get(messages.size() - 1);
                        if ("user".equals(last.path("role").asText()))
                            yield ToolConversationRegression.lookupStep("last.1", "*") + "data: [DONE]\n\n";
                        var selected = json.readTree(last.path("content").asText());
                        yield chunk("步骤状态 " + selected.path("status").asText(), "stop") + "data: [DONE]\n\n";
                    }
                    case "editor-language" -> chunk(languageReply(body.path("messages"), json), "stop") + "data: [DONE]\n\n";
                    case "fast-private-burst" -> "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning\":\"private-burst\"}}]}\n\n".repeat(120)
                            + chunk("字", null).repeat(80) + chunk("完成", "stop") + "data: [DONE]\n\n";
                    case "reasoning-alias" -> "data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"\"}}]}\n\n"
                            + "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning\":\"private-alias-thought\"}}]}\n\n"
                            + chunk("可见结果", "stop") + "data: [DONE]\n\n";
                    case "unknown-write" -> "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"uncertain\",\"type\":\"function\",\"function\":{\"name\":\"controlled_write\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}\n\ndata: [DONE]\n\n";
                    case "balance-rate" -> "{\"error\":{\"code\":\"insufficient_quota\"}}";
                    case "json" -> "{\"choices\":[]}";
                    case "eof" -> chunk("partial", null) + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":0}}\n\n";
                    case "done-only" -> "data: [DONE]\n\n";
                    case "length" -> chunk("partial", "length") + "data: [DONE]\n\n";
                    case "signals" -> signalReply.get() + "data: [DONE]\n\n";
                    case "signal-eof", "signal-idle", "signal-mixed" -> signalReply.get();
                    case "filter" -> chunk("partial", "content_filter") + "data: [DONE]\n\n";
                    case "unknown-finish" -> chunk("partial", "unknown") + "data: [DONE]\n\n";
                    case "trailing" -> chunk("partial", "stop").replace("}]}\n", "}]} {}\n") + "data: [DONE]\n\n";
                    case "malformed" -> "data: {invalid-secret-body}\n\n";
                    case "oversized" -> "data: " + "x".repeat(65537) + "\n\n";
                    case "tool" -> "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"function\":{\"name\":\"unknown\"}}]}}]}\n\n";
                    case "usage-limit" -> chunk("partial", "stop") + "data: {\"choices\":[],\"usage\":{\"completion_tokens\":5000}}\n\ndata: [DONE]\n\n";
                    case "output-limit" -> chunk("x".repeat(1000), null).repeat(70) + chunk("", "stop") + "data: [DONE]\n\n";
                    case "framed" -> ": comment\r\ndata: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\"}}]}\r\n\r\n"
                            + "data: {\"choices\":[{\"index\":0,\n"
                            + "data: \"delta\":{\"content\":\"多字节\"},\"finish_reason\":\"stop\"}]}\n\n"
                            + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":7,\"completion_tokens\":3}}\n\ndata: [DONE]\n\n";
                    default -> "provider-secret-key";
                };
                exchange.getResponseHeaders().set("Content-Type", "json".equals(kind) ? "application/json" : "text/event-stream");
                exchange.sendResponseHeaders("auth".equals(kind) ? 401 : Set.of("rate", "balance-rate").contains(kind) ? 429 : 200, 0);
                try {
                    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
                    if ("framed".equals(kind)) for (byte value : bytes) { exchange.getResponseBody().write(value); exchange.getResponseBody().flush(); }
                    else exchange.getResponseBody().write(bytes);
                    if ("signal-mixed".equals(kind)) {
                        exchange.getResponseBody().flush();
                        Thread.sleep(300);
                        exchange.getResponseBody().write(frame(Map.of("function_call", Map.of("name", "controlled_write")),
                                "function_call").getBytes(StandardCharsets.UTF_8));
                    }
                    if ("signal-idle".equals(kind)) {
                        for (int i = 0; i < 6; i++) {
                            exchange.getResponseBody().write(": keepalive\n\n".getBytes(StandardCharsets.UTF_8));
                            exchange.getResponseBody().flush();
                            Thread.sleep(1000);
                        }
                    }
                } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                finally { exchange.close(); }
                return;
            }
            if (body.path("stream").asBoolean()) {
                var release = streamRelease.get();
                exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, 0);
                try {
                    if (beforeFirst.get()) { firstChunk.get().countDown(); release.await(20, TimeUnit.SECONDS); }
                    exchange.getResponseBody().write(("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"星河\"" + (reasoning.get() ? ",\"reasoning_content\":\"private-thought\"" : "") + "},\"finish_reason\":null}]}\n\n").getBytes(StandardCharsets.UTF_8));
                    exchange.getResponseBody().flush(); streamFirst.countDown(); firstChunk.get().countDown();
                    if (body.toString().contains("断线停止")) {
                        Thread.sleep(1800);
                        exchange.getResponseBody().write(chunk("途中", null).getBytes(StandardCharsets.UTF_8));
                        exchange.getResponseBody().flush();
                    }
                    if (body.toString().contains("Only heartbeat and usage after content")) {
                        // If these frames reset the five-second idle clock, the final answer will incorrectly succeed.
                        for (int i = 0; i < 6 && !release.await(1, TimeUnit.SECONDS); i++) {
                            exchange.getResponseBody().write((": heartbeat\n\ndata: {\"choices\":[],\"usage\":{\"prompt_tokens\":7}}\n\n"
                                    + "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning\":42,\"metadata\":true}}]}\n\n")
                                    .getBytes(StandardCharsets.UTF_8));
                            exchange.getResponseBody().flush();
                        }
                    } else release.await(body.toString().contains("hold beyond grace") ? 45 : Boolean.getBoolean("ai.test.conversationSocket") ? 10 : 20, TimeUnit.SECONDS);
                    exchange.getResponseBody().write("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"继续\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
                } catch (InterruptedException failure) { Thread.currentThread().interrupt(); }
                finally { exchange.close(); }
                return;
            }
            if (revokeDuringCall.get()) allowed.set(false);
            byte[] bytes = ("{\"id\":\"synthetic\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"Remembered context\"},\"finish_reason\":\"" + (truncated.get() ? "length" : "stop") + "\"}]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try { exchange.getResponseBody().write(bytes); } finally { exchange.close(); }
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy(), admission, json);
        Long previous = configuration.setting().getDefaultModelId();
        try {
            var draft = configuration.draft(); var candidate = new Candidate();
            candidate.setId(draft.id()); candidate.setDraftHandle(draft.draftHandle());
            candidate.setName("Dialogue synthetic"); candidate.setProvider("OPENAI_COMPATIBLE");
            candidate.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            candidate.setModelIdentifier("general-chat"); candidate.setApiKey("synthetic-key");
            candidate.setTestProof(configuration.testProof(configuration.candidate(candidate, true)));
            var saved = configuration.save(candidate, true); var s = configuration.setting();
            configuration.saveSettings(new SettingsChange(s.getRowVersion(), true, saved.id(), false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", saved.id() + ":true").token()));
            AiConversationScene scene = new AiConversationScene() {
                public String code() { return "sql"; }
                public List<AiToolProtocol.Definition> tools() { return unknownTool.get() ? List.of(new AiToolProtocol.Definition("controlled_write", "Synthetic uncertain side effect, never business SQL", Map.of())) : List.of(); }
                public String execute(Context context, String name, Map<String, String> arguments) { uncertainWrites.incrementAndGet(); throw AiErrors.error("connection_failed"); }
                public List<Resource> resources() { return List.of(new Resource("11", "Synthetic database")); }
                public Context resolve(String id, String sql) { return new Context(id, "Synthetic database", "v1", "SQL input: " + sql); }
                public void authorize(Context c) {
                    java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(sceneLatencyMillis.get()));
                    if (!allowed.get() || !Objects.equals(V3UserUtil.getUid(), 1L) || !Set.of("", "11", "12").contains(c.resourceId())) throw AiErrors.error("forbidden");
                    if (Thread.currentThread() == requestThread && revokeIdentityOnRead.getAndSet(false)) identityAllowed.set(false);
                    if (Thread.currentThread() == requestThread) {
                        Runnable change = changePolicyOnRead.getAndSet(null);
                        if (change != null) change.run();
                    }
                }
            };
            var authorization = (io.dataease.api.permissions.auth.api.InteractiveAuthApi) java.lang.reflect.Proxy.newProxyInstance(
                    ConversationRegression.class.getClassLoader(), new Class<?>[]{io.dataease.api.permissions.auth.api.InteractiveAuthApi.class}, (proxy, method, arguments) -> {
                        if (!Set.of("checkAiAllowed", "checkAiCommunityAllowed").contains(method.getName())) throw new UnsupportedOperationException(method.getName());
                        identityChecks.incrementAndGet();
                        if (Thread.currentThread() == requestThread) requestIdentityChecks.incrementAndGet();
                        if ("de-ai-sessions".equals(Thread.currentThread().getName())) scheduledIdentityChecks.incrementAndGet();
                        access.verify(access.capture(), false);
                        return identityAllowed.get() && Objects.equals(arguments[0], 1L);
                    });
            var authorizationBeans = new StaticListableBeanFactory(Map.of("authorization", authorization));
            // Exercise real AiAccess verification; only the external authorization SPI is synthetic.
            var dialogueAccess = new SyntheticAccess(authorizationBeans.getBeanProvider(io.dataease.api.permissions.auth.api.InteractiveAuthApi.class), null) {
                public AiDeploymentMode.State mode() {
                    return System.getProperty("ai.test.peerFile") == null ? access.mode()
                            : new AiDeploymentMode.State(AiDeploymentMode.Mode.COMMUNITY, "controlled-community");
                }
                public Identity capture() {
                    Long proxy = V3UserUtil.getProxy().isProxy() ? V3UserUtil.getProxy().getProxyOid() : null;
                    Long actor = V3UserUtil.getUid();
                    Long workspace = io.dataease.ai.security.identity.AiOwnerContext.organization(actor,
                            proxy == null ? ConversationSocketRegression.workspace() : proxy);
                    return new Identity(actor, workspace, proxy, mode());
                }
            };
            var beans = new StaticListableBeanFactory(); beans.addBean("scene", scene);
            if (Boolean.getBoolean("ai.test.conversationSocket")) {
                for (String editor : List.of("dataset-sql", "dataset-calc-field"))
                    beans.addBean(editor, new AiConversationScene() {
                        public String code() { return editor; }
                        public boolean editorConversation() { return true; }
                        public List<AiToolProtocol.Definition> tools() { return scene.tools(); }
                        public String execute(Context context, String tool, Map<String, String> args) { return scene.execute(context, tool, args); }
                        public List<Resource> resources() { return scene.resources(); }
                        public Context resolve(String id, String sql) { return scene.resolve(id, sql); }
                        public void authorize(Context context) { scene.authorize(context); }
                    });
            }
            var editorMillis = new AtomicLong();
            java.util.function.Supplier<AiConversationManage> create = () -> new AiConversationManage(beans.getBeanProvider(AiConversationScene.class),
                    beans.getBeanProvider(AiRuntimeManage.class), dialogueAccess, 1, editorMillis::get);
            var manage = create.get();
            beans.addBean("conversation", manage);
            var runtime = new AiRuntimeManage(beans.getBeanProvider(AiFeature.class), configuration, policies, keys, transport, json, dialogueAccess);
            beans.addBean("runtime", runtime);
            if (Boolean.getBoolean("ai.test.conversationSocket")) {
                // The disconnect regression keeps three simultaneous requests alive and queues a fourth.
                configuration.saveSettings(new SettingsChange(configuration.setting().getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                        configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, null, null, null, null, null, 3));
                ConversationSocketRegression.run(manage, create, editorMillis, allowed, sent, streamRelease, enabled -> enable(configuration, enabled), mode -> {
                    unknownTool.set("unknown-write".equals(mode)); protocol.set(mode);
                }, seconds -> configuration.saveSettings(new SettingsChange(configuration.setting().getRowVersion(), true, saved.id(),
                        false, null, 30000, 4096, null, null, configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, seconds, null, null, null, null, null)));
                return;
            }
            var mvc = MockMvcBuilders.standaloneSetup(new AiConversationServer(manage)).build();
            protocol.set("signals");
            responseSignals(mvc, json, signalReply, unknownTool, uncertainWrites, sent);
            protocol.set("normal");
            var configMvc = MockMvcBuilders.standaloneSetup(new io.dataease.ai.server.AiConfigurationServer(configuration, null)).build();
            // The same three public sessions cover admission order, duplicate receipts and stopped waiters.
            var fifoSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(fifoSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 1));
            var qa = open(mvc, json, "fifo-a"); var qb = open(mvc, json, "fifo-b"); var qc = open(mvc, json, "fifo-c");
            String qaPath = "/ai/conversations/" + qa.path("sessionId").asText() + "/executions";
            String qbPath = "/ai/conversations/" + qb.path("sessionId").asText() + "/executions";
            String qcPath = "/ai/conversations/" + qc.path("sessionId").asText() + "/executions";
            streamRelease.set(new CountDownLatch(1));
            String aRun = start(mvc, json, qaPath, qa, "Holding A");
            await(mvc, json, aRun + "/events", "RUNNING", "星河");
            var body = json.writeValueAsBytes(Map.of("contextVersion", qb.path("contextVersion").asText(), "text", "Waiting B", "submissionKey", "fifo-b"));
            var receipt = json.readTree(mvc.perform(post(qbPath).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getContentAsString());
            if (!"QUEUED".equals(receipt.path("status").asText()) || receipt.path("acceptedAt").asLong() <= 0
                    || receipt.path("queueDeadline").asLong() - receipt.path("acceptedAt").asLong() != 30000)
                throw new AssertionError("Busy submission must return a timed QUEUED receipt: " + receipt);
            var duplicate = json.readTree(mvc.perform(post(qbPath).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getContentAsString());
            if (!receipt.equals(duplicate)) throw new AssertionError("Duplicate submission changed the waiting receipt");
            String bRun = qbPath + "/" + receipt.path("executionId").asText();
            String cRun = start(mvc, json, qcPath, qc, "Waiting C");
            await(mvc, json, cRun + "/events", "QUEUED", "Waiting C");
            queuePolicy(configMvc, json, 0, 10);
            enable(configuration, false);
            mvc.perform(post(aRun + "/stop"));
            var acquired = await(mvc, json, bRun + "/events", "RUNNING", "星河");
            if (acquired.path("deadline").asLong() - acquired.path("startedAt").asLong() != 60000)
                throw new AssertionError("Promoted B lost execution time");
            await(mvc, json, cRun + "/events", "QUEUED", "Waiting C");
            mvc.perform(post(cRun + "/stop"));
            streamRelease.get().countDown();
            await(mvc, json, bRun + "/events", "COMPLETED", "继续");
            var stopped = await(mvc, json, cRun + "/events", "CANCELLED", "cancelled");
            if (stopped.path("events").get(stopped.path("events").size() - 1).path("modelRequests").asInt(-1) != 0)
                throw new AssertionError("Stopped waiter sent a request");
            enable(configuration, true);
            queuePolicy(configMvc, json, 30, 60);
            for (var entry : List.of(qa, qb, qc)) mvc.perform(delete("/ai/conversations/" + entry.path("sessionId").asText()));
            fifoSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(fifoSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 20));
            System.out.println("PASS foreground FIFO, duplicate receipt, execution deadline and zero-send queued stop");
            var recoverySettings = json.readTree(configMvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            if (recoverySettings.path("recovery").path("stepRetries").asInt(-1) != 2 || recoverySettings.path("recovery").path("attemptRetries").asInt(-1) != 3) throw new AssertionError("AI administrator exposes bounded recovery defaults");

            protocol.set("framed");
            try { idleMaintenance(mvc, json, configuration, identityChecks, identityAllowed); }
            catch (Exception | AssertionError failure) { manage.destroy(); throw failure; }
            protocol.set("normal"); sent.clear();

            byte[] openOnce = json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "idempotent-editor", "sql", "select 1", "openKey", "open-once"));
            var openedOnce = json.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(openOnce)).andReturn().getResponse().getContentAsString());
            var reopened = json.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(openOnce)).andReturn().getResponse().getContentAsString());
            if (!openedOnce.path("sessionId").equals(reopened.path("sessionId"))) throw new AssertionError("lost Open response must reuse the same session and quota");
            byte[] submittedOnce = json.writeValueAsBytes(Map.of("contextVersion", openedOnce.path("contextVersion").asText(), "text", "Frozen question", "submissionKey", "submission-once"));
            String executionsOnce = "/ai/conversations/" + openedOnce.path("sessionId").asText() + "/executions";
            var runOnce = json.readTree(mvc.perform(post(executionsOnce).contentType(MediaType.APPLICATION_JSON).content(submittedOnce)).andReturn().getResponse().getContentAsString());
            var replayOnce = json.readTree(mvc.perform(post(executionsOnce).contentType(MediaType.APPLICATION_JSON).content(submittedOnce)).andReturn().getResponse().getContentAsString());
            if (!runOnce.path("executionId").equals(replayOnce.path("executionId")) || runOnce.path("taskId").asText().isBlank()) throw new AssertionError("lost accepted response must reuse the same task/attempt/execution");
            mvc.perform(delete("/ai/conversations/" + openedOnce.path("sessionId").asText()));
            boolean closedOpeningDenied = false;
            try { mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(openOnce)); }
            catch (jakarta.servlet.ServletException expected) { closedOpeningDenied = expected.getCause() instanceof AiErrors.Failure known && "scope_changed".equals(known.safeCode()); }
            if (!closedOpeningDenied) throw new AssertionError("closed Open keys cannot recreate a context or consume new quota");

            protocol.set("framed");
            byte[] invokeOnce = json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "button-key", "sql", "select 1", "text", "One button task", "submissionKey", "button-once"));
            var invoked = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType(MediaType.APPLICATION_JSON).content(invokeOnce)).andReturn().getResponse().getContentAsString());
            var invokedAgain = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType(MediaType.APPLICATION_JSON).content(invokeOnce)).andReturn().getResponse().getContentAsString());
            if (!invoked.path("executionId").equals(invokedAgain.path("executionId"))) throw new AssertionError("unknown Invoke response replays the accepted task before opening a new session");
            mvc.perform(delete("/ai/conversations/" + invoked.path("sessionId").asText()));
            boolean closedInvokeDenied = false;
            try { mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType(MediaType.APPLICATION_JSON).content(invokeOnce)); }
            catch (jakarta.servlet.ServletException expected) { closedInvokeDenied = expected.getCause() instanceof AiErrors.Failure known && "scope_changed".equals(known.safeCode()); }
            if (!closedInvokeDenied) throw new AssertionError("closed button task keys cannot replay model work");
            var otherKeyScope = open(mvc, json, "other-key-context");
            boolean changedScopeDenied = false;
            try { mvc.perform(post("/ai/conversations/" + otherKeyScope.path("sessionId").asText() + "/executions").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("contextVersion", otherKeyScope.path("contextVersion").asText(), "text", "Frozen question", "submissionKey", "submission-once")))); }
            catch (jakarta.servlet.ServletException expected) { changedScopeDenied = expected.getCause() instanceof AiErrors.Failure known && "conflict".equals(known.safeCode()); }
            if (!changedScopeDenied) throw new AssertionError("a submission key cannot be rebound to another session/context");
            mvc.perform(delete("/ai/conversations/" + otherKeyScope.path("sessionId").asText()));
            protocol.set("eof");
            var retrySession = open(mvc, json, "retry-editor");
            String retryExecutions = "/ai/conversations/" + retrySession.path("sessionId").asText() + "/executions";
            String failedPath = start(mvc, json, retryExecutions, retrySession, "Original frozen task");
            var failedAttempt = await(mvc, json, failedPath + "/events", "FAILED", "partial");
            var failedMeter = failedAttempt.path("metering");
            if (!"PARTIAL".equals(failedMeter.path("usageStatus").asText()) || failedMeter.path("inputTokens").asLong(-1) != 0
                    || failedMeter.hasNonNull("outputTokens") || failedMeter.path("elapsedMillis").asLong(-1) < 0)
                throw new AssertionError("Failed attempt retains even a zero input-only report: " + failedMeter);
            var alternateDraft = configuration.draft(); var alternate = new Candidate();
            alternate.setId(alternateDraft.id()); alternate.setDraftHandle(alternateDraft.draftHandle()); alternate.setName("New attempt model");
            alternate.setProvider("OPENAI_COMPATIBLE"); alternate.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1"); alternate.setModelIdentifier("new-attempt-model"); alternate.setApiKey("synthetic-new-key");
            alternate.setTestProof(configuration.testProof(configuration.candidate(alternate, true))); var alternateModel = configuration.save(alternate, true);
            var beforeNewModel = configuration.setting();
            configuration.saveSettings(new SettingsChange(beforeNewModel.getRowVersion(), true, alternateModel.id(), false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", alternateModel.id() + ":true").token()));
            await(mvc, json, failedPath + "/events", "FAILED", "partial");
            protocol.set("framed");
            String laterPath = start(mvc, json, retryExecutions, retrySession, "Later successful turn");
            await(mvc, json, laterPath + "/events", "COMPLETED", "多字节");
            byte[] retryBody = json.writeValueAsBytes(Map.of("retryKey", "retry-once", "expectedAttemptId", failedAttempt.path("attemptId").asText()));
            identityAllowed.set(false);
            try { mvc.perform(post(failedPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(retryBody)); throw new AssertionError("disabled user cannot manually retry"); }
            catch (jakarta.servlet.ServletException failure) { if (!(failure.getCause() instanceof AiErrors.Failure known) || !known.safeCode().equals("forbidden")) throw failure; }
            identityAllowed.set(true);
            int beforeShutdownRetry = sent.size();
            enable(configuration, false);
            try {
                mvc.perform(post(failedPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(retryBody));
                throw new AssertionError("shutdown must reject a new manual retry");
            } catch (jakarta.servlet.ServletException failure) {
                if (!(failure.getCause() instanceof AiErrors.Failure known) || !known.safeCode().equals("disabled")) throw failure;
            }
            if (sent.size() != beforeShutdownRetry) throw new AssertionError("shutdown refusal reached the model");
            enable(configuration, true);
            int beforeRetry = requestIdentityChecks.get();
            var retried = json.readTree(mvc.perform(post(failedPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(retryBody)).andReturn().getResponse().getContentAsString());
            if (requestIdentityChecks.get() - beforeRetry != 1) throw new AssertionError("manual retry must freshly check usage once");
            String retriedPath = retryExecutions + "/" + retried.path("executionId").asText();
            var recovered = await(mvc, json, retriedPath + "/events", "COMPLETED", "多字节");
            if (!failedAttempt.path("taskId").equals(recovered.path("taskId")) || recovered.path("attemptNumber").asInt() != 2
                    || !failedAttempt.path("attemptId").equals(recovered.path("sourceAttemptId"))) throw new AssertionError("manual retry preserves task and links an independent attempt");
            var retryMeter = recovered.path("metering");
            if (!"COMPLETE".equals(retryMeter.path("usageStatus").asText()) || retryMeter.path("inputTokens").asLong() != 7
                    || retryMeter.path("outputTokens").asLong() != 3 || retryMeter.path("elapsedMillis").asLong(-1) < 0
                    || !failedMeter.equals(json.readTree(mvc.perform(get(failedPath + "/events").param("after", "0"))
                            .andReturn().getResponse().getContentAsString()).path("metering")))
                throw new AssertionError("Manual retry receives its own metering and leaves the source attempt frozen: " + retryMeter);
            var frozen = sent.get(sent.size() - 1).path("messages");
            if (frozen.size() != 2 || !frozen.get(1).path("content").asText().equals("Original frozen task") || !sent.get(sent.size() - 1).path("model").asText().equals("new-attempt-model")) throw new AssertionError("retry must use first complete input snapshot, never later history");
            identityAllowed.set(false); int beforeReplay = requestIdentityChecks.get();
            var replayRetry = json.readTree(mvc.perform(post(failedPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(retryBody)).andReturn().getResponse().getContentAsString());
            if (!replayRetry.path("executionId").equals(retried.path("executionId"))) throw new AssertionError("retry response loss must not create another attempt");
            if (requestIdentityChecks.get() != beforeReplay) throw new AssertionError("accepted retry replay must not requery user enablement");
            identityAllowed.set(true);
            String followingPath = start(mvc, json, retryExecutions, retrySession, "After old retry");
            await(mvc, json, followingPath + "/events", "COMPLETED", "多字节");
            var following = sent.get(sent.size() - 1).path("messages");
            if (following.size() != 4 || !following.get(1).path("content").asText().equals("Later successful turn")) throw new AssertionError("old retry must not overwrite later successful history");
            var afterNewModel = configuration.setting();
            configuration.saveSettings(new SettingsChange(afterNewModel.getRowVersion(), true, saved.id(), false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", saved.id() + ":true").token()));
            mvc.perform(delete("/ai/conversations/" + retrySession.path("sessionId").asText()));
            protocol.set("framed"); temporaryFailures.set(1); sent.clear();
            var transientSession = open(mvc, json, "transient-editor");
            long retryStarted = System.currentTimeMillis();
            String transientPath = start(mvc, json, "/ai/conversations/" + transientSession.path("sessionId").asText() + "/executions", transientSession, "Retry temporary service failure");
            for (int wait = 0; wait < 100 && sent.isEmpty(); wait++) Thread.sleep(10);
            if (sent.isEmpty()) throw new AssertionError("initial retryable HTTP request never reached provider");
            enable(configuration, false); identityAllowed.set(false);
            var retryUsage = await(mvc, json, transientPath + "/events", "COMPLETED", "多字节").path("metering");
            if (!"PARTIAL".equals(retryUsage.path("usageStatus").asText()) || retryUsage.path("inputTokens").asLong() != 7
                    || retryUsage.path("outputTokens").asLong() != 3 || retryUsage.path("elapsedMillis").asLong() < 1000)
                throw new AssertionError("The 503 request has missing usage and the retry wait belongs to this answer: " + retryUsage);
            enable(configuration, true); identityAllowed.set(true);
            if (sent.size() != 2 || !sent.get(0).equals(sent.get(1)) || System.currentTimeMillis() - retryStarted < 1000) throw new AssertionError("temporary model failure retries original model/input after bounded wait");

            var idlePolicy = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(configMvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            idlePolicy.put("expectedVersion", idlePolicy.path("rowVersion").asLong()).put("modelIdleTimeoutSeconds", 5).put("maxModelRequests", 2);
            configMvc.perform(post("/ai/settings").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(idlePolicy)));
            for (String end : List.of("signal-mixed", "signal-eof", "signal-idle")) {
                protocol.set(end);
                for (String code : "signal-mixed".equals(end) ? List.of("mixed_tool_protocols") : List.of("legacy_function_call", "tool_unavailable")) {
                    unknownTool.set("legacy_function_call".equals(code));
                    signalReply.set(unknownTool.get() ? part(Map.of("function_call", Map.of("name", "controlled_write")))
                            : part(Map.of("tool_calls", List.of(Map.of("index", 0, "id", "one", "type", "function",
                                    "function", Map.of("name", "controlled_write", "arguments", "{}"))))));
                    sent.clear();
                    var session = open(mvc, json, end);
                    try {
                        var page = ToolConversationRegression.terminal(mvc, ToolConversationRegression.start(mvc, session, "Check protocol"));
                        var events = page.path("events");
                        if (!code.equals(events.path(events.size() - 1).path("error").asText())
                                || sent.size() != 1 || uncertainWrites.get() != 0 || page.at("/recovery/technicalRetries").asInt(-1) != 0)
                            throw new AssertionError("An incompatible call before " + end + " must remain " + code + ": " + page);
                    } finally {
                        mvc.perform(delete("/ai/conversations/" + session.path("sessionId").asText()));
                    }
                }
            }
            unknownTool.set(false);
            protocol.set("normal");
            for (boolean beforeContent : List.of(true, false)) {
                sent.clear(); beforeFirst.set(beforeContent);
                firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
                var session = open(mvc, json, beforeContent ? "idle-before" : "idle-after");
                var path = "/ai/conversations/" + session.path("sessionId").asText();
                try {
                    var run = start(mvc, json, path + "/executions", session,
                            beforeContent ? "Wait for effective model output" : "Only heartbeat and usage after content");
                    if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("Controlled request did not start");
                    if (beforeContent) {
                        for (int n = 0; n < 450 && sent.size() < 2; n++) Thread.sleep(20);
                        if (sent.size() != 2) throw new AssertionError("An idle request with no delivered content can retry");
                        streamRelease.get().countDown();
                    }
                    var page = await(mvc, json, run + "/events", beforeContent ? "COMPLETED" : "FAILED", beforeContent ? "继续" : "model_idle_timeout");
                    var last = page.path("events").get(page.path("events").size() - 1);
                    if (!beforeContent && page.at("/metering/inputTokens").asInt(-1) != 7)
                        throw new AssertionError("Usage, metadata and malformed reasoning must not renew the idle clock");
                    if (sent.size() != (beforeContent ? 2 : 1) || last.path("modelRequests").asInt(-1) != sent.size()
                            || page.at("/recovery/technicalRetries").asInt(-1) != (beforeContent ? 1 : 0) || !page.toString().contains("星河"))
                        throw new AssertionError("Observed upstream count, delivered text and actual retries must match final events: " + page);
                } finally {
                    streamRelease.get().countDown(); mvc.perform(delete(path));
                }
            }
            protocol.set("framed"); beforeFirst.set(false); streamRelease.set(streamFinish);
            idlePolicy = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(configMvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            idlePolicy.put("expectedVersion", idlePolicy.path("rowVersion").asLong()).put("modelIdleTimeoutSeconds", 180).put("maxModelRequests", 30);
            configMvc.perform(post("/ai/settings").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(idlePolicy)));
            System.out.println("PASS idle before first content retries with the last request, idle after delivery preserves text without replay");
            recovery(configMvc, json, 0, 0); sent.clear(); temporaryFailures.set(1);
            String disabledPath = start(mvc, json, "/ai/conversations/" + transientSession.path("sessionId").asText() + "/executions", transientSession, "Recovery disabled");
            await(mvc, json, disabledPath + "/events", "FAILED", "provider_unavailable");
            Thread.sleep(1150);
            if (sent.size() != 1) throw new AssertionError("zero policy disables technical model retries");
            recovery(configMvc, json, 2, 3); sent.clear(); temporaryFailures.set(10);
            String cancelWaitPath = start(mvc, json, "/ai/conversations/" + transientSession.path("sessionId").asText() + "/executions", transientSession, "Stop retry wait");
            for (int wait = 0; wait < 100 && sent.isEmpty(); wait++) Thread.sleep(10);
            mvc.perform(post(cancelWaitPath + "/stop")); Thread.sleep(1300);
            if (sent.size() != 1) throw new AssertionError("cancelled wait cannot send another model request");
            temporaryFailures.set(0);
            mvc.perform(delete("/ai/conversations/" + transientSession.path("sessionId").asText()));
            sent.clear(); protocol.set("unknown-write"); unknownTool.set(true);
            var unknownSession = open(mvc, json, "unknown-editor");
            String unknownPath = start(mvc, json, "/ai/conversations/" + unknownSession.path("sessionId").asText() + "/executions", unknownSession, "Controlled unknown result");
            var unknownResult = await(mvc, json, unknownPath + "/events", "FAILED", "outcome_unknown");
            if (unknownResult.path("retryEligible").asBoolean() || uncertainWrites.get() != 1) throw new AssertionError("unknown side effect must not be automatically or manually replayable");
            mvc.perform(delete("/ai/conversations/" + unknownSession.path("sessionId").asText()));
            unknownTool.set(false); protocol.set("balance-rate"); sent.clear();
            var balanceSession = open(mvc, json, "balance-editor");
            String balanceRun = start(mvc, json, "/ai/conversations/" + balanceSession.path("sessionId").asText() + "/executions", balanceSession, "Balance failures require human action");
            await(mvc, json, balanceRun + "/events", "FAILED", "provider_balance");
            if (sent.size() != 1) throw new AssertionError("429 insufficient balance must not be automatically retried as rate limiting");
            mvc.perform(delete("/ai/conversations/" + balanceSession.path("sessionId").asText()));
            // A finished one-shot result releases its slot, but a retry must atomically reacquire it.
            protocol.set("eof");
            var quotaButton = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "quota-button", "sql", "select 1", "text", "Safe failed one-shot"))))
                    .andReturn().getResponse().getContentAsString());
            String quotaButtonPath = "/ai/conversations/" + quotaButton.path("sessionId").asText() + "/executions/" + quotaButton.path("executionId").asText();
            var failedButton = await(mvc, json, quotaButtonPath + "/events", "FAILED", "partial");
            var occupied = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
            for (int slot = 0; slot < 4; slot++) occupied.add(open(mvc, json, "quota-active-" + slot));
            byte[] buttonRetry = json.writeValueAsBytes(Map.of("retryKey", "quota-retry", "expectedAttemptId", failedButton.path("attemptId").asText()));
            boolean quotaDenied = false;
            try { mvc.perform(post(quotaButtonPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(buttonRetry)); }
            catch (jakarta.servlet.ServletException expected) { quotaDenied = expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode()); }
            if (!quotaDenied) throw new AssertionError("finished one-shot retry cannot launch a fifth active conversation");
            mvc.perform(delete("/ai/conversations/" + occupied.remove(0).path("sessionId").asText()));
            protocol.set("normal"); streamRelease.set(new CountDownLatch(1));
            var admittedButton = json.readTree(mvc.perform(post(quotaButtonPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(buttonRetry)).andReturn().getResponse().getContentAsString());
            String admittedButtonPath = "/ai/conversations/" + admittedButton.path("sessionId").asText() + "/executions/" + admittedButton.path("executionId").asText();
            await(mvc, json, admittedButtonPath + "/events", "RUNNING", "星河");
            quotaDenied = false;
            try { open(mvc, json, "quota-overflow"); }
            catch (jakarta.servlet.ServletException expected) { quotaDenied = expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode()); }
            if (!quotaDenied) throw new AssertionError("running one-shot retry occupies a conversation slot");
            mvc.perform(post(admittedButtonPath + "/stop")); streamRelease.get().countDown();
            occupied.add(open(mvc, json, "quota-after-cancel"));
            for (var active : occupied) mvc.perform(delete("/ai/conversations/" + active.path("sessionId").asText()));
            mvc.perform(delete("/ai/conversations/" + quotaButton.path("sessionId").asText()));
            // A retired chat keeps its Task snapshot, while each running retry still occupies a slot.
            var retiredSource = open(mvc, json, "retired-quota");
            streamRelease.set(new CountDownLatch(1));
            String retiredRun = start(mvc, json, "/ai/conversations/" + retiredSource.path("sessionId").asText() + "/executions", retiredSource, "Frozen retired task");
            await(mvc, json, retiredRun + "/events", "RUNNING", "星河");
            var cancelledRetired = json.readTree(mvc.perform(post(retiredRun + "/stop")).andReturn().getResponse().getContentAsString());
            var stoppedMeter = cancelledRetired.path("metering");
            if (!"MISSING".equals(stoppedMeter.path("usageStatus").asText()) || stoppedMeter.hasNonNull("inputTokens")
                    || stoppedMeter.hasNonNull("outputTokens") || stoppedMeter.path("elapsedMillis").asLong(-1) < 0)
                throw new AssertionError("Stop freezes duration and preserves unreported usage: " + stoppedMeter);
            streamRelease.get().countDown();
            occupied.clear(); occupied.add(open(mvc, json, "retired-quota"));
            for (int slot = 1; slot < 4; slot++) occupied.add(open(mvc, json, "retired-active-" + slot));
            byte[] retiredRetry = json.writeValueAsBytes(Map.of("retryKey", "retired-retry", "expectedAttemptId", cancelledRetired.path("attemptId").asText()));
            quotaDenied = false;
            try { mvc.perform(post(retiredRun + "/retry").contentType(MediaType.APPLICATION_JSON).content(retiredRetry)); }
            catch (jakarta.servlet.ServletException expected) { quotaDenied = expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode()); }
            if (!quotaDenied) throw new AssertionError("retired task retry must reacquire the four-activity quota");
            mvc.perform(delete("/ai/conversations/" + occupied.remove(occupied.size() - 1).path("sessionId").asText()));
            streamRelease.set(new CountDownLatch(1));
            var admittedRetired = json.readTree(mvc.perform(post(retiredRun + "/retry").contentType(MediaType.APPLICATION_JSON).content(retiredRetry)).andReturn().getResponse().getContentAsString());
            String admittedRetiredPath = "/ai/conversations/" + admittedRetired.path("sessionId").asText() + "/executions/" + admittedRetired.path("executionId").asText();
            await(mvc, json, admittedRetiredPath + "/events", "RUNNING", "星河");
            quotaDenied = false;
            try { open(mvc, json, "retired-overflow"); }
            catch (jakarta.servlet.ServletException expected) { quotaDenied = expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode()); }
            if (!quotaDenied) throw new AssertionError("running retired task retry occupies the fourth activity slot");
            var stoppedRetired = json.readTree(mvc.perform(post(admittedRetiredPath + "/stop")).andReturn().getResponse().getContentAsString());
            streamRelease.get().countDown();
            // Open and a released Task retry compete for the final slot under the same atomic boundary.
            streamRelease.set(new CountDownLatch(1));
            var quotaRace = Executors.newFixedThreadPool(2);
            var readyQuotaRace = new CountDownLatch(2); var beginQuotaRace = new CountDownLatch(1);
            try {
                var requests = List.of(
                        post(admittedRetiredPath + "/retry").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("retryKey", "retired-race", "expectedAttemptId", stoppedRetired.path("attemptId").asText()))),
                        post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "competing-open", "sql", "select 1"))));
                var outcomes = new ArrayList<Future<com.fasterxml.jackson.databind.JsonNode>>();
                for (var request : requests) outcomes.add(quotaRace.submit(() -> {
                    V3UserUtil.setUid(1L); readyQuotaRace.countDown();
                    try {
                        if (!beginQuotaRace.await(5, TimeUnit.SECONDS)) throw new AssertionError("quota race starts together");
                        return json.readTree(mvc.perform(request).andReturn().getResponse().getContentAsString());
                    } catch (jakarta.servlet.ServletException expected) {
                        if (expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode())) return null;
                        throw expected;
                    } finally { V3UserUtil.clear(); }
                }));
                if (!readyQuotaRace.await(5, TimeUnit.SECONDS)) throw new AssertionError("quota contenders ready");
                beginQuotaRace.countDown();
                var retryOutcome = outcomes.get(0).get(10, TimeUnit.SECONDS);
                var openOutcome = outcomes.get(1).get(10, TimeUnit.SECONDS);
                if ((retryOutcome == null) == (openOutcome == null)) throw new AssertionError("exactly one concurrent Open/retry acquires the fourth activity slot");
                if (retryOutcome != null) mvc.perform(post("/ai/conversations/" + retryOutcome.path("sessionId").asText() + "/executions/" + retryOutcome.path("executionId").asText() + "/stop"));
                if (openOutcome != null) mvc.perform(delete("/ai/conversations/" + openOutcome.path("sessionId").asText()));
            } finally { beginQuotaRace.countDown(); streamRelease.get().countDown(); quotaRace.shutdownNow(); }
            occupied.add(open(mvc, json, "retired-after-cancel"));
            int beforeRetiredTurn = sent.size();
            deny(mvc, pathFor(retiredSource), retiredSource.path("contextVersion").asText(), "Legacy retired context must not call model");
            if (sent.size() != beforeRetiredTurn) throw new AssertionError("legacy retired context is rejected before any model HTTP request");
            for (var active : occupied) mvc.perform(delete("/ai/conversations/" + active.path("sessionId").asText()));
            mvc.perform(delete("/ai/conversations/" + retiredSource.path("sessionId").asText()));
            streamRelease.set(streamFinish);
            protocol.set("framed");
            String lastEditedSession = null;
            for (int edit = 0; edit < 6; edit++) {
                var edited = json.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", "continuously-edited", "sql", "select " + edit)))).andReturn().getResponse().getContentAsString());
                lastEditedSession = edited.path("sessionId").asText();
                String editedRun = start(mvc, json, "/ai/conversations/" + edited.path("sessionId").asText() + "/executions", edited, "Explain edited SQL");
                await(mvc, json, editedRun + "/events", "COMPLETED", "多字节");
            }
            mvc.perform(delete("/ai/conversations/" + lastEditedSession));
            sent.clear(); protocol.set("normal");
            protocol.set("framed"); continuity(mvc, json, sent); protocol.set("normal");
            sent.clear();
            System.out.println("PASS public foreground Open/submit idempotency, frozen manual retry, atomic activity quota and temporary model recovery");
            if (Boolean.getBoolean("ai.test.recoveryOnly")) { manage.destroy(); return; }
            var open = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"editor-a\",\"sql\":\"select 1\"}"))
                    .andReturn().getResponse();
            if (open.getStatus() != 200) throw new AssertionError("conversation opens through HTTP");
            var session = json.readTree(open.getContentAsString());
            String path = "/ai/conversations/" + session.path("sessionId").asText() + "/turns";
            String version = session.path("contextVersion").asText();
            for (String question : List.of("First question", "Follow up")) {
                var answer = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("contextVersion", version, "text", question))))
                        .andReturn().getResponse();
                if (answer.getStatus() != 200 || !answer.getContentAsString().contains("Remembered context")) throw new AssertionError("dialogue HTTP response");
            }
            if (sent.size() != 2 || sent.get(1).path("messages").size() != 4
                    || !sent.get(1).path("messages").get(2).path("content").asText().equals("Remembered context")
                    || !sent.get(1).path("tools").isMissingNode() && !sent.get(1).path("tools").isEmpty()) throw new AssertionError("follow-up carries trusted context and completed history without tools");
            // Final aggregate input includes the existing conversation; a failed turn is never remembered.
            int before = sent.size();
            deny(mvc, path, version, "x".repeat(29990));
            deny(mvc, path, "forged-version", "forged context");
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("contextVersion", version, "text", "Valid after rejected turn"))));
            if (sent.size() != before + 1 || sent.get(sent.size() - 1).path("messages").size() != 6)
                throw new AssertionError("failed turn entered completed history");
            before = sent.size();
            V3UserUtil.setUid(2L);
            deny(mvc, path, version, "another user");
            V3UserUtil.clear(); V3UserUtil.setUid(1L); V3UserUtil.setProxy(9001L);
            deny(mvc, path, version, "another workspace");
            V3UserUtil.clear(); V3UserUtil.setUid(1L);
            if (sent.size() != before) throw new AssertionError("denial or budget reached upstream");
            allowed.set(false); deny(mvc, path, version, "revoked"); allowed.set(true);
            deny(mvc, path, version, "revoked history cannot resume");
            if (sent.size() != before) throw new AssertionError("revoked history reused");
            var second = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"editor-b\",\"sql\":\"select 2\"}"))
                    .andReturn().getResponse();
            var other = json.readTree(second.getContentAsString());
            String otherPath = "/ai/conversations/" + other.path("sessionId").asText() + "/turns";
            String otherVersion = other.path("contextVersion").asText();
            mvc.perform(post(otherPath).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("contextVersion", otherVersion, "text", "Independent editor"))));
            if (sent.get(sent.size() - 1).path("messages").size() != 2) throw new AssertionError("editors share history");
            revokeDuringCall.set(true);
            deny(mvc, otherPath, otherVersion, "Revoke before delivery");
            allowed.set(true); revokeDuringCall.set(false);
            deny(mvc, otherPath, otherVersion, "late history cannot resume");
            // Closing a context removes its history and prevents later delivery/reuse.
            var third = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"editor-c\",\"sql\":\"select 3\"}"))
                    .andReturn().getResponse();
            var closed = json.readTree(third.getContentAsString());
            String closedId = closed.path("sessionId").asText();
            if (mvc.perform(delete("/ai/conversations/" + closedId)).andReturn().getResponse().getStatus() != 200)
                throw new AssertionError("context close HTTP");
            deny(mvc, "/ai/conversations/" + closedId + "/turns", closed.path("contextVersion").asText(), "closed history");
            var streamingOpen = mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"stream\",\"sql\":\"select 1\"}"))
                    .andReturn().getResponse();
            var streamingSession = json.readTree(streamingOpen.getContentAsString());
            String streamingPath = "/ai/conversations/" + streamingSession.path("sessionId").asText() + "/executions";
            var started = mvc.perform(post(streamingPath).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("contextVersion", streamingSession.path("contextVersion").asText(), "text", "Stream this"))))
                    .andReturn().getResponse();
            if (started.getStatus() != 200) throw new AssertionError("streaming execution starts through dialogue HTTP");
            var run = json.readTree(started.getContentAsString());
            String eventsPath = streamingPath + "/" + run.path("executionId").asText() + "/events";
            if (!streamFirst.await(5, TimeUnit.SECONDS)) throw new AssertionError("real upstream stream requested");
            com.fasterxml.jackson.databind.JsonNode events = null;
            for (int attempt = 0; attempt < 100; attempt++) {
                events = json.readTree(mvc.perform(get(eventsPath).param("after", "0")).andReturn().getResponse().getContentAsString());
                if (events.toString().contains("星河")) break;
                Thread.sleep(20);
            }
            if (events == null || !events.toString().contains("星河") || !"RUNNING".equals(events.path("status").asText()))
                throw new AssertionError("first actual upstream increment is delivered while upstream remains blocked");
            for (int read = 0; read < 3; read++) {
                int beforeRead = requestIdentityChecks.get();
                int beforeSettings = settingSql.get().get();
                var increment = json.readTree(mvc.perform(get(eventsPath).param("after", "0")).andReturn().getResponse().getContentAsString());
                int lookups = requestIdentityChecks.get() - beforeRead;
                int settingsReads = settingSql.get().get() - beforeSettings;
                System.out.println("DIAG running conversation event read identity lookups=" + lookups + ", setting SQL=" + settingsReads);
                if (!"RUNNING".equals(increment.path("status").asText()) || lookups != 0)
                    throw new AssertionError("accepted event reads must not query user enablement: " + lookups);
                if (settingsReads != 0) throw new AssertionError("event reads must not reload execution settings: " + settingsReads);
            }
            int beforeSweep = scheduledIdentityChecks.get();
            int beforeSweepSettings = scheduledSettingSql.get();
            Thread.sleep(2200);
            int sweepLookups = scheduledIdentityChecks.get() - beforeSweep;
            int sweepSettings = scheduledSettingSql.get() - beforeSweepSettings;
            if (sweepLookups != 0)
                throw new AssertionError("active sweeps must not query user enablement: " + sweepLookups);
            if (sweepSettings != 0)
                throw new AssertionError("active sweeps must not reload execution settings: " + sweepSettings);
            System.out.println("PASS running event reads use 0 identity lookups and 0 setting SQL each; active sweeps use " + sweepLookups + " identity lookups and " + sweepSettings + " setting SQL over 2.2s");
            // Execution IDs are not bearer credentials; another actor cannot read or stop this stream.
            V3UserUtil.clear(); V3UserUtil.setUid(2L);
            denyGet(mvc, eventsPath); deny(mvc, streamingPath + "/" + run.path("executionId").asText() + "/stop", version, "forged stop");
            V3UserUtil.clear(); V3UserUtil.setUid(1L);
            deny(mvc, streamingPath, streamingSession.path("contextVersion").asText(), "Concurrent turn on same context");
            boolean activeRefreshDenied = false;
            try { mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", streamingSession.path("editorId").asText(), "sql", "select 2", "previousSessionId", streamingSession.path("sessionId").asText())))); }
            catch (jakarta.servlet.ServletException expected) { activeRefreshDenied = expected.getCause() instanceof AiErrors.Failure known && "concurrency".equals(known.safeCode()); }
            if (!activeRefreshDenied) throw new AssertionError("context refresh cannot retire a running conversation");
            streamFinish.countDown();
            for (int attempt = 0; attempt < 100; attempt++) {
                events = json.readTree(mvc.perform(get(eventsPath).param("after", "0")).andReturn().getResponse().getContentAsString());
                if (!"RUNNING".equals(events.path("status").asText())) break;
                Thread.sleep(20);
            }
            if (!"COMPLETED".equals(events.path("status").asText()) || !events.toString().contains("继续"))
                throw new AssertionError("stream completes with both actual upstream increments");
            // Stop retains the context and completed history, excludes partial output, and frees interactive admission.
            var currentSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(currentSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 1));
            streamRelease.set(new CountDownLatch(1));
            String stopRun = start(mvc, json, streamingPath, streamingSession, "Cancelled partial turn");
            await(mvc, json, stopRun + "/events", "RUNNING", "星河");
            // Another editor cannot acquire the occupied interactive slot; stream must retain it through its full body.
            var competing = json.readTree(mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"competitor\",\"sql\":\"select 1\"}"))
                    .andReturn().getResponse().getContentAsString());
            String competingPath = "/ai/conversations/" + competing.path("sessionId").asText() + "/executions";
            queuePolicy(configMvc, json, 0, 60);
            try { start(mvc, json, competingPath, competing, "No queue"); throw new AssertionError("Disabled queue accepted a waiter"); }
            catch (jakarta.servlet.ServletException busy) {
                if (!(busy.getCause() instanceof AiErrors.Failure known) || !"interactive_queue_full".equals(known.safeCode())) throw busy;
            }
            queuePolicy(configMvc, json, 1, 60);
            String rejectedRun = start(mvc, json, competingPath, competing, "Expire before release");
            var expiredWait = await(mvc, json, rejectedRun + "/events", "FAILED", "interactive_queue_timeout");
            if (expiredWait.hasNonNull("startedAt") || expiredWait.at("/events/1/modelRequests").asInt(-1) != 0)
                throw new AssertionError("Expired waiter started or counted a send");
            // Hold the session monitor so the stop endpoint observes expiry before either scheduled sweep.
            var sessions = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(manage, "sessions");
            synchronized (sessions.get(competing.path("sessionId").asText())) {
                String late = start(mvc, json, competingPath, competing, "Stop after the queue deadline");
                var queued = await(mvc, json, late + "/events", "QUEUED", "Stop after the queue deadline");
                Thread.sleep(Math.max(0, queued.path("queueDeadline").asLong() - System.currentTimeMillis() + 1));
                var stoppedLate = json.readTree(mvc.perform(post(late + "/stop")).andReturn().getResponse().getContentAsString());
                if (!"FAILED".equals(stoppedLate.path("status").asText()) || !"interactive_queue_timeout".equals(stoppedLate.at("/events/0/error").asText())
                        || stoppedLate.at("/events/0/modelRequests").asInt(-1) != 0)
                    throw new AssertionError("Late stop must preserve the unsent queue timeout: " + stoppedLate);
            }
            queuePolicy(configMvc, json, 30, 60);
            var cancelled = json.readTree(mvc.perform(post(stopRun + "/stop")).andReturn().getResponse().getContentAsString());
            if (!"CANCELLED".equals(cancelled.path("status").asText())) throw new AssertionError("stop publishes CANCELLED");
            streamRelease.get().countDown();
            String resumed = start(mvc, json, streamingPath, streamingSession, "Continue after stop");
            await(mvc, json, resumed + "/events", "COMPLETED", "继续");
            var followup = sent.get(sent.size() - 1).path("messages").toString();
            if (followup.contains("Cancelled partial turn") || !followup.contains("Stream this") || !followup.contains("星河继续"))
                throw new AssertionError("cancelled partial turn polluted completed model history");
            var stoppedAgain = json.readTree(mvc.perform(post(stopRun + "/stop")).andReturn().getResponse().getContentAsString());
            if (!"CANCELLED".equals(stoppedAgain.path("status").asText()) || stoppedAgain.path("events").size() != 1)
                throw new AssertionError("terminal cancellation is idempotent and does not publish late completion");
            mvc.perform(delete("/ai/conversations/" + competing.path("sessionId").asText()));
            // The native SDK normalizes finish reasons; a truncated synchronous reply must not be completed/history.
            truncated.set(true);
            try {
                mvc.perform(post(pathFor(streamingSession)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("contextVersion", streamingSession.path("contextVersion").asText(), "text", "Truncated synchronous reply"))));
                throw new AssertionError("truncated synchronous response accepted");
            } catch (jakarta.servlet.ServletException failure) {
                if (!(failure.getCause() instanceof AiErrors.Failure known) || !"response_truncated".equals(known.safeCode()))
                    throw new AssertionError("synchronous truncation must have its own safe error", failure);
            }
            truncated.set(false);
            var timeoutSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(timeoutSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, 5, 10, null, null, null, null, 1));
            protocol.set("private-unattended");
            String timeoutRun = start(mvc, json, streamingPath, streamingSession, "Finite whole-turn timeout");
            var timedOut = await(mvc, json, timeoutRun + "/events", "FAILED", "execution_timeout");
            var terminalEvent = timedOut.path("events").get(timedOut.path("events").size() - 1);
            if (terminalEvent.path("modelRequests").asInt(-1) != 1 || timedOut.toString().contains("private-unattended"))
                throw new AssertionError("Private reasoning must renew only the idle clock, without replay or disclosure");
            var normalSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(normalSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, 180, 60, null, null, null, null, 1));
            // Fast supplier packetization must make progress within the configured deadline even with a slow external READ boundary.
            var burstSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(burstSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 10, null, null, null, null, 1));
            sceneLatencyMillis.set(40); protocol.set("fast-private-burst");
            String burstRun = start(mvc, json, streamingPath, streamingSession, "Read a fast private/token burst within the fixed deadline");
            var burstEvents = await(mvc, json, burstRun + "/events", "COMPLETED", "完成");
            String burstText = java.util.stream.StreamSupport.stream(burstEvents.path("events").spliterator(), false)
                    .filter(event -> "TEXT".equals(event.path("type").asText())).map(event -> event.path("text").asText()).collect(java.util.stream.Collectors.joining());
            if (!burstText.equals("字".repeat(80) + "完成") || burstEvents.toString().contains("private-burst"))
                throw new AssertionError("fast supplier burst lost visible progress or disclosed private content");
            sceneLatencyMillis.set(0); protocol.set("normal");
            var restoredSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(restoredSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 1));
            reasoning.set(true);
            String privateReasoning = start(mvc, json, streamingPath, streamingSession, "Only visible content");
            var visible = await(mvc, json, privateReasoning + "/events", "COMPLETED", "星河");
            if (visible.toString().contains("private-thought")) throw new AssertionError("provider private reasoning was exposed");
            reasoning.set(false);
            protocol.set("reasoning-alias");
            String aliasRun = start(mvc, json, streamingPath, streamingSession, "Private reasoning alias stays private");
            var aliasEvents = await(mvc, json, aliasRun + "/events", "COMPLETED", "可见结果");
            if (aliasEvents.toString().contains("private-alias-thought") || aliasEvents.toString().contains("reasoning"))
                throw new AssertionError("private reasoning alias reached browser event delivery");
            protocol.set("normal");
            String aliasFollowup = start(mvc, json, streamingPath, streamingSession, "Visible follow-up after alias");
            await(mvc, json, aliasFollowup + "/events", "COMPLETED", "继续");
            var aliasHistory = sent.get(sent.size() - 1).path("messages").toString();
            if (aliasHistory.contains("private-alias-thought") || !aliasHistory.contains("可见结果"))
                throw new AssertionError("private reasoning alias entered completed model history");
            for (String invalid : List.of("json", "eof", "done-only", "length", "filter", "unknown-finish", "malformed", "oversized", "tool", "usage-limit", "output-limit", "auth", "rate", "trailing")) {
                protocol.set(invalid);
                String failed = start(mvc, json, streamingPath, streamingSession, "Invalid protocol " + invalid);
                var failure = await(mvc, json, failed + "/events", "FAILED", "FAILED");
                if ("length".equals(invalid) && !failure.toString().contains("response_truncated"))
                    throw new AssertionError("stream truncation must have its own safe error");
                if (failure.toString().contains("secret")) throw new AssertionError("provider secret leaked through safe events");
            }
            protocol.set("framed");
            String framed = start(mvc, json, streamingPath, streamingSession, "Framed UTF-8");
            await(mvc, json, framed + "/events", "COMPLETED", "多字节");
            protocol.set("normal");
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String revoked = start(mvc, json, streamingPath, streamingSession, "Identity revoked before delivery");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("revocation stream reached upstream");
            revokeIdentityOnRead.set(true);
            await(mvc, json, revoked + "/events", "RUNNING", "星河");
            streamRelease.get().countDown();
            await(mvc, json, revoked + "/events", "COMPLETED", "继续");
            deny(mvc, streamingPath, streamingSession.path("contextVersion").asText(), "Disabled user cannot submit next question");
            identityAllowed.set(true);
            int beforeNextQuestion = requestIdentityChecks.get();
            String nextQuestion = start(mvc, json, streamingPath, streamingSession, "Re-enabled user asks again");
            if (requestIdentityChecks.get() - beforeNextQuestion != 1) throw new AssertionError("each new question must freshly verify user enablement exactly once");
            await(mvc, json, nextQuestion + "/events", "COMPLETED", "继续");
            mvc.perform(delete("/ai/conversations/" + streamingSession.path("sessionId").asText()));
            // Resource revocation also suppresses buffered output and permanently retires that context.
            var resourceRevoked = open(mvc, json, "resource-revoked");
            String resourcePath = "/ai/conversations/" + resourceRevoked.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String resourceRun = start(mvc, json, resourcePath, resourceRevoked, "Resource READ revoked");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("resource revocation upstream started");
            allowed.set(false); denyGet(mvc, resourceRun + "/events"); allowed.set(true); streamRelease.get().countDown();
            deny(mvc, resourcePath, resourceRevoked.path("contextVersion").asText(), "Restored READ cannot revive history");
            // Current settings revisions are checked again before buffered delivery, not only before model send.
            var configChanged = open(mvc, json, "config-changed");
            String configPath = "/ai/conversations/" + configChanged.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String configRun = start(mvc, json, configPath, configChanged, "Configuration changes before delivery");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("configuration upstream started");
            var revised = configuration.setting();
            configuration.saveSettings(new SettingsChange(revised.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 1));
            streamRelease.get().countDown();
            await(mvc, json, configRun + "/events", "COMPLETED", "继续");
            mvc.perform(delete("/ai/conversations/" + configChanged.path("sessionId").asText()));
            for (boolean reopenDuringRead : List.of(false, true)) {
                var shutdownDuringRead = open(mvc, json, "shutdown-during-read-" + reopenDuringRead);
                String shutdownExecutions = "/ai/conversations/" + shutdownDuringRead.path("sessionId").asText() + "/executions";
                firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
                String blocked = start(mvc, json, shutdownExecutions, shutdownDuringRead, "Disable AI while checking buffered delivery");
                await(mvc, json, blocked + "/events", "RUNNING", "星河");
                changePolicyOnRead.set(() -> {
                    enable(configuration, false);
                    if (reopenDuringRead) enable(configuration, true);
                });
                await(mvc, json, blocked + "/events", "RUNNING", "星河");
                if (changePolicyOnRead.get() != null) throw new AssertionError("policy must change inside the result authorization boundary");
                streamRelease.get().countDown();
                await(mvc, json, blocked + "/events", "COMPLETED", "继续");
                if (!reopenDuringRead) {
                    deny(mvc, shutdownExecutions, shutdownDuringRead.path("contextVersion").asText(), "New question while AI disabled");
                    enable(configuration, true);
                }
                String next = start(mvc, json, shutdownExecutions, shutdownDuringRead, "New question after re-enable");
                await(mvc, json, next + "/events", "COMPLETED", "继续");
                mvc.perform(delete("/ai/conversations/" + shutdownDuringRead.path("sessionId").asText()));
            }
            System.out.println("PASS accepted questions survive AI shutdown and off/on transitions; disabled AI rejects new questions and re-enable preserves conversation history");
            // Closing an active context cancels its stream; the released slot is usable by a fresh editor.
            var activeClose = open(mvc, json, "close-active");
            String closePath = "/ai/conversations/" + activeClose.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String closingRun = start(mvc, json, closePath, activeClose, "Close active editor");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("active close upstream started");
            mvc.perform(delete("/ai/conversations/" + activeClose.path("sessionId").asText()));
            denyGet(mvc, closingRun + "/events"); streamRelease.get().countDown();
            // Stop before the first model delta cancels an active read and releases its slot.
            var early = open(mvc, json, "early-stop");
            String earlyPath = "/ai/conversations/" + early.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1)); beforeFirst.set(true);
            String earlyRun = start(mvc, json, earlyPath, early, "Stop before first delta");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("pre-delta request reached provider");
            var earlyStop = json.readTree(mvc.perform(post(earlyRun + "/stop")).andReturn().getResponse().getContentAsString());
            if (!"CANCELLED".equals(earlyStop.path("status").asText()) || earlyStop.toString().contains("星河"))
                throw new AssertionError("pre-first-delta stop terminal");
            beforeFirst.set(false); streamRelease.get().countDown();
            String earlyNext = start(mvc, json, earlyPath, early, "Healthy after early stop");
            await(mvc, json, earlyNext + "/events", "COMPLETED", "星河");
            mvc.perform(delete("/ai/conversations/" + early.path("sessionId").asText()));
            // Cancel one active stream while an independent healthy stream retains its connection and lease.
            var parallelSettings = configuration.setting();
            configuration.saveSettings(new SettingsChange(parallelSettings.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null,
                    configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, 60, null, null, null, null, 2));
            var parallelA = open(mvc, json, "parallel-a"); var parallelB = open(mvc, json, "parallel-b");
            String parallelPathA = "/ai/conversations/" + parallelA.path("sessionId").asText() + "/executions";
            String parallelPathB = "/ai/conversations/" + parallelB.path("sessionId").asText() + "/executions";
            streamRelease.set(new CountDownLatch(1));
            String parallelRunA = start(mvc, json, parallelPathA, parallelA, "Cancel A");
            String parallelRunB = start(mvc, json, parallelPathB, parallelB, "Keep B");
            await(mvc, json, parallelRunA + "/events", "RUNNING", "星河");
            await(mvc, json, parallelRunB + "/events", "RUNNING", "星河");
            mvc.perform(post(parallelRunA + "/stop"));
            await(mvc, json, parallelRunB + "/events", "RUNNING", "星河");
            streamRelease.get().countDown();
            await(mvc, json, parallelRunB + "/events", "COMPLETED", "继续");
            mvc.perform(delete("/ai/conversations/" + parallelA.path("sessionId").asText()));
            mvc.perform(delete("/ai/conversations/" + parallelB.path("sessionId").asText()));
            var abandoned = open(mvc, json, "abandoned-editor");
            String abandonedPath = "/ai/conversations/" + abandoned.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String lost = start(mvc, json, abandonedPath, abandoned, "Client disappears without close or events");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("lost client upstream started");
            Thread.sleep(16200);
            denyGet(mvc, lost + "/events");
            streamRelease.get().countDown();
            var capacity = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
            for (int index = 0; index < 4; index++) capacity.add(open(mvc, json, "after-abandonment-" + index));
            for (var item : capacity) mvc.perform(delete("/ai/conversations/" + item.path("sessionId").asText()));
            // A continuously readable private/heartbeat stream must retire its whole abandoned context too.
            protocol.set("private-unattended");
            var privateAbandoned = open(mvc, json, "private-abandoned");
            String privateAbandonedPath = "/ai/conversations/" + privateAbandoned.path("sessionId").asText() + "/executions";
            String privateLost = start(mvc, json, privateAbandonedPath, privateAbandoned, "No client polls while private frames keep arriving");
            Thread.sleep(16200);
            denyGet(mvc, privateLost + "/events");
            capacity.clear();
            for (int index = 0; index < 4; index++) capacity.add(open(mvc, json, "after-private-abandonment-" + index));
            for (var item : capacity) mvc.perform(delete("/ai/conversations/" + item.path("sessionId").asText()));
            protocol.set("normal");
            var shutdown = open(mvc, json, "shutdown-editor");
            String shutdownPath = "/ai/conversations/" + shutdown.path("sessionId").asText() + "/executions";
            firstChunk.set(new CountDownLatch(1)); streamRelease.set(new CountDownLatch(1));
            String shutdownRun = start(mvc, json, shutdownPath, shutdown, "Shutdown while active");
            if (!firstChunk.get().await(5, TimeUnit.SECONDS)) throw new AssertionError("shutdown upstream started");
            manage.destroy(); streamRelease.get().countDown(); denyGet(mvc, shutdownRun + "/events");
            System.out.println("PASS conversation HTTP multiround/isolation/budget, true upstream increments, stop/admission/history, protocol/UTF-8/output limits, finite timeout, permission revocation/configuration snapshot delivery, close/shutdown and lost-client capacity recovery");
        } finally {
            var s = configuration.setting();
            configuration.saveSettings(new SettingsChange(s.getRowVersion(), true, previous, false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", previous + ":true").token()));
            streamFinish.countDown(); streamRelease.get().countDown(); transport.close(); server.stop(0); providerWorkers.shutdownNow();
        }
    }
}
