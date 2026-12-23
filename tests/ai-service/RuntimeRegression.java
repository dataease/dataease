package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.entity.*;
import io.dataease.ai.dao.repository.*;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ai.runtime.*;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.*;
import org.springframework.ai.chat.messages.*;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;
import java.util.*;
import java.util.concurrent.atomic.*;

public final class RuntimeRegression {
    private static void rejects(String code, Runnable action) {
        try { action.run(); throw new AssertionError("Expected " + code); }
        catch (AiErrors.Failure failure) { if (!code.equals(failure.safeCode())) throw failure; }
    }
    private static void usageReads(AiRuntimeManage runtime, AiConfigurationManage configuration,
                                   CoreAiOrgPolicyRepository policies, AiAccess access) throws Exception {
        // Current identity is synthetic here; settings and workspace policies are read from isolated H2.
        var field = AiConfigurationManage.class.getDeclaredField("em"); field.setAccessible(true);
        var em = (jakarta.persistence.EntityManager) field.get(configuration);
        var tx = new org.springframework.transaction.support.TransactionTemplate(new org.springframework.orm.jpa.JpaTransactionManager(em.getEntityManagerFactory()));
        long org = 987654321L;
        var owner = new AiAccess.Identity(1L, org, null, access.mode());
        var policy = new CoreAiOrgPolicy(); policy.setOrgId(org); policy.setUsageEpoch(7L);
        tx.executeWithoutResult(status -> em.persist(policy));
        long globalEpoch = configuration.setting().getUsageEpoch();
        try {
            int settings = ConversationRegression.settingsReads(), organizations = ConversationRegression.organizationReads();
            for (int read = 0; read < 3; read++) {
                if (!(globalEpoch + ":7").equals(runtime.usageRevision(owner))) throw new AssertionError("current workspace shutdown epoch");
            }
            if (ConversationRegression.settingsReads() - settings != 3 || ConversationRegression.organizationReads() - organizations != 3)
                throw new AssertionError("each usage revision check must read global settings and workspace policy only once");
            tx.executeWithoutResult(status -> { var current = em.find(CoreAiOrgPolicy.class, org); current.setMode("DISABLED"); current.setUsageEpoch(8L); });
            try { runtime.usageRevision(owner); throw new AssertionError("workspace disablement reused a previous grant"); }
            catch (AiErrors.Failure denied) { if (!"organization_disabled".equals(denied.safeCode())) throw denied; }
            tx.executeWithoutResult(status -> { var current = em.find(CoreAiOrgPolicy.class, org); current.setMode("INHERIT"); current.setUsageEpoch(9L); });
            if (!(globalEpoch + ":9").equals(runtime.usageRevision(owner))) throw new AssertionError("workspace off/on must publish the new epoch on the next check");
            tx.executeWithoutResult(status -> policies.deleteById(org));
            if (!(globalEpoch + ":0").equals(runtime.usageRevision(owner))) throw new AssertionError("missing workspace policy inherits the global setting");
            int beforeCommunity = ConversationRegression.organizationReads();
            runtime.usageRevision(new AiAccess.Identity(1L, null, null, access.mode()));
            if (ConversationRegression.organizationReads() != beforeCommunity) throw new AssertionError("community usage must not query workspace policy");
            System.out.println("PASS usage policy: one settings and one workspace SQL per check, fresh disable/off-on epochs, inherited missing policy and no community workspace reads");
        } finally { tx.executeWithoutResult(status -> { if (policies.existsById(org)) policies.deleteById(org); }); }
    }
    public static void run(AiConfigurationManage configuration, CoreAiOrgPolicyRepository policies, AiSecrets keys,
                           AiAdmission admission, AiAccess access) throws Exception {
        AtomicBoolean allowed = new AtomicBoolean(true);
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean revokeOnResponse = new AtomicBoolean();
        AiFeature feature = new AiFeature() {
            public String code(){return "synthetic-sql";}
            public void authorize(AiExecutionContext context){if(!allowed.get())throw AiErrors.error("forbidden");}
            public void authorizeInput(AiExecutionContext context, Prompt prompt){
                authorize(context);
                // 故意修改业务收到的校验副本，不能影响底座已经检查的真实参数。
                ((org.springframework.ai.openai.OpenAiChatOptions)prompt.getOptions()).setModel("changed-by-inspector");
            }
            public void checkSampleConfirmation(AiExecutionContext context){if(!"confirmed".equals(context.scope().confirmation()))throw AiErrors.error("samples_denied");}
            public TaskIdentity taskIdentity(String id){return new TaskIdentity(1L,null,"v1");}
        };
        AiTransport transport = new AiTransport(new AiOutboundPolicy(),admission,new ObjectMapper()) {
            @Override public ChatResponse callModel(AiConfigurationManage.Connection c,CoreAiSetting s,Prompt p,long deadline,Runnable recheck, io.dataease.ai.audit.AiAuditManage.ModelCapture capture, io.dataease.ai.engine.runtime.AiRecovery recovery){
                recheck.run();calls.incrementAndGet();
                if(!"general-chat".equals(p.getOptions().getModel()))throw new AssertionError("resolved model");
                if (revokeOnResponse.get()) allowed.set(false);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("OK"))));
            }
        };
        var beans=new StaticListableBeanFactory(Map.of("feature",feature));
        AiRuntimeManage provider=new AiRuntimeManage(beans.getBeanProvider(AiFeature.class),configuration,policies,keys,transport,new ObjectMapper(),access);
        var attributes=new ServletRequestAttributes(new MockHttpServletRequest());RequestContextHolder.setRequestAttributes(attributes);
        try{
            usageReads(provider, configuration, policies, access);
            var scope=new AiDataScope("dataset:1@v1","permissions:v1",null,false,null);
            var context=provider.current("synthetic-sql",scope);
            ChatModel revoked=provider.current(context);
            if(!"OK".equals(revoked.call("hello")))throw new AssertionError("direct call");
            if(!"OK".equals(ChatClient.builder(revoked).build().prompt().user("hello via ChatClient").call().content()))throw new AssertionError("ChatClient call");
            revokeOnResponse.set(true);
            rejects("forbidden", () -> revoked.call("revoke during generation"));
            revokeOnResponse.set(false); allowed.set(true);
            var model = provider.current(provider.current("synthetic-sql", scope));
            int before=calls.get();
            var advisor = new org.springframework.ai.chat.client.advisor.api.CallAdvisor() {
                public String getName(){return "synthetic-over-budget";}
                public int getOrder(){return 0;}
                public org.springframework.ai.chat.client.ChatClientResponse adviseCall(org.springframework.ai.chat.client.ChatClientRequest request, org.springframework.ai.chat.client.advisor.api.CallAdvisorChain chain){
                    return chain.nextCall(new org.springframework.ai.chat.client.ChatClientRequest(new Prompt("x".repeat(30001)),request.context()));
                }
            };
            rejects("input_limit", () -> ChatClient.builder(model).defaultAdvisors(advisor).build().prompt("short before advisor").call().content());
            rejects("input_limit", () -> model.call("x".repeat(30001)));
            try {
                model.stream(new Prompt("hello")).blockLast();
                throw new AssertionError("A non-streaming SDK entry must reject the stream");
            } catch (AiErrors.Failure failure) {
                if (!"unsupported".equals(failure.safeCode()) || !"i18n_ai_operation_unavailable".equals(failure.getMessageKey()))
                    throw new AssertionError("An entry restriction must not be described as a model rejection");
            }
            if(calls.get()!=before)throw new AssertionError("rejected capability reached transport");
            allowed.set(false); rejects("forbidden", () -> model.call("hello")); allowed.set(true);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
            rejects("forbidden", () -> model.call("hello"));
            RequestContextHolder.setRequestAttributes(attributes);
            var boundScope=new AiDataScope("dataset:1@v1","permissions:v1",AiPromptFingerprint.of(new Prompt("original")),false,null);
            var bound=provider.current(provider.current("synthetic-sql",boundScope));
            rejects("scope_changed", () -> bound.call("changed"));
            var sampleScope=new AiDataScope("dataset:1@v1","permissions:v1",AiPromptFingerprint.of(new Prompt("sample")),true,"confirmed");
            var sample=provider.current(provider.current("synthetic-sql",sampleScope));
            rejects("samples_denied", () -> sample.call("sample"));
            var task=provider.current(provider.task("synthetic-sql","task-1",sampleScope));
            rejects("samples_denied", () -> task.call("sample"));
            if (Boolean.getBoolean("ai.test.runtimeOnly")) {
                var slots = new java.util.ArrayList<AiExecutionContext>();
                try {
                    int limit = configuration.setting().getTaskMaxRunning();
                    for (int i = 0; i < limit; i++) {
                        var nativeTask = provider.task("synthetic-sql", "native-" + i, scope);
                        slots.add(nativeTask);
                        if (!"OK".equals(provider.current(nativeTask).call("native job"))) throw new AssertionError("registered task denied");
                    }
                    try (var extra = provider.task("synthetic-sql", "native-extra", scope)) {
                        try { provider.current(extra).call("full"); throw new AssertionError("direct SDK bypassed background capacity"); }
                        catch (AiErrors.Failure expected) { if (!"concurrency".equals(expected.safeCode())) throw expected; }
                        slots.removeFirst().close();
                        if (!"OK".equals(provider.current(extra).call("free"))) throw new AssertionError("native slot not released");
                    }
                } finally { slots.forEach(AiExecutionContext::close); }
                System.out.println("PASS registered SDK background attempts share durable capacity and release on close");
            }
            before = calls.get();
            var pending = provider.current(provider.current("synthetic-sql", scope));
            Long id = configuration.setting().getDefaultModelId();
            String token = configuration.impact("DISABLE", id.toString()).token();
            configuration.action(id, new io.dataease.api.ai.config.AiConfigDtos.ModelAction(configuration.detail(id).rowVersion(), false, token), false);
            rejects("scope_changed", () -> pending.call("model disabled before admission"));
            configuration.action(id, new io.dataease.api.ai.config.AiConfigDtos.ModelAction(configuration.detail(id).rowVersion(), true, null), false);
            if (calls.get() != before) throw new AssertionError("rejected foreground call reached transport");
            var unaccepted = provider.current(provider.current("synthetic-sql", scope));
            try (var accepted = provider.current("synthetic-sql", scope)) {
                var running = provider.current(accepted);
                running.call("accepted before shutdown");
                var configMvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new io.dataease.ai.server.AiConfigurationServer(configuration, null)).build();
                var mapper = new ObjectMapper();
                var off = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(configMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/ai/settings")).andReturn().getResponse().getContentAsString());
                off.put("expectedVersion", off.path("rowVersion").asLong()); off.put("enabled", false);
                off.put("impactToken", mapper.readTree(configMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/ai/settings/impact").param("defaultModelId", off.path("defaultModelId").asText()).param("enabled", "false")).andReturn().getResponse().getContentAsString()).path("token").asText());
                if (configMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/ai/settings").contentType("application/json").content(mapper.writeValueAsBytes(off))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("native epoch off accepted");
                var on = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(configMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/ai/settings")).andReturn().getResponse().getContentAsString());
                on.put("expectedVersion", on.path("rowVersion").asLong()); on.put("enabled", true);
                if (configMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/ai/settings").contentType("application/json").content(mapper.writeValueAsBytes(on))).andReturn().getResponse().getStatus() != 200) throw new AssertionError("native epoch on accepted");
                if (!"OK".equals(running.call("same accepted attempt"))) throw new AssertionError("accepted attempt lost snapshot");
            }
            int beforeOldContext = calls.get();
            rejects("scope_changed", () -> unaccepted.call("old native context"));
            if (calls.get() != beforeOldContext) throw new AssertionError("revoked native epoch reached transport");
            try (var fresh = provider.current("synthetic-sql", scope)) {
                if (!"OK".equals(provider.current(fresh).call("fresh native attempt"))) throw new AssertionError("fresh native context may bind current epoch");
            }
            System.out.println("PASS AI native call and ChatClient, final input budget, stream rejection, revocation, context isolation and scope binding");
        }finally{RequestContextHolder.resetRequestAttributes();transport.close();}
    }
}
