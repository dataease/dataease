package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.configuration.AiModelTestManage;
import io.dataease.ai.dao.repository.CoreAiOrgPolicyRepository;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.security.credential.AiSecrets;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.dataease.api.ai.config.AiConfigDtos.*;
import io.dataease.api.ai.runtime.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class TokenCapabilityRegression {
    private static Candidate candidate(AiConfigurationManage config,String address){
        Draft draft=config.draft();Candidate c=new Candidate();c.setId(draft.id());c.setDraftHandle(draft.draftHandle());c.setName("Native completion "+draft.id());c.setProvider("OPENAI_COMPATIBLE");c.setBaseUrl(address);c.setApiKey("synthetic-key");c.setModelIdentifier("completion-only");return c;
    }
    public static void run(AiConfigurationManage config,CoreAiOrgPolicyRepository policies,AiAccess access,AiSecrets keys,AiAdmission admission,AtomicBoolean permitted)throws Exception{
        var json=new ObjectMapper();var requests=new AtomicInteger();var mode=new AtomicInteger();var bodies=new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var handlers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(handlers);
        var block = new AtomicBoolean();
        var entered = new CountDownLatch(4);
        var release = new CountDownLatch(1);
        Runnable barrier = () -> {
            if (!block.get()) return;
            entered.countDown();
            try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("probe did not release"); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        };
        server.createContext("/v1/models", exchange -> {
            barrier.run();
            byte[] bytes = "{\"data\":[{\"id\":\"completion-only\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try { exchange.getResponseBody().write(bytes); } finally { exchange.close(); }
        });
        server.createContext("/v1/chat/completions",exchange->{
            barrier.run();
            requests.incrementAndGet();var body=json.readTree(exchange.getRequestBody());synchronized(bodies){bodies.add(body);}
            boolean firstStyle=body.has("max_tokens");String response;int status;
            if(mode.get()==1){status=400;response="{\"error\":{\"code\":\"invalid_request_error\",\"param\":\"model\",\"message\":\"synthetic-private-error\"}}";}
            else if(firstStyle || mode.get()==2){status=400;response="{\"error\":{\"code\":\"unsupported_parameter\",\"param\":\""+(firstStyle?"max_tokens":"max_completion_tokens")+"\",\"message\":\"synthetic-private-error\"}}";if(mode.get()==3)permitted.set(false);}
            else if(body.has("response_format") && !"json_object".equals(body.path("response_format").path("type").asText())) {
                status=400;response="{\"error\":{\"code\":\"invalid_request_error\",\"param\":\"response_format\"}}";
            }
            else {
                status=200;
                String content=body.has("response_format")?switch(mode.get()) {
                    case 4 -> "{\"ok\":true,\"extra\":1}";
                    case 5 -> "{\"ok\":false}";
                    case 6 -> "{\"ok\":\"true\"}";
                    case 7 -> "not JSON";
                    case 8 -> "{\"ok\":true} {\"extra\":1}";
                    default -> "{\"ok\":true}";
                }:"OK";
                response=json.writeValueAsString(Map.of("id","synthetic-id","object","chat.completion","choices",List.of(Map.of(
                        "index",0,"message",Map.of("role","assistant","content",content),"finish_reason","stop"))));
            }
            byte[] bytes=response.getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);try{exchange.getResponseBody().write(bytes);}finally{exchange.close();}
        });server.start();
        var outbound=new AiOutboundPolicy() {public String normalize(String url){return url;}public InetAddress[] resolve(String host)throws UnknownHostException{return InetAddress.getAllByName(host);}};
        var deadlines=Collections.synchronizedList(new ArrayList<Long>());
        var discoveryDeadline = new AtomicLong();
        var transport=new AiTransport(outbound,admission,json){
            @Override public List<String> discover(AiConfigurationManage.Connection c, io.dataease.ai.dao.entity.CoreAiSetting s, long deadline, Runnable recheck) {
                discoveryDeadline.set(deadline); return super.discover(c, s, deadline, recheck);
            }
            @Override public org.springframework.ai.chat.model.ChatResponse call(AiConfigurationManage.Connection c,io.dataease.ai.dao.entity.CoreAiSetting s,Prompt p,boolean task,long deadline,Runnable recheck){deadlines.add(deadline);return super.call(c,s,p,task,deadline,recheck);}
        };
        try{
            var tests=new AiModelTestManage(config,transport,access,json);String address="http://127.0.0.1:"+server.getAddress().getPort()+"/v1";
            Candidate c=candidate(config,address);
            long beforeTest = System.currentTimeMillis();
            TestResult result=tests.test(c,false);
            if (deadlines.isEmpty() || deadlines.get(0) < beforeTest + 60000 || deadlines.get(0) > System.currentTimeMillis() + 60000)
                throw new AssertionError("connection test did not use its fixed 60s deadline");
            if(!result.basic()||!result.structured()||requests.get()!=3||deadlines.stream().distinct().count()!=1)throw new AssertionError("finite capability negotiation/shared deadline");
            if(!bodies.get(0).has("max_tokens")||bodies.get(1).has("max_tokens")||!bodies.get(2).has("max_completion_tokens"))throw new AssertionError("schema must use negotiated field");
            var format=bodies.get(2).path("response_format");
            if(!"json_object".equals(format.path("type").asText())||format.has("json_schema"))throw new AssertionError("OpenAI compatible JSON mode");
            String basicPrompt = bodies.get(0).at("/messages/0/content").asText();
            String structuredPrompt = bodies.get(2).at("/messages/0/content").asText();
            if (!basicPrompt.contains("只回复 OK") || !basicPrompt.equals(bodies.get(1).at("/messages/0/content").asText())
                    || !structuredPrompt.contains("JSON") || !structuredPrompt.contains("{\"ok\":true}"))
                throw new AssertionError("Negotiation must preserve the basic probe; JSON mode needs its keyword and exact target object");
            String proof=result.testProof();String[] parts=proof.split("\\.");String payload=new String(Base64.getUrlDecoder().decode(parts[1]),StandardCharsets.UTF_8).replace("MAX_COMPLETION_TOKENS","MAX_TOKENS");
            c.setTestProof(parts[0]+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8))+"."+parts[2]);
            try{config.save(c,true);throw new AssertionError("tampered capability accepted");}catch(AiErrors.Failure expected){}
            c.setTestProof(proof);Model saved=config.save(c,true);if(!"MAX_COMPLETION_TOKENS".equals(saved.outputTokenParameter()))throw new AssertionError("capability not saved");
            var s=config.setting();Long oldDefault=s.getDefaultModelId();config.saveSettings(new SettingsChange(s.getRowVersion(),true,saved.id(),false,60,30000,4096,5,2,config.impact("SETTINGS",saved.id()+":true").token()));
            AiFeature feature=new AiFeature(){public String code(){return "completion-test";}public void authorize(AiExecutionContext c){}public void authorizeInput(AiExecutionContext c,Prompt p){}};
            var provider=new AiRuntimeManage(new StaticListableBeanFactory(Map.of("feature",feature)).getBeanProvider(AiFeature.class),config,policies,keys,transport,json,access);
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
            io.dataease.permission.util.V3UserUtil.setUid(1L);
            try (var context = provider.current("completion-test", new AiDataScope("dataset:1@v1", "permissions:v1", null, false, null))) {
                if (!"OK".equals(provider.current(context).call("runtime"))) throw new AssertionError("runtime result");
            } finally {
                io.dataease.permission.util.V3UserUtil.clear();
                RequestContextHolder.resetRequestAttributes();
            }
            var last=bodies.get(bodies.size()-1);if(last.has("max_tokens")||!last.has("max_completion_tokens"))throw new AssertionError("runtime default ignored capability");
            Candidate inline=new Candidate();inline.setId(saved.id());inline.setExpectedVersion(saved.rowVersion());inline.setExpectedConfigRevision(saved.configRevision());inline.setProvider(saved.provider());inline.setBaseUrl(saved.baseUrl());inline.setModelIdentifier(saved.modelIdentifier());
            TestResult inlineResult=tests.test(inline,true);if(!inlineResult.structured()||inlineResult.testProof()!=null)throw new AssertionError("inline test must not expose a save proof");
            s=config.setting();config.saveSettings(new SettingsChange(s.getRowVersion(),true,oldDefault,false,60,30000,4096,5,2,config.impact("SETTINGS",oldDefault+":true").token()));
            mode.set(1);int before=requests.get();if(tests.test(candidate(config,address),false).basic()||requests.get()!=before+1)throw new AssertionError("ordinary 400 retried");
            mode.set(2);before=requests.get();if(tests.test(candidate(config,address),false).basic()||requests.get()!=before+2)throw new AssertionError("negotiation loop");
            mode.set(3);before=requests.get();try{tests.test(candidate(config,address),false);throw new AssertionError("revoked negotiation continued");}catch(AiErrors.Failure expected){}finally{permitted.set(true);}
            if(requests.get()!=before+1)throw new AssertionError("negotiation bypassed reauthorization");
            for(int invalid:new int[]{4,5,6,7,8}) {
                mode.set(invalid);before=requests.get();TestResult rejected=tests.test(candidate(config,address),false);
                if(!rejected.basic()||rejected.structured()||rejected.testProof()!=null||!"response_invalid".equals(rejected.errorCode())
                        ||requests.get()!=before+3)throw new AssertionError("invalid JSON structure accepted or retried: "+invalid);
            }
            mode.set(0);
            var probeCandidate = candidate(config, address);
            long beforeDiscover = System.currentTimeMillis();
            if (!tests.discover(probeCandidate).equals(List.of("completion-only"))
                    || discoveryDeadline.get() < beforeDiscover + 60000 || discoveryDeadline.get() > System.currentTimeMillis() + 60000)
                throw new AssertionError("model discovery did not use its fixed 60s deadline");
            block.set(true);
            try (var callers = Executors.newVirtualThreadPerTaskExecutor()) {
                var discoveryA = callers.submit(() -> tests.discover(probeCandidate));
                var discoveryB = callers.submit(() -> tests.discover(probeCandidate));
                var probeA = callers.submit(() -> tests.test(probeCandidate, false));
                var probeB = callers.submit(() -> tests.test(probeCandidate, false));
                try {
                    if (!entered.await(4, TimeUnit.SECONDS)) throw new AssertionError("two simultaneous probes of each kind did not reach provider");
                    for (Runnable extra : List.<Runnable>of(() -> tests.discover(probeCandidate), () -> tests.test(probeCandidate, false))) {
                        try { extra.run(); throw new AssertionError("unbounded management probe"); }
                        catch (AiErrors.Failure busy) { if (!"concurrency".equals(busy.safeCode())) throw busy; }
                        permitted.set(false);
                        try { extra.run(); throw new AssertionError("unauthorized management probe"); }
                        catch (AiErrors.Failure denied) { if (!"forbidden".equals(denied.safeCode())) throw denied; }
                        finally { permitted.set(true); }
                    }
                } finally { block.set(false); release.countDown(); }
                if (discoveryA.get().size() != 1 || discoveryB.get().size() != 1 || !probeA.get().structured() || !probeB.get().structured())
                    throw new AssertionError("in-flight management operations were displaced");
            }
            System.out.println("PASS two discovery operations + two connection tests, independent fixed 60s deadlines, capacity refusal and permission recheck");
            System.out.println("PASS AI JSON-only compatible provider, strict local structure/trailing-content validation, token negotiation, signed capability, no generic retry and reauthorization");
        }finally{permitted.set(true);transport.close();server.stop(0);handlers.shutdownNow();}
    }
}
