package io.dataease.ai;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.repository.CoreAiOrgPolicyRepository;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.dataease.api.ai.config.AiConfigDtos.*;
import io.dataease.api.ai.runtime.AiFeature;
import jakarta.persistence.*;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Real public dialogue/model HTTP and isolated audit observations; synthetic business resource. */
public final class AuditRegression {
    public static void run(AiConfigurationManage configuration, CoreAiOrgPolicyRepository policies, AiSecrets keys,
            AiAdmission admission, AiAccess access, EntityManager em, PlatformTransactionManager manager,
            JdbcTemplate jdbc, EntityManagerFactory factory) throws Exception {
        var json = new ObjectMapper();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mode = new java.util.concurrent.atomic.AtomicReference<String>("normal");
        var sends = new java.util.concurrent.atomic.AtomicInteger();
        var failures = new java.util.concurrent.atomic.AtomicInteger();
        var partialReady = new java.util.concurrent.CountDownLatch(1);
        var releasePartial = new java.util.concurrent.CountDownLatch(1);
        var holdAuditWrite = new java.util.concurrent.atomic.AtomicBoolean();
        var writing = new java.util.concurrent.CountDownLatch(1);
        var allowWrite = new java.util.concurrent.CountDownLatch(1);
        var received = new java.util.concurrent.CountDownLatch(1);
        var allowResponse = new java.util.concurrent.CountDownLatch(1);
        server.createContext("/v1/chat/completions", exchange -> {
            var request = json.readTree(exchange.getRequestBody()); sends.incrementAndGet();
            if ("held-audit-write".equals(mode.get())) {
                received.countDown();
                waitFor(allowResponse);
            }
            if (failures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) {
                byte[] body = "{\"error\":{\"message\":\"retry-failure-body synthetic-audit-secret\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(503, body.length);
                try { exchange.getResponseBody().write(body); } finally { exchange.close(); } return;
            }
            String body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"reasoning\":\"internal-process\",\"content\":\"audit-answer\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
            if ("tool".equals(mode.get())) {
                var messages = request.path("messages");
                if (!"tool".equals(messages.path(messages.size() - 1).path("role").asText())) {
                    body = ToolConversationRegression.call("audit-tool-result", "read_synthetic", "{}") + "data: [DONE]\n\n";
                }
                body = body.replace("data: [DONE]", "data: {\"choices\":[],\"usage\":{\"total_tokens\":5}}\n\ndata: [DONE]");
            }
            if ("partial".equals(mode.get())) body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"unfinished-private\"},\"finish_reason\":null}]}\n\n";
            if ("usage".equals(mode.get())) body = body.replace("data: [DONE]", "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":7,\"completion_tokens\":3,\"total_tokens\":10}}\n\ndata: [DONE]");
            if ("slow".equals(mode.get())) body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"cancelled-partial\"},\"finish_reason\":null}]}\n\n";
            if ("echo".equals(mode.get())) body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"hello synthetic-audit-\"},\"finish_reason\":null}]}\n\ndata: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"secret goodbye\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
            if ("invalid-json".equals(mode.get())) body = "{\"unexpected\":\"invalid-private-payload synthetic-audit-secret\"}";
            if ("native".equals(mode.get())) body = "{\"id\":\"native-audit\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"native-answer\"},\"finish_reason\":\"stop\"}]}";
            exchange.getResponseHeaders().set("Content-Type", Set.of("invalid-json", "native").contains(mode.get()) ? "application/json" : "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try {
                exchange.getResponseBody().write(body.getBytes(StandardCharsets.UTF_8)); exchange.getResponseBody().flush();
                if ("slow".equals(mode.get())) { partialReady.countDown(); try { releasePartial.await(5, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); } }
            } finally { exchange.close(); }
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy(), admission, json);
        try {
            var draft = configuration.draft(); var candidate = new Candidate();
            candidate.setId(draft.id()); candidate.setDraftHandle(draft.draftHandle()); candidate.setName("Audit fixture");
            candidate.setProvider("OPENAI_COMPATIBLE"); candidate.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            candidate.setModelIdentifier("audit-model"); candidate.setApiKey("synthetic-audit-secret");
            candidate.setTestProof(configuration.testProof(configuration.candidate(candidate, true)));
            var model = configuration.save(candidate, true); var settings = configuration.setting();
            configuration.saveSettings(new SettingsChange(settings.getRowVersion(), true, model.id(), false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", model.id() + ":true").token()));
            AiConversationScene scene = new AiConversationScene() {
                public String code() { return "sql"; }
                public List<Resource> resources() { return List.of(new Resource("11", "Synthetic")); }
                public Context resolve(String id, String sql) { return new Context(id, "Synthetic", "v1", "trusted-context:" + sql); }
                public void authorize(Context context) { }
                public List<AiToolProtocol.Definition> tools() {
                    return List.of(new AiToolProtocol.Definition("read_synthetic", "Read a synthetic business result", Map.of()));
                }
                public String execute(Context context, String name, Map<String, String> arguments) {
                    return "{\"status\":\"INVALID\",\"code\":\"audit-invalid-input\"}";
                }
            };
            var beans = new StaticListableBeanFactory(); beans.addBean("scene", scene);
            beans.addBean("nativeAudit", new AiFeature() {
                public String code() { return "native-audit"; }
                public void authorize(io.dataease.api.ai.runtime.AiExecutionContext context) { }
                public void authorizeInput(io.dataease.api.ai.runtime.AiExecutionContext context, org.springframework.ai.chat.prompt.Prompt prompt) { }
            });
            var conversations = new AiConversationManage(beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access);
            beans.addBean("conversation", conversations);
            var decision = new java.util.concurrent.atomic.AtomicReference<Boolean>(true);
            var checkedTarget = new java.util.concurrent.atomic.AtomicReference<Long>();
            var restriction = new java.util.concurrent.atomic.AtomicReference<Set<Long>>();
            var auth = (io.dataease.api.permissions.auth.api.InteractiveAuthApi) java.lang.reflect.Proxy.newProxyInstance(AuditRegression.class.getClassLoader(),
                    new Class[]{io.dataease.api.permissions.auth.api.InteractiveAuthApi.class}, (proxy, method, args) -> {
                        if (method.getName().equals("checkAiAuditAccess")) {
                            Long target = (Long) args[3];
                            checkedTarget.set(target);
                            return restriction.get() != null && target != null ? restriction.get().contains(target) : decision.get();
                        }
                        if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                        return null;
                    });
            var authorization = new StaticListableBeanFactory(); authorization.addBean("auth", auth);
            var auditAccess = new SyntheticAccess(authorization.getBeanProvider(io.dataease.api.permissions.auth.api.InteractiveAuthApi.class), null) {
                public Identity capture() { return access.capture(); }
                public void verify(Identity identity, boolean configurationAccess) { access.verify(identity, configurationAccess); }
                public AiDeploymentMode.State mode() { return access.mode(); }
            };
            var auditManager = new org.springframework.orm.jpa.JpaTransactionManager(factory) {
                @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {
                    if (holdAuditWrite.compareAndSet(true, false)) {
                        writing.countDown(); waitFor(allowWrite);
                    }
                    super.doBegin(transaction, definition);
                }
            };
            var preparing = new java.util.concurrent.CountDownLatch(1);
            var allowPreparation = new java.util.concurrent.CountDownLatch(1);
            var cancelling = new java.util.concurrent.CountDownLatch(1);
            var releaseCancelled = new java.util.concurrent.CompletableFuture<Void>();
            var auditJson = new ObjectMapper() {
                @Override public com.fasterxml.jackson.databind.JsonNode readTree(String payload) throws com.fasterxml.jackson.core.JsonProcessingException {
                    if ("held-audit-preparation".equals(mode.get()) && payload.contains("audit-question")) {
                        preparing.countDown(); waitFor(allowPreparation);
                    }
                    if ("cancel-audit-preparation".equals(mode.get()) && payload.contains("audit-question")) {
                        cancelling.countDown(); releaseCancelled.orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                    }
                    return super.readTree(payload);
                }
            };
            var audit = new AiAuditManage(em, auditManager, auditAccess, auditJson);
            var migration = new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager); migration.execute(); migration.execute();
            var runtime = new AiRuntimeManage(beans.getBeanProvider(AiFeature.class), configuration, policies, keys, transport, json, access, audit);
            beans.addBean("runtime", runtime);
            var mvc = MockMvcBuilders.standaloneSetup(new AiConversationServer(conversations), new io.dataease.ai.server.AiAuditServer(audit), new io.dataease.ai.server.AiConfigurationServer(configuration,null)).build();
            var retention = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            retention.put("expectedVersion",retention.path("rowVersion").asLong()); retention.putObject("retention").put("auditDays",45).put("deliveryDays",7);
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(retention))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("configured audit retention through public settings API");
            mode.set("held-audit-write"); holdAuditWrite.set(true);
            var active = invoke(mvc, json, "audit-during-send");
            try {
                waitFor(writing);
                if (!received.await(2, java.util.concurrent.TimeUnit.SECONDS))
                    throw new AssertionError("A blocked audit insert prevented the counted request from reaching its provider");
                allowWrite.countDown();
                String path = "/ai/audit/" + active.path("executionId").asText();
                boolean visible = false;
                for (int attempt = 0; attempt < 100 && !visible; attempt++) {
                    try {
                        var detail = json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString());
                        visible = "RUNNING".equals(detail.at("/entries/0/status").asText()) && "MODEL".equals(detail.at("/entries/0/kind").asText());
                    } catch (jakarta.servlet.ServletException pending) {
                        if (!(pending.getCause() instanceof AiErrors.Failure)) throw pending;
                    }
                    if (!visible) Thread.sleep(20);
                }
                if (!visible) throw new AssertionError("An in-flight model request must be visible before response headers arrive");
            } finally { allowWrite.countDown(); allowResponse.countDown(); }
            await(mvc, json, active, "COMPLETED");
            retention = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            retention.put("expectedVersion", retention.path("rowVersion").asLong()).put("requestTimeoutSeconds", 5);
            mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(retention)));
            mode.set("held-audit-preparation");
            int beforePreparation = sends.get();
            var expired = invoke(mvc, json, "audit-before-send");
            waitFor(preparing);
            Thread.sleep(Math.max(0, expired.path("deadline").asLong() - System.currentTimeMillis()) + 100);
            allowPreparation.countDown();
            String expiredRun = "/ai/conversations/" + expired.path("sessionId").asText() + "/executions/" + expired.path("executionId").asText();
            var page = ToolConversationRegression.terminal(mvc, expiredRun);
            var last = page.path("events").path(page.path("events").size() - 1);
            var expiredAudit = json.readTree(mvc.perform(get("/ai/audit/" + expired.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (!"timeout".equals(last.path("error").asText()) || last.path("modelRequests").asInt(-1) != 0
                    || sends.get() != beforePreparation || !expired.path("executionId").equals(expiredAudit.path("executionId")) || !expiredAudit.path("entries").isEmpty())
                throw new AssertionError("Deadline before dispatch must yield zero upstream sends, zero model requests and no MODEL audit entry: " + last);
            System.out.println("PASS blocked audit write allows upstream dispatch and a RUNNING audit before response headers; deadline during preparation yields 0 sends, 0 counted requests and 0 MODEL entries");
            mvc.perform(delete("/ai/conversations/" + expired.path("sessionId").asText()));
            mode.set("cancel-audit-preparation");
            var stopped = invoke(mvc, json, "audit-stop-before-send");
            String stopPath = "/ai/conversations/" + stopped.path("sessionId").asText() + "/executions/" + stopped.path("executionId").asText() + "/stop";
            try {
                waitFor(cancelling);
                var stopPage = json.readTree(mvc.perform(post(stopPath)).andReturn().getResponse().getContentAsString());
                var event = stopPage.path("events").path(stopPage.path("events").size() - 1);
                if (!"CANCELLED".equals(event.path("type").asText()) || event.path("modelRequests").asInt(-1) != 0)
                    throw new AssertionError("Stopping during audit preparation must immediately report zero sends: " + stopPage);
            } finally { releaseCancelled.complete(null); }
            var stoppedAudit = json.readTree(mvc.perform(get("/ai/audit/" + stopped.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (!"CANCELLED".equals(stoppedAudit.path("status").asText()) || !stoppedAudit.path("entries").isEmpty() || sends.get() != beforePreparation)
                throw new AssertionError("Cancelled preparation must not create a MODEL entry or reach the provider");
            mvc.perform(delete("/ai/conversations/" + stopped.path("sessionId").asText()));
            retention = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            retention.put("expectedVersion", retention.path("rowVersion").asLong()).put("requestTimeoutSeconds", 60);
            mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(retention)));
            mode.set("native");
            var previousRequest = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(new org.springframework.web.context.request.ServletRequestAttributes(new org.springframework.mock.web.MockHttpServletRequest()));
            String nativeExecution;
            int beforeNative = sends.get();
            try {
                var context = runtime.current("native-audit", new io.dataease.api.ai.runtime.AiDataScope("owned-native", "v1", null, false, null));
                nativeExecution = context.executionId();
                var nativeModel = runtime.current(context);
                if (!"native-answer".equals(nativeModel.call("native-first")) || !"native-answer".equals(nativeModel.call("native-second")))
                    throw new AssertionError("native SDK supports multiple actual calls under one context");
            } finally { org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(previousRequest); }
            var nativeEvidence = json.readTree(mvc.perform(get("/ai/audit/" + nativeExecution)).andReturn().getResponse().getContentAsString());
            if (sends.get() != beforeNative + 2 || nativeEvidence.path("entries").size() != 2
                    || !nativeEvidence.path("entries").get(0).path("requestBody").asText().contains("native-first")
                    || !nativeEvidence.path("entries").get(1).path("requestBody").asText().contains("native-second")
                    || nativeEvidence.path("incomplete").asBoolean())
                throw new AssertionError("same-context native calls must each retain actual input/output audit");
            for (var entry : nativeEvidence.path("entries")) if (!"SUCCEEDED".equals(entry.path("status").asText())
                    || !entry.path("responseBody").asText().contains("native-answer"))
                throw new AssertionError("every repeated native call retains its completed response");
            System.out.println("PASS native SDK same-context repeated model calls retain both actual audit entries");
            mode.set("normal");
            var response = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType("application/json")
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"audit-editor\",\"sql\":\"select 1\",\"text\":\"audit-question\"}")).andReturn().getResponse().getContentAsString());
            String execution = response.path("executionId").asText();
            for (int index = 0; index < 200; index++) {
                var events = json.readTree(mvc.perform(get("/ai/conversations/" + response.path("sessionId").asText() + "/executions/" + execution + "/events").param("after", "0")).andReturn().getResponse().getContentAsString());
                if ("COMPLETED".equals(events.path("status").asText())) break;
                Thread.sleep(20);
            }
            var detail = mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse();
            if (detail.getStatus() != 200) throw new AssertionError("administrator can inspect persisted actual execution audit via HTTP, got " + detail.getStatus());
            var evidence = json.readTree(detail.getContentAsString());
            if (evidence.path("retentionExpiresAt").asLong()-evidence.path("finishedAt").asLong() != java.util.concurrent.TimeUnit.DAYS.toMillis(45)) throw new AssertionError("actual model HTTP execution uses configured independent audit retention");
            if (!evidence.toString().contains("internal-process") || !evidence.toString().contains("audit-question") || !evidence.toString().contains("trusted-context:select 1"))
                throw new AssertionError("audit keeps actual complete input and vendor output, including process");
            if (evidence.toString().contains("synthetic-audit-secret")) throw new AssertionError("system credential entered audit");
            if (!"sql:11@v1".equals(evidence.path("resourceReference").asText())) throw new AssertionError("audit preserves actual authorized business resource, not a session lookup key");
            if (!evidence.path("taskId").equals(response.path("taskId")) || !evidence.path("attemptId").equals(response.path("attemptId"))
                    || evidence.path("entries").size() != 1 || !evidence.path("entries").get(0).path("usageJson").isNull()) throw new AssertionError("trusted attempt coordinates and unknown provider usage");
            var list = mvc.perform(get("/ai/audit")).andReturn().getResponse();
            if (list.getStatus() != 200) throw new AssertionError("Administrator can browse recent AI audit executions through HTTP");
            var pageOfExecutions = json.readTree(list.getContentAsString());
            if (!pageOfExecutions.path("items").findValuesAsText("executionId").contains(execution)
                    || pageOfExecutions.toString().contains("audit-question"))
                throw new AssertionError("Recent audit list must contain the actual attempt without request evidence: " + pageOfExecutions);
            var summary = json.readTree(mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getContentAsString());
            if (!execution.equals(summary.path("executionId").asText()) || !"COMPLETED".equals(summary.path("status").asText())
                    || !"sql:11@v1".equals(summary.path("resourceReference").asText()) || !summary.path("entries").isMissingNode())
                throw new AssertionError("Execution summary contains contextual metadata without body evidence: " + summary);
            mvc.perform(delete("/ai/conversations/" + response.path("sessionId").asText()));
            if (mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getStatus() != 200) throw new AssertionError("closing a chat preserves audit without recovering chat");
            var off = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            off.put("expectedVersion", off.path("rowVersion").asLong()); off.put("enabled", false);
            off.put("impactToken", json.readTree(mvc.perform(get("/ai/settings/impact").param("defaultModelId", off.path("defaultModelId").asText()).param("enabled", "false")).andReturn().getResponse().getContentAsString()).path("token").asText());
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(off))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("public AI shutdown accepted");
            if (mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getStatus() != 200) throw new AssertionError("AI shutdown must preserve independent authorized administrator audit detail");
            var disabledList = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString());
            if (!disabledList.path("items").findValuesAsText("executionId").contains(execution)
                    || mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getStatus() != 200)
                throw new AssertionError("AI shutdown must preserve authorized list and summary");
            var on = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            on.put("expectedVersion", on.path("rowVersion").asLong()); on.put("enabled", true);
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(on))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("public AI reopen accepted");

            mode.set("partial");
            var partial = json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType("application/json")
                    .content("{\"scene\":\"sql\",\"resourceId\":\"11\",\"editorId\":\"audit-partial\",\"sql\":\"select 1\",\"text\":\"partial-question\"}")).andReturn().getResponse().getContentAsString());
            String partialId = partial.path("executionId").asText();
            for (int index = 0; index < 200; index++) {
                var progress = json.readTree(mvc.perform(get("/ai/conversations/" + partial.path("sessionId").asText() + "/executions/" + partialId + "/events").param("after", "0")).andReturn().getResponse().getContentAsString());
                if ("RUNNING".equals(progress.path("status").asText())) { Thread.sleep(20); continue; }
                var value = json.readTree(mvc.perform(get("/ai/audit/" + partialId)).andReturn().getResponse().getContentAsString());
                if ("FAILED".equals(value.path("status").asText())) {
                    if (!value.path("incomplete").asBoolean() || !value.toString().contains("unfinished-private") || !value.path("entries").get(0).path("incomplete").asBoolean()) throw new AssertionError("failed partial output must remain incomplete");
                    break;
                }
                if (index == 199) throw new AssertionError("failed partial audit never completed");
                Thread.sleep(20);
            }
            decision.set(null); denied(mvc, "/ai/audit/" + execution);
            decision.set(false); denied(mvc, "/ai/audit/" + execution);
            decision.set(true);
            if (checkedTarget.get() != null) throw new AssertionError("audit authorization uses persisted global scope");
            mode.set("normal");
            String manualRetryPath = "/ai/conversations/" + partial.path("sessionId").asText() + "/executions/" + partialId + "/retry";
            byte[] manualRetryBody = json.writeValueAsBytes(Map.of("retryKey", "audit-manual-retry", "expectedAttemptId", partial.path("attemptId").asText()));
            var repeated = json.readTree(mvc.perform(post(manualRetryPath).contentType("application/json").content(manualRetryBody)).andReturn().getResponse().getContentAsString());
            var replay = json.readTree(mvc.perform(post(manualRetryPath).contentType("application/json").content(manualRetryBody)).andReturn().getResponse().getContentAsString());
            await(mvc, json, repeated, "COMPLETED");
            var attemptIds = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString()).path("items").findValuesAsText("executionId");
            String repeatedId = repeated.path("executionId").asText();
            if (partialId.equals(repeatedId) || !repeated.path("executionId").equals(replay.path("executionId"))
                    || Collections.frequency(attemptIds, partialId) != 1 || Collections.frequency(attemptIds, repeatedId) != 1)
                throw new AssertionError("Manual retry adds one audit row and idempotent replay preserves its execution");
            System.out.println("PASS AI audit distinguishes a manual retry and its idempotent replay through HTTP");
            failures.set(1); mode.set("tool");
            var retry = invoke(mvc, json, "audit-retry"); await(mvc, json, retry, "COMPLETED");
            var retried = json.readTree(mvc.perform(get("/ai/audit/" + retry.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (retried.path("entries").size() != 4 || !retried.path("entries").get(0).path("responseBody").asText().contains("retry-failure-body"))
                throw new AssertionError("each real technical resend preserves its intermediate upstream failure body");
            var first = retried.path("entries").get(0); var second = retried.path("entries").get(1);
            if (!first.path("stepId").equals(second.path("stepId")) || !first.path("id").equals(second.path("previousEntryId")) || retried.toString().contains("synthetic-audit-secret"))
                throw new AssertionError("technical sends share the logical step, predecessor and credential redaction");
            String retryPath = "/ai/audit/" + retry.path("executionId").asText();
            var retrySteps = json.readTree(mvc.perform(get(retryPath + "/entries")).andReturn().getResponse().getContentAsString());
            if (retrySteps.path("total").asInt() != 4 || !"MODEL".equals(retrySteps.at("/items/0/kind").asText())
                    || !"provider_unavailable".equals(retrySteps.at("/items/0/errorCode").asText())
                    || !retrySteps.at("/items/0/id").equals(retrySteps.at("/items/1/previousEntryId"))
                    || !"provider_unavailable".equals(retrySteps.at("/items/1/recoveryReason").asText())
                    || !"TOOL".equals(retrySteps.at("/items/2/kind").asText())
                    || !"read_synthetic".equals(retrySteps.at("/items/2/toolName").asText())
                    || !retrySteps.at("/items/2/validationFailed").asBoolean()
                    || !"MODEL".equals(retrySteps.at("/items/3/kind").asText())
                    || retrySteps.toString().contains("requestBody") || retrySteps.toString().contains("responseBody"))
                throw new AssertionError("entries metadata must order actual model, retry and validation calls: " + retrySteps);
            var toolBodies = json.readTree(mvc.perform(get(retryPath + "/entries/" + retrySteps.at("/items/2/id").asText())).andReturn().getResponse().getContentAsString());
            var legacyTool = retried.at("/entries/2");
            if (!toolBodies.path("requestBody").equals(legacyTool.path("requestBody"))
                    || !toolBodies.path("responseBody").equals(legacyTool.path("responseBody"))
                    || !toolBodies.path("responseBody").asText().contains("audit-invalid-input"))
                throw new AssertionError("lazy tool evidence must be identical to retained evidence");
            var retrySummary = json.readTree(mvc.perform(get(retryPath + "/summary")).andReturn().getResponse().getContentAsString());
            if (retrySummary.path("durationMillis").asLong(-1) != retrySummary.path("finishedAt").asLong() - retrySummary.path("startedAt").asLong()
                    || !"PARTIAL".equals(retrySummary.at("/tokenUsage/coverage").asText())
                    || retrySummary.at("/tokenUsage/totalTokens").asLong(-1) != 10
                    || retrySummary.at("/tokenUsage/modelRequests").asInt(-1) != 3)
                throw new AssertionError("usage must aggregate actual reports and preserve failed attempts with unknown use: " + retrySummary);

            mode.set("echo");
            var echo = invoke(mvc, json, "audit-echo"); await(mvc, json, echo, "COMPLETED");
            var echoEvidence = json.readTree(mvc.perform(get("/ai/audit/" + echo.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            var combined = new StringBuilder();
            for (String line : echoEvidence.path("entries").get(0).path("responseBody").asText().split("\n")) {
                if (line.startsWith("data: {") ) combined.append(json.readTree(line.substring(6)).path("choices").path(0).path("delta").path("content").asText());
            }
            if (combined.toString().contains("synthetic-audit-secret")) throw new AssertionError("provider echo split across frames must not expose the system key through audit");
            mode.set("slow");
            var cancelled = invoke(mvc, json, "audit-cancelled");
            if (!partialReady.await(3, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("cancel fixture produced no partial output");
            Thread.sleep(50);
            mvc.perform(delete("/ai/conversations/" + cancelled.path("sessionId").asText())); releasePartial.countDown();
            boolean capturedCancel = false;
            for (int index = 0; index < 200; index++) {
                var value = json.readTree(mvc.perform(get("/ai/audit/" + cancelled.path("executionId").asText())).andReturn().getResponse().getContentAsString());
                if (!value.path("entries").get(0).path("finishedAt").isNull()) {
                    if (!"CANCELLED".equals(value.path("status").asText()) || !value.path("incomplete").asBoolean() || !value.toString().contains("cancelled-partial")) throw new AssertionError("cancelled partial output remains persistently incomplete");
                    capturedCancel = true; break;
                }
                Thread.sleep(20);
            }
            if (!capturedCancel) throw new AssertionError("cancelled request audit never finished");
            mode.set("usage");
            var measured = invoke(mvc, json, "audit-usage"); await(mvc, json, measured, "COMPLETED");
            var measuredAudit = json.readTree(mvc.perform(get("/ai/audit/" + measured.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (json.readTree(measuredAudit.path("entries").get(0).path("usageJson").asText()).path("total_tokens").asInt() != 10) throw new AssertionError("only actual provider usage is recorded");
            var measuredSummary = json.readTree(mvc.perform(get("/ai/audit/" + measured.path("executionId").asText() + "/summary")).andReturn().getResponse().getContentAsString());
            if (!"COMPLETE".equals(measuredSummary.at("/tokenUsage/coverage").asText()) || measuredSummary.at("/tokenUsage/totalTokens").asLong(-1) != 10)
                throw new AssertionError("complete usage reflects actual provider total");
            mode.set("invalid-json");
            var invalid = invoke(mvc, json, "audit-invalid-protocol"); await(mvc, json, invalid, "FAILED");
            var invalidAudit = json.readTree(mvc.perform(get("/ai/audit/" + invalid.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (!invalidAudit.toString().contains("invalid-private-payload") || invalidAudit.toString().contains("synthetic-audit-secret")) throw new AssertionError("invalid upstream protocol body is preserved safely as incomplete evidence");

            verifyAuditPage(mvc, json, jdbc, decision, restriction);
            verifyEvidencePages(mvc, json, jdbc, restriction);
            mode.set("normal");
            jdbc.execute("drop table core_ai_audit_entry");
            var degraded = invoke(mvc, json, "audit-degraded"); await(mvc, json, degraded, "COMPLETED");
            migration.execute();
            boolean restored = false;
            for (int index = 0; index < 350; index++) {
                if (audit.pendingGapCount() == 0) {
                    var gap = json.readTree(mvc.perform(get("/ai/audit/" + degraded.path("executionId").asText())).andReturn().getResponse().getContentAsString());
                    if (!gap.path("incomplete").asBoolean() || gap.path("gapCount").asLong() <= 0 || !"COMPLETED".equals(gap.path("status").asText())) throw new AssertionError("recovered audit marks missing evidence while execution remains complete");
                    restored = true; break;
                }
                Thread.sleep(20);
            }
            if (!restored) throw new AssertionError("bounded gap metadata did not recover after audit store restored");
            audit.close();
            System.out.println("PASS AI public HTTP actual execution input/output, unknown usage, partial failure and persistent audit after chat close");
        } finally { releasePartial.countDown(); transport.close(); server.stop(0); }
    }
    private static void verifyEvidencePages(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, JdbcTemplate jdbc,
            java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction) throws Exception {
        long now = System.currentTimeMillis();
        insertExecution(jdbc, "audit-many-steps", 29L, now - 2000, now + 60_000);
        jdbc.update("update core_ai_audit_execution set last_sequence=107,gap_count=1,started_at=null where id='audit-many-steps'");
        for (int sequence = 1; sequence <= 107; sequence++) {
            if (sequence == 103) continue;
            jdbc.update("insert into core_ai_audit_entry (id,execution_id,sequence,kind,request_body,response_body,usage_json) values (?,'audit-many-steps',?,'MODEL','request-evidence','response-evidence',?)",
                    70000L + sequence, sequence, sequence == 101 ? "{\"total_tokens\":2}" : null);
        }
        restriction.set(Set.of(29L));
        String path = "/ai/audit/audit-many-steps";
        for (int page = 1; page <= 2; page++) {
            var result = json.readTree(mvc.perform(get(path + "/entries").param("page", String.valueOf(page)).param("pageSize", "100"))
                    .andReturn().getResponse().getContentAsString());
            if (result.path("total").asLong() != 106 || result.path("missingEntries").asLong() != 1
                    || result.at("/items/0/sequence").asInt(-1) != (page == 1 ? 1 : 101)
                    || result.path("items").size() != (page == 1 ? 100 : 6)
                    || result.toString().contains("response-evidence"))
                throw new AssertionError("retained entries after the old 100-entry limit must remain pageable without bodies: " + result);
        }
        var summary = json.readTree(mvc.perform(get(path + "/summary")).andReturn().getResponse().getContentAsString());
        if (!summary.path("durationMillis").isNull() || !"PARTIAL".equals(summary.at("/tokenUsage/coverage").asText())
                || summary.at("/tokenUsage/totalTokens").asLong(-1) != 2 || summary.at("/tokenUsage/modelRequests").asLong(-1) != 106)
            throw new AssertionError("execution token usage covers all pages and duration needs both timestamps: " + summary);
        String last = path + "/entries/70107";
        var body = json.readTree(mvc.perform(get(last)).andReturn().getResponse().getContentAsString());
        if (!"response-evidence".equals(body.path("responseBody").asText()))
            throw new AssertionError("last retained body remains readable beyond the first 100");
        denied(mvc, path + "/entries/70103");
        denied(mvc, "/ai/audit/audit-page-a/entries/70107");
        restriction.set(Set.of());
        denied(mvc, path + "/entries");
        denied(mvc, last);
        restriction.set(Set.of(29L));
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id='audit-many-steps'", now - 1);
        denied(mvc, path + "/entries");
        denied(mvc, last);
        restriction.set(null);
        System.out.println("PASS real model, retry and tool evidence; 106 paged steps, exact lazy bodies, aggregate usage, expiration and revocation through HTTP");
    }
    private static void verifyAuditPage(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, JdbcTemplate jdbc,
            java.util.concurrent.atomic.AtomicReference<Boolean> decision,
            java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction) throws Exception {
        long now = System.currentTimeMillis();
        long old = now - java.time.Duration.ofDays(14).toMillis();
        long expires = now + 60_000;
        insertExecution(jdbc, "audit-page-a", 29L, old, expires);
        insertExecution(jdbc, "audit-page-b", 29L, old, expires);
        insertExecution(jdbc, "audit-page-other", 30L, old, expires);
        insertExecution(jdbc, "audit-page-expired", 29L, old, now - 1);
        restriction.set(Set.of(29L));
        var recent = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString());
        if (recent.path("items").findValuesAsText("executionId").stream().anyMatch(id -> id.startsWith("audit-page-")))
            throw new AssertionError("Default week includes an older execution: " + recent);

        for (int page = 1; page <= 2; page++) {
            var response = mvc.perform(get("/ai/audit").param("page", String.valueOf(page)).param("pageSize", "1")
                    .param("startedFrom", String.valueOf(old)).param("startedBefore", String.valueOf(old + 1))).andReturn().getResponse();
            var result = json.readTree(response.getContentAsString());
            String expected = page == 1 ? "audit-page-b" : "audit-page-a";
            if (result.path("total").asLong(-1) != 2 || !expected.equals(result.at("/items/0/executionId").asText()))
                throw new AssertionError("Pagination must use stable order and count only authorized, retained items: " + result);
        }
        denied(mvc, "/ai/audit/audit-page-other/summary");
        denied(mvc, "/ai/audit/audit-page-expired/summary");
        restriction.set(Set.of());
        denied(mvc, "/ai/audit/audit-page-a/summary");
        var revoked = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1))).andReturn().getResponse().getContentAsString());
        if (revoked.path("total").asLong(-1) != 0 || !revoked.path("items").isEmpty())
            throw new AssertionError("Revoked organization must disappear from results and total: " + revoked);
        decision.set(false);
        denied(mvc, "/ai/audit");
        decision.set(true);
        restriction.set(null);
        System.out.println("PASS AI audit dates, stable pagination, scope, revocation and retention through HTTP");
    }
    private static void insertExecution(JdbcTemplate jdbc, String execution, Long organization, long start, long expires) {
        jdbc.update("insert into core_ai_audit_execution (id,organization_id,started_at,finished_at,retention_expires_at,status,last_sequence) values (?,?,?,?,?,'COMPLETED',0)",
                execution, organization, start, start + 1, expires);
    }
    private static com.fasterxml.jackson.databind.JsonNode invoke(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, String editor) throws Exception {
        return json.readTree(mvc.perform(post("/ai/conversations/capabilities/sql.assist").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("scene", "sql", "resourceId", "11", "editorId", editor, "sql", "select 1", "text", "audit-question"))))
                .andReturn().getResponse().getContentAsString());
    }
    private static void waitFor(java.util.concurrent.CountDownLatch gate) {
        try { if (!gate.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for audit test boundary"); }
        catch (InterruptedException e) { throw new AssertionError(e); }
    }
    private static void await(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, com.fasterxml.jackson.databind.JsonNode run, String status) throws Exception {
        for (int i = 0; i < 350; i++) {
            var events = json.readTree(mvc.perform(get("/ai/conversations/" + run.path("sessionId").asText() + "/executions/" + run.path("executionId").asText() + "/events").param("after", "0")).andReturn().getResponse().getContentAsString());
            if (status.equals(events.path("status").asText())) { mvc.perform(delete("/ai/conversations/" + run.path("sessionId").asText())); return; }
            Thread.sleep(20);
        }
        throw new AssertionError("execution did not reach " + status);
    }
    private static void denied(org.springframework.test.web.servlet.MockMvc mvc, String path) throws Exception {
        try { if (mvc.perform(get(path)).andReturn().getResponse().getStatus() >= 400) return; }
        catch (jakarta.servlet.ServletException failure) { if (failure.getCause() instanceof AiErrors.Failure) return; throw failure; }
        throw new AssertionError("null/false audit authorization must fail closed");
    }

}
