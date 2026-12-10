package io.dataease.ai.configuration;

import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;

import io.dataease.api.ai.config.AiConfigDtos.*;
import org.springframework.ai.chat.prompt.*;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.Semaphore;

@Component
public class AiModelTestManage {
    private static final long TEST_TIMEOUT_MILLIS = 60_000;
    private final Semaphore discoveries = new Semaphore(AiTransport.MANAGEMENT_PER_OPERATION);
    private final Semaphore tests = new Semaphore(AiTransport.MANAGEMENT_PER_OPERATION);
    private static final String BASIC_PROBE = AiPromptResources.section("model-test.md", "basic");
    private static final String STRUCTURED_PROBE = AiPromptResources.section("model-test.md", "structured");
    private final AiConfigurationManage configuration;
    private final AiTransport transport;
    private final AiAccess access;
    private final ObjectMapper json;
    public AiModelTestManage(AiConfigurationManage configuration, AiTransport transport, AiAccess access, ObjectMapper json) {
        this.configuration = configuration; this.transport = transport; this.access = access; this.json = json;
    }
    public List<String> discover(Candidate candidate) {
        long deadline = System.currentTimeMillis() + TEST_TIMEOUT_MILLIS;
        var connection = configuration.candidate(candidate, false);
        var recheck = configuration.maintenanceCheck(connection, candidate);
        if (!discoveries.tryAcquire()) throw AiErrors.error("concurrency");
        try { return transport.discover(connection, configuration.setting(), deadline, recheck); }
        finally { discoveries.release(); }
    }
    public TestResult test(Candidate candidate, boolean savedSummary) {
        long started = System.currentTimeMillis();
        var connection = configuration.candidate(candidate, true);
        if (!tests.tryAcquire()) throw AiErrors.error("concurrency");
        try { return probe(candidate, savedSummary, connection, started); }
        finally { tests.release(); }
    }
    private TestResult probe(Candidate candidate, boolean savedSummary, AiConfigurationManage.Connection connection, long started) {
        var settings = configuration.setting();
        long deadline = started + TEST_TIMEOUT_MILLIS;
        AiAccess.Identity identity = access.configurationIdentity();
        Runnable recheck = configuration.maintenanceCheck(connection, candidate, identity);
        boolean basic = false, structured = false;
        String parameter = "MAX_TOKENS";
        // Capability negotiation uses a bounded synthetic probe even when runtime requests follow the model.
        int probeTokens = settings.getMaxOutputTokens() > 0 ? settings.getMaxOutputTokens() : 4096;
        try {
            OpenAiChatOptions options = OpenAiChatOptions.builder().model(connection.identifier()).maxTokens(probeTokens).internalToolExecutionEnabled(false).build();
            try {
                transport.call(connection, settings, new Prompt(BASIC_PROBE, options), false, deadline, recheck);
            } catch (AiErrors.Failure failure) {
                if (!"max_tokens_unsupported".equals(failure.safeCode())) throw failure;
                // 仅明确参数不支持时协商一次。所有探测共享本次检测名额和期限，每次发送复核权限。
                parameter = "MAX_COMPLETION_TOKENS";
                options.setMaxTokens(null); options.setMaxCompletionTokens(probeTokens);
                transport.call(connection, settings, new Prompt(BASIC_PROBE, options), false, deadline, recheck);
            }
            basic = true;
            // OpenAI 兼容不等于支持原生 JSON Schema；使用 JSON 模式并由 DE 严格校验结构。
            options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
            var result = transport.call(connection, settings, new Prompt(STRUCTURED_PROBE, options), false, deadline, recheck);
            com.fasterxml.jackson.databind.JsonNode parsed;
            try {
                parsed = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readTree(result.getResult().getOutput().getText());
            } catch (com.fasterxml.jackson.core.JsonProcessingException invalidJson) { throw AiErrors.error("response_invalid"); }
            if (!parsed.isObject() || parsed.size() != 1 || !parsed.path("ok").isBoolean() || !parsed.path("ok").asBoolean()) throw AiErrors.error("response_invalid");
            recheck.run();
            if (System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
            structured = true;
            // 行内测试只更新摘要；可能更新连接版本，不签发编辑保存凭证。
            String proof = savedSummary ? null : configuration.testProof(connection, parameter, identity);
            if (savedSummary) configuration.testSummary(connection, true, started, null, parameter);
            return new TestResult(true, true, null, proof);
        } catch (Exception e) {
            String code = AiErrors.code(e);
            if ("forbidden".equals(code) || "conflict".equals(code)) throw AiErrors.error(code);
            if (savedSummary) configuration.testSummary(connection, false, started, code, parameter);
            return new TestResult(basic, structured, code, null);
        }
    }
}
