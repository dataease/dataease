package io.dataease.ai;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.entity.CoreAiTask;
import io.dataease.ai.dao.entity.CoreAiTaskAttempt;
import io.dataease.ai.dao.entity.CoreAiTaskNode;
import io.dataease.ai.dao.entity.CoreAiTaskResource;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.task.AiTaskManage;
import io.dataease.ai.engine.task.AiBusinessTaskScene;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiDeploymentMode;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.server.AiTaskServer;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import java.util.*;

/** Public task HTTP contract. Business identity and resource are controlled fixtures. */
public final class TaskRegression {
    private static com.fasterxml.jackson.databind.JsonNode await(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, String path, String status) throws Exception {
        com.fasterxml.jackson.databind.JsonNode result = null;
        for (int i = 0; i < 240; i++) {
            result = json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString());
            if (status.equals(result.path("status").asText())) return result;
            Thread.sleep(25);
        }
        throw new AssertionError("task expected " + status + ": " + result);
    }
    private static void recovery(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, int step, int attempt) throws Exception {
        var current = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        current.put("expectedVersion", current.path("rowVersion").asLong());
        ((com.fasterxml.jackson.databind.node.ObjectNode) current.path("taskScheduling")).put("maxRunning", 1);
        current.set("recovery", json.valueToTree(Map.of("stepRetries", step, "attemptRetries", attempt, "initialDelayMillis", 100)));
        if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("recovery settings accepted through public configuration HTTP");
    }
    private static void budget(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, int limit) throws Exception {
        var current = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        current.put("expectedVersion", current.path("rowVersion").asLong()).put("maxModelRequests", limit);
        var saved = json.readTree(mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current))).andReturn().getResponse().getContentAsString());
        if (saved.path("maxModelRequests").asInt() != limit) throw new AssertionError("model request limit was not published");
    }

    private static com.fasterxml.jackson.databind.JsonNode submitBudgetTask(org.springframework.test.web.servlet.MockMvc mvc,
            ObjectMapper json, String template, String key) throws Exception {
        var input = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(template);
        input.put("submissionKey", key).put("sql", "budget fixture").put("text", key);
        return json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(json.writeValueAsBytes(input))).andReturn().getResponse().getContentAsString());
    }

    private static String seedRetiredTask(EntityManager em, PlatformTransactionManager manager, org.springframework.test.web.servlet.MockMvc mvc,
                                          ObjectMapper json, String request, String scene, String state) throws Exception {
        String key = "retired-" + state;
        String current = request.replace("same-submit", key);
        String legacy = current.replace("dataset-sql", scene);
        try {
            mvc.perform(post("/ai/tasks").contentType("application/json").content(legacy));
            throw new AssertionError("retired scene accepted: " + scene);
        } catch (jakarta.servlet.ServletException expected) {
            if (!(expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure failure)
                    || !"i18n_ai_operation_unavailable".equals(failure.getMessageKey())) throw expected;
        }
        // Seed pre-upgrade inputs before the scheduler starts, keeping the real owner and task/attempt bindings.
        var accepted = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(current)).andReturn().getResponse().getContentAsString());
        long id = accepted.path("taskId").asLong();
        new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(status -> {
            var task = em.find(CoreAiTask.class, id);
            task.setInputJson(task.getInputJson().replace("dataset-sql", scene));
            var attempt = em.find(CoreAiTaskAttempt.class, task.getCurrentAttemptId());
            attempt.setStatus(state);
            if ("COMPLETED".equals(state)) {
                attempt.setFinishedAt(System.currentTimeMillis());
                attempt.setDeliveryExpiresAt(attempt.getFinishedAt() + AiTaskManage.DELIVERY_MILLIS);
                attempt.setResultJson("{\"text\":\"private historic result\"}");
                return;
            }
            if ("RUNNING".equals(state)) {
                var node = new CoreAiTaskNode();
                node.setId(key); node.setHeartbeatAt(System.currentTimeMillis() - 60000); em.persist(node);
                attempt.setNodeId(key); attempt.setFence(key); attempt.setStartedAt(node.getHeartbeatAt());
            }
            var claim = new CoreAiTaskResource();
            claim.setResourceKey(key); claim.setTaskId(id); claim.setAttemptId(attempt.getId()); em.persist(claim);
        });
        return "/ai/tasks/" + id;
    }

    private static void verifyRetiredTask(EntityManager em, org.springframework.test.web.servlet.MockMvc mvc,
                                          ObjectMapper json, String path, String state) throws Exception {
        var status = await(mvc, json, path, state);
        if (!status.path("resourceName").isNull() || !status.path("resourceId").isNull()
                || !status.path("result").isNull() || status.path("retryEligible").asBoolean(true))
            throw new AssertionError("only the owner's safe status may be returned: " + status);
        long attemptId = status.path("attemptId").asLong();
        var attempt = em.find(CoreAiTaskAttempt.class, attemptId);
        if (attempt.getFence() != null || !em.createQuery("select r.resourceKey from CoreAiTaskResource r where r.attemptId=:attempt")
                .setParameter("attempt", attemptId).getResultList().isEmpty()) throw new AssertionError("retired task retained a claim");
        if ("COMPLETED".equals(state) && !attempt.getResultJson().contains("private historic result"))
            throw new AssertionError("retiring a scene must preserve existing delivery records");
        try {
            mvc.perform(post(path + "/retry").contentType("application/json").content(json.writeValueAsBytes(
                    Map.of("retryKey", "retired-retry", "expectedAttemptId", attemptId))));
            throw new AssertionError("retired task allowed retry");
        } catch (jakarta.servlet.ServletException expected) {
            if (!(expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure failure)
                    || !"i18n_ai_retry_unavailable".equals(failure.getMessageKey())) throw expected;
        }
    }

    @RestController
    static final class BusinessTasks {
        private final AiTaskManage tasks;

        BusinessTasks(AiTaskManage tasks) { this.tasks = tasks; }

        @PostMapping("/datasource/metadata/11/ai/{scene}")
        public AiTaskManage.BusinessStatus submit(@PathVariable("scene") String scene,
                                                   @RequestParam(name = "key", required = false) String key) {
            return tasks.submitBusiness(scene, "11", List.of("orders"), key);
        }

        @GetMapping("/datasource/metadata/11/ai/{scene}")
        public AiTaskManage.BusinessStatus status(@PathVariable("scene") String scene,
                                                   @RequestParam(name = "taskId", required = false) String id,
                                                   @RequestParam(name = "latest", defaultValue = "false") boolean latest,
                                                   @RequestParam(name = "key", required = false) String key) {
            if (key != null) return tasks.lookupBusiness(scene, "11", key, List.of("orders"));
            return tasks.businessStatus(scene, "11", id, latest);
        }
    }

    private static AiBusinessTaskScene businessScene(String code) {
        return new AiBusinessTaskScene() {
            public String code() { return code; }

            public void authorizeResource(String id) {
                if (!"11".equals(id)) throw io.dataease.ai.support.AiErrors.error("forbidden");
            }

            public ResourceClaim resourceClaim(String id) { return new ResourceClaim(id, "*", code); }

            public Context resolveTask(String id, String input, List<String> tables) {
                authorizeResource(id);
                return new Context(id, "fixture", "1", "", tables);
            }

            public void authorize(Context context) { authorizeResource(context.resourceId()); }

            public void execute(Context context, Execution execution) {
                String output = execution.call(new Prompt("Generate business metadata"));
                execution.write(() -> {
                    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
                        throw new IllegalStateException("business write must share the summary transaction");
                    }
                    return Map.of("written", "business answer".equals(output) ? 1 : 0);
                });
                if ("fixture-semantic".equals(code)) throw io.dataease.ai.support.AiErrors.error("invalid");
            }
        };
    }

    public static void run(EntityManager em, PlatformTransactionManager manager, AiAccess access, AiConfigurationManage configuration, io.dataease.ai.dao.repository.CoreAiOrgPolicyRepository policies, io.dataease.ai.security.credential.AiSecrets keys, io.dataease.ai.engine.runtime.AiAdmission admission) throws Exception {
        var sceneAllowed = new java.util.concurrent.atomic.AtomicBoolean(true);
        var toolsOn = new java.util.concurrent.atomic.AtomicBoolean();
        var executed = new java.util.concurrent.atomic.AtomicInteger();
        var uncertain = new java.util.concurrent.atomic.AtomicBoolean();
        var toolFailures = new java.util.concurrent.atomic.AtomicInteger();
        var beans = new StaticListableBeanFactory();
        beans.addBean("fixture-relation", businessScene("fixture-relation"));
        beans.addBean("fixture-semantic", businessScene("fixture-semantic"));
        beans.addBean("scene", new AiConversationScene() {
            public String code() { return "dataset-sql"; }
            public List<Resource> resources() { return List.of(); }
            public Context resolve(String id, String input) { return new Context(id, "fixture", "v1", input); }
            public void authorize(Context context) {
                if (!sceneAllowed.get() || !Objects.equals(io.dataease.permission.util.V3UserUtil.getUid(), 1L)) throw io.dataease.ai.support.AiErrors.error("forbidden");
            }
            public io.dataease.api.ai.conversation.AiConversationDtos.Result result(Context context, String text, List<io.dataease.api.ai.conversation.AiConversationDtos.Tool> tools, String editor, String draft) {
                boolean approved = "retain-budget-candidate".equals(context.instruction()) && tools.stream()
                        .anyMatch(tool -> "inspect".equals(tool.name()) && "SUCCEEDED".equals(tool.status()));
                if (text.isEmpty() && !approved)
                    return new io.dataease.api.ai.conversation.AiConversationDtos.Result("EXPLANATION", "", null, context.resourceId(), context.resourceName(), context.revision(), editor, draft);
                return new io.dataease.api.ai.conversation.AiConversationDtos.Result("SQL_SUGGESTION", text, "select 1", context.resourceId(), context.resourceName(), context.revision(), editor, draft);
            }
            public List<io.dataease.ai.engine.runtime.AiToolProtocol.Definition> tools(Context context) {
                return (toolsOn.get() || "budget fixture".equals(context.instruction())) ? List.of(new io.dataease.ai.engine.runtime.AiToolProtocol.Definition("inspect", "inspect authorized metadata", Map.of(), uncertain.get() ? io.dataease.ai.engine.runtime.AiToolProtocol.RetrySafety.UNKNOWN : io.dataease.ai.engine.runtime.AiToolProtocol.RetrySafety.READ_ONLY)) : List.of();
            }
            public String execute(Context context, String name, Map<String, String> arguments) {
                if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) throw new AssertionError("tool I/O must not hold metadata transaction");
                authorize(context); executed.incrementAndGet();
                if ("oversized-result".equals(context.instruction())) return "x".repeat(32769);
                if (uncertain.get() || toolFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) throw io.dataease.ai.support.AiErrors.error("connection_failed");
                return "{\"tables\":[\"authorized_table\"]}";
            }
        });
        var followed = new java.util.concurrent.atomic.AtomicBoolean();
        var stateSends = new java.util.concurrent.atomic.AtomicInteger();
        var rollbackSends = new java.util.concurrent.atomic.AtomicInteger();
        var continuationFailures = new java.util.concurrent.atomic.AtomicInteger();
        var policyFailures = new java.util.concurrent.atomic.AtomicInteger(3);
        var policySends = new java.util.concurrent.atomic.AtomicInteger();
        var budgetSends = new java.util.concurrent.ConcurrentHashMap<String, Integer>();
        var legacyPolicySends = new java.util.concurrent.atomic.AtomicInteger();
        var failCommit = new java.util.concurrent.atomic.AtomicBoolean();
        var failingManager = new org.springframework.orm.jpa.JpaTransactionManager(em.getEntityManagerFactory()) {
            @Override protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status) {
                if (failCommit.get() && !Thread.currentThread().getName().equals("de-ai-task-heartbeat")) throw new org.springframework.transaction.TransactionSystemException("controlled unavailable commit");
                super.doCommit(status);
            }
        };
        failingManager.setRollbackOnCommitFailure(true);
        var conversations = new AiConversationManage(beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access);
        beans.addBean("conversations", conversations);
        var chatMvc = MockMvcBuilders.standaloneSetup(new AiConversationServer(conversations)).build();
        var requestActor = new ThreadLocal<Long>();
        var requestOrg = new ThreadLocal<Long>();
        var taskAccess = new SyntheticAccess(null, null) {
            @Override
            public Identity capture() {
                var identity = access.capture();
                Long actor = requestActor.get();
                if (requestOrg.get() != null) return new Identity(identity.actor(), requestOrg.get(), null, identity.deployment());
                return actor == null ? identity
                        : new Identity(actor, identity.organization(), identity.proxy(), identity.deployment());
            }

            @Override
            public AiDeploymentMode.State mode() { return access.mode(); }

            @Override
            public void verify(Identity identity, boolean configurationAccess) {
                access.verify(identity, configurationAccess);
            }
        };
        var tasks = new AiTaskManage(em, failingManager, beans.getBeanProvider(AiConversationScene.class),
                beans.getBeanProvider(AiRuntimeManage.class), taskAccess, new ObjectMapper(), beans.getBeanProvider(AiConversationManage.class));
        var json = new ObjectMapper();
        var transport = new io.dataease.ai.engine.runtime.AiTransport(new io.dataease.ai.engine.runtime.AiOutboundPolicy(), admission, json);
        var failAudit = new java.util.concurrent.atomic.AtomicBoolean();
        var auditManager = new org.springframework.orm.jpa.JpaTransactionManager(em.getEntityManagerFactory()) {
            @Override protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status) {
                if (failAudit.get()) throw new org.springframework.transaction.TransactionSystemException("controlled audit-only failure");
                super.doCommit(status);
            }
        };
        auditManager.setRollbackOnCommitFailure(true);
        var auditAccess = new SyntheticAccess(null, null) {
            public Identity capture() { return access.capture(); }
            public AiDeploymentMode.State mode() { return access.mode(); }
            public void verify(Identity identity, boolean configurationAccess) { access.verify(identity, configurationAccess); }
            public void audit(Identity identity, Long organization) { access.verify(identity, false); }
        };
        var audit = new AiAuditManage(em, auditManager, auditAccess, json);
        beans.addBean("tasks", tasks);
        beans.addBean("runtime", new AiRuntimeManage(beans.getBeanProvider(io.dataease.api.ai.runtime.AiFeature.class), configuration, policies, keys, transport, json, access, audit));
        var mvc = MockMvcBuilders.standaloneSetup(new AiTaskServer(tasks), new io.dataease.ai.server.AiAuditServer(audit)).build();
        var businessMvc = MockMvcBuilders.standaloneSetup(new BusinessTasks(tasks))
                .addFilters(new io.dataease.filter.RequestIdFilter(), new io.dataease.ai.audit.AiDiagnosticRequest()).build();
        String request = "{\"submissionKey\":\"same-submit\",\"scene\":\"dataset-sql\",\"capability\":\"dataset-sql.assist\",\"resourceId\":\"11\",\"editorId\":\"editor\",\"sql\":\"select 1\",\"text\":\"explain\"}";
        var first = mvc.perform(post("/ai/tasks").contentType("application/json").content(request)).andReturn().getResponse();
        if (first.getStatus() != 200) throw new AssertionError("task accepted");
        var a = json.readTree(first.getContentAsString());
        if (!a.path("taskId").isTextual() || !a.path("attemptId").isTextual()) throw new AssertionError("Snowflake IDs preserve exact browser precision");
        var b = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request)).andReturn().getResponse().getContentAsString());
        if (!a.path("taskId").equals(b.path("taskId")) || !"QUEUED".equals(a.path("status").asText())) throw new AssertionError("same submission returns the durable queued task");
        var read = json.readTree(mvc.perform(get("/ai/tasks/" + a.path("taskId").asText())).andReturn().getResponse().getContentAsString());
        if (!read.path("attemptId").equals(a.path("attemptId"))) throw new AssertionError("public task read identifies current attempt");
        String path = "/ai/tasks/" + a.path("taskId").asText();
        var cancelled = json.readTree(mvc.perform(post(path + "/cancel")).andReturn().getResponse().getContentAsString());
        if (!"CANCELLED".equals(cancelled.path("status").asText())) throw new AssertionError("queued cancellation is durable");
        var stopped = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", a.path("taskId").asText()))
                .andReturn().getResponse().getContentAsString());
        if (stopped.size() != 1 || !"CANCELLED".equals(stopped.at("/0/status").asText())
                || !"cancelled".equals(stopped.at("/0/failureCode").asText())
                || stopped.at("/0/tokenUsage/modelRequests").asInt(-1) != 0 || stopped.at("/0/lastSequence").asInt(-1) != 0)
            throw new AssertionError("cancelling a queued task must preserve its reason without any send: " + stopped);
        var notices = json.readTree(mvc.perform(get("/ai/tasks/notices")).andReturn().getResponse().getContentAsString());
        if (notices.size() != 1 || !"CANCELLED".equals(notices.get(0).path("status").asText())) throw new AssertionError("offline cancelled task has durable completion notice");
        mvc.perform(post("/ai/tasks/notices/" + a.path("attemptId").asText() + "/ack"));
        mvc.perform(post("/ai/tasks/notices/" + a.path("attemptId").asText() + "/ack"));
        if (json.readTree(mvc.perform(get("/ai/tasks/notices")).andReturn().getResponse().getContentAsString()).size() != 0) throw new AssertionError("acknowledged notice is not redelivered");
        String retry = json.writeValueAsString(Map.of("retryKey", "retry-once", "expectedAttemptId", a.path("attemptId").asText()));
        var retried = json.readTree(mvc.perform(post(path + "/retry").contentType("application/json").content(retry)).andReturn().getResponse().getContentAsString());
        var repeatedRetry = json.readTree(mvc.perform(post(path + "/retry").contentType("application/json").content(retry)).andReturn().getResponse().getContentAsString());
        if (retried.path("attemptNumber").asInt() != 2 || !retried.path("attemptId").equals(repeatedRetry.path("attemptId"))) throw new AssertionError("retry increments attempt once and is idempotent");
        boolean retryConflict = false;
        try {
            mvc.perform(post(path + "/retry").contentType("application/json").content(json.writeValueAsString(Map.of("retryKey", "retry-once", "expectedAttemptId", retried.path("attemptId").asText()))));
        } catch (jakarta.servlet.ServletException expected) { retryConflict = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
        if (!retryConflict) throw new AssertionError("retry key cannot replay a different source attempt");
        boolean conflict = false;
        try { mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("explain", "different"))); }
        catch (jakarta.servlet.ServletException expected) { conflict = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
        if (!conflict) throw new AssertionError("same submission key cannot overwrite changed input");
        var changed = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "new-submit").replace("explain", "different"))).andReturn().getResponse().getContentAsString());
        if (changed.path("taskId").equals(a.path("taskId"))) throw new AssertionError("changed input with fresh submission creates a new task");
        mvc.perform(post(path + "/cancel"));
        mvc.perform(post("/ai/tasks/" + changed.path("taskId").asText() + "/cancel"));
        var bounded = new ArrayList<String>();
        for (int i = 0; i < 20; i++) {
            var accepted = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "bounded-" + i))).andReturn().getResponse().getContentAsString());
            bounded.add("/ai/tasks/" + accepted.path("taskId").asText());
        }
        if (json.readTree(mvc.perform(get("/ai/tasks")).andReturn().getResponse().getContentAsString()).size() != 20) throw new AssertionError("only current owner's bounded active tasks listed");
        boolean boundedReject = false;
        try { mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "bounded-twenty-first"))); }
        catch (jakarta.servlet.ServletException expected) { boundedReject = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
        if (!boundedReject) throw new AssertionError("twenty-first queued task rejected before unbounded admission");
        for (String boundedPath : bounded) mvc.perform(post(boundedPath + "/cancel"));
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            var modelRequest = json.readTree(exchange.getRequestBody());
            if (modelRequest.has("tools")) {
                for (var message : modelRequest.path("messages")) {
                    String content = message.path("content").asText();
                    if ("user".equals(message.path("role").asText()) && content.startsWith("budget-")) budgetSends.merge(content, 1, Integer::sum);
                }
            }
            if (modelRequest.path("messages").toString().contains("Generate business metadata")) {
                byte[] body = "{\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"business answer\"},\"finish_reason\":\"stop\"}]}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try { exchange.getResponseBody().write(body); } finally { exchange.close(); }
                return;
            }
            if (modelRequest.path("messages").toString().contains("rolled-back-acceptance")) rollbackSends.incrementAndGet();
            if (modelRequest.path("messages").toString().contains("legacy-policy")) {
                legacyPolicySends.incrementAndGet(); exchange.sendResponseHeaders(503, -1); exchange.close(); return;
            }
            if (modelRequest.path("messages").toString().contains("policy-snapshot")) {
                policySends.incrementAndGet();
                if (policyFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) { exchange.sendResponseHeaders(503, -1); exchange.close(); return; }
            }
            if (modelRequest.path("messages").toString().contains("follow-background")) {
                String messages = modelRequest.path("messages").toString();
                long questions = java.util.stream.StreamSupport.stream(modelRequest.path("messages").spliterator(), false)
                        .filter(message -> "user".equals(message.path("role").asText()) && "background-question".equals(message.path("content").asText())).count();
                boolean candidate = java.util.stream.StreamSupport.stream(modelRequest.path("messages").spliterator(), false)
                        .anyMatch(message -> "assistant".equals(message.path("role").asText()) && message.path("content").asText().contains("SQL:\nselect 1"));
                followed.set(questions == 1 && messages.contains("durable answer") && candidate);
            }
            if (modelRequest.path("messages").toString().contains("state-save-failure")) { stateSends.incrementAndGet(); failCommit.set(true); }
            if (modelRequest.path("messages").toString().contains("authorized_table") && (modelRequest.path("messages").toString().contains("retain-budget-candidate")
                    || continuationFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0)) {
                exchange.sendResponseHeaders(503, -1); exchange.close(); return;
            }
            boolean needsTool = modelRequest.has("tools") && !modelRequest.path("messages").toString().contains("authorized_table");
            String toolFrame = "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"inspect-1\",\"type\":\"function\",\"function\":{\"name\":\"inspect\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}\n\ndata: [DONE]\n\n";
            String question = modelRequest.path("messages").path(1).path("content").asText();
            if ("background-batch".equals(question)) {
                var firstCall = Map.of("index", 0, "id", "a", "type", "function", "function", Map.of("name", "inspect", "arguments", "{}"));
                var secondCall = Map.of("index", 1, "id", "b", "type", "function", "function", Map.of("name", "inspect", "arguments", "{}"));
                toolFrame = ToolConversationRegression.frame(Map.of("tool_calls", List.of(firstCall, secondCall)), "tool_calls") + "data: [DONE]\n\n";
            }
            if ("background-repeat".equals(question)) needsTool = true;
            byte[] body = (needsTool ? toolFrame : ("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"durable answer\",\"reasoning\":\"administrator-process-only\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n")).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream"); exchange.sendResponseHeaders(200, body.length);
            try { exchange.getResponseBody().write(body); } finally { exchange.close(); }
        });
        server.start();
        Long previous = configuration.setting().getDefaultModelId();
        try {
            var draft = configuration.draft(); var candidate = new io.dataease.api.ai.config.AiConfigDtos.Candidate();
            candidate.setId(draft.id()); candidate.setDraftHandle(draft.draftHandle()); candidate.setName("Task synthetic");
            candidate.setProvider("OPENAI_COMPATIBLE"); candidate.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            candidate.setModelIdentifier("task-model-v1"); candidate.setApiKey("synthetic-key");
            candidate.setTestProof(configuration.testProof(configuration.candidate(candidate, true))); var saved = configuration.save(candidate, true);
            var setting = configuration.setting();
            configuration.saveSettings(new io.dataease.api.ai.config.AiConfigDtos.SettingsChange(setting.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null, configuration.impact("SETTINGS", saved.id() + ":true").token(), null, null, null, null, null, null, null, null, null, null, 1));
            beans.addBean("tasks", tasks);
            beans.addBean("runtime", new AiRuntimeManage(beans.getBeanProvider(io.dataease.api.ai.runtime.AiFeature.class), configuration, policies, keys, transport, json, access, audit));
            var configMvc = MockMvcBuilders.standaloneSetup(new io.dataease.ai.server.AiConfigurationServer(configuration, null)).build();
            var originalScheduling = configuration.querySettings().taskScheduling();
            recovery(configMvc, json, 1, 1);
            var policyTask = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "policy-snapshot").replace("explain", "policy-snapshot"))).andReturn().getResponse().getContentAsString());
            if (!"QUEUED".equals(policyTask.path("status").asText())) throw new AssertionError("policy task remains queued before the worker starts");
            var legacyPolicyTask = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "legacy-policy").replace("explain", "legacy-policy"))).andReturn().getResponse().getContentAsString());
            // Historical queued rows predate recovery snapshots; seed that version boundary before starting workers.
            new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(status -> em.createQuery("update CoreAiTaskAttempt a set a.recoveryJson=null where a.id=:id")
                    .setParameter("id", Long.valueOf(legacyPolicyTask.path("attemptId").asText())).executeUpdate());
            recovery(configMvc, json, 2, 2);
            String relationPath = "/datasource/metadata/11/ai/fixture-relation";
            String semanticPath = "/datasource/metadata/11/ai/fixture-semantic";
            var relationTask = json.readTree(businessMvc.perform(post(relationPath).param("key", "submitted")).andReturn().getResponse().getContentAsString());
            if (!relationTask.equals(json.readTree(businessMvc.perform(get(relationPath).param("key", "submitted")).andReturn().getResponse().getContentAsString())))
                throw new AssertionError("the same operation must recover a queued task");
            failAudit.set(true);
            try {
                businessMvc.perform(post(relationPath).param("key", "audit-unavailable"));
                throw new AssertionError("another operation must not inherit the occupied task");
            } catch (jakarta.servlet.ServletException expected) {
                if (!(expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure busy)
                        || !"task_resource_busy".equals(busy.safeCode())
                        || !Map.of("admission", "REJECTED").equals(busy.getErrorData()))
                    throw new AssertionError("unavailable audit must retain the refusal without a diagnostic number", expected);
            } finally {
                failAudit.set(false);
            }
            com.fasterxml.jackson.databind.JsonNode duplicateTask;
            requestActor.set(2L);
            try {
                var visible = json.readTree(businessMvc.perform(get(relationPath)).andReturn().getResponse().getContentAsString());
                if (!"QUEUED".equals(visible.path("status").asText()) || !relationTask.path("id").equals(visible.path("id"))
                        || visible.path("owned").asBoolean(true)
                        || !businessMvc.perform(get(relationPath).param("key", "submitted")).andReturn().getResponse().getContentAsString().isEmpty()) {
                    throw new AssertionError("second datasource manager sees the active task on opening");
                }
                duplicateTask = json.readTree(businessMvc.perform(post(relationPath)).andReturn().getResponse().getContentAsString());
            } finally {
                requestActor.remove();
            }
            var semanticTask = json.readTree(businessMvc.perform(post(semanticPath)).andReturn().getResponse().getContentAsString());
            if (!"QUEUED".equals(relationTask.path("status").asText()) || !relationTask.path("id").equals(duplicateTask.path("id"))
                    || !"QUEUED".equals(semanticTask.path("status").asText()) || relationTask.path("id").equals(semanticTask.path("id"))) {
                throw new AssertionError("same resource and operation share one claim; distinct operations queue independently");
            }
            if (json.readTree(mvc.perform(get("/ai/tasks")).andReturn().getResponse().getContentAsString()).size() != 2) {
                throw new AssertionError("business tasks do not enter the conversation task list");
            }
            var queuedDemo = seedRetiredTask(em, manager, mvc, json, request, "structure-mutex", "QUEUED");
            var runningDemo = seedRetiredTask(em, manager, mvc, json, request, "sql", "RUNNING");
            var completedDemo = seedRetiredTask(em, manager, mvc, json, request, "sql", "COMPLETED");
            if (json.readTree(mvc.perform(get("/ai/tasks")).andReturn().getResponse().getContentAsString()).size() != 4)
                throw new AssertionError("retired tasks must not block listing the owner's active tasks");
            verifyRetiredTask(em, mvc, json, completedDemo, "COMPLETED");
            budget(configMvc, json, 2);
            var held = submitBudgetTask(mvc, json, request, "budget-accepted");
            var legacy = submitBudgetTask(mvc, json, request, "budget-legacy");
            new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(status -> {
                var row = em.find(io.dataease.ai.dao.entity.CoreAiTaskAttempt.class, legacy.path("attemptId").asLong());
                try {
                    var old = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(row.getRecoveryJson());
                    old.remove("maxModelRequests");
                    row.setRecoveryJson(json.writeValueAsString(old));
                } catch (com.fasterxml.jackson.core.JsonProcessingException failure) {
                    throw new AssertionError(failure);
                }
            });
            budget(configMvc, json, 1);
            var small = submitBudgetTask(mvc, json, request, "budget-new");
            tasks.start();
            verifyRetiredTask(em, mvc, json, queuedDemo, "CANCELLED");
            verifyRetiredTask(em, mvc, json, runningDemo, "INTERRUPTED");
            await(mvc, json, "/ai/tasks/" + held.path("taskId").asText(), "COMPLETED");
            await(mvc, json, "/ai/tasks/" + legacy.path("taskId").asText(), "COMPLETED");
            String smallPath = "/ai/tasks/" + small.path("taskId").asText();
            var limited = await(mvc, json, smallPath, "FAILED");
            if (!"step_limit".equals(limited.path("errorCode").asText())
                    || !Map.of("budget-accepted", 2, "budget-legacy", 2, "budget-new", 1).equals(budgetSends))
                throw new AssertionError("background tool requests use the accepted limit or the legacy default: " + budgetSends);
            budget(configMvc, json, 2);
            mvc.perform(post(smallPath + "/retry").contentType("application/json").content(json.writeValueAsBytes(
                    Map.of("retryKey", "larger-budget", "expectedAttemptId", small.path("attemptId").asText()))));
            var budgetRetry = await(mvc, json, smallPath, "COMPLETED");
            if (budgetRetry.path("attemptNumber").asInt() != 2 || budgetSends.get("budget-new") != 3)
                throw new AssertionError("manual background retry must get a fresh limit and counter");
            budget(configMvc, json, 12);
            System.out.println("PASS background model requests: queued budget 2 sent 2, legacy attempt sent 2 despite current limit 1, new budget 1 sent 1, manual retry budget 2 sent 2");
            var relationDone = await(businessMvc, json, relationPath + "?taskId=" + relationTask.path("id").asText(), "COMPLETED");
            var semanticDone = await(businessMvc, json, semanticPath + "?taskId=" + semanticTask.path("id").asText(), "FAILED");
            if (json.readTree(relationDone.path("summary").asText()).path("written").asInt() != 1
                    || json.readTree(semanticDone.path("summary").asText()).path("written").asInt() != 1
                    || !businessMvc.perform(get(relationPath)).andReturn().getResponse().getContentAsString().isEmpty()) {
                throw new AssertionError("synchronous business writes retain their summary on both terminal paths and release claims");
            }
            requestActor.set(2L);
            try {
                if (!businessMvc.perform(get(relationPath).param("taskId", relationTask.path("id").asText()))
                        .andReturn().getResponse().getContentAsString().isEmpty()
                        || !businessMvc.perform(get(relationPath).param("latest", "true")).andReturn().getResponse().getContentAsString().isEmpty()
                        || !businessMvc.perform(get(relationPath).param("key", "submitted")).andReturn().getResponse().getContentAsString().isEmpty())
                    throw new AssertionError("resource occupancy grants no right to another manager's completed result");
            } finally {
                requestActor.remove();
            }
            requestOrg.set(88L);
            try {
                if (!businessMvc.perform(get(relationPath).param("latest", "true")).andReturn().getResponse().getContentAsString().isEmpty()
                        || !businessMvc.perform(get(relationPath).param("key", "submitted")).andReturn().getResponse().getContentAsString().isEmpty())
                    throw new AssertionError("the original manager cannot recover task results in a different workspace");
            } finally {
                requestOrg.remove();
            }
            System.out.println("PASS datasource managers share active claims but never each other's finished results");
            var legacyPolicy = await(mvc, json, "/ai/tasks/" + legacyPolicyTask.path("taskId").asText(), "FAILED");
            if (legacyPolicy.path("recovery").path("technicalRetries").asInt() != 0 || legacyPolicySends.get() != 1) throw new AssertionError("legacy queued attempts without an acceptance snapshot cannot gain automatic retries: " + legacyPolicy);
            String policyPath = "/ai/tasks/" + policyTask.path("taskId").asText();
            var originalPolicy = await(mvc, json, policyPath, "FAILED");
            if (originalPolicy.path("recovery").path("technicalRetries").asInt() != 1 || policySends.get() != 2) throw new AssertionError("an accepted queued attempt must retain its original recovery policy after settings change: " + originalPolicy);
            recovery(configMvc, json, 0, 0);
            var newPolicyAttempt = json.readTree(mvc.perform(post(policyPath + "/retry").contentType("application/json").content(json.writeValueAsBytes(Map.of("retryKey", "new-policy", "expectedAttemptId", originalPolicy.path("attemptId").asText())))).andReturn().getResponse().getContentAsString());
            var retriedPolicy = await(mvc, json, policyPath, "FAILED");
            if (retriedPolicy.path("recovery").path("technicalRetries").asInt() != 0 || policySends.get() != 3 || newPolicyAttempt.path("attemptNumber").asInt() != 2) throw new AssertionError("only an explicitly new attempt adopts the new zero-retry policy");
            var restoredPolicy = configuration.setting();
            configuration.saveSettings(new io.dataease.api.ai.config.AiConfigDtos.SettingsChange(restoredPolicy.getRowVersion(), true, saved.id(), false, null, 30000, 4096, null, null, null, originalScheduling, new io.dataease.api.ai.config.AiConfigDtos.Recovery(2, 3, 1000), null, null, null, null, null, null, null, null, 1));
            var submitted = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "background"))).andReturn().getResponse().getContentAsString());
            String backgroundPath = "/ai/tasks/" + submitted.path("taskId").asText();
            // A durable task uses its own running slot while the only interactive slot is occupied.
            try (var interactive = admission.enter(configuration.setting())) {
                if (interactive.startedAt() <= 0) throw new AssertionError("expected a running interactive task");
                tasks.start();
                Thread.sleep(1000);
                com.fasterxml.jackson.databind.JsonNode done = null;
                for (int i = 0; i < 200; i++) {
                    done = json.readTree(mvc.perform(get(backgroundPath)).andReturn().getResponse().getContentAsString());
                    if ("COMPLETED".equals(done.path("status").asText())) break;
                    Thread.sleep(25);
                }
                if (!"COMPLETED".equals(done.path("status").asText()) || !"durable answer".equals(done.path("result").path("text").asText())
                        || !"task-model-v1".equals(done.path("modelIdentifier").asText())) throw new AssertionError("detached durable completion with a pinned model and a background slot: " + done);
            }
            var origin = json.readTree(chatMvc.perform(post("/ai/conversations").contentType("application/json").content("{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"editor\",\"sql\":\"select 1\"}")).andReturn().getResponse().getContentAsString());
            String originRequest = request.replace("same-submit", "origin-task").replace("\"text\":\"explain\"", "\"text\":\"background-question\",\"origin\":{\"sessionId\":\"" + origin.path("sessionId").asText() + "\",\"contextVersion\":\"" + origin.path("contextVersion").asText() + "\"}");
            var linked = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(originRequest)).andReturn().getResponse().getContentAsString());
            String linkedPath = "/ai/tasks/" + linked.path("taskId").asText();
            await(mvc, json, linkedPath, "COMPLETED");
            mvc.perform(post("/ai/tasks/notices/" + linked.path("attemptId").asText() + "/ack"));
            var received = mvc.perform(post(linkedPath + "/conversation").contentType("application/json").content("{\"sessionId\":\"" + origin.path("sessionId").asText() + "\",\"contextVersion\":\"" + origin.path("contextVersion").asText() + "\"}")).andReturn().getResponse();
            if (received.getStatus() != 200) throw new AssertionError("still open original conversation accepts background result independently of notice acknowledgement");
            mvc.perform(post(linkedPath + "/conversation").contentType("application/json").content("{\"sessionId\":\"" + origin.path("sessionId").asText() + "\",\"contextVersion\":\"" + origin.path("contextVersion").asText() + "\"}"));
            boolean originDenied = false;
            try { mvc.perform(post(linkedPath + "/conversation").contentType("application/json").content("{\"sessionId\":\"other-session\",\"contextVersion\":\"other-version\"}")); }
            catch (jakarta.servlet.ServletException expected) { originDenied = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
            if (!originDenied) throw new AssertionError("client cannot redirect a completed result into another conversation");
            var follow = json.readTree(chatMvc.perform(post("/ai/conversations/" + origin.path("sessionId").asText() + "/executions").contentType("application/json").content("{\"contextVersion\":\"" + origin.path("contextVersion").asText() + "\",\"text\":\"follow-background\"}")).andReturn().getResponse().getContentAsString());
            await(chatMvc, json, "/ai/conversations/" + origin.path("sessionId").asText() + "/executions/" + follow.path("executionId").asText() + "/events", "COMPLETED");
            if (!followed.get()) throw new AssertionError("follow-up model prompt contains original background request and legal result");
            chatMvc.perform(delete("/ai/conversations/" + origin.path("sessionId").asText()));
            boolean closedDenied = false;
            try { mvc.perform(post(linkedPath + "/conversation").contentType("application/json").content("{\"sessionId\":\"" + origin.path("sessionId").asText() + "\",\"contextVersion\":\"" + origin.path("contextVersion").asText() + "\"}")); }
            catch (jakarta.servlet.ServletException expected) { closedDenied = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
            if (!closedDenied) throw new AssertionError("closed conversation is never recreated from persisted task");
            int beforeTools = executed.get();
            toolsOn.set(true);
            budget(configMvc, json, 2);
            var retain = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(request);
            retain.put("submissionKey", "retain-budget-candidate").put("text", "budget-retain").put("sql", "retain-budget-candidate");
            var accepted = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json")
                    .content(json.writeValueAsBytes(retain))).andReturn().getResponse().getContentAsString());
            var retained = await(mvc, json, "/ai/tasks/" + accepted.path("taskId").asText(), "COMPLETED");
            if (!"select 1".equals(retained.at("/result/sql").asText()) || budgetSends.get("budget-retain") != 2)
                throw new AssertionError("Last-send 503 must deliver the already validated candidate using exactly two model requests");
            budget(configMvc, json, 12);
            for (var failure : Map.of("background-batch", "tool_batch_limit", "background-repeat", "duplicate_tool_call",
                    "oversized-result", "tool_result_limit").entrySet()) {
                int before = executed.get();
                var input = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(request);
                input.put("submissionKey", failure.getKey()).put("text", failure.getKey()).put("sql", failure.getKey());
                var rejected = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json")
                        .content(json.writeValueAsBytes(input))).andReturn().getResponse().getContentAsString());
                var terminal = await(mvc, json, "/ai/tasks/" + rejected.path("taskId").asText(), "FAILED");
                if (!failure.getValue().equals(terminal.path("errorCode").asText())
                        || executed.get() - before != ("background-batch".equals(failure.getKey()) ? 0 : 1))
                    throw new AssertionError("Background tool protocol must identify the actual boundary: " + terminal);
            }
            beforeTools = executed.get();
            var withTools = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "with-tools"))).andReturn().getResponse().getContentAsString());
            var toolResult = await(mvc, json, "/ai/tasks/" + withTools.path("taskId").asText(), "COMPLETED");
            if (executed.get() - beforeTools != 1 || !"durable answer".equals(toolResult.path("result").path("text").asText())) throw new AssertionError("trusted task executes actual authorized tool and correlated continuation");
            toolFailures.set(1);
            var safeToolRetry = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "safe-tool-retry"))).andReturn().getResponse().getContentAsString());
            var safeToolResult = await(mvc, json, "/ai/tasks/" + safeToolRetry.path("taskId").asText(), "COMPLETED");
            if (safeToolResult.path("recovery").path("technicalRetries").asInt() != 1 || safeToolResult.path("executionId").asText().isBlank()) throw new AssertionError("trusted readonly tool retry shares attempt count and safe execution projection");
            int beforeSharedRetries = executed.get();
            toolFailures.set(2); continuationFailures.set(2);
            var sharedRetry = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "shared-attempt-retries"))).andReturn().getResponse().getContentAsString());
            var sharedRetryResult = await(mvc, json, "/ai/tasks/" + sharedRetry.path("taskId").asText(), "FAILED");
            if (sharedRetryResult.path("recovery").path("technicalRetries").asInt() != 3 || executed.get() - beforeSharedRetries != 3)
                throw new AssertionError("technical model/tool retries share attempt limit three and never replay completed tool work: " + sharedRetryResult);
            uncertain.set(true);
            var unsafe = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "uncertain-write"))).andReturn().getResponse().getContentAsString());
            String unsafePath = "/ai/tasks/" + unsafe.path("taskId").asText();
            var unsafeResult = await(mvc, json, unsafePath, "FAILED");
            boolean unsafeDenied = false;
            try { mvc.perform(post(unsafePath + "/retry").contentType("application/json").content(json.writeValueAsBytes(Map.of("retryKey", "do-not-replay", "expectedAttemptId", unsafeResult.path("attemptId").asText())))); }
            catch (jakarta.servlet.ServletException expected) { unsafeDenied = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
            if (!unsafeDenied) throw new AssertionError("an unknown tool side effect must deny manual blind replay");
            uncertain.set(false);
            sceneAllowed.set(false);
            if (json.readTree(mvc.perform(get("/ai/tasks/notices")).andReturn().getResponse().getContentAsString()).size() != 0) throw new AssertionError("revoked resource notices are withheld");
            boolean deniedResult = false;
            try { mvc.perform(get("/ai/tasks/" + withTools.path("taskId").asText())); }
            catch (jakarta.servlet.ServletException expected) { deniedResult = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
            if (!deniedResult) throw new AssertionError("revoked resource cannot be read through task API");
            var cancelledCompleted = json.readTree(mvc.perform(post("/ai/tasks/" + withTools.path("taskId").asText() + "/cancel")).andReturn().getResponse().getContentAsString());
            if (!cancelledCompleted.path("result").isNull() || !cancelledCompleted.path("resourceName").isNull()) throw new AssertionError("cancellation cannot disclose a completed result or resource after READ revocation");
            sceneAllowed.set(true);
            // Explicit isolated expired sample: ordinary result/notice APIs must reject before cleanup runs.
            new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(status ->
                    em.createQuery("update CoreAiTaskAttempt a set a.deliveryExpiresAt=:expired where a.id=:id")
                            .setParameter("expired", System.currentTimeMillis() - 1).setParameter("id", toolResult.path("attemptId").asLong()).executeUpdate());
            boolean expiredDenied = false;
            try { mvc.perform(get("/ai/tasks/" + withTools.path("taskId").asText())); }
            catch (jakarta.servlet.ServletException expected) { expiredDenied = expected.getCause() instanceof io.dataease.ai.support.AiErrors.Failure; }
            if (!expiredDenied) throw new AssertionError("expired business result rejected at read boundary before physical cleanup");
            var pendingNotices = json.readTree(mvc.perform(get("/ai/tasks/notices")).andReturn().getResponse().getContentAsString());
            for (var notice : pendingNotices) if (notice.path("attemptId").equals(toolResult.path("attemptId"))) throw new AssertionError("expired notice cannot be delivered");
            String safe = pendingNotices.toString();
            if (safe.contains("ownerJson") || safe.contains("fence") || safe.contains("explain") || safe.contains("durable answer")) throw new AssertionError("ordinary notices expose only safe delivery projection");
            var evidence = json.readTree(mvc.perform(get("/ai/audit/" + toolResult.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (!evidence.toString().contains("administrator-process-only") || !evidence.toString().contains("authorized_table")) throw new AssertionError("background actual model and tool outputs are audited");
            long auditedTools = java.util.stream.StreamSupport.stream(evidence.path("entries").spliterator(), false).filter(entry -> "TOOL".equals(entry.path("kind").asText())).count();
            if (auditedTools < 1 || !evidence.path("taskId").asText().equals(toolResult.path("taskId").asText()) || toolResult.toString().contains("administrator-process-only") || toolResult.toString().contains("requestBody")) throw new AssertionError("task correlation and ordinary task/audit isolation");
            failAudit.set(true);
            var auditFailure = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "audit-save-failure").replace("explain", "audit-save-failure"))).andReturn().getResponse().getContentAsString());
            var auditSuccess = await(mvc, json, "/ai/tasks/" + auditFailure.path("taskId").asText(), "COMPLETED");
            if (!"durable answer".equals(auditSuccess.path("result").path("text").asText())) throw new AssertionError("pure audit transaction failure cannot roll back task/result success");
            failAudit.set(false);
            var stateFailure = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "state-save-failure").replace("explain", "state-save-failure"))).andReturn().getResponse().getContentAsString());
            String statePath = "/ai/tasks/" + stateFailure.path("taskId").asText();
            for (int i = 0; i < 200 && !failCommit.get(); i++) Thread.sleep(25);
            if (!failCommit.get()) throw new AssertionError("controlled commit failure reached actual model completion");
            // Failed terminal commits must keep the execution slot and its lease alive.
            String pendingLease = em.createQuery("select a.nodeId from CoreAiTaskAttempt a where a.taskId=:task", String.class)
                    .setParameter("task", stateFailure.path("taskId").asLong()).getSingleResult();
            long pendingHeartbeat = em.find(CoreAiTaskNode.class, pendingLease).getHeartbeatAt();
            Thread.sleep(2200);
            if (em.find(CoreAiTaskNode.class, pendingLease).getHeartbeatAt() <= pendingHeartbeat)
                throw new AssertionError("terminal commit failure must not suspend the execution heartbeat");
            int sentBeforeRecovery = stateSends.get();
            var notSaved = json.readTree(mvc.perform(get(statePath)).andReturn().getResponse().getContentAsString());
            if ("COMPLETED".equals(notSaved.path("status").asText()) || !notSaved.path("result").isNull()) throw new AssertionError("uncommitted result must never be delivered as success");
            failCommit.set(false);
            await(mvc, json, statePath, "FAILED");
            if (stateSends.get() != sentBeforeRecovery) throw new AssertionError("terminal persistence recovery cannot rerun model work");
            long acceptedBefore = em.createQuery("select count(t) from CoreAiTask t", Long.class).getSingleResult();
            failCommit.set(true);
            boolean rolledBack = false;
            try { mvc.perform(post("/ai/tasks").contentType("application/json").content(request.replace("same-submit", "rolled-back-acceptance").replace("explain", "rolled-back-acceptance"))); }
            catch (jakarta.servlet.ServletException expected) { rolledBack = expected.getCause() instanceof org.springframework.transaction.TransactionSystemException; }
            finally { failCommit.set(false); }
            if (!rolledBack) throw new AssertionError("acceptance reached the controlled transaction commit failure");
            Thread.sleep(1800);
            if (em.createQuery("select count(t) from CoreAiTask t", Long.class).getSingleResult() != acceptedBefore || rollbackSends.get() != 0)
                throw new AssertionError("rolled-back acceptance cannot survive or run through wakeup/fallback discovery");
            System.out.println("PASS acceptance rollback creates neither durable task nor model request after fallback discovery");
        } finally {
            failCommit.set(false);
            conversations.destroy(); tasks.destroy(); transport.close(); audit.close(); server.stop(0);
            var setting = configuration.setting();
            configuration.saveSettings(new io.dataease.api.ai.config.AiConfigDtos.SettingsChange(setting.getRowVersion(), true, previous, false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", previous + ":true").token()));
        }
        System.out.println("PASS task HTTP acceptance/idempotency, retry source binding, exact IDs, background capacity/text/tools, revoked result/cancel isolation, repeated terminal commit failure recovery without model rerun");
    }
}
