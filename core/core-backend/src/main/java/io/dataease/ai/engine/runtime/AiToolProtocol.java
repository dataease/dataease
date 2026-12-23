package io.dataease.ai.engine.runtime;

import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.ai.runtime.AiPromptFingerprint;
import org.springframework.ai.chat.prompt.Prompt;
import java.util.*;

/** Conversation-only protocol. No callbacks, provider extensions or private reasoning replay. */
public final class AiToolProtocol {
    private AiToolProtocol() { }
    public static final int MAX_ARGUMENTS = 8192, MAX_RESULTS = 32768;
    private static final ObjectMapper JSON = new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private static final String ARGUMENT_CORRECTION = AiPromptResources.read("tool-argument-correction.md");
    static {
        JSON.getFactory().setStreamReadConstraints(com.fasterxml.jackson.core.StreamReadConstraints.builder()
                .maxNestingDepth(12).maxStringLength(65536).maxNumberLength(20).build());
    }
    public enum RetrySafety { READ_ONLY, IDEMPOTENT, UNKNOWN }
    public record Definition(String name, String description, Map<String, String> parameters, RetrySafety retrySafety,
                             boolean editorProposal) {
        public Definition(String name, String description, Map<String, String> parameters, RetrySafety retrySafety) {
            this(name, description, parameters, retrySafety, false);
        }
        public Definition asEditorProposal() { return new Definition(name, description, parameters, retrySafety, true); }
        public Definition(String name, String description, Map<String, String> parameters) { this(name, description, parameters, RetrySafety.UNKNOWN); }
        public Definition { parameters = Map.copyOf(parameters); }
    }
    public record Call(String id, String name, String arguments) { }
    public record Message(String role, String content, List<Call> calls, String callId) {
        public Message { calls = calls == null ? List.of() : List.copyOf(calls); }
        public static Message text(String role, String text) { return new Message(role, text, List.of(), null); }
        public static Message assistant(Step step) { return new Message("assistant", step.text(), step.calls(), null); }
        public static Message result(Call call, String result) { return new Message("tool", result, List.of(), call.id()); }
    }
    public record Input(List<Message> messages, List<Definition> tools) {
        public Input { messages = List.copyOf(messages); tools = List.copyOf(tools); }
    }
    public record Step(String text, List<Call> calls) { public Step { calls = List.copyOf(calls); } }
    public static ObjectNode payload(Input input) {
        var root = JSON.createObjectNode(); var messages = root.putArray("messages");
        for (var message : input.messages()) {
            var node = messages.addObject(); node.put("role", message.role()); node.put("content", message.content());
            if (message.callId() != null) node.put("tool_call_id", message.callId());
            if (!message.calls().isEmpty()) {
                var calls = node.putArray("tool_calls");
                for (var call : message.calls()) {
                    var item = calls.addObject(); item.put("id", call.id()); item.put("type", "function");
                    var function = item.putObject("function"); function.put("name", call.name()); function.put("arguments", call.arguments());
                }
            }
        }
        if (!input.tools().isEmpty()) {
            var tools = root.putArray("tools");
            for (var tool : input.tools()) {
                var item = tools.addObject(); item.put("type", "function"); var function = item.putObject("function");
                function.put("name", tool.name()); function.put("description", tool.description());
                var params = function.putObject("parameters"); params.put("type", "object"); params.put("additionalProperties", false);
                var properties = params.putObject("properties"); var required = params.putArray("required");
                if (tool.editorProposal()) properties.putObject("followUp").put("type", "boolean")
                        .put("description", AiPromptResources.section("tools/editor.md", "followUp"));
                tool.parameters().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    properties.putObject(entry.getKey()).put("type", "string").put("description", entry.getValue()); required.add(entry.getKey());
                });
            }
            root.put("parallel_tool_calls", false);
        } else root.put("tool_choice", "none");
        return root;
    }
    public static String fingerprint(Input input) { return AiPromptFingerprint.of(new Prompt(payload(input).toString())); }
    public static Definition declared(List<Definition> tools, Call call) {
        return tools.stream().filter(tool -> tool.name().equals(call.name())).findFirst()
                .orElseThrow(() -> AiErrors.diagnostic("tool_unavailable", "TOOL_VALIDATION", "delta.tool_calls[].function.name",
                        tools.isEmpty() ? "no_tools" : "undeclared"));
    }
    public static AiErrors.Failure duplicateCallId() {
        return AiErrors.diagnostic("duplicate_tool_call", "TOOL_VALIDATION", "delta.tool_calls[].id", "duplicate");
    }
    public static AiErrors.Failure repeatedRequest() {
        return AiErrors.diagnostic("duplicate_tool_call", "TOOL_VALIDATION", "delta.tool_calls", "repeated_request");
    }
    public record Arguments(Map<String, String> values, boolean followUp) { }
    public static Map<String, String> arguments(Definition definition, Call call) {
        return parseArguments(definition, call).values();
    }
    /** Keep the optional delivery choice out of business arguments and duplicate-call identity. */
    public static Arguments parseArguments(Definition definition, Call call) {
        if (call.arguments() == null || call.arguments().length() > MAX_ARGUMENTS) throw badArguments("schema");
        try {
            JsonNode node = JSON.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(call.arguments());
            if (!(node instanceof ObjectNode object)) throw badArguments("schema");
            var followUp = definition.editorProposal() ? object.remove("followUp") : null;
            if ((followUp != null && !followUp.isBoolean()) || object.size() != definition.parameters().size())
                throw badArguments("schema");
            var result = new LinkedHashMap<String, String>();
            for (String name : definition.parameters().keySet()) {
                var value = node.get(name);
                if (value == null || !value.isTextual() || value.asText().isBlank()) throw badArguments("schema");
                result.put(name, value.asText());
            }
            return new Arguments(Map.copyOf(result), followUp != null && followUp.booleanValue());
        } catch (java.io.IOException invalid) { throw badArguments("parse"); }
    }
    private static AiErrors.Failure badArguments(String reason) {
        return AiErrors.diagnostic("tool_arguments_invalid", "TOOL_VALIDATION", "delta.tool_calls[].function.arguments", reason);
    }
    /** A declared argument passed schema checks but its value was rejected by the tool. */
    public static AiErrors.Failure invalidArgumentValue() {
        return badArguments("value");
    }
    /** Only malformed arguments of a known tool can request model correction; never expose the exception. */
    public static String correction(Call call, AiRecovery recovery, Set<String> invalid, AiErrors.Failure malformed) {
        String canonical = call.name() + ":" + Objects.toString(call.arguments(), "").strip();
        try { canonical = call.name() + ":" + JSON.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(JSON.convertValue(JSON.readTree(call.arguments()), Object.class)); }
        catch (Exception ignored) { }
        if (!invalid.add(canonical))
            throw AiErrors.diagnostic("duplicate_tool_call", "TOOL_VALIDATION", "delta.tool_calls[].function.arguments", "repeated_arguments");
        if (!recovery.correct(canonical)) throw malformed;
        return result(Map.of("status", "INVALID", "code", "arguments", "message", ARGUMENT_CORRECTION));
    }
    public static boolean invalidResult(String result) {
        try { return "INVALID".equals(JSON.readTree(result).path("status").asText()); }
        catch (Exception ignored) { return false; }
    }
    public static String result(Object value) {
        try {
            String result = JSON.writeValueAsString(value);
            checkResultSize(result);
            return result;
        } catch (java.io.IOException invalid) { throw AiErrors.diagnostic("tool_result_invalid", "TOOL_RESULT", null, "encoding"); }
    }
    public static void checkResultSize(String result) {
        if (result.length() > MAX_RESULTS || result.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_RESULTS)
            throw AiErrors.error("tool_result_limit");
    }
    /** Shared across all model steps; independent of provider-reported usage and packet sizes. */
    public static final class Budget {
        private long raw, generated, results;
        private int frames;
        public final int output;
        private final int maxCallsPerReply;
        public Budget(int output) { this(output, 1); }
        public Budget(int output, int maxCallsPerReply) {
            if (output < 0) throw AiErrors.error("output_limit");
            this.output = output;
            this.maxCallsPerReply = maxCallsPerReply;
        }
        int maxCallsPerReply() { return maxCallsPerReply; }
        public synchronized void frame() { if (++frames > 20000) throw AiErrors.diagnostic("response_limit", "RESPONSE", "frame", "frame_count"); }
        public synchronized void raw(int bytes) { raw += bytes; if (raw > 4 * 1024 * 1024) throw AiErrors.diagnostic("response_limit", "RESPONSE", null, "body_limit"); }
        public synchronized void generated(int chars) { generated += chars; if (generated > 262144L) throw AiErrors.error("output_limit"); }
        public synchronized void result(String result) { results += result.getBytes(java.nio.charset.StandardCharsets.UTF_8).length; if (results > MAX_RESULTS) throw AiErrors.error("tool_result_limit"); }
    }
}
