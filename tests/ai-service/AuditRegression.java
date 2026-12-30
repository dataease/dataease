package io.dataease.ai;

import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.audit.AiAuditNames;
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
import io.dataease.ai.security.identity.AiOwnerContext;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.audit.AiAuditResources;
import io.dataease.dataset.manage.DatasetGroupManage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.dataease.api.ai.audit.AiAuditApi.FailedItem;
import io.dataease.api.ai.audit.AiAuditApi.TaskDiagnostics;
import io.dataease.api.ai.config.AiConfigDtos.*;
import io.dataease.api.ai.runtime.AiFeature;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.api.permissions.org.api.OrgApi;
import io.dataease.api.permissions.org.vo.OrgPageVO;
import io.dataease.api.permissions.user.api.UserApi;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.model.BusiNodeVO;
import jakarta.persistence.*;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

/** Real public dialogue/model HTTP and isolated audit observations; synthetic business resource. */
public final class AuditRegression {
    private static final long BATCH_NAME_BASE = 10000L;
    private static final int BATCH_NAME_ROWS = 2205;
    private record AuditScopeCheck(Set<Long> candidates, Object transaction) { }

    public static void run(AiConfigurationManage configuration, CoreAiOrgPolicyRepository policies, AiSecrets keys,
            AiAdmission admission, AiAccess access, EntityManager em, PlatformTransactionManager manager,
            JdbcTemplate jdbc, EntityManagerFactory factory) throws Exception {
        var json = new ObjectMapper();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mode = new java.util.concurrent.atomic.AtomicReference<String>("normal");
        var replies = new java.util.concurrent.ConcurrentLinkedQueue<Reply>();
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
            Reply reply = replies.poll();
            if (reply != null) {
                if (reply.type() != null) exchange.getResponseHeaders().set("Content-Type", reply.type());
                exchange.sendResponseHeaders(reply.status(), 0);
                try {
                    if (reply.delayMillis() > 0) Thread.sleep(reply.delayMillis());
                    exchange.getResponseBody().write(reply.body().getBytes(StandardCharsets.UTF_8));
                    exchange.getResponseBody().flush();
                    if (reply.closeGate() != null) waitFor(reply.closeGate());
                } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
                finally { exchange.close(); }
                return;
            }
            if ("idle-native".equals(mode.get())) {
                try { Thread.sleep(6300); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            }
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
            if ("usage".equals(mode.get())) body = body.replace("data: [DONE]", """
                    data: {"choices":[],"usage":{"prompt_tokens":0,"prompt_tokens_details":{"cached_tokens":0}}}

                    data: {"choices":[],"usage":{"completion_tokens":3,"completion_tokens_details":{"reasoning_tokens":2}}}

                    data: {"choices":[],"usage":{"total_tokens":3,"completion_tokens_details":{"audio_tokens":0}}}

                    data: {"choices":[],"usage":{"prompt_tokens":null}}

                    data: {"choices":[],"usage":{}}

                    data: [DONE]""");
            if ("usage-extra".equals(mode.get())) body = body.replace("data: [DONE]",
                    "data: {\"choices\":[],\"usage\":{\"vendor\":\"synthetic-audit-secret\"}}\n\ndata: [DONE]");
            if ("usage-large".equals(mode.get())) body = body.replace("data: [DONE]",
                    "data: {\"choices\":[],\"usage\":{\"total_tokens\":7,\"vendor\":\"" + "x".repeat(4000) + "\"}}\n\ndata: [DONE]");
            if ("oversized".equals(mode.get())) {
                byte[] error = ("{\"error\":{\"message\":\"" + "x".repeat(AiAuditManage.MAX_BODY) + "\"}}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(400, error.length);
                try { exchange.getResponseBody().write(error); } finally { exchange.close(); }
                return;
            }
            if ("slow".equals(mode.get())) body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"cancelled-partial\"},\"finish_reason\":null}]}\n\n";
            if ("echo".equals(mode.get())) body = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"hello synthetic-audit-\"},\"finish_reason\":null}]}\n\ndata: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"secret goodbye\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
            if ("invalid-json".equals(mode.get())) body = "{\"unexpected\":\"invalid-private-payload synthetic-audit-secret\"}";
            if (Set.of("native", "idle-native").contains(mode.get())) body = "{\"id\":\"native-audit\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"native-answer\"},\"finish_reason\":\"stop\"}]}";
            exchange.getResponseHeaders().set("Content-Type", Set.of("invalid-json", "native", "idle-native").contains(mode.get()) ? "application/json" : "text/event-stream");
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
            var unused = configuration.detail(settings.getDefaultModelId());
            configuration.saveSettings(new SettingsChange(settings.getRowVersion(), true, model.id(), false, 60, 30000, 4096, 5, 2, configuration.impact("SETTINGS", model.id() + ":true").token()));
            configuration.action(unused.id(), new ModelAction(unused.rowVersion(), false,
                    configuration.impact("DISABLE", unused.id().toString()).token()), false);
            var admissionErrors = List.of("key_unavailable", "configuration_unavailable", "policy_blocked", "input_limit");
            AiConversationScene scene = new AiConversationScene() {
                public String code() { return "visualization-read"; }
                public List<Resource> resources() { return List.of(new Resource("11", "Synthetic")); }
                public Context resolve(String id, String sql) { return new Context(id, "Synthetic", "v1", "trusted-context:" + sql); }
                public void authorize(Context context) {
                    if (admissionErrors.contains(mode.get())) throw AiErrors.error(mode.get());
                }
                public List<AiToolProtocol.Definition> tools() {
                    if ("text-only".equals(mode.get())) return List.of();
                    return List.of(new AiToolProtocol.Definition("read_synthetic", "Read a synthetic business result", Map.of()));
                }
                public String execute(Context context, String name, Map<String, String> arguments) {
                    return "{\"status\":\"INVALID\",\"code\":\"audit-invalid-input\"}";
                }
            };
            var beans = new StaticListableBeanFactory(); beans.addBean("scene", scene);
            for (String editor : List.of("dataset-sql", "dataset-calc-field")) beans.addBean(editor, new AiConversationScene() {
                public String code() { return editor; }
                public boolean editorConversation() { return true; }
                public List<Resource> resources() { return scene.resources(); }
                public Context resolve(String id, String sql) { return scene.resolve(id, sql); }
                public void authorize(Context context) {
                    if (!"dataset-editor".equals(mode.get())) throw AiErrors.modelConflict("model_disabled");
                }
            });
            beans.addBean("nativeAudit", new AiFeature() {
                public String code() { return "native-audit"; }
                public void authorize(io.dataease.api.ai.runtime.AiExecutionContext context) { }
                public void authorizeInput(io.dataease.api.ai.runtime.AiExecutionContext context, org.springframework.ai.chat.prompt.Prompt prompt) { }
            });
            var conversations = new AiConversationManage(beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access);
            beans.addBean("conversation", conversations);
            var decision = new java.util.concurrent.atomic.AtomicReference<Boolean>(true);
            var readRevoked = new java.util.concurrent.atomic.AtomicBoolean();
            var deniedDataset = new java.util.concurrent.atomic.AtomicReference<BusiPerCheckDTO>();
            var resourceChecks = new java.util.concurrent.atomic.AtomicInteger();
            var checkedTarget = new java.util.concurrent.atomic.AtomicReference<Long>();
            var restriction = new java.util.concurrent.atomic.AtomicReference<Set<Long>>();
            var checkedScopes = new ArrayList<AuditScopeCheck>();
            var afterScope = new java.util.concurrent.atomic.AtomicReference<Runnable>();
            var auth = (io.dataease.api.permissions.auth.api.InteractiveAuthApi) java.lang.reflect.Proxy.newProxyInstance(AuditRegression.class.getClassLoader(),
                    new Class[]{io.dataease.api.permissions.auth.api.InteractiveAuthApi.class}, (proxy, method, args) -> {
                        if (method.getName().equals("aiAuditOrganizations")) {
                            var candidates = new HashSet<Long>();
                            var allowed = new HashSet<Long>();
                            for (var scope : (Set<?>) args[3]) {
                                Long target = (Long) scope;
                                candidates.add(target);
                                if (restriction.get() != null && target != null ? restriction.get().contains(target) : decision.get()) {
                                    allowed.add(target);
                                }
                            }
                            checkedScopes.add(new AuditScopeCheck(candidates,
                                    org.springframework.transaction.support.TransactionSynchronizationManager.getResource(factory)));
                            var revoke = afterScope.getAndSet(null);
                            if (revoke != null) revoke.run();
                            return allowed;
                        }
                        if (method.getName().equals("checkAiAuditAccess")) {
                            Long target = (Long) args[3];
                            checkedTarget.set(target);
                            return restriction.get() != null && target != null ? restriction.get().contains(target) : decision.get();
                        }
                        // Exercise the older extension's individual checks in the revoked datasource case.
                        if (method.getName().equals("readableAiAuditResources") && !readRevoked.get()) {
                            resourceChecks.incrementAndGet();
                            var denied = deniedDataset.get();
                            if (denied == null || args[0] != denied.getBusiEnum() || denied.getAuthEnum() != AuthEnum.READ)
                                return args[1];
                            var allowed = new HashSet<>((Set<?>) args[1]);
                            allowed.remove(denied.getId());
                            return allowed;
                        }
                        if (method.getName().equals("checkAuth")) {
                            var request = (BusiPerCheckDTO) args[0];
                            resourceChecks.incrementAndGet();
                            // Outside the session's organization another role would grant MANAGE.
                            boolean denied = request.equals(deniedDataset.get()) && AiOwnerContext.active(access.capture().actor());
                            if (denied || readRevoked.get() && request.getId().equals(11L)) {
                                throw new DEException(50001, "Legacy resource authorization error").causedBy(
                                        DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden"));
                            }
                            return null;
                        }
                        if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                        return null;
                    });
            var authorization = new StaticListableBeanFactory(); authorization.addBean("auth", auth);
            var auditAccess = new SyntheticAccess(authorization.getBeanProvider(io.dataease.api.permissions.auth.api.InteractiveAuthApi.class), null) {
                public Identity capture() {
                    var current = access.capture();
                    return switch (mode.get()) {
                        case "community-admin", "community-user" -> new Identity("community-admin".equals(mode.get()) ? 1L : 2L,
                                null, null, new AiDeploymentMode.State(AiDeploymentMode.Mode.COMMUNITY, "test-community"));
                        case "records-reader" -> new Identity(101L, 29L, null, current.deployment());
                        default -> current;
                    };
                }
                public void verify(Identity identity, boolean configurationAccess) {
                    if (configurationAccess && "records-reader".equals(mode.get())) throw AiErrors.error("forbidden");
                    access.verify(identity, configurationAccess);
                }
                public AiDeploymentMode.State mode() { return access.mode(); }
            };
            var auditManager = new org.springframework.orm.jpa.JpaTransactionManager(factory) {
                @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {
                    if ("audit-offline".equals(mode.get())) throw new IllegalStateException("Synthetic audit outage");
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
            jdbc.execute("create table core_datasource(id bigint primary key)");
            jdbc.execute("create table core_dataset_group(id bigint primary key, node_type varchar(50))");
            jdbc.execute("create table per_busi_resource(id bigint primary key, rt_id int, leaf boolean, org_root boolean)");
            jdbc.update("insert into core_datasource values (11)");
            var folder = datasource(85L, "Sales");
            folder.setLeaf(false);
            folder.setChildren(List.of(datasource(9007199254740993L, "Orders")));
            var names = auditNames(em, auditAccess, authorization, folder);
            org.springframework.test.util.ReflectionTestUtils.setField(conversations, "auditResources", authorization.getBean(AiAuditResources.class));
            var audit = new AiAuditManage(em, auditManager, auditAccess, auditJson, names);
            var migration = new io.dataease.listener.sql.AiAuditInit(jdbc, factory, em, manager); migration.execute(); migration.execute();
            var tasks = new io.dataease.ai.engine.task.AiTaskManage(em, manager,
                    beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access, json);
            beans.addBean("tasks", tasks);
            var runtime = new AiRuntimeManage(beans.getBeanProvider(AiFeature.class), configuration, policies, keys, transport, json, access, audit);
            beans.addBean("runtime", runtime);
            var mvc = MockMvcBuilders.standaloneSetup(new AiConversationServer(conversations),
                            new io.dataease.ai.server.AiAuditServer(audit), new io.dataease.ai.server.AiConfigurationServer(configuration, null),
                            new io.dataease.ai.server.AiTaskServer(tasks), new io.dataease.ai.server.AiAvailabilityServer(access, runtime))
                    .setControllerAdvice(new io.dataease.exception.GlobalExceptionHandler())
                    .addFilters(new io.dataease.filter.RequestIdFilter(), new io.dataease.ai.audit.AiDiagnosticRequest()).build();
            var currentModels = new HashSet<JsonNode>();
            for (var configured : List.of(model, unused)) {
                currentModels.add(json.createObjectNode().put("id", configured.id().toString())
                        .put("label", configured.name()).put("modelIdentifier", configured.modelIdentifier()));
            }
            mode.set("records-reader");
            var empty = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString());
            if (empty.path("total").asLong(-1) != 0 || !modelOptions(empty).equals(currentModels)
                    || !empty.at("/options/modelIdentifiers").equals(json.createArrayNode()))
                throw new AssertionError("Without audit rows, readers must see only the ID, name and identifier of every current model");
            decision.set(false);
            denied(mvc, "/ai/audit");
            decision.set(true);
            mode.set("normal");
            var retention = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            retention.put("expectedVersion",retention.path("rowVersion").asLong()); retention.putObject("retention").put("auditDays",45).put("deliveryDays",7);
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(retention))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("configured audit retention through public settings API");
            for (String code : admissionErrors) {
                mode.set(code);
                for (String contract : List.of("2", "1")) {
                    var denied = mvc.perform(post("/ai/conversations").contentType("application/json")
                            .header("X-DE-Error-Contract", contract).content(json.writeValueAsBytes(Map.of("scene", "visualization-read",
                                    "resourceId", "11", "editorId", "admission", "sql", ""))))
                            .andReturn().getResponse();
                    var error = json.readTree(denied.getContentAsByteArray());
                    if (denied.getStatus() != 500 || error.path("code").asInt() != 500 || sends.get() != 0
                            || !Objects.equals("2".equals(contract) ? "i18n_ai_" + code : null, error.path("messageKey").textValue()))
                        throw new AssertionError("Explicit refusal must be recognizable without a receipt lookup: " + code + " " + error);
                }
            }
            verifyRefusal(mvc, json, jdbc, mode, decision, restriction);
            verifyLegacyDiagnostics(mvc, json, jdbc, restriction);
            mode.set("text-only");
            verifyStreamDiagnostics(mvc, json, replies);
            mode.set("normal");
            verifyStreamDiagnostics(mvc, json, replies);
            verifyProviderDiagnostics(mvc, json, replies, sends);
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
            retention.put("expectedVersion", retention.path("rowVersion").asLong()).put("interactiveTimeoutSeconds", 10);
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
            if (!"execution_timeout".equals(last.path("error").asText()) || last.path("modelRequests").asInt(-1) != 0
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
            retention.put("expectedVersion", retention.path("rowVersion").asLong()).put("interactiveTimeoutSeconds", 60)
                    .put("modelIdleTimeoutSeconds", 5);
            mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(retention)));
            verifyOpenResponses(mvc, json, replies, sends);
            var slowPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            slowPolicy.put("expectedVersion", slowPolicy.path("rowVersion").asLong());
            slowPolicy.withObjectProperty("recovery").put("stepRetries", 0);
            mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(slowPolicy)));
            for (int status : List.of(500, 502, 503, 504)) {
                replies.add(new Reply(status, "text/html", "private-payload"));
                var details = failedSummary(mvc, json, status == 504 ? "provider_gateway_timeout" : "provider_unavailable", 1).path("taskDiagnostics");
                if (details.path("httpStatus").asInt() != status || details.hasNonNull("providerCode"))
                    throw new AssertionError("Unparsable errors retain the actual server response status");
            }
            mode.set("idle-native");
            var savedRequest = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(new org.springframework.web.context.request.ServletRequestAttributes(new org.springframework.mock.web.MockHttpServletRequest()));
            try {
                var slow = runtime.current("native-audit", new io.dataease.api.ai.runtime.AiDataScope("owned-native", "v1", null, false, null));
                try { runtime.current(slow).call("slow non-streaming response"); throw new AssertionError("Non-streaming idle deadline was ignored"); }
                catch (AiErrors.Failure expiredCall) { if (!"model_idle_timeout".equals(expiredCall.safeCode())) throw expiredCall; }
                var summary = json.readTree(mvc.perform(get("/ai/audit/" + slow.executionId() + "/summary")).andReturn().getResponse().getContentAsString());
                if (!"model_idle_timeout".equals(summary.path("failureCode").asText()) || summary.at("/tokenUsage/modelRequests").asInt() != 1)
                    throw new AssertionError("One real idle request and its failure must be queryable: " + summary);
            } finally { org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(savedRequest); }
            slowPolicy = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            slowPolicy.put("expectedVersion", slowPolicy.path("rowVersion").asLong()).put("modelIdleTimeoutSeconds", 180);
            slowPolicy.withObjectProperty("recovery").put("stepRetries", 2);
            mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(slowPolicy)));
            mode.set("native");
            var previousRequest = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(new org.springframework.web.context.request.ServletRequestAttributes(new org.springframework.mock.web.MockHttpServletRequest()));
            String nativeExecution;
            io.dataease.api.ai.runtime.AiExecutionContext nativeContext;
            int beforeNative = sends.get();
            try {
                var context = runtime.current("native-audit", new io.dataease.api.ai.runtime.AiDataScope("owned-native", "v1", null, false, null));
                nativeContext = context;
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
            var response = invoke(mvc, json, "audit-editor");
            String execution = response.path("executionId").asText();
            var waitingSummary = json.readTree(mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getContentAsString());
            if (!"QUEUED".equals(response.path("status").asText()) || !"QUEUED".equals(waitingSummary.path("status").asText())
                    || waitingSummary.hasNonNull("runStartedAt") || waitingSummary.path("startedAt").asLong() != response.path("acceptedAt").asLong())
                throw new AssertionError("Admission, including an unsent waiting attempt, must be traceable");
            nativeContext.close();
            for (int index = 0; index < 200; index++) {
                var events = json.readTree(mvc.perform(get("/ai/conversations/" + response.path("sessionId").asText() + "/executions/" + execution + "/events").param("after", "0")).andReturn().getResponse().getContentAsString());
                if ("COMPLETED".equals(events.path("status").asText())) break;
                Thread.sleep(20);
            }
            var finishedSummary = json.readTree(mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getContentAsString());
            if (finishedSummary.path("runStartedAt").asLong() <= finishedSummary.path("startedAt").asLong()
                    || finishedSummary.path("durationMillis").asLong() != finishedSummary.path("finishedAt").asLong() - response.path("acceptedAt").asLong())
                throw new AssertionError("Audit elapsed time omitted waiting or lost the actual start");
            var detail = mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse();
            if (detail.getStatus() != 200) throw new AssertionError("administrator can inspect persisted actual execution audit via HTTP, got " + detail.getStatus());
            var evidence = json.readTree(detail.getContentAsString());
            if (evidence.path("retentionExpiresAt").asLong()-evidence.path("finishedAt").asLong() != java.util.concurrent.TimeUnit.DAYS.toMillis(45)) throw new AssertionError("actual model HTTP execution uses configured independent audit retention");
            if (!evidence.toString().contains("internal-process") || !evidence.toString().contains("audit-question") || !evidence.toString().contains("trusted-context:select 1"))
                throw new AssertionError("audit keeps actual complete input and vendor output, including process");
            if (evidence.toString().contains("synthetic-audit-secret")) throw new AssertionError("system credential entered audit");
            if (!"visualization-read:11@v1".equals(evidence.path("resourceReference").asText())) throw new AssertionError("audit preserves actual authorized business resource, not a session lookup key");
            if (!evidence.path("taskId").equals(response.path("taskId")) || !evidence.path("attemptId").equals(response.path("attemptId"))
                    || evidence.path("entries").size() != 1 || !evidence.path("entries").get(0).path("usageJson").isNull()) throw new AssertionError("trusted attempt coordinates and unknown provider usage");
            var list = mvc.perform(get("/ai/audit")).andReturn().getResponse();
            if (list.getStatus() != 200) throw new AssertionError("Administrator can browse recent AI audit executions through HTTP");
            var pageOfExecutions = json.readTree(list.getContentAsString());
            int listed = pageOfExecutions.path("items").findValuesAsText("executionId").indexOf(execution);
            if (listed < 0 || pageOfExecutions.toString().contains("audit-question"))
                throw new AssertionError("Recent audit list must contain the actual attempt without request evidence: " + pageOfExecutions);
            var uncalled = json.readTree(mvc.perform(get("/ai/audit").param("modelId", unused.id().toString()))
                    .andReturn().getResponse().getContentAsString());
            if (uncalled.path("total").asLong(-1) != 0 || !uncalled.path("items").isEmpty() || !modelOptions(uncalled).equals(currentModels))
                throw new AssertionError("Selecting a disabled model with no calls must return no rows and preserve the model options");
            var match = assertDiagnosticMatch(mvc, json, execution, execution);
            var summary = json.readTree(mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getContentAsString());
            if (!"Audit fixture".equals(summary.path("modelName").asText()) || !"audit-model".equals(summary.path("modelIdentifier").asText())
                    || !summary.equals(pageOfExecutions.path("items").get(listed)) || !summary.equals(match))
                throw new AssertionError("List, summary and lookup must agree on the current model name and recorded identifier: " + summary);
            if (!execution.equals(summary.path("executionId").asText()) || !"COMPLETED".equals(summary.path("status").asText())
                    || !"visualization-read:11@v1".equals(summary.path("resourceReference").asText()) || !summary.path("entries").isMissingNode())
                throw new AssertionError("Execution summary contains contextual metadata without body evidence: " + summary);
            mvc.perform(delete("/ai/conversations/" + response.path("sessionId").asText()));
            if (mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getStatus() != 200) throw new AssertionError("closing a chat preserves audit without recovering chat");
            var off = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            off.put("expectedVersion", off.path("rowVersion").asLong()); off.put("enabled", false);
            off.put("impactToken", json.readTree(mvc.perform(get("/ai/settings/impact").param("defaultModelId", off.path("defaultModelId").asText()).param("enabled", "false")).andReturn().getResponse().getContentAsString()).path("token").asText());
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(off))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("public AI shutdown accepted");
            var unavailable = json.readTree(mvc.perform(get("/ai/availability")).andReturn().getResponse().getContentAsString());
            if (unavailable.path("available").asBoolean(true) || !"disabled".equals(unavailable.path("reason").asText()))
                throw new AssertionError("Availability identifies the disabled service: " + unavailable);
            if (mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getStatus() != 200) throw new AssertionError("AI shutdown must preserve independent authorized administrator audit detail");
            var disabledList = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString());
            if (!disabledList.path("items").findValuesAsText("executionId").contains(execution)
                    || mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getStatus() != 200)
                throw new AssertionError("AI shutdown must preserve authorized list and summary");
            var on = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
            on.put("expectedVersion", on.path("rowVersion").asLong()); on.put("enabled", true);
            if (mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(on))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("public AI reopen accepted");

            mode.set("partial");
            var prefixed = MockMvcBuilders.standaloneSetup(new AiConversationServer(conversations))
                    .setCustomHandlerMapping(() -> {
                        var mapping = new org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping();
                        mapping.setPathPrefixes(Map.of("/de2api", type -> true));
                        return mapping;
                    })
                    .addFilters(new io.dataease.filter.RequestIdFilter(), new io.dataease.ai.audit.AiDiagnosticRequest()).build();
            String suppliedId = "1234567890abcdef1234567890abcdef";
            var partialResponse = prefixed.perform(executionRequest(prefixed, json, "/de2api/ai/conversations", "audit-partial", "partial-question")
                    .header("X-DE-Request-ID", suppliedId)).andReturn().getResponse();
            var partial = json.readTree(partialResponse.getContentAsString());
            String diagnosticId = partialResponse.getHeader("X-DE-Request-ID");
            requireIssuedId(diagnosticId, suppliedId);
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
            assertDiagnosticMatch(mvc, json, partialId, partialId);
            assertDiagnosticMatch(mvc, json, diagnosticId, partialId);
            assertDiagnosticMatch(mvc, json, suppliedId, null);
            decision.set(null); denied(mvc, "/ai/audit/" + execution);
            decision.set(false); denied(mvc, "/ai/audit/" + execution);
            assertDiagnosticMatch(mvc, json, diagnosticId, null);
            decision.set(true);
            if (checkedTarget.get() != null) throw new AssertionError("audit authorization uses persisted global scope");
            mode.set("normal");
            String manualRetryPath = "/ai/conversations/" + partial.path("sessionId").asText() + "/executions/" + partialId + "/retry";
            byte[] manualRetryBody = json.writeValueAsBytes(Map.of("retryKey", "audit-manual-retry", "expectedAttemptId", partial.path("attemptId").asText()));
            var retriedResponse = mvc.perform(post(manualRetryPath).contentType("application/json").content(manualRetryBody))
                    .andReturn().getResponse();
            var replayResponse = mvc.perform(post(manualRetryPath).contentType("application/json").content(manualRetryBody))
                    .andReturn().getResponse();
            var repeated = json.readTree(retriedResponse.getContentAsString());
            var replay = json.readTree(replayResponse.getContentAsString());
            String retryDiagnosticId = retriedResponse.getHeader("X-DE-Request-ID");
            requireIssuedId(retryDiagnosticId, diagnosticId);
            var refused = mvc.perform(post(manualRetryPath).header("X-DE-Request-ID", diagnosticId)
                    .header("X-DE-Error-Contract", "2").contentType("application/json")
                    .content(json.writeValueAsBytes(Map.of("retryKey", "audit-stale-retry", "expectedAttemptId", partial.path("attemptId").asText()))))
                    .andReturn().getResponse();
            String refusedId = refused.getHeader("X-DE-Request-ID");
            requireIssuedId(refusedId, diagnosticId);
            var refusal = json.readTree(refused.getContentAsString());
            if (refused.getStatus() != 409 || refusal.path("code").asInt() != 50005 || !refusedId.equals(refusal.path("requestId").asText())
                    || !"i18n_ai_conflict".equals(refusal.path("messageKey").asText()) || refused.getHeader("X-DE-AI-Audit-Request") != null)
                throw new AssertionError("A rejected retry must return the safe conflict without an audit confirmation");
            await(mvc, json, repeated, "COMPLETED");
            var attemptIds = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString()).path("items").findValuesAsText("executionId");
            String repeatedId = repeated.path("executionId").asText();
            if (partialId.equals(repeatedId) || !repeated.path("executionId").equals(replay.path("executionId"))
                    || Collections.frequency(attemptIds, partialId) != 1 || Collections.frequency(attemptIds, repeatedId) != 1)
                throw new AssertionError("Manual retry adds one audit row and idempotent replay preserves its execution");
            assertDiagnosticMatch(mvc, json, retryDiagnosticId, repeatedId);
            assertDiagnosticMatch(mvc, json, replayResponse.getHeader("X-DE-Request-ID"), repeatedId);
            assertDiagnosticMatch(mvc, json, refusedId, null);
            if (mvc.perform(get("/ai/audit/" + refusedId + "/summary")).andReturn().getResponse().getStatus() != 403)
                throw new AssertionError("A retry rejected before acceptance must have no audit summary");
            assertDiagnosticMatch(mvc, json, diagnosticId, partialId);
            var taskMatches = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", partial.path("taskId").asText()))
                    .andReturn().getResponse().getContentAsString());
            if (!taskMatches.findValuesAsText("executionId").equals(List.of(repeatedId, partialId)))
                throw new AssertionError("Foreground task ID must locate both trusted attempts in retry order");
            System.out.println("PASS AI audit resolves a failed assistant execution and successful manual retry, including replay, and never maps a refused retry to its source");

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
            String measuredPath = "/ai/audit/" + measured.path("executionId").asText();
            var measuredAudit = json.readTree(mvc.perform(get(measuredPath)).andReturn().getResponse().getContentAsString());
            var reported = json.readTree(measuredAudit.path("entries").get(0).path("usageJson").asText());
            if (reported.at("/prompt_tokens").asInt(-1) != 0 || reported.at("/completion_tokens").asInt(-1) != 3
                    || reported.at("/total_tokens").asInt(-1) != 3
                    || reported.at("/prompt_tokens_details/cached_tokens").asInt(-1) != 0
                    || reported.at("/completion_tokens_details/reasoning_tokens").asInt(-1) != 2
                    || reported.at("/completion_tokens_details/audio_tokens").asInt(-1) != 0)
                throw new AssertionError("actual usage across provider frames, including zero, must survive later empty reports: " + reported);
            var measuredEntry = json.readTree(mvc.perform(get(measuredPath + "/entries/" + measuredAudit.at("/entries/0/id").asText()))
                    .andReturn().getResponse().getContentAsString());
            if (!reported.equals(json.readTree(measuredEntry.path("usageJson").asText())))
                throw new AssertionError("legacy detail and lazy evidence must preserve the same provider breakdown");
            var measuredSummary = json.readTree(mvc.perform(get("/ai/audit/" + measured.path("executionId").asText() + "/summary")).andReturn().getResponse().getContentAsString());
            if (!"COMPLETE".equals(measuredSummary.at("/tokenUsage/coverage").asText()) || measuredSummary.at("/tokenUsage/totalTokens").asLong(-1) != 3)
                throw new AssertionError("complete usage reflects actual provider total");
            var measuredLookup = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", measured.path("executionId").asText()))
                    .andReturn().getResponse().getContentAsString());
            if (measuredLookup.size() != 1 || !measuredSummary.path("tokenUsage").equals(measuredLookup.at("/0/tokenUsage")))
                throw new AssertionError("diagnostic lookup and execution summary expose the same retained usage");
            var completed = json.readTree(mvc.perform(get("/ai/audit").param("status", "COMPLETED").param("pageSize", "100"))
                    .andReturn().getResponse().getContentAsString());
            boolean listedUsage = false;
            for (var item : completed.path("items")) {
                if (measured.path("executionId").equals(item.path("executionId"))) {
                    listedUsage = measuredSummary.path("tokenUsage").equals(item.path("tokenUsage"));
                }
            }
            if (!listedUsage) throw new AssertionError("the filtered audit list must retain actual provider usage");
            mode.set("usage-extra");
            var extra = invoke(mvc, json, "audit-usage-extra"); await(mvc, json, extra, "COMPLETED");
            String extraPath = "/ai/audit/" + extra.path("executionId").asText();
            var extraAudit = json.readTree(mvc.perform(get(extraPath)).andReturn().getResponse().getContentAsString());
            var extraSummary = json.readTree(mvc.perform(get(extraPath + "/summary")).andReturn().getResponse().getContentAsString());
            if (!"[SYSTEM_SECRET_REDACTED]".equals(json.readTree(extraAudit.at("/entries/0/usageJson").asText()).path("vendor").asText())
                    || !"UNKNOWN".equals(extraSummary.at("/tokenUsage/coverage").asText()))
                throw new AssertionError("extension-only usage must retain cleaned evidence without inventing a token count");
            mode.set("usage-large");
            var large = invoke(mvc, json, "audit-usage-large"); await(mvc, json, large, "COMPLETED");
            var largeAudit = json.readTree(mvc.perform(get("/ai/audit/" + large.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (json.readTree(largeAudit.at("/entries/0/usageJson").asText()).path("total_tokens").asInt(-1) != 7)
                throw new AssertionError("provider metadata exceeding the usage column limit must preserve reported counts");
            mode.set("oversized");
            var oversized = invoke(mvc, json, "audit-oversized"); await(mvc, json, oversized, "FAILED");
            String oversizedPath = "/ai/audit/" + oversized.path("executionId").asText() + "/entries";
            var truncated = json.readTree(mvc.perform(get(oversizedPath)).andReturn().getResponse().getContentAsString()).at("/items/0");
            if (!truncated.path("captureTruncated").asBoolean() || !truncated.path("incomplete").asBoolean()
                    || !"FAILED".equals(truncated.path("status").asText()) || !"provider_rejected".equals(truncated.path("errorCode").asText()))
                throw new AssertionError("transport truncation must be distinct from the provider failure: " + truncated);
            mode.set("invalid-json");
            var invalid = invoke(mvc, json, "audit-invalid-protocol"); await(mvc, json, invalid, "FAILED");
            var invalidAudit = json.readTree(mvc.perform(get("/ai/audit/" + invalid.path("executionId").asText())).andReturn().getResponse().getContentAsString());
            if (!invalidAudit.toString().contains("invalid-private-payload") || invalidAudit.toString().contains("synthetic-audit-secret")) throw new AssertionError("invalid upstream protocol body is preserved safely as incomplete evidence");

            verifySynchronousDiagnostic(mvc, json);
            verifyAuditPage(mvc, json, jdbc, mode, decision, restriction, readRevoked, model.id(), currentModels);
            verifyLargeNameFilters(mvc, json, jdbc, restriction, resourceChecks);
            verifyBulkAuditScope(mvc, json, jdbc, restriction, checkedScopes, afterScope);
            verifyExpiryDuringRead(mvc, json, jdbc, checkedScopes, afterScope);
            verifyEvidencePages(mvc, json, jdbc, restriction);
            mode.set("dataset-editor");
            var editors = MockMvcBuilders.standaloneSetup(new ToolConversationRegression.ConnectedEditor(conversations),
                    new io.dataease.ai.server.AiAuditServer(audit)).build();
            verifyDatasetResources(editors, json, jdbc, em, manager, folder, auditAccess, replies, deniedDataset);
            try {
                mode.set("text-only");
                replies.add(new Reply("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":false}}]}\n\n"));
                verifyBackgroundDiagnostics(mvc, json, tasks, jdbc,
                        new io.dataease.ai.retention.AiRetentionCleanup(em, manager));
            } finally {
                tasks.destroy();
            }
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
    private static void verifyLegacyDiagnostics(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            JdbcTemplate jdbc, java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction) throws Exception {
        String stored = """
                {"stage":"MODEL","httpStatus":504,"providerCode":"gateway_timeout","partialResult":true,
                "failedItems":[{"item":"Orders","errorCode":"provider_gateway_timeout","stage":"MODEL","httpStatus":504,"providerCode":"gateway_timeout"}]}
                """;
        var item = new FailedItem("Orders", "provider_gateway_timeout", "MODEL", 504, "gateway_timeout");
        var oldCall = new TaskDiagnostics("MODEL", 504, "gateway_timeout", List.of(item), true);
        if (!oldCall.equals(json.readValue(stored, TaskDiagnostics.class)) || !json.readTree(stored).equals(json.valueToTree(oldCall)))
            throw new AssertionError("The old SDK constructor must preserve the original background diagnostics payload");
        long now = System.currentTimeMillis();
        for (var id : List.of("legacy-partial", "legacy-expired", "legacy-other")) {
            insertExecution(jdbc, id, "legacy-other".equals(id) ? 30L : 29L, now - 100, "legacy-expired".equals(id) ? now - 1 : now + 60000);
            jdbc.update("update core_ai_audit_execution set feature='background-assistance',status='PARTIAL',task_diagnostics=? where id=?", stored, id);
        }
        restriction.set(Set.of(29L));
        try {
            var summary = json.readTree(mvc.perform(get("/ai/audit/legacy-partial/summary")).andReturn().getResponse().getContentAsString());
            if (!"PARTIAL".equals(summary.path("status").asText()) || !json.readTree(stored).equals(summary.path("taskDiagnostics")))
                throw new AssertionError("Legacy partial failure evidence must remain readable");
            denied(mvc, "/ai/audit/legacy-other/summary");
            denied(mvc, "/ai/audit/legacy-expired/summary");
        } finally { restriction.set(null); }
    }

    private record Reply(int status, String type, String body, int delayMillis, java.util.concurrent.CountDownLatch closeGate) {
        Reply(int status, String type, String body) { this(status, type, body, 0, null); }
        Reply(String event) { this(200, "text/event-stream", event); }
    }

    private static com.fasterxml.jackson.databind.JsonNode failedSummary(org.springframework.test.web.servlet.MockMvc mvc,
            ObjectMapper json, String code, int requests) throws Exception {
        return failedSummary(mvc, json, code, code, requests);
    }

    private static com.fasterxml.jackson.databind.JsonNode failedSummary(org.springframework.test.web.servlet.MockMvc mvc,
            ObjectMapper json, String code, String auditCode, int requests) throws Exception {
        var run = invoke(mvc, json, "diagnose-" + code);
        String execution = run.path("executionId").asText();
        String session = "/ai/conversations/" + run.path("sessionId").asText();
        var events = ToolConversationRegression.terminal(mvc, session + "/executions/" + execution);
        var last = events.path("events").path(events.path("events").size() - 1);
        var summary = json.readTree(mvc.perform(get("/ai/audit/" + execution + "/summary")).andReturn().getResponse().getContentAsString());
        mvc.perform(delete(session));
        if (!"FAILED".equals(events.path("status").asText()) || !code.equals(last.path("error").asText())
                || last.path("modelRequests").asInt() != requests || events.toString().contains("private-payload")
                || events.toString().contains("providerCode") || events.toString().contains("fieldPath")
                || !auditCode.equals(summary.path("failureCode").asText()) || summary.path("taskDiagnostics").toString().contains("private-payload"))
            throw new AssertionError("Expected safe final diagnosis " + code + ", got " + last + summary.path("taskDiagnostics"));
        return summary;
    }

    private static void verifyOpenResponses(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            Queue<Reply> replies, java.util.concurrent.atomic.AtomicInteger sends) throws Exception {
        record Rejection(Reply reply, String code, String field, String expected) { }
        for (var test : List.of(
                new Rejection(new Reply(401, "application/json", "{\"error\":{\"code\":\"invalid_api_key\"}}"),
                        "provider_authentication", "providerCode", "invalid_api_key"),
                new Rejection(new Reply(401, "application/json", "{\"error\":"),
                        "provider_authentication", "stage", "MODEL"),
                new Rejection(new Reply(400, "application/json", "{\"error\":{\"code\":\"unsupported_parameter\",\"param\":\"max_tokens\"}}"),
                        "max_tokens_unsupported", "providerCode", "unsupported_parameter"),
                new Rejection(new Reply(200, "text/html", "<body>private-payload</body>"),
                        "response_not_stream", "responseType", "html"),
                new Rejection(new Reply("data: {broken}\n\n"), "response_invalid", "reason", "invalid_json"))) {
            var release = new java.util.concurrent.CountDownLatch(1);
            var reply = test.reply();
            int before = sends.get();
            // The diagnostic body can arrive later than the short connection drain window.
            replies.add(new Reply(reply.status(), reply.type(), reply.body(), reply.status() == 400 ? 250 : 0, release));
            try {
                var details = failedSummary(mvc, json, test.code(), 1).path("taskDiagnostics");
                if (sends.get() != before + 1 || details.path("httpStatus").asInt() != reply.status()
                        || !test.expected().equals(details.path(test.field()).asText()))
                    throw new AssertionError("Expected a final diagnosis before HTTP close, without replay: " + details);
            } finally { release.countDown(); }
        }
        System.out.println("PASS rejected responses keep their diagnosis without waiting for HTTP close or replaying the request");
    }

    private static void verifyProviderDiagnostics(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            Queue<Reply> replies, java.util.concurrent.atomic.AtomicInteger sends) throws Exception {
        record Rejection(int status, String reported, String code, String auditCode) {
            Rejection(int status, String reported, String code) { this(status, reported, code, code); }
        }
        for (var test : List.of(
                new Rejection(408, "request_timeout", "provider_request_timeout"),
                new Rejection(401, "invalid_api_key", "provider_authentication"),
                new Rejection(403, "authentication_error", "provider_authentication"),
                new Rejection(402, "billing_not_active", "provider_balance"),
                new Rejection(429, "insufficient_quota", "provider_balance"),
                new Rejection(429, "billing_hard_limit_reached", "provider_balance"),
                new Rejection(429, "billing_not_active", "provider_balance"),
                new Rejection(429, "unsupported_parameter", "max_tokens_unsupported"),
                new Rejection(422, "unsupported_parameter", "max_tokens_unsupported"),
                new Rejection(400, "unsupported_parameter", "provider_unsupported", "provider_rejected"),
                new Rejection(404, "model_not_found", "provider_rejected"),
                new Rejection(405, "private-payload", "provider_rejected"),
                new Rejection(418, "private-payload", "provider_failed", "upstream_failed"))) {
            int before = sends.get();
            replies.add(new Reply(test.status(), "application/json", json.writeValueAsString(Map.of("error",
                    Map.of("code", test.reported(), "message", "private-payload", "param",
                            "max_tokens_unsupported".equals(test.code()) ? "max_tokens" : "private-payload")))));
            var details = failedSummary(mvc, json, test.code(), test.auditCode(), 1).path("taskDiagnostics");
            if (sends.get() != before + 1 || !"MODEL".equals(details.path("stage").asText())
                    || details.path("httpStatus").asInt() != test.status()
                    || !Objects.equals("private-payload".equals(test.reported()) ? null : test.reported(), details.path("providerCode").textValue()))
                throw new AssertionError("Unexpected provider diagnosis or retry for " + test.status() + ": " + details);
        }
        String body = "{\"error\":{\"code\":\"invalid_api_key\"}}";
        for (int bytes : List.of(65536, 65537)) {
            replies.add(new Reply(401, "application/json", body + " ".repeat(bytes - body.length())));
            var evidence = failedSummary(mvc, json, "provider_authentication", 1).path("taskDiagnostics");
            if (evidence.hasNonNull("providerCode") != (bytes == 65536))
                throw new AssertionError("Trailing bytes must count towards the error body limit");
        }
        var limit = new Reply(429, "application/json", "{\"error\":{\"code\":\"rate_limit_exceeded\"}}");
        replies.add(limit);
        replies.add(new Reply("data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":false}}]}\n\n"));
        var summary = failedSummary(mvc, json, "response_content_invalid", 2);
        var details = summary.path("taskDiagnostics");
        var steps = json.readTree(mvc.perform(get("/ai/audit/" + summary.path("executionId").asText() + "/entries"))
                .andReturn().getResponse().getContentAsString());
        if (!"provider_rate_limit".equals(steps.at("/items/0/errorCode").asText()) || details.hasNonNull("providerCode")
                || !"delta.content".equals(details.path("fieldPath").asText()) || details.path("httpStatus").asInt() != 200)
            throw new AssertionError("A prior rate limit must stay on its own step: " + details);
        replies.add(limit);
        var recovered = invoke(mvc, json, "diagnose-recovery");
        await(mvc, json, recovered, "COMPLETED");
        var success = json.readTree(mvc.perform(get("/ai/audit/" + recovered.path("executionId").asText() + "/summary"))
                .andReturn().getResponse().getContentAsString());
        if (success.hasNonNull("taskDiagnostics") || success.hasNonNull("failureCode") || success.at("/tokenUsage/modelRequests").asInt() != 2)
            throw new AssertionError("A transient failure cannot become the summary of a recovered attempt");
        System.out.println("PASS provider status, allow-listed codes and terminal-only retry diagnosis");
    }

    private static void verifyStreamDiagnostics(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            Queue<Reply> replies) throws Exception {
        for (String type : List.of("html", "json")) {
            replies.add("html".equals(type) ? new Reply(200, "text/html", "<body>private-payload</body>")
                    : new Reply(200, "application/json", "{\"unexpected\":\"private-payload\"}"));
            var details = failedSummary(mvc, json, "response_not_stream", 1).path("taskDiagnostics");
            if (!"RESPONSE".equals(details.path("stage").asText()) || details.path("httpStatus").asInt() != 200
                    || !type.equals(details.path("responseType").asText()))
                throw new AssertionError("An ordinary response must explain the missing stream: " + details);
        }
        record Invalid(String data, String code, String field, String expected, String actual) { }
        for (var invalid : List.of(
                new Invalid("{\"choices\":[{\"index\":0,\"delta\":{\"content\":{\"private-payload\":true}}}]}",
                        "response_content_invalid", "delta.content", "string", "object"),
                new Invalid("{\"choices\":[{\"index\":0,\"delta\":{\"refusal\":{\"private-payload\":true}}}]}",
                        "response_invalid", "delta.refusal", "string", "object"),
                new Invalid("{\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":[\"private-payload\"]}]}",
                        "response_finish_invalid", "finish_reason", "string", "array"),
                new Invalid("[]", "response_invalid", "frame", "object", "array"),
                new Invalid("{\"choices\":true}", "response_invalid", "choices", "array", "boolean"),
                new Invalid("{\"choices\":[{\"index\":\"private-payload\"}]}", "response_invalid", "choices[].index", "integer", "string"),
                new Invalid("{\"choices\":[{\"index\":0,\"delta\":null}]}", "response_invalid", "delta", "object", "null"),
                new Invalid("{\"choices\":[{\"index\":0,\"delta\":{\"role\":7}}]}", "response_invalid", "delta.role", "string", "integer"))) {
            replies.add(new Reply("data: " + invalid.data() + "\n\n"));
            var details = failedSummary(mvc, json, invalid.code(), 1).path("taskDiagnostics");
            if (!"RESPONSE".equals(details.path("stage").asText()) || !invalid.field().equals(details.path("fieldPath").asText())
                    || !invalid.expected().equals(details.path("expectedType").asText()) || !invalid.actual().equals(details.path("actualType").asText()))
                throw new AssertionError("Incorrect safe field/type evidence: " + details);
        }
        replies.add(new Reply(ToolConversationRegression.frame(Map.of("reasoning", "private-payload"), "stop") + "data: [DONE]\n\n"));
        var empty = failedSummary(mvc, json, "response_empty", 1).path("taskDiagnostics");
        if (!"RESPONSE".equals(empty.path("stage").asText()) || empty.path("httpStatus").asInt() != 200)
            throw new AssertionError("A completed stream with no answer must be diagnosed separately from a broken stream: " + empty);
        record Broken(String body, String code, String reason) { }
        for (var broken : List.of(
                new Broken("", "response_incomplete", "empty_body"),
                new Broken("data: [DONE]\n\n", "response_incomplete", "missing_finish"),
                new Broken("data: {broken}\n\n", "response_invalid", "invalid_json"),
                new Broken("data: {\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"private-payload\"}]}\n\n", "response_finish_invalid", "unknown_finish"),
                new Broken("data: " + "x".repeat(65537), "response_limit", "frame_limit"))) {
            replies.add(new Reply(broken.body()));
            var details = failedSummary(mvc, json, broken.code(), 1).path("taskDiagnostics");
            if (!broken.reason().equals(details.path("reason").asText()))
                throw new AssertionError("An incomplete or invalid model response must retain its cause: " + details);
        }
        replies.add(new Reply("data: {\"error\":{\"code\":\"invalid_request_error\",\"message\":\"private-payload\"}}\n\n"));
        var service = failedSummary(mvc, json, "response_service_error", 1).path("taskDiagnostics");
        if (!"invalid_request_error".equals(service.path("providerCode").asText()) || service.path("httpStatus").asInt() != 200)
            throw new AssertionError("An in-stream error must preserve its actual HTTP status and approved code: " + service);
        System.out.println("PASS public assistant events and administrator-only response diagnostics by execution ID");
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

    private static Set<JsonNode> modelOptions(JsonNode page) {
        var models = page.at("/options/models");
        if (!models.isArray()) throw new AssertionError("Expected an array of audit model options");
        var options = new HashSet<JsonNode>();
        models.forEach(options::add);
        if (options.size() != models.size()) throw new AssertionError("Duplicate audit model option");
        return options;
    }

    private static void assertModelFilter(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            long start, Long modelId, String identifier, String... expected) throws Exception {
        var request = get("/ai/audit").param("startedFrom", String.valueOf(start))
                .param("startedBefore", String.valueOf(start + 1)).param("modelIdentifier", identifier);
        if (modelId != null) request.param("modelId", modelId.toString());
        var page = json.readTree(mvc.perform(request).andReturn().getResponse().getContentAsString());
        if (page.path("total").asLong(-1) != expected.length
                || !page.path("items").findValuesAsText("executionId").equals(List.of(expected)))
            throw new AssertionError("Unexpected executions for model " + modelId + " and identifier " + identifier + ": " + page);
    }

    private static void verifyAuditPage(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, JdbcTemplate jdbc,
            java.util.concurrent.atomic.AtomicReference<String> mode,
            java.util.concurrent.atomic.AtomicReference<Boolean> decision,
            java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction,
            java.util.concurrent.atomic.AtomicBoolean readRevoked, Long modelId, Set<JsonNode> currentModels) throws Exception {
        long now = System.currentTimeMillis();
        long old = now - java.time.Duration.ofDays(14).toMillis();
        long expires = now + 60_000;
        insertExecution(jdbc, "audit-page-a", 29L, old, expires);
        insertExecution(jdbc, "audit-page-b", 29L, old, expires);
        insertExecution(jdbc, "audit-page-other", 30L, old, expires);
        insertExecution(jdbc, "audit-page-expired", 29L, old, now - 1);
        jdbc.update("update core_ai_audit_execution set actor_id=101, finished_at=finished_at+1, feature='development-assistant', resource_reference='sql:11@v1', model_id=9007199254740993, model_identifier='historical-model', last_sequence=3 where id='audit-page-a'");
        jdbc.update("update core_ai_audit_execution set actor_id=102, feature='development-assistant', resource_reference='sql:110@v1', model_id=9007199254740993, model_identifier='historical-model', last_sequence=1 where id='audit-page-b'");
        jdbc.update("update core_ai_audit_execution set actor_id=103, feature='development-assistant', resource_reference='sql:12@v1', model_id=9007199254740994, model_identifier='out-of-scope-model' where id in ('audit-page-other','audit-page-expired')");
        // The configuration regression already retired a model. Only its historical step remains visible here.
        Long deletedId = jdbc.queryForObject("select min(id) from core_ai_model where deleted_at is not null", Long.class);
        Long deletedAt = jdbc.queryForObject("select deleted_at from core_ai_model where id=?", Long.class, deletedId);
        jdbc.update("""
                insert into core_ai_audit_entry (id,execution_id,sequence,kind,model_id,model_identifier) values
                (69001,'audit-page-a',1,'MODEL',?,'earlier-identifier'),
                (69002,'audit-page-a',2,'MODEL',?,'retired-model'),
                (69003,'audit-page-a',3,'TOOL',9007199254740995,'tool-only'),
                (69007,'audit-page-b',1,'MODEL',?,'retired-model')
                """, modelId, deletedId, modelId);
        var previousMode = mode.getAndSet("records-reader");
        var all = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1))).andReturn().getResponse().getContentAsString());
        if (all.path("total").asLong(-1) != 3
                || !all.path("items").findValuesAsText("actorId").containsAll(List.of("101", "102", "103"))
                || !all.at("/options/organizations").findValuesAsText("label").equals(List.of("Operations workspace", "Other workspace")))
            throw new AssertionError("All organizations must include the retained calls from all three users: " + all);
        var other = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1)).param("organizationId", "30"))
                .andReturn().getResponse().getContentAsString());
        var summary = json.readTree(mvc.perform(get("/ai/audit/audit-page-other/summary")).andReturn().getResponse().getContentAsString());
        if (other.path("total").asLong(-1) != 1 || !"audit-page-other".equals(summary.path("executionId").asText())
                || summary.path("actorId").asLong() != 103 || !"Other workspace".equals(summary.path("organizationName").asText())
                || !summary.equals(other.at("/items/0")))
            throw new AssertionError("A global audit reader can filter and inspect another workspace's records: " + other);
        assertDiagnosticMatch(mvc, json, "audit-page-other", "audit-page-other");
        mode.set(previousMode);
        restriction.set(Set.of(29L));
        var filtered = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1)).param("organizationId", "29")
                .param("feature", "sql").param("status", "COMPLETED").param("modelId", "9007199254740993")
                .param("modelIdentifier", "historical-model").param("resourceId", "11")).andReturn().getResponse().getContentAsString());
        if (filtered.path("total").asLong(-1) != 1 || !"audit-page-a".equals(filtered.at("/items/0/executionId").asText())
                || !"11".equals(filtered.at("/items/0/resourceId").asText())
                || !filtered.at("/items/0/modelName").isNull() || !"historical-model".equals(filtered.at("/items/0/modelIdentifier").asText())
                || !filtered.at("/options/organizations").findValuesAsText("id").equals(List.of("29"))
                || !filtered.at("/options/features").equals(json.valueToTree(List.of("sql")))
                || !filtered.at("/options/statuses").equals(json.valueToTree(List.of("COMPLETED"))))
            throw new AssertionError("Combined audit filters must match exact selected resource ID and expose only in-scope, retained models: " + filtered);
        var visibleModels = new HashSet<>(currentModels);
        visibleModels.add(json.createObjectNode().put("id", "9007199254740993").put("label", "historical-model").put("deleted", true));
        visibleModels.add(json.createObjectNode().put("id", deletedId.toString()).put("label", "Renamed")
                .put("modelIdentifier", "general-chat").put("deleted", true).put("deletedAt", deletedAt));
        if (!modelOptions(filtered).equals(visibleModels))
            throw new AssertionError("Only missing or deleted models may add historical options from retained, authorized calls");
        var identifiers = filtered.at("/options/modelIdentifiers");
        var actual = new HashSet<String>();
        identifiers.forEach(value -> actual.add(value.asText()));
        if (identifiers.size() != actual.size() || !actual.equals(Set.of("audit-model", "earlier-identifier", "historical-model", "retired-model")))
            throw new AssertionError("Identifiers must come only from retained, authorized executions and model steps: " + identifiers);
        assertModelFilter(mvc, json, old, null, "retired-model", "audit-page-b", "audit-page-a");
        assertModelFilter(mvc, json, old, modelId, "retired-model", "audit-page-b");
        assertModelFilter(mvc, json, old, 9007199254740993L, "retired-model");
        assertModelFilter(mvc, json, old, null, "retired");
        var steps = json.readTree(mvc.perform(get("/ai/audit/audit-page-a/entries")).andReturn().getResponse().getContentAsString());
        if (!"Audit fixture".equals(steps.at("/items/0/modelName").asText()) || !"earlier-identifier".equals(steps.at("/items/0/modelIdentifier").asText())
                || !steps.at("/items/1/modelName").isNull() || !"retired-model".equals(steps.at("/items/1/modelIdentifier").asText()))
            throw new AssertionError("Each step must keep its own identifier even when its model changed or was deleted: " + steps);
        var named = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1)).param("actorName", "TIONS %")
                .param("actorAccount", "ICE.OP").param("resourceName", "ER _ LED")).andReturn().getResponse().getContentAsString());
        if (named.path("total").asLong(-1) != 1 || !"audit-page-a".equals(named.at("/items/0/executionId").asText())
                || !"Operations % Primary".equals(named.at("/items/0/actorName").asText())
                || !"alice.ops".equals(named.at("/items/0/actorAccount").asText())
                || !"Operations workspace".equals(named.at("/items/0/organizationName").asText())
                || !"Order _ ledger".equals(named.at("/items/0/resourceName").asText()))
            throw new AssertionError("Current visible names and account match literal, case-insensitive substrings: " + named);
        readRevoked.set(true);
        var hiddenName = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1)).param("resourceName", "ER _ LED"))
                .andReturn().getResponse().getContentAsString());
        var byId = json.readTree(mvc.perform(get("/ai/audit/audit-page-a/summary")).andReturn().getResponse().getContentAsString());
        var byLookup = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", "audit-page-a"))
                .andReturn().getResponse().getContentAsString());
        if (hiddenName.path("total").asLong(-1) != 0 || !byId.path("resourceName").isNull()
                || !"11".equals(byId.path("resourceId").asText()) || !byId.equals(byLookup.at("/0")))
            throw new AssertionError("Revoked datasource name must stop matching and fall back to the recorded ID: " + byId);
        readRevoked.set(false);
        var longest = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1)).param("sortBy", "duration")
                .param("sortDirection", "desc").param("pageSize", "1")).andReturn().getResponse().getContentAsString());
        if (!"audit-page-a".equals(longest.at("/items/0/executionId").asText())) {
            throw new AssertionError("Duration sorting precedes the stable timestamp and ID tie-breakers: " + longest);
        }
        var recent = json.readTree(mvc.perform(get("/ai/audit")).andReturn().getResponse().getContentAsString());
        if (recent.path("items").findValuesAsText("executionId").stream().anyMatch(id -> id.startsWith("audit-page-"))
                || !modelOptions(recent).equals(visibleModels) || !recent.at("/options/modelIdentifiers").equals(identifiers))
            throw new AssertionError("The default week must exclude older rows but retain their model options: " + recent);

        assertDiagnosticMatch(mvc, json, "audit-page-a", "audit-page-a");
        assertDiagnosticMatch(mvc, json, "audit-page", null);
        assertDiagnosticMatch(mvc, json, "audit-page-other", null);
        assertDiagnosticMatch(mvc, json, "audit-page-expired", null);
        assertDiagnosticMatch(mvc, json, "audit-page-unknown", null);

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
        assertDiagnosticMatch(mvc, json, "audit-page-a", null);
        var revoked = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(old))
                .param("startedBefore", String.valueOf(old + 1))).andReturn().getResponse().getContentAsString());
        if (revoked.path("total").asLong(-1) != 0 || !revoked.path("items").isEmpty()
                || !revoked.at("/options/organizations").isArray() || !revoked.at("/options/organizations").isEmpty()
                || !modelOptions(revoked).equals(currentModels))
            throw new AssertionError("Revoked organization must disappear from results and total: " + revoked);
        decision.set(false);
        denied(mvc, "/ai/audit");
        decision.set(true);
        restriction.set(null);
        System.out.println("PASS AI audit all organizations, explicit workspace filter, cross-user lookup, pagination, revocation and retention through HTTP");
    }

    private static void verifyExpiryDuringRead(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            JdbcTemplate jdbc, List<AuditScopeCheck> checkedScopes,
            java.util.concurrent.atomic.AtomicReference<Runnable> afterScope) throws Exception {
        long now = System.currentTimeMillis();
        long start = now - java.time.Duration.ofDays(21).toMillis();
        long expiry = now + 500;
        insertExecution(jdbc, "expiry-visible", 29L, start + 1, now + 60_000);
        insertExecution(jdbc, "expiry-off-page", 32L, start, expiry);
        jdbc.update("update core_ai_audit_execution set model_id=69004, model_identifier='expiring-model' where id='expiry-off-page'");
        // Outside the dates, only a retained deleted model can affect the options or their expiry.
        insertExecution(jdbc, "expiry-no-model", 33L, start - 1, expiry);
        insertExecution(jdbc, "expiry-step-only", 34L, start - 1, expiry);
        jdbc.update("""
                insert into core_ai_audit_entry (id,execution_id,sequence,kind,model_id,model_identifier)
                values (69006,'expiry-step-only',1,'MODEL',69006,'expired-step-model')
                """);
        checkedScopes.clear();
        // Cross the deadline in the final scope check, after counting the off-page row.
        afterScope.set(() -> afterScope.set(() -> {
            while (System.currentTimeMillis() < expiry) java.util.concurrent.locks.LockSupport.parkUntil(expiry);
        }));
        var page = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(start))
                .param("startedBefore", String.valueOf(start + 2)).param("pageSize", "1"))
                .andReturn().getResponse().getContentAsString());
        if (!checkedScopes.getFirst().candidates().containsAll(List.of(32L, 34L)) || checkedScopes.getFirst().candidates().contains(33L)
                || checkedScopes.getLast().candidates().contains(32L) || checkedScopes.getLast().candidates().contains(34L)
                || page.path("total").asLong() != 1
                || !"expiry-visible".equals(page.at("/items/0/executionId").asText())
                || page.at("/options/models").findValuesAsText("id").contains("69004")
                || page.at("/options/models").findValuesAsText("id").contains("69006")
                || !page.at("/options/organizations").findValuesAsText("id").equals(List.of("29"))) {
            throw new AssertionError("An off-page expiry must refresh the total and filter options together: " + page);
        }
        System.out.println("PASS AI audit list rebuilds totals and options when retention expires during the read");
    }

    private static void verifyBulkAuditScope(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            JdbcTemplate jdbc, java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction,
            List<AuditScopeCheck> checkedScopes, java.util.concurrent.atomic.AtomicReference<Runnable> afterScope) throws Exception {
        long now = System.currentTimeMillis();
        long start = now - java.time.Duration.ofDays(20).toMillis();
        insertExecution(jdbc, "audit-bulk-allowed", 29L, start, now + 60_000);
        insertExecution(jdbc, "audit-bulk-global", null, start, now + 60_000);
        insertExecution(jdbc, "audit-bulk-other-day", 30L, start - 1, now + 60_000);
        jdbc.update("update core_ai_audit_execution set model_id=69005, model_identifier='other-day-model' where id='audit-bulk-other-day'");
        for (long organization = 1000; organization < 2100; organization++) {
            insertExecution(jdbc, "audit-bulk-" + organization, organization, start, now + 60_000);
        }
        restriction.set(Set.of(29L, 30L));
        var request = get("/ai/audit").param("startedFrom", String.valueOf(start))
                .param("startedBefore", String.valueOf(start + 1)).param("pageSize", "1")
                .header("X-DE-Error-Contract", "2");
        checkedScopes.clear();
        var response = json.readTree(mvc.perform(request).andReturn().getResponse().getContentAsString());
        if (checkedScopes.size() != 2 || checkedScopes.getFirst().candidates().size() != 1103
                || !checkedScopes.getLast().candidates().equals(new HashSet<>(Arrays.asList(null, 29L, 30L)))
                || checkedScopes.getFirst().transaction() == null || checkedScopes.getLast().transaction() == null
                || checkedScopes.getFirst().transaction() == checkedScopes.getLast().transaction()
                || response.path("total").asLong(-1) != 2 || response.path("items").size() != 1
                || !response.at("/options/models").findValuesAsText("id").contains("69005")
                || !response.at("/options/organizations").findValuesAsText("id").equals(List.of("29", "global"))) {
            throw new AssertionError("List must use one bulk scope for rows, options and total, then recheck it: " + response);
        }
        afterScope.set(() -> restriction.set(Set.of(29L)));
        if (mvc.perform(request).andReturn().getResponse().getStatus() != 403) {
            throw new AssertionError("Revoking a workspace that only contributes model options must deny the full response");
        }
        afterScope.set(() -> restriction.set(Set.of()));
        if (mvc.perform(request).andReturn().getResponse().getStatus() != 403) {
            throw new AssertionError("Revocation before the final scope check must deny the full response");
        }
        restriction.set(null);
        var wide = json.readTree(mvc.perform(request).andReturn().getResponse().getContentAsString());
        if (wide.path("total").asLong(-1) != 1102 || wide.at("/options/organizations").size() != 1102
                || !"audit-bulk-global".equals(wide.at("/items/0/executionId").asText())) {
            throw new AssertionError("Large authorized scope must keep exact options, total and page: " + wide);
        }
        System.out.println("PASS AI audit list and options use one bulk decision and one fresh recheck across 1103 candidates");
    }

    private static void verifyLargeNameFilters(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            JdbcTemplate jdbc, java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction,
            java.util.concurrent.atomic.AtomicInteger resourceChecks) throws Exception {
        long now = System.currentTimeMillis();
        long start = now - java.time.Duration.ofDays(12).toMillis();
        var rows = new ArrayList<Object[]>();
        for (int index = 0; index < BATCH_NAME_ROWS; index++) {
            long id = BATCH_NAME_BASE + index;
            rows.add(new Object[]{"audit-names-" + id, index == 2204 ? 30L : 29L, id,
                    "sql:" + id + "@v1", start, start + 1, index == 2202 ? now - 1 : now + 60_000});
        }
        jdbc.batchUpdate("insert into core_ai_audit_execution (id,organization_id,actor_id,feature,resource_reference,"
                + "started_at,finished_at,retention_expires_at,status,last_sequence) "
                + "values (?,?,?,'development-assistant',?,?,?,?,'COMPLETED',0)", rows);
        restriction.set(Set.of(29L));
        for (int page : List.of(2, 551)) {
            resourceChecks.set(0);
            var result = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(start))
                    .param("startedBefore", String.valueOf(start + 1)).param("actorName", "large roster")
                    .param("actorAccount", "batch-user").param("resourceName", "included source")
                    .param("sortBy", "duration").param("page", String.valueOf(page)).param("pageSize", "2"))
                    .andReturn().getResponse().getContentAsString());
            var expectedIds = page == 2 ? List.of("audit-names-12194", "audit-names-12192") : List.of();
            if (result.path("total").asLong(-1) != 1100 || !expectedIds.equals(result.path("items").findValuesAsText("executionId")))
                throw new AssertionError("large name filters must preserve exact intersection, stable page order and authorized total: " + result);
            if (resourceChecks.get() != 1) throw new AssertionError("Expected a single batch READ for matching sources");
        }
        jdbc.update("update core_ai_audit_execution set dataset_ref='9007199254740993' where id in ('audit-names-12193','audit-names-12194')");
        resourceChecks.set(0);
        var byDataset = json.readTree(mvc.perform(get("/ai/audit").param("startedFrom", String.valueOf(start))
                .param("startedBefore", String.valueOf(start + 1)).param("actorName", "large roster")
                .param("resourceName", "ordERS").param("pageSize", "1").param("page", "2"))
                .andReturn().getResponse().getContentAsString());
        if (byDataset.path("total").asInt() != 2 || !"audit-names-12193".equals(byDataset.at("/items/0/executionId").asText())
                || !"Other source 12193".equals(byDataset.at("/items/0/datasource/name").asText()) || resourceChecks.get() != 2)
            throw new AssertionError("Check only the matching dataset and the displayed source: " + resourceChecks + " checks, " + byDataset);
        restriction.set(null);
        System.out.println("PASS resource search over " + BATCH_NAME_ROWS + " calls, stable second page, " + resourceChecks + " resource checks for selective name");
    }
    private static String datasetCall(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, String scene,
            Map<String, ?> dataset, boolean sync) throws Exception {
        var request = new HashMap<String, Object>(dataset);
        request.putAll(Map.of("scene", scene, "resourceId", "11", "editorId", "audit-dataset", "sql", "select 1"));
        var opened = json.readTree(mvc.perform(post("/ai/conversations").contentType("application/json")
                .content(json.writeValueAsBytes(request))).andReturn().getResponse().getContentAsString());
        String session = "/ai/conversations/" + opened.path("sessionId").asText();
        var execution = json.readTree(mvc.perform(post(session + (sync ? "/turns" : "/executions")).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("contextVersion", opened.path("contextVersion").asText(),
                        "subscription", "mock-mvc-editor", "text", "audit-question")))).andReturn().getResponse().getContentAsString());
        if (sync) mvc.perform(delete(session));
        else await(mvc, json, execution, "COMPLETED");
        return "/ai/audit/" + execution.get("executionId").asText() + "/summary";
    }

    private static JsonNode assertResourceCount(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            String name, String id, int expected) throws Exception {
        var query = get("/ai/audit");
        if (name != null) query.param("resourceName", name);
        if (id != null) query.param("resourceId", id);
        var page = json.readTree(mvc.perform(query).andReturn().getResponse().getContentAsString());
        if (page.path("total").asInt(-1) != expected)
            throw new AssertionError("Unexpected resource matches for " + name + " / " + id + ": " + page.path("total"));
        return page;
    }

    private static DatasetGroupInfoDTO newDataset(String draftId) {
        var dto = new DatasetGroupInfoDTO();
        dto.setNodeType("dataset");
        dto.setAiDatasetDraftId(draftId);
        return dto;
    }

    private static void verifyDatasetResources(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            JdbcTemplate jdbc, EntityManager em, PlatformTransactionManager manager, BusiNodeVO folder,
            AiAccess access, Queue<Reply> replies, java.util.concurrent.atomic.AtomicReference<BusiPerCheckDTO> deniedDataset) throws Exception {
        var draft = UUID.randomUUID();
        String path = datasetCall(mvc, json, "dataset-sql", Map.of("datasetDraftId", draft), false);
        var original = json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString());
        if (!"UNSAVED".equals(original.at("/dataset/status").asText())
                || !"Order _ ledger".equals(original.at("/datasource/path").asText()) || original.toString().contains(draft.toString()))
            throw new AssertionError("A new dataset must keep its source without exposing its draft key: " + original);

        var tree = new io.dataease.dataset.server.DatasetTreeServer();
        setField(tree, "rootFolderCreatePermissionManage", new io.dataease.resource.RootFolderCreatePermissionManage() {
            @Override public void check(Long pid, BusiResourceEnum type) { }
        });
        var nextId = new java.util.concurrent.atomic.AtomicLong(12L);
        var tx = new org.springframework.transaction.support.TransactionTemplate(manager);
        setField(tree, "datasetGroupManage", new DatasetGroupManage(null) {
            @Override public DatasetGroupInfoDTO save(DatasetGroupInfoDTO dto, boolean rename, boolean encode) {
                return tx.execute(status -> {
                    dto.setId(nextId.getAndIncrement());
                    jdbc.update("insert into core_dataset_group values (?, 'dataset')", dto.getId());
                    return dto;
                });
            }
        });
        // Plain saves do not require an audit component. A failed save must not consume the draft.
        tree.create(newDataset(null));
        setField(tree, "aiAuditDrafts", new io.dataease.ai.audit.AiAuditDrafts(em, access, manager));
        nextId.set(12L);
        try {
            tree.create(newDataset(draft.toString()));
            throw new AssertionError("Duplicate dataset ID must fail");
        } catch (org.springframework.dao.DuplicateKeyException expected) { }
        tree.save(newDataset(UUID.randomUUID().toString()));
        if (!original.equals(json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString())))
            throw new AssertionError("A failed save or another draft must not change this dataset");

        // JPA flushes the link at commit. Its failure must not roll back the dataset or fail the request.
        jdbc.execute("alter table core_ai_audit_draft add constraint reject_link check (dataset_id <> 14)");
        var created = tree.create(newDataset(draft.toString()));
        if (created.getId() != 14L || jdbc.queryForObject("select count(*) from core_dataset_group where id = 14", Integer.class) != 1
                || !original.equals(json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString())))
            throw new AssertionError("An audit outage must leave the saved dataset intact and the draft unbound");
        tree.create(json.readValue("{\"nodeType\":\"dataset\",\"aiDatasetDraftId\":\"invalid\"}", DatasetGroupInfoDTO.class));

        long savedId = 9007199254740993L;
        nextId.set(savedId);
        tree.create(newDataset(draft.toString()));
        tree.save(newDataset(draft.toString()));
        long now = System.currentTimeMillis();
        jdbc.update("update core_ai_audit_draft set created_at=?", now - java.util.concurrent.TimeUnit.DAYS.toMillis(2));
        new io.dataease.ai.retention.AiRetentionCleanup(em, manager).clean();
        if (!jdbc.queryForList("select dataset_id from core_ai_audit_draft", Long.class).equals(List.of(savedId)))
            throw new AssertionError("Only the draft with a retained execution should remain linked");
        var saved = json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString());
        if (!"Sales / Orders".equals(saved.at("/dataset/path").asText())
                || !saved.path("datasource").equals(original.path("datasource"))) throw new AssertionError("Saved dataset context missing");

        jdbc.update("insert into per_busi_resource values (?, 3, true, false)", savedId);
        String sql = datasetCall(mvc, json, "dataset-sql", Map.of("datasetId", savedId), false);
        replies.add(new Reply(200, "application/json", """
                {"id":"audit","object":"chat.completion","choices":[{"index":0,"message":{"role":"assistant","content":"ok"},"finish_reason":"stop"}]}
                """));
        String calc = datasetCall(mvc, json, "dataset-calc-field",
                Map.of("calcField", Map.of("fieldId", 42, "dataset", Map.of("id", savedId))), true);
        folder.setName("Retail");
        String datasetId = String.valueOf(savedId);
        assertResourceCount(mvc, json, "rDeRs", null, 3);
        assertResourceCount(mvc, json, "Retail", null, 0);
        assertResourceCount(mvc, json, "Orders", datasetId, 3);
        assertResourceCount(mvc, json, "Orders", "11", 0);
        assertResourceCount(mvc, json, "ledger", datasetId, 0);
        for (String summary : List.of(path, sql, calc)) {
            var current = json.readTree(mvc.perform(get(summary)).andReturn().getResponse().getContentAsString());
            if (!"Retail / Orders".equals(current.at("/dataset/path").asText())
                    || !String.valueOf(savedId).equals(current.at("/dataset/id").asText()))
                throw new AssertionError("Both editors must show the current resource path: " + current);
        }
        deniedDataset.set(new BusiPerCheckDTO(folder.getId(), BusiResourceEnum.DATASET, AuthEnum.READ));
        var leafOnly = assertResourceCount(mvc, json, "Orders", datasetId, 3);
        if (!"Orders".equals(leafOnly.at("/items/0/dataset/path").asText()) || leafOnly.toString().contains("Retail"))
            throw new AssertionError("A readable dataset must not expose a denied parent directory");
        deniedDataset.set(new BusiPerCheckDTO(savedId, BusiResourceEnum.DATASET, AuthEnum.MANAGE));
        String denied = datasetCall(mvc, json, "dataset-sql", Map.of("datasetId", savedId), false);
        var fallback = json.readTree(mvc.perform(get(denied)).andReturn().getResponse().getContentAsString());
        if (fallback.hasNonNull("dataset") || !"11".equals(fallback.at("/datasource/id").asText()))
            throw new AssertionError("SQL must keep only its datasource when the session owner lacks dataset MANAGE");
        deniedDataset.set(new BusiPerCheckDTO(savedId, BusiResourceEnum.DATASET, AuthEnum.READ));
        assertResourceCount(mvc, json, "Orders", null, 0);
        assertResourceCount(mvc, json, null, datasetId, 3);
        jdbc.update("update core_ai_audit_execution set resource_reference='dataset-sql:19@v1' where dataset_ref=?", String.valueOf(savedId));
        var unavailable = json.readTree(mvc.perform(get(sql)).andReturn().getResponse().getContentAsString());
        if (!"FORBIDDEN".equals(unavailable.at("/dataset/status").asText())
                || !"DELETED".equals(unavailable.at("/datasource/status").asText())
                || unavailable.at("/dataset/name").isTextual() || unavailable.at("/dataset/path").isTextual()
                || unavailable.at("/datasource/path").isTextual())
            throw new AssertionError("Do not conflate missing resources with denied resources: " + unavailable);
        deniedDataset.set(null);
        folder.setChildren(List.of());
        jdbc.update("delete from per_busi_resource where id=?", savedId);
        jdbc.update("delete from core_dataset_group where id=?", savedId);
        var deleted = assertResourceCount(mvc, json, null, datasetId, 3);
        if (!"DELETED".equals(deleted.at("/items/0/dataset/status").asText()))
            throw new AssertionError("A deleted dataset must still match its recorded ID and show the deletion");
        System.out.println("PASS editor audit, rollback and isolated first save, current paths, same-resource filters, deletion and denied access");
    }

    private static void verifySynchronousDiagnostic(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json) throws Exception {
        var opened = mvc.perform(post("/ai/conversations").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("scene", "visualization-read", "resourceId", "11", "editorId", "diag-sync", "sql", "select 1"))))
                .andReturn().getResponse();
        var session = json.readTree(opened.getContentAsString());
        String sessionPath = "/ai/conversations/" + session.path("sessionId").asText();
        String question = "fixture synchronous request failure";
        var failed = mvc.perform(post(sessionPath + "/turns").header("X-DE-Error-Contract", "2")
                .contentType("application/json").content(json.writeValueAsBytes(
                        Map.of("contextVersion", session.path("contextVersion").asText(), "text", question))))
                .andReturn().getResponse();
        String id = json.readTree(failed.getContentAsString()).path("requestId").asText();
        requireIssuedId(id, null);
        if (failed.getStatus() < 400 || !id.equals(failed.getHeader("X-DE-Request-ID")))
            throw new AssertionError("The public assistant error must display the issued diagnostic ID");
        var matches = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", id)).andReturn().getResponse().getContentAsString());
        if (!matches.isArray() || matches.size() != 1 || !"FAILED".equals(matches.at("/0/status").asText()))
            throw new AssertionError("The assistant error ID must resolve its actual failed execution");
        String execution = matches.at("/0/executionId").asText();
        var detail = json.readTree(mvc.perform(get("/ai/audit/" + execution)).andReturn().getResponse().getContentAsString());
        if (!detail.at("/entries/0/requestBody").asText().contains(question))
            throw new AssertionError("The ID must lead to the recorded model request associated with that error");
        mvc.perform(delete(sessionPath));
        System.out.println("PASS AI audit resolves a real assistant HTTP error number to the model step captured for that request");
    }

    private static void verifyBackgroundDiagnostics(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            io.dataease.ai.engine.task.AiTaskManage tasks, JdbcTemplate jdbc, io.dataease.ai.retention.AiRetentionCleanup cleanup) throws Exception {
        var submitted = mvc.perform(post("/ai/tasks").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("capability", "visualization-read.assist", "scene", "visualization-read", "resourceId", "11",
                        "editorId", "background-diagnostics", "submissionKey", "background-diagnostics", "text", "failed first"))))
                .andReturn().getResponse();
        var task = json.readTree(submitted.getContentAsString());
        String originalReceipt = submitted.getHeader("X-DE-Request-ID");
        requireIssuedId(originalReceipt, null);
        if (!"QUEUED".equals(task.path("status").asText())) throw new AssertionError("The background request must first be queued");
        var queued = json.readTree(mvc.perform(get("/ai/audit/lookup").param("number", task.path("taskId").asText()))
                .andReturn().getResponse().getContentAsString());
        String queuedExecution = queued.at("/0/executionId").asText();
        if (queued.size() != 1 || queuedExecution.isBlank() || !"QUEUED".equals(queued.at("/0/status").asText())
                || queued.at("/0/lastSequence").asInt(-1) != 0 || queued.at("/0/tokenUsage/modelRequests").asInt(-1) != 0
                || !queued.at("/0/runStartedAt").isNull())
            throw new AssertionError("an admitted task must be visible while queued without any model evidence: " + queued);
        assertDiagnosticMatch(mvc, json, originalReceipt, queuedExecution);
        var timeoutRequest = Map.of("capability", "visualization-read.assist", "scene", "visualization-read", "resourceId", "11",
                "editorId", "queue-timeout", "submissionKey", "queue-timeout", "text", "Never sent");
        var expiring = json.readTree(mvc.perform(post("/ai/tasks").contentType("application/json")
                .content(json.writeValueAsBytes(timeoutRequest))).andReturn().getResponse().getContentAsString());
        jdbc.update("update core_ai_task_attempt set queue_deadline=? where id=?", System.currentTimeMillis() - 1, expiring.path("attemptId").asLong());
        tasks.start();
        var timedOut = awaitTask(mvc, json, "/ai/tasks/" + expiring.path("taskId").asText(), "FAILED");
        var timedOutSummary = json.readTree(mvc.perform(get("/ai/audit/" + timedOut.path("executionId").asText() + "/summary"))
                .andReturn().getResponse().getContentAsString());
        if (!"queue_timeout".equals(timedOutSummary.path("failureCode").asText()) || !"QUEUE".equals(timedOutSummary.at("/taskDiagnostics/stage").asText())
                || !timedOutSummary.path("runStartedAt").isNull() || timedOutSummary.path("lastSequence").asInt(-1) != 0
                || timedOutSummary.at("/tokenUsage/modelRequests").asInt(-1) != 0)
            throw new AssertionError("queue expiration must publish its reason and zero model requests: " + timedOutSummary);
        String path = "/ai/tasks/" + task.path("taskId").asText();
        var original = awaitTask(mvc, json, path, "FAILED");
        String originalExecution = original.path("executionId").asText();
        if (!originalExecution.equals(queuedExecution)) throw new AssertionError("dispatch replaced the accepted execution ID");
        assertDiagnosticMatch(mvc, json, originalReceipt, originalExecution);
        var timing = json.readTree(mvc.perform(get("/ai/audit/" + originalExecution + "/summary")).andReturn().getResponse().getContentAsString());
        if (timing.path("startedAt").asLong() < task.path("createdAt").asLong()
                || timing.path("startedAt").asLong() >= original.path("startedAt").asLong()
                || timing.path("runStartedAt").asLong() != original.path("startedAt").asLong()
                || timing.path("durationMillis").asLong() != timing.path("finishedAt").asLong() - timing.path("startedAt").asLong())
            throw new AssertionError("Background audit must include this attempt's queue wait and preserve its claim time");

        var details = timing.path("taskDiagnostics");
        if (!"response_content_invalid".equals(timing.path("failureCode").asText())
                || !"RESPONSE".equals(details.path("stage").asText()) || details.path("httpStatus").asInt() != 200
                || !"delta.content".equals(details.path("fieldPath").asText()) || !"string".equals(details.path("expectedType").asText())
                || !"boolean".equals(details.path("actualType").asText()))
            throw new AssertionError("Background text streams must retain the final response diagnosis: " + details);
        var retry = mvc.perform(post(path + "/retry").contentType("application/json").content(json.writeValueAsBytes(
                Map.of("retryKey", "background-diagnostics-retry", "expectedAttemptId", original.path("attemptId").asText()))))
                .andReturn().getResponse();
        String retryReceipt = retry.getHeader("X-DE-Request-ID");
        requireIssuedId(retryReceipt, originalReceipt);
        var next = awaitTask(mvc, json, path, "COMPLETED");
        String nextExecution = next.path("executionId").asText();
        if (nextExecution.isBlank() || nextExecution.equals(originalExecution)) throw new AssertionError("A task retry needs its own execution");
        assertDiagnosticMatch(mvc, json, retryReceipt, nextExecution);
        var retried = json.readTree(mvc.perform(get("/ai/audit/" + nextExecution + "/summary")).andReturn().getResponse().getContentAsString());
        if (retried.path("startedAt").asLong() < original.path("finishedAt").asLong()
                || retried.path("runStartedAt").asLong() != next.path("startedAt").asLong())
            throw new AssertionError("Background retry inherited the original task's queue clock");
        long expired = System.currentTimeMillis() - 1;
        jdbc.update("update core_ai_task_attempt set delivery_expires_at=? where id=?", expired, original.path("attemptId").asLong());
        cleanup.clean();
        assertDiagnosticMatch(mvc, json, originalReceipt, originalExecution);
        jdbc.update("update core_ai_audit_execution set retention_expires_at=? where id=?", expired, originalExecution);
        assertDiagnosticMatch(mvc, json, originalReceipt, null);
        cleanup.clean();
        assertDiagnosticMatch(mvc, json, retryReceipt, nextExecution);
        System.out.println("PASS AI background request ID follows the admitted attempt through delivery expiry and stops resolving at audit expiry");
    }

    private static com.fasterxml.jackson.databind.JsonNode awaitTask(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            String path, String status) throws Exception {
        for (int attempt = 0; attempt < 300; attempt++) {
            var result = json.readTree(mvc.perform(get(path)).andReturn().getResponse().getContentAsString());
            if (status.equals(result.path("status").asText())) return result;
            Thread.sleep(20);
        }
        throw new AssertionError("Background task did not reach " + status);
    }

    private static void requireIssuedId(String id, String supplied) {
        if (id == null || !id.matches("[0-9a-f]{32}") || id.equals(supplied))
            throw new AssertionError("AI HTTP requests use a new server-issued ID");
    }

    private static void verifyRefusal(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, JdbcTemplate jdbc,
            java.util.concurrent.atomic.AtomicReference<String> mode, java.util.concurrent.atomic.AtomicReference<Boolean> decision,
            java.util.concurrent.atomic.AtomicReference<Set<Long>> restriction) throws Exception {
        mode.set("audit-offline");
        var draft = Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "refusal", "sql", "sensitive-input");
        var offline = mvc.perform(post("/ai/conversations").header("X-DE-Error-Contract", "2")
                .contentType("application/json").content(json.writeValueAsBytes(draft))).andReturn().getResponse();
        var rejection = json.readTree(offline.getContentAsByteArray());
        if (offline.getStatus() != 409 || !"i18n_ai_model_disabled".equals(rejection.path("messageKey").asText())
                || !"REJECTED".equals(rejection.at("/data/admission").asText()) || rejection.path("data").has("diagnosticId"))
            throw new AssertionError("Audit outage must preserve the specific refusal without a diagnostic number: " + rejection);
        mode.set("normal");
        assertDiagnosticMatch(mvc, json, rejection.path("requestId").asText(), null);
        var response = mvc.perform(post("/ai/conversations").header("X-DE-Error-Contract", "2")
                .contentType("application/json").content(json.writeValueAsBytes(draft))).andReturn().getResponse();
        String number = json.readTree(response.getContentAsByteArray()).at("/data/diagnosticId").asText();
        assertDiagnosticMatch(mvc, json, number, number);
        var refusedList = json.readTree(mvc.perform(get("/ai/audit").param("status", "REJECTED")).andReturn().getResponse().getContentAsByteArray());
        var record = refusedList.at("/items/0");
        if (refusedList.path("total").asInt() != 1 || !number.equals(record.path("executionId").asText())
                || !"model_disabled".equals(record.path("failureCode").asText()) || refusedList.toString().contains("sensitive-input")
                || record.path("retentionExpiresAt").asLong() - record.path("startedAt").asLong() != java.util.concurrent.TimeUnit.DAYS.toMillis(45))
            throw new AssertionError("Expected the retained safe reason and configured expiry: " + refusedList);
        decision.set(false);
        assertDiagnosticMatch(mvc, json, number, null);
        denied(mvc, "/ai/audit/" + number + "/summary");
        denied(mvc, "/ai/audit/" + number + "/entries");
        decision.set(true);
        mode.set("community-user");
        assertDiagnosticMatch(mvc, json, number, null);
        denied(mvc, "/ai/audit/" + number + "/summary");
        mode.set("community-admin");
        assertDiagnosticMatch(mvc, json, number, number);
        // Move the fixture to an organization that neither community nor an unrelated workspace can see.
        jdbc.update("update core_ai_audit_execution set organization_id=29 where id=?", number);
        assertDiagnosticMatch(mvc, json, number, null);
        mode.set("normal");
        restriction.set(Set.of(31L));
        assertDiagnosticMatch(mvc, json, number, null);
        denied(mvc, "/ai/audit/" + number + "/summary");
        if (!json.readTree(mvc.perform(get("/ai/audit").param("status", "REJECTED")).andReturn().getResponse().getContentAsByteArray()).path("items").isEmpty())
            throw new AssertionError("Other workspaces cannot see a refusal in the list");
        restriction.set(Set.of(29L));
        assertDiagnosticMatch(mvc, json, number, number);
        restriction.set(null);
        jdbc.update("update core_ai_audit_execution set retention_expires_at=1 where id=?", number);
        assertDiagnosticMatch(mvc, json, number, null);
        denied(mvc, "/ai/audit/" + number + "/summary");
        if (!json.readTree(mvc.perform(get("/ai/audit").param("status", "REJECTED")).andReturn().getResponse().getContentAsByteArray()).path("items").isEmpty())
            throw new AssertionError("Expired refusals must disappear from the list");
        System.out.println("PASS refusal audit respects outage, administrator authorization and expiry without recording SQL");
    }

    private static com.fasterxml.jackson.databind.JsonNode assertDiagnosticMatch(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json,
            String number, String expectedExecution) throws Exception {
        var response = mvc.perform(get("/ai/audit/lookup").param("number", number)).andReturn().getResponse();
        var result = json.readTree(response.getContentAsString());
        if (response.getStatus() != 200 || !result.isArray()
                || !result.findValuesAsText("executionId").equals(expectedExecution == null ? List.of() : List.of(expectedExecution)))
            throw new AssertionError("Diagnostic ID must resolve only its retained and authorized execution: " + result);
        return result.path(0);
    }

    private static AiAuditNames auditNames(EntityManager em, AiAccess auditAccess, StaticListableBeanFactory beans, BusiNodeVO folder) {
        var users = (UserApi) java.lang.reflect.Proxy.newProxyInstance(AuditRegression.class.getClassLoader(),
                new Class<?>[]{UserApi.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("listUserInfosByIds")) return null;
                    var profiles = Map.of(101L, Map.of("id", 101L, "name", "Operations % Primary", "account", "alice.ops"),
                            102L, Map.of("id", 102L, "name", "Operations Primary", "account", "bob.ops"),
                            103L, Map.of("id", 103L, "name", "Operations % Primary", "account", "alice.ops"));
                    return ((List<?>) args[0]).stream().map(id -> {
                        if (id instanceof Long actor && actor >= BATCH_NAME_BASE && actor < BATCH_NAME_BASE + BATCH_NAME_ROWS
                                && actor != BATCH_NAME_BASE + 2200) {
                            return Map.of("id", actor, "name", "Large roster", "account", "batch-user-" + actor);
                        }
                        return profiles.get(id);
                    }).filter(Objects::nonNull).toList();
                });
        var organizations = (OrgApi) java.lang.reflect.Proxy.newProxyInstance(AuditRegression.class.getClassLoader(),
                new Class<?>[]{OrgApi.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("pageTree")) return null;
                    var parent = new OrgPageVO();
                    parent.setId(28L);
                    parent.setName("Workspace without records");
                    var operations = new OrgPageVO();
                    operations.setId(29L);
                    operations.setName("Operations workspace");
                    var other = new OrgPageVO();
                    other.setId(30L);
                    other.setName("Other workspace");
                    parent.setChildren(List.of(operations, other));
                    return List.of(parent);
                });
        var datasources = (DatasourceApi) java.lang.reflect.Proxy.newProxyInstance(AuditRegression.class.getClassLoader(),
                new Class<?>[]{DatasourceApi.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("tree")) return null;
                    var sources = new ArrayList<>(List.of(datasource(11L, "Order _ ledger"), datasource(110L, "Order archive"),
                            datasource(12L, "Order _ ledger")));
                    for (long id = BATCH_NAME_BASE; id < BATCH_NAME_BASE + BATCH_NAME_ROWS; id++) {
                        sources.add(datasource(id, id % 2 == 0 ? "Included source " + id : "Other source " + id));
                    }
                    return sources;
                });
        beans.addBean("auditUsers", users);
        beans.addBean("auditOrganizations", organizations);
        beans.addBean("auditDatasources", datasources);
        beans.addBean("auditDatasets", new DatasetGroupManage(null) {
            @Override public List<BusiNodeVO> tree(io.dataease.model.BusiNodeRequest request) {
                return List.of(folder);
            }
        });
        var resources = new AiAuditResources(em, auditAccess,
                beans.getBeanProvider(io.dataease.api.permissions.auth.api.InteractiveAuthApi.class),
                new io.dataease.system.manage.CorePermissionManage(), beans.getBeanProvider(DatasourceApi.class),
                beans.getBeanProvider(DatasetGroupManage.class));
        beans.addBean("auditResources", resources);
        return new AiAuditNames(beans.getBeanProvider(UserApi.class), beans.getBeanProvider(OrgApi.class), resources);
    }

    private static BusiNodeVO datasource(long id, String name) {
        var source = new BusiNodeVO();
        source.setId(id);
        source.setName(name);
        source.setLeaf(true);
        return source;
    }

    private static void insertExecution(JdbcTemplate jdbc, String execution, Long organization, long start, long expires) {
        jdbc.update("insert into core_ai_audit_execution (id,organization_id,started_at,finished_at,retention_expires_at,status,last_sequence) values (?,?,?,?,?,'COMPLETED',0)",
                execution, organization, start, start + 1, expires);
    }
    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder executionRequest(
            org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, String base, String editor, String question) throws Exception {
        var session = json.readTree(mvc.perform(post(base).contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("scene", "visualization-read", "resourceId", "11", "editorId", editor, "sql", "select 1"))))
                .andReturn().getResponse().getContentAsByteArray());
        return post(base + "/" + session.path("sessionId").asText() + "/executions").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("contextVersion", session.path("contextVersion").asText(), "text", question)));
    }
    private static com.fasterxml.jackson.databind.JsonNode invoke(org.springframework.test.web.servlet.MockMvc mvc, ObjectMapper json, String editor) throws Exception {
        return json.readTree(mvc.perform(executionRequest(mvc, json, "/ai/conversations", editor, "audit-question"))
                .andReturn().getResponse().getContentAsByteArray());
    }
    private static void waitFor(java.util.concurrent.CountDownLatch gate) {
        try { if (!gate.await(18, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for audit test boundary"); }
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
