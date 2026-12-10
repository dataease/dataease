package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiPromptPolicy;
import io.dataease.ai.engine.runtime.AiRecovery;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import io.dataease.api.ai.config.AiConfigDtos.SettingsChange;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

/** Real provider wire requests against an owned server, with no external model or credentials. */
public final class ModelLimitsRegression {
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void rejected(MockMvc mvc, RequestBuilder request, String code) throws Exception {
        try {
            int status = mvc.perform(request).andReturn().getResponse().getStatus();
            if ("invalid".equals(code) && status == 400) return;
        } catch (jakarta.servlet.ServletException failure) {
            if (failure.getRootCause() instanceof AiErrors.Failure ai && code.equals(ai.safeCode())) return;
            throw failure;
        }
        throw new AssertionError("expected configuration request to fail: " + code);
    }

    private static void requestLimits(AiConfigurationManage configuration, ObjectMapper json, AtomicBoolean permitted) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new io.dataease.ai.server.AiConfigurationServer(configuration, null)).build();
        var current = (ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        check(current.path("maxModelRequests").asInt() == 30, "administrator sees the default 30 model requests per question");
        var defaults = current.path("defaults");
        check(defaults.path("interactiveTimeoutSeconds").asInt() == 600 && defaults.path("backgroundTimeoutSeconds").asInt() == 1800
                && defaults.path("modelIdleTimeoutSeconds").asInt() == 180 && defaults.path("interactiveMaxWaitSeconds").asInt() == 30
                && defaults.path("interactiveMaxRunning").asInt() == 20 && defaults.at("/taskScheduling/maxRunning").asInt() == 5
                && defaults.at("/taskScheduling/maxQueued").asInt() == 200 && defaults.at("/taskScheduling/maxQueuedPerUser").asInt() == 20
                && defaults.at("/taskScheduling/maxWaitSeconds").asInt() == 1800 && defaults.path("maxModelRequests").asInt() == 30
                && defaults.path("maxInputCharsText").asText().equals("0") && defaults.path("maxOutputTokensText").asText().equals("0")
                && defaults.at("/recovery/stepRetries").asInt() == 2 && defaults.at("/recovery/attemptRetries").asInt() == 3
                && defaults.at("/recovery/initialDelayMillis").asInt() == 1000 && defaults.at("/retention/auditDays").asInt() == 30
                && defaults.at("/retention/deliveryDays").asInt() == 7, "version defaults cover all four settings groups");
        current.put("expectedVersion", current.path("rowVersion").asLong()).put("maxModelRequests", 24)
                .put("maxInputCharsText", " " + "0".repeat(64) + "64k ").put("maxOutputTokensText", "1.50M")
                .put("interactiveMaxRunning", 1).put("interactiveMaxWaitSeconds", 0);
        current.remove(java.util.List.of("maxInputChars", "maxOutputTokens"));
        ((ObjectNode) current.path("taskScheduling")).put("maxRunning", 100);
        var first = post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current));
        mvc.perform(first);
        rejected(mvc, first, "conflict");
        current = (ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        check(current.path("maxInputChars").asInt() == 65536 && current.path("maxInputCharsText").asText().equals("64K")
                && current.path("maxOutputTokens").asInt() == 1572864 && current.path("maxOutputTokensText").asText().equals("1.5M")
                && current.path("interactiveMaxWaitSeconds").asInt(-1) == 0 && current.at("/taskScheduling/maxRunning").asInt() == 100,
                "independent capacities and exact length units survive re-reading");
        current.put("expectedVersion", current.path("rowVersion").asLong());
        for (String key : java.util.List.of("modelIdleTimeoutSeconds", "interactiveTimeoutSeconds", "backgroundTimeoutSeconds",
                "interactiveMaxWaitSeconds", "interactiveMaxRunning", "maxModelRequests")) {
            int max = switch (key) {
                case "modelIdleTimeoutSeconds" -> 3600;
                case "interactiveTimeoutSeconds" -> 7200;
                case "backgroundTimeoutSeconds" -> 86400;
                case "interactiveMaxWaitSeconds" -> 600;
                case "interactiveMaxRunning" -> 100;
                default -> Integer.MAX_VALUE;
            };
            for (double invalid : new double[]{-1, 1.5, (long) max + 1}) {
                var wrong = current.deepCopy().put(key, invalid);
                rejected(mvc, post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(wrong)), "invalid");
            }
        }
        for (String invalid : java.util.List.of("-1", "0K", "1.1K", "2048M", "2147483648", "1e3", "K")) {
            var wrong = current.deepCopy().put("maxInputCharsText", invalid);
            wrong.remove("maxInputChars");
            rejected(mvc, post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(wrong)), "invalid");
        }
        current.put("maxOutputTokensText", "1536k");
        mvc.perform(post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current)));
        current = (ObjectNode) json.readTree(mvc.perform(get("/ai/settings")).andReturn().getResponse().getContentAsString());
        check(current.path("maxOutputTokensText").asText().equals("1536K"), "unit-only changes persist");
        current.put("expectedVersion", current.path("rowVersion").asLong());
        current.remove(java.util.List.of("maxModelRequests", "modelIdleTimeoutSeconds", "interactiveMaxWaitSeconds", "interactiveMaxRunning",
                "maxInputCharsText", "maxOutputTokensText", "interactiveTimeoutSeconds", "backgroundTimeoutSeconds"));
        current.put("maxInputChars", 2048);
        var legacy = post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current));
        permitted.set(false);
        try {
            rejected(mvc, get("/ai/settings"), "forbidden");
            rejected(mvc, legacy, "forbidden");
        } finally {
            permitted.set(true);
        }
        for (String key : java.util.List.of("requestTimeoutSeconds", "interactiveConcurrency", "backgroundConcurrency")) {
            rejected(mvc, post("/ai/settings").contentType("application/json").content(json.writeValueAsBytes(current.deepCopy().put(key, 6))), "legacy_limits");
        }
        var saved = json.readTree(mvc.perform(legacy).andReturn().getResponse().getContentAsString());
        check(saved.path("maxModelRequests").asInt() == 24 && saved.path("interactiveMaxWaitSeconds").asInt(-1) == 0
                && saved.path("maxOutputTokensText").asText().equals("1536K") && saved.path("maxInputCharsText").asText().equals("2048"),
                "legacy saves preserve new fields and unchanged units, changed integers use plain digits");
        var echoed = ((ObjectNode) saved).deepCopy();
        echoed.put("expectedVersion", echoed.path("rowVersion").asLong()).put("maxOutputTokens", 8192);
        var plain = json.readTree(mvc.perform(post("/ai/settings").contentType("application/json")
                .content(json.writeValueAsBytes(echoed))).andReturn().getResponse().getContentAsString());
        check(plain.path("maxOutputTokensText").asText().equals("8192"), "old UI spreading unchanged text can change the integer");
        // One request per boundary group verifies the effective values without multiplying fixtures.
        var limits = ((ObjectNode) plain).deepCopy();
        for (boolean upper : new boolean[]{true, false}) {
            limits.put("expectedVersion", limits.path("rowVersion").asLong())
                    .put("modelIdleTimeoutSeconds", upper ? 3600 : 5).put("interactiveTimeoutSeconds", upper ? 7200 : 10)
                    .put("backgroundTimeoutSeconds", upper ? 86400 : 10).put("interactiveMaxWaitSeconds", upper ? 600 : 0)
                    .put("interactiveMaxRunning", upper ? 100 : 1).put("maxModelRequests", upper ? Integer.MAX_VALUE : 1);
            limits.putObject("taskScheduling").put("maxRunning", upper ? 100 : 1).put("maxQueued", upper ? 10000 : 1)
                    .put("maxQueuedPerUser", upper ? 1000 : 1).put("maxWaitSeconds", upper ? 86400 : 1);
            limits.putObject("recovery").put("stepRetries", upper ? 5 : 0).put("attemptRetries", upper ? 5 : 0)
                    .put("initialDelayMillis", upper ? 10000 : 100);
            limits.putObject("retention").put("auditDays", upper ? 3650 : 1).put("deliveryDays", upper ? 3650 : 1);
            var data = json.readTree(mvc.perform(post("/ai/settings").contentType("application/json")
                    .content(json.writeValueAsBytes(limits))).andReturn().getResponse().getContentAsString());
            check(data.get("maxModelRequests").equals(limits.get("maxModelRequests"))
                    && data.get("taskScheduling").equals(limits.get("taskScheduling")) && data.get("recovery").equals(limits.get("recovery"))
                    && data.get("retention").equals(limits.get("retention")), "legal endpoints persist for all four groups");
            limits = (ObjectNode) data;
        }
        var restored = limits.deepCopy();
        restored.setAll((ObjectNode) defaults);
        restored.put("expectedVersion", limits.path("rowVersion").asLong());
        var restoredData = json.readTree(mvc.perform(post("/ai/settings").contentType("application/json")
                .content(json.writeValueAsBytes(restored))).andReturn().getResponse().getContentAsString());
        for (var fields = defaults.fields(); fields.hasNext();) {
            var field = fields.next();
            check(field.getValue().equals(restoredData.get(field.getKey())), "restore defaults for " + field.getKey());
        }
        check(restoredData.path("defaultModelId").equals(current.path("defaultModelId"))
                && restoredData.path("allowSamples").equals(current.path("allowSamples")), "restore preserves adjacent configuration");
        System.out.println("PASS settings HTTP defaults, exact K/M units, boundaries, independent capacities, CAS, authorization and legacy saves");
    }

    public static void run(AiConfigurationManage configuration, AiAdmission admission, AtomicBoolean permitted) throws Exception {
        SettingsDefaultsRegression.run();
        var json = new ObjectMapper();
        requestLimits(configuration, json, permitted);
        var fresh = new CoreAiSetting();
        check(fresh.getMaxInputChars() == 0 && fresh.getMaxOutputTokens() == 0, "new installations must follow the model");
        try (var validators = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            for (int output : new int[]{0, 65536, 1048576})
                check(validators.getValidator().validate(new SettingsChange(1L, false, null, false, 60, 1048576, output, 5, 2, null)).isEmpty(), "0 / 64K / 1M settings accepted");
        }
        var before = configuration.setting();
        configuration.saveSettings(new SettingsChange(before.getRowVersion(), before.getEnabled(), before.getDefaultModelId(), before.getAllowSamples(), 60, 0, 0, 5, 2, null));
        var settings = configuration.setting();
        check(settings.getMaxOutputTokens() == 0 && settings.getMaxInputChars() == 0, "model defaults persist through normal settings publication");
        var defaultPrompt = AiPromptPolicy.constrain(new Prompt("Explain SQL"), "synthetic", 0, 0, json);
        var options = (OpenAiChatOptions) defaultPrompt.getOptions();
        check(options.getMaxTokens() == null && options.getMaxCompletionTokens() == null, "no output parameter in model-default prompt");
        AiPromptPolicy.constrain(new Prompt("a".repeat(300000)), "synthetic", 0, 0, json);
        var explicit = AiPromptPolicy.constrain(new Prompt("SQL", OpenAiChatOptions.builder().maxTokens(65536).build()), "synthetic", 0, 0, json);
        check(explicit.getOptions().getMaxTokens() == 65536, "native SDK caller can explicitly request 64K");
        var wire = new AtomicReference<com.fasterxml.jackson.databind.JsonNode>();
        var temporaryFailures = new AtomicInteger();
        var wireRequests = new java.util.concurrent.CopyOnWriteArrayList<com.fasterxml.jackson.databind.JsonNode>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            var request = json.readTree(exchange.getRequestBody()); wire.set(request); wireRequests.add(request);
            if (temporaryFailures.getAndUpdate(value -> Math.max(0, value - 1)) > 0) {
                exchange.sendResponseHeaders(503, -1); exchange.close(); return;
            }
            boolean stream = request.path("stream").asBoolean();
            String body = stream
                    ? "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"OK\"},\"finish_reason\":\"stop\"}]}\n\ndata: {\"choices\":[],\"usage\":{\"completion_tokens\":9000}}\n\ndata: [DONE]\n\n"
                    : "{\"id\":\"synthetic\",\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"OK\"},\"finish_reason\":\"stop\"}]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", stream ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try { exchange.getResponseBody().write(bytes); } finally { exchange.close(); }
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy(), admission, json);
        var connection = new AiConfigurationManage.Connection(1L, 1, "OPENAI_COMPATIBLE", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1", "synthetic", "synthetic");
        try {
            transport.call(connection, settings, defaultPrompt, false, System.currentTimeMillis() + 5000, () -> { });
            check(!wire.get().has("max_tokens") && !wire.get().has("max_completion_tokens"), "native wire must omit model-default output parameter");
            transport.call(connection, settings, explicit, false, System.currentTimeMillis() + 5000, () -> { });
            check(wire.get().path("max_tokens").asInt() == 65536, "native explicit 64K reaches the provider intact");
            for (boolean tools : new boolean[]{false, true}) {
                wireRequests.clear(); temporaryFailures.set(tools ? 1 : 0);
                var done = new CountDownLatch(1); var failure = new AtomicReference<Throwable>(); var text = new StringBuilder();
                java.util.function.Consumer<Throwable> failed = error -> { failure.set(error); done.countDown(); };
                var recovery = new AiRecovery(settings);
                if (tools) {
                    var unrestricted = new AiToolProtocol.Budget(0);
                    var payload = json.createObjectNode().put("model", "synthetic").put("stream", true);
                    try (var stream = transport.toolStream()) {
                        stream.start(connection, settings, payload, System.currentTimeMillis() + 5000, unrestricted.output, unrestricted, () -> { }, () -> { }, text::append, result -> done.countDown(), failed, recovery);
                        check(done.await(5, TimeUnit.SECONDS), "tool stream completes");
                    }
                } else {
                    try (var stream = transport.stream()) {
                        stream.start(connection, settings, defaultPrompt, System.currentTimeMillis() + 5000, () -> { }, () -> { }, text::append, done::countDown, failed, recovery);
                        check(done.await(5, TimeUnit.SECONDS), "plain stream completes");
                    }
                }
                if (failure.get() != null) throw new AssertionError("model-default stream must accept provider usage", failure.get());
                check("OK".contentEquals(text), "incremental output preserved");
                check(!wire.get().has("max_tokens") && !wire.get().has("max_completion_tokens"), "stream wire must omit output parameter");
                check(wireRequests.size() == (tools ? 2 : 1) && wireRequests.stream().noneMatch(request -> request.has("max_tokens") || request.has("max_completion_tokens")), "technical retries must retain model-default parameters");
            }
            System.out.println("PASS model-default settings, 64K/1M validation, native/plain/tool wire omission, provider usage and independent per-request limits");
        } finally { transport.close(); server.stop(0); }
    }
}
