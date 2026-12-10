package io.dataease.ai.engine.runtime;

import io.dataease.ai.configuration.AiConfigurationManage.Connection;
import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.support.AiErrors;

import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.http.*;
import org.springframework.http.client.*;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.net.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.*;

@Component
public class AiTransport {
    private final AiOutboundPolicy outbound;
    private final AiAdmission admission;
    private final ObjectMapper json;
    private final CloseableHttpClient http;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(40, 40, 60, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(40), runnable -> { Thread t = new Thread(runnable, "de-ai-http"); t.setDaemon(true); return t; }, new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(1, r -> { Thread t = new Thread(r, "de-ai-deadlines"); t.setDaemon(true); return t; });
    private static final String ON_DISPATCH = AiTransport.class.getName() + ".dispatch";
    private static final int MAX_RESPONSE = 4 * 1024 * 1024;
    public AiTransport(AiOutboundPolicy outbound, AiAdmission admission, ObjectMapper json) { this.outbound = outbound; this.admission = admission; this.json = json;
        deadlines.setRemoveOnCancelPolicy(true);
        var manager = PoolingHttpClientConnectionManagerBuilder.create().setMaxConnTotal(40).setMaxConnPerRoute(40)
                .setDnsResolver(new DnsResolver() {
                    public InetAddress[] resolve(String host) throws UnknownHostException { return outbound.resolve(host); }
                    public String resolveCanonicalHostname(String host) { return host; }
                }).setDefaultConnectionConfig(org.apache.hc.client5.http.config.ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofSeconds(300)).setSocketTimeout(Timeout.DISABLED)
                        .setTimeToLive(TimeValue.ofMinutes(5)).setValidateAfterInactivity(TimeValue.ofSeconds(5)).build()).build();
        http = HttpClients.custom().setConnectionManager(manager)
                .addRequestInterceptorLast((request, entity, context) -> {
                    // The route is connected. DNS, TLS and pool acquisition failures never count as a model send.
                    var dispatch = (Runnable) context.removeAttribute(ON_DISPATCH);
                    if (dispatch != null) dispatch.run();
                }).disableAutomaticRetries().disableRedirectHandling()
                .disableCookieManagement().evictExpiredConnections().evictIdleConnections(TimeValue.ofSeconds(60)).build();
        // Spring AI 1.1.8 在空 choices 分支 WARN 完整 Prompt；精确禁用此 logger，统一返回 DE 安全错误。
        org.springframework.boot.logging.LoggingSystem.get(getClass().getClassLoader()).setLogLevel(
                "org.springframework.ai.openai.OpenAiChatModel", org.springframework.boot.logging.LogLevel.OFF); }
    public ChatResponse call(Connection connection, CoreAiSetting settings, Prompt prompt, boolean background, long deadline, Runnable recheck) {
        return call(connection, settings, prompt, background, deadline, recheck, null);
    }
    public ChatResponse call(Connection connection, CoreAiSetting settings, Prompt prompt, boolean background, long deadline, Runnable recheck,
                             io.dataease.ai.audit.AiAuditManage.Session audit) {
        return call(connection, settings, prompt, background, deadline, recheck, audit, false);
    }
    public ChatResponse call(Connection connection, CoreAiSetting settings, Prompt prompt, boolean background, long deadline, Runnable recheck,
                             io.dataease.ai.audit.AiAuditManage.Session audit, boolean acceptedConversation) {
        AiAuditManage.ModelCapture capture = audit == null ? null : audit::beginModel;
        return callCaptured(connection, settings, prompt, background, deadline, recheck, capture, acceptedConversation, null);
    }
    public ChatResponse callModel(Connection connection, CoreAiSetting settings, Prompt prompt, boolean background, long deadline,
                                  Runnable recheck, AiAuditManage.ModelCapture audit, AiRecovery recovery) {
        return recovery.model(deadline, () -> {
            if (Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
            if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
            recovery.usage().requireRemaining();
        }, () -> false, request -> callCaptured(connection, settings, prompt, background, deadline, recheck, audit, true, request));
    }
    ChatResponse callCaptured(Connection connection, CoreAiSetting settings, Prompt prompt, boolean background, long deadline, Runnable recheck,
                              AiAuditManage.ModelCapture capture, boolean acceptedConversation, AiModelUsage.Request request) {
        return execute(connection, settings, background, deadline, recheck, (client, ignored, clock) -> {
            OpenAiApi api = OpenAiApi.builder().baseUrl(connection.url()).apiKey(connection.key())
                    .completionsPath(outbound.completionPath(connection.url())).restClientBuilder(client).responseErrorHandler(new org.springframework.web.client.DefaultResponseErrorHandler() {
                        @Override public boolean hasError(ClientHttpResponse response) throws IOException { return response.getStatusCode().value() >= 300; }
                        @Override public void handleError(URI uri, HttpMethod method, ClientHttpResponse response) throws IOException { throw providerError(response); }
                    }).build();
            ChatResponse response = OpenAiChatModel.builder().openAiApi(api).retryTemplate(RetryTemplate.builder().maxAttempts(1).build())
                    .toolExecutionEligibilityPredicate((options, output) -> false).build().call(prompt);
            if (response == null || response.getResults().isEmpty()) throw AiErrors.error("response_invalid");
            for (var result : response.getResults()) {
                if ("length".equalsIgnoreCase(result.getMetadata().getFinishReason())) throw AiErrors.error("response_truncated");
                if (result.getOutput() == null || result.getOutput().hasToolCalls()) throw AiErrors.error("response_invalid");
            }
            if (response.getResult().getOutput().getText() == null || response.getResult().getOutput().getText().isBlank())
                throw AiErrors.error("response_invalid");
            return response;
        }, capture, acceptedConversation, request);
    }
    public List<String> discover(Connection connection, CoreAiSetting settings, long deadline, Runnable recheck) {
        return execute(connection, settings, false, deadline, recheck, (builder, ignored, clock) -> {
            String result = builder.baseUrl(connection.url()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + connection.key()).build()
                    .get().uri(outbound.discoveryPath(connection.url())).retrieve().body(String.class);
            try {
                var array = json.readTree(result).get("data");
                if (array == null || !array.isArray()) throw AiErrors.error("response_invalid");
                java.util.ArrayList<String> ids = new java.util.ArrayList<>();
                for (var item : array) if (item.path("id").isTextual() && item.path("id").asText().length() <= 256) ids.add(item.path("id").asText());
                return ids.stream().distinct().limit(2000).toList();
            } catch (IOException e) { throw AiErrors.error("response_invalid"); }
        });
    }
    private interface Work<T> { T run(RestClient.Builder builder, AiModelUsage.Request usage, ExchangeDeadline clock); }
    private <T> T execute(Connection c, CoreAiSetting s, boolean background, long deadline, Runnable recheck, Work<T> work) {
        return execute(c, s, background, deadline, recheck, work, null, false, null);
    }
    private <T> T execute(Connection c, CoreAiSetting s, boolean background, long deadline, Runnable recheck, Work<T> work,
                          AiAuditManage.ModelCapture audit, boolean acceptedConversation, AiModelUsage.Request usage) {
        String timeout = usage == null ? "timeout" : "execution_timeout";
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0) throw AiErrors.error(timeout);
        Future<T> future;
        RequestCancellation cancellation = new RequestCancellation();
        try {
            future = executor.submit(() -> {
                try {
                    return perform(c, s, background, deadline, recheck, cancellation, work, audit, acceptedConversation, usage);
                } finally {
                    clearWorker();
                }
            });
        } catch (RejectedExecutionException e) { throw AiErrors.error("concurrency"); }
        try { return future.get(remaining, TimeUnit.MILLISECONDS); }
        catch (TimeoutException e) { cancellation.cancel(); future.cancel(true); throw AiErrors.error(timeout); }
        catch (InterruptedException e) { cancellation.cancel(); future.cancel(true); Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
        catch (ExecutionException e) {
            if (cancellation.cancelled() || System.currentTimeMillis() >= deadline) throw AiErrors.error(timeout);
            if (e.getCause() instanceof io.dataease.exception.DEException known) throw known;
            org.slf4j.LoggerFactory.getLogger(AiTransport.class).warn("AI transport failure category: {}", e.getCause().getClass().getName());
            if (e.getCause() instanceof NoClassDefFoundError missing && missing.getMessage() != null && missing.getMessage().matches("[A-Za-z0-9_/$.-]+")) {
                org.slf4j.LoggerFactory.getLogger(AiTransport.class).warn("AI runtime dependency unavailable: {}", missing.getMessage());
            }
            if (e.getCause() instanceof LinkageError) throw AiErrors.error("configuration_unavailable");
            // 不将供应商正文、URL、认证头或异常 cause 透传到管理 API。
            throw AiErrors.error(connectionFailure(e.getCause()));
        }
    }
    private <T> T perform(Connection c, CoreAiSetting s, boolean background, long deadline, Runnable recheck,
                          RequestCancellation cancellation, Work<T> work, AiAuditManage.ModelCapture audit,
                          boolean acceptedConversation, AiModelUsage.Request usage) {
        recheck.run();
        outbound.normalize(c.url());
        long budget = deadline - System.currentTimeMillis();
        if (budget <= 0) throw AiErrors.error(usage == null ? "timeout" : "execution_timeout");
        if (Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
        var clock = new ExchangeDeadline(deadline, usage == null ? 0 : s.getModelIdleTimeoutSeconds() * 1000L);
        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(http) {
            @Override protected org.apache.hc.core5.http.ClassicHttpRequest createHttpUriRequest(HttpMethod method, URI uri) {
                HttpUriRequestBase request = new HttpUriRequestBase(method.name(), uri);
                request.setConfig(RequestConfig.custom().setConnectionRequestTimeout(Timeout.ofMilliseconds(budget))
                        .setResponseTimeout(Timeout.ofMilliseconds(budget)).setHardCancellationEnabled(true).build());
                cancellation.attach(request);
                clock.attach(request);
                return request;
            }
        };
        Runnable[] onDispatch = new Runnable[1];
        factory.setHttpContextFactory((method, uri) -> {
            var context = org.apache.hc.client5.http.protocol.HttpClientContext.create();
            context.setAttribute(ON_DISPATCH, onDispatch[0]);
            return context;
        });
        final io.dataease.ai.audit.AiAuditManage.Exchange[] capture = new io.dataease.ai.audit.AiAuditManage.Exchange[1];
        boolean succeeded = false; String error = null;
        try {
            RestClient.Builder builder = RestClient.builder().requestFactory(factory)
                    .defaultStatusHandler(status -> status.value() >= 300, (request, response) -> { throw providerError(response); })
                    .requestInterceptor((request, bytes, execution) -> {
                if (bytes.length > 4 * 1024 * 1024) throw AiErrors.error("input_limit");
                AiAdmission.Permit permit = acquire(s, background, deadline, recheck, cancellation, acceptedConversation);
                try {
                    recheck.run();
                    Runnable dispatch = () -> {
                        if (System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
                        if (cancellation.cancelled() || Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
                        clock.dispatched();
                        if (usage != null) usage.sent();
                    };
                    onDispatch[0] = () -> {
                        if (audit == null) dispatch.run();
                        else capture[0] = audit.begin(new String(bytes, java.nio.charset.StandardCharsets.UTF_8), c.key(), dispatch);
                    };
                    var response = bounded(execution.execute(request, bytes), permit, deadline, capture[0]);
                    if (capture[0] == null) return response;
                    return captured(response, capture[0]);
                } catch (Throwable e) { permit.close(); throw e; }
            });
            T result = work.run(builder, usage, clock);
            clock.receivedResult();
            // 在无请求持久化上下文的传输线程复核，避免请求级实体缓存延续旧配置/资源授权。
            recheck.run();
            if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
            succeeded = true; return result;
        } catch (RuntimeException failure) {
            String expired = clock.expired();
            if (expired != null) { error = expired; throw AiErrors.error(expired); }
            error = failure instanceof AiErrors.Failure known ? known.safeCode() : connectionFailure(failure); throw failure;
        } finally {
            clock.close();
            if (capture[0] != null) capture[0].finish(succeeded, succeeded ? null : error != null ? error : cancellation.cancelled() ? "cancelled" : "upstream_failed");
        }
    }
    /**
     * Background work and accepted conversations may reach admission while configuration is publishing.
     * Wait only before sending HTTP, outside a transaction. Accepted conversations refresh capacity only;
     * background work also refreshes execution policy.
     * This is not a provider retry and cannot replay a request whose outcome is unknown. */
    private AiAdmission.Permit acquire(CoreAiSetting settings, boolean background, long deadline,
                                       Runnable recheck, RequestCancellation cancellation, boolean acceptedConversation) {
        long until = Math.min(deadline, System.currentTimeMillis() + 1000);
        while (true) {
            if (cancellation.cancelled() || Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
            if (System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
            recheck.run();
            try { return acceptedConversation ? admission.acquireCurrent(background, deadline) : admission.acquire(settings, background, deadline); }
            catch (AiErrors.Failure blocked) {
                if ((!background && !acceptedConversation) || !"policy_blocked".equals(blocked.safeCode()) || System.currentTimeMillis() >= until) throw blocked;
            }
            try { Thread.sleep(Math.min(25, Math.max(1, until - System.currentTimeMillis()))); }
            catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
        }
    }
    /** One controlled interactive upstream stream. No default WebClient, retry or model-side tool execution. */
    public final class Stream implements AutoCloseable {
        private final boolean background, acceptedConversation;
        private Stream(boolean background, boolean acceptedConversation) { this.background = background; this.acceptedConversation = acceptedConversation; }
        private final RequestCancellation cancellation = new RequestCancellation();
        private Future<?> future;
        private boolean started, closed;
        public synchronized void start(Connection c, CoreAiSetting s, Prompt prompt, long deadline, Runnable recheck, Runnable progress,
                                       java.util.function.Consumer<String> delta, Runnable completed,
                                       java.util.function.Consumer<Throwable> failed, AiRecovery recovery) {
            if (started || closed) throw AiErrors.error("cancelled");
            started = true;
            Runnable guard = () -> {
                if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
                if (cancellation.cancelled() || Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
                progress.run();
            };
            try {
                future = executor.submit(() -> {
                    try {
                        var delivered = new java.util.concurrent.atomic.AtomicBoolean();
                        var budget = new AiToolProtocol.Budget(s.getMaxOutputTokens());
                        recovery.model(deadline, guard, delivered::get, modelRequest -> perform(c, s, background, deadline, recheck, cancellation, (builder, usage, clock) -> {
                            var options = (org.springframework.ai.openai.OpenAiChatOptions) prompt.getOptions();
                            var payload = json.createObjectNode();
                            if (acceptedConversation) payload.putObject("stream_options").put("include_usage", true);
                            payload.put("model", options.getModel()); payload.put("stream", true); payload.put("n", 1);
                            if (options.getMaxTokens() != null) payload.put("max_tokens", options.getMaxTokens());
                            if (options.getMaxCompletionTokens() != null) payload.put("max_completion_tokens", options.getMaxCompletionTokens());
                            if (options.getTemperature() != null) payload.put("temperature", options.getTemperature());
                            if (options.getTopP() != null) payload.put("top_p", options.getTopP());
                            if (options.getFrequencyPenalty() != null) payload.put("frequency_penalty", options.getFrequencyPenalty());
                            if (options.getPresencePenalty() != null) payload.put("presence_penalty", options.getPresencePenalty());
                            if (options.getStopSequences() != null) payload.set("stop", json.valueToTree(options.getStopSequences()));
                            if (options.getResponseFormat() != null) payload.set("response_format", json.valueToTree(options.getResponseFormat()));
                            var messages = payload.putArray("messages");
                            for (var message : prompt.getInstructions()) {
                                var item = messages.addObject(); item.put("role", message.getMessageType().getValue()); item.put("content", message.getText());
                            }
                            return builder.baseUrl(c.url()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + c.key()).build()
                                    .post().uri(outbound.completionPath(c.url())).contentType(MediaType.APPLICATION_JSON).body(payload)
                                    .exchange((request, response) -> {
                                        if (response.getStatusCode().value() >= 300) throw providerError(response);
                                        MediaType type = response.getHeaders().getContentType();
                                        if (type == null || !MediaType.TEXT_EVENT_STREAM.isCompatibleWith(type)) throw AiErrors.error("unsupported");
                                        readEvents(response.getBody(), options.getMaxTokens() != null ? options.getMaxTokens() : options.getMaxCompletionTokens() != null ? options.getMaxCompletionTokens() : 0, guard, text -> { delivered.set(true); delta.accept(text); }, budget, usage, clock);
                                        return Boolean.TRUE;
                                    });
                        }, modelCapture(recovery), acceptedConversation, modelRequest));
                        if (!cancellation.cancelled()) completed.run();
                    } catch (Throwable failure) {
                        if (!cancellation.cancelled()) failed.accept(safeFailure(failure, deadline));
                    } finally { clearWorker(); }
                });
            } catch (RejectedExecutionException failure) { throw AiErrors.error("concurrency"); }
        }
        @Override public synchronized void close() {
            closed = true; cancellation.cancel(); if (future != null) { future.cancel(true); executor.purge(); }
        }
    }
    /** One model step, scheduled directly: its completion may enqueue the next step, never await a child worker. */
    public Stream stream(boolean background, boolean acceptedConversation) { return new Stream(background, acceptedConversation); }
    public Stream stream(boolean background) { return new Stream(background, false); }
    public final class ToolStream implements AutoCloseable {
        private final boolean background, acceptedConversation;
        private ToolStream(boolean background, boolean acceptedConversation) { this.background = background; this.acceptedConversation = acceptedConversation; }
        private final RequestCancellation cancellation = new RequestCancellation();
        private Future<?> future;
        private boolean closed;
        public synchronized void start(Connection connection, CoreAiSetting settings, com.fasterxml.jackson.databind.node.ObjectNode payload,
                                       long deadline, int allocation, AiToolProtocol.Budget budget, Runnable recheck, Runnable progress,
                                       java.util.function.Consumer<String> delta, java.util.function.Consumer<AiToolProtocol.Step> completed,
                                       java.util.function.Consumer<Throwable> failed, AiRecovery recovery) {
            if (closed || future != null) throw AiErrors.error("cancelled");
            Runnable guard = () -> {
                if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
                if (cancellation.cancelled() || Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
                progress.run();
            };
            try {
                future = executor.submit(() -> {
                    try {
                        var delivered = new java.util.concurrent.atomic.AtomicBoolean();
                        var result = recovery.model(deadline, guard, delivered::get, modelRequest ->
                                perform(connection, settings, background, deadline, recheck, cancellation, (builder, usage, clock) -> {
                            return builder.baseUrl(connection.url()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + connection.key()).build()
                                .post().uri(outbound.completionPath(connection.url())).contentType(MediaType.APPLICATION_JSON).body(payload)
                                .exchange((request, response) -> {
                                    if (response.getStatusCode().value() >= 300) throw providerError(response);
                                    var type = response.getHeaders().getContentType();
                                    if (type == null || !MediaType.TEXT_EVENT_STREAM.isCompatibleWith(type)) throw AiErrors.error("unsupported");
                                    return readToolEvents(response.getBody(), allocation, budget, guard, text -> { delivered.set(true); delta.accept(text); }, usage, clock);
                                });
                        }, modelCapture(recovery), acceptedConversation, modelRequest));
                        guard.run(); if (!cancellation.cancelled()) completed.accept(result);
                    } catch (Throwable failure) { if (!cancellation.cancelled()) failed.accept(safeFailure(failure, deadline)); }
                    finally { clearWorker(); }
                });
            } catch (RejectedExecutionException failure) { throw AiErrors.error("concurrency"); }
        }
        @Override public synchronized void close() {
            closed = true; cancellation.cancel(); if (future != null) { future.cancel(true); executor.purge(); }
        }
    }
    public ToolStream toolStream() { return new ToolStream(false, false); }
    private static AiAuditManage.ModelCapture modelCapture(AiRecovery recovery) {
        var audit = recovery.audit();
        return audit == null ? null : audit::beginModel;
    }
    public ToolStream toolStream(boolean background, boolean acceptedConversation) { return new ToolStream(background, acceptedConversation); }
    public ToolStream toolStream(boolean background) { return new ToolStream(background, false); }
    private AiToolProtocol.Step readToolEvents(InputStream input, int allocation, AiToolProtocol.Budget budget, Runnable guard,
                                               java.util.function.Consumer<String> delta, AiModelUsage.Request usage, ExchangeDeadline clock) throws IOException {
        var bounded = new FilterInputStream(input) {
            @Override public int read() throws IOException { int value = super.read(); if (value != -1) budget.raw(1); return value; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException { int count = in.read(bytes, offset, length); if (count > 0) budget.raw(count); return count; }
        };
        var frames = new SseFrames(bounded, guard);
        var text = new StringBuilder();
        var pending = new TreeMap<Integer, StreamedCall>();
        String finish = null;
        long generated = 0;
        while (true) {
            String event = frames.next(); budget.frame(); guard.run();
            if (event.isBlank()) continue;
            if ("[DONE]".equals(event)) {
                if ("stop".equals(finish) && pending.isEmpty() && !text.toString().isBlank()) {
                    clock.streamEnded();
                    return new AiToolProtocol.Step(text.toString(), List.of());
                }
                if ("tool_calls".equals(finish) && !pending.isEmpty()) {
                    var calls = new ArrayList<AiToolProtocol.Call>(pending.size());
                    var ids = new HashSet<String>();
                    for (var entry : pending.entrySet()) {
                        var call = entry.getValue().complete();
                        if (entry.getKey() != calls.size()) throw AiErrors.error("response_invalid");
                        if (!ids.add(call.id())) throw AiErrors.error("duplicate_tool_call");
                        calls.add(call);
                    }
                    clock.streamEnded();
                    return new AiToolProtocol.Step(text.toString(), calls);
                }
                throw AiErrors.error("response_invalid");
            }
            com.fasterxml.jackson.databind.JsonNode root;
            try (var parser = json.getFactory().createParser(event)) {
                parser.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
                root = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser);
            } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("response_invalid"); }
            if (root == null || !root.isObject() || root.has("error") || !root.path("choices").isArray()) throw AiErrors.error("response_invalid");
            usage.report(root.get("usage"), allocation);
            var choices = root.path("choices"); if (choices.isEmpty() && root.path("usage").isObject()) continue;
            if (choices.size() != 1 || !choices.get(0).path("index").isInt() || choices.get(0).path("index").asInt() != 0 || finish != null) throw AiErrors.error("response_invalid");
            var choice = choices.get(0); var chunk = choice.path("delta"); if (!chunk.isObject()) throw AiErrors.error("response_invalid");
            var names = chunk.fieldNames();
            while (names.hasNext()) { String key = names.next(); if (!java.util.Set.of("role", "content", "reasoning", "reasoning_content", "tool_calls").contains(key) && !chunk.path(key).isNull()) throw AiErrors.error("unsupported"); }
            if (chunk.hasNonNull("role") && !"assistant".equals(chunk.path("role").asText())) throw AiErrors.error("response_invalid");
            for (String key : List.of("content", "reasoning", "reasoning_content")) {
                if (!chunk.hasNonNull(key)) continue;
                if (!chunk.path(key).isTextual()) throw AiErrors.error("response_invalid");
                String part = chunk.path(key).asText(); if (!part.isEmpty()) clock.progress();
                generated += part.length(); budget.generated(part.length());
                if (generated > (allocation > 0 ? Math.min(262144L, allocation * 16L) : 262144L)) throw AiErrors.error("output_limit");
                if ("content".equals(key) && !part.isEmpty()) { text.append(part); delta.accept(part); }
            }
            var calls = chunk.path("tool_calls");
            if (chunk.hasNonNull("tool_calls") && !(calls.isArray() && calls.isEmpty())) {
                if (!calls.isArray()) throw AiErrors.error("unsupported");
                if (calls.size() > budget.maxCallsPerReply()) throw AiErrors.error("tool_batch_limit");
                var frameIndices = new HashSet<Integer>();
                for (var call : calls) {
                    var index = call.path("index");
                    if (!index.isInt() || index.intValue() < 0) throw AiErrors.error("unsupported");
                    if (index.intValue() >= budget.maxCallsPerReply()) {
                        if (pending.size() >= budget.maxCallsPerReply()) throw AiErrors.error("tool_batch_limit");
                        throw AiErrors.error("unsupported");
                    }
                    if (!frameIndices.add(index.intValue())) throw AiErrors.error("response_invalid");
                    var partial = pending.computeIfAbsent(index.intValue(), ignored -> new StreamedCall());
                    int added = partial.append(call, budget);
                    if (added > 0) clock.progress();
                    generated += added;
                    if (allocation > 0 && generated > allocation * 16L) throw AiErrors.error("output_limit");
                }
            }
            if (choice.hasNonNull("finish_reason")) {
                finish = choice.path("finish_reason").asText();
                if ("length".equals(finish)) throw AiErrors.error("response_truncated");
                if (!java.util.Set.of("stop", "tool_calls").contains(finish)) throw AiErrors.error("response_invalid");
            }
        }
    }
    /** Each index has independent fragments even when several calls share the same response frame. */
    private static final class StreamedCall {
        private final StringBuilder arguments = new StringBuilder();
        private String id, type, name;

        int append(JsonNode call, AiToolProtocol.Budget budget) {
            rejectUnknown(call, Set.of("index", "id", "type", "function"));
            if (call.hasNonNull("id")) {
                id = stable(id, call.path("id"), "[A-Za-z0-9_-]{1,128}");
                budget.generated(id.length());
            }
            if (call.hasNonNull("type")) {
                type = stable(type, call.path("type"), "function");
                budget.generated(type.length());
            }
            if (!call.hasNonNull("function")) return 0;
            var fn = call.path("function");
            if (!fn.isObject()) throw AiErrors.error("response_invalid");
            rejectUnknown(fn, Set.of("name", "arguments"));
            if (fn.hasNonNull("name")) {
                name = stable(name, fn.path("name"), "[A-Za-z0-9_-]{1,64}");
                budget.generated(name.length());
            }
            if (!fn.hasNonNull("arguments")) return 0;
            var part = fn.path("arguments");
            if (!part.isTextual() || arguments.length() + part.textValue().length() > AiToolProtocol.MAX_ARGUMENTS)
                throw AiErrors.error("response_invalid");
            arguments.append(part.textValue());
            budget.generated(part.textValue().length());
            return part.textValue().length();
        }

        AiToolProtocol.Call complete() {
            if (id == null || name == null || !"function".equals(type) || arguments.isEmpty()) throw AiErrors.error("response_invalid");
            return new AiToolProtocol.Call(id, name, arguments.toString());
        }
    }
    private static void rejectUnknown(com.fasterxml.jackson.databind.JsonNode node, java.util.Set<String> allowed) {
        var names = node.fieldNames(); while (names.hasNext()) if (!allowed.contains(names.next())) throw AiErrors.error("unsupported");
    }
    private static String stable(String previous, com.fasterxml.jackson.databind.JsonNode value, String pattern) {
        if (!value.isTextual() || !value.asText().matches(pattern) || previous != null && !previous.equals(value.asText())) throw AiErrors.error("response_invalid");
        return value.asText();
    }
    public Stream stream() { return new Stream(false, false); }
    private RuntimeException safeFailure(Throwable failure, long deadline) {
        if (failure instanceof AiErrors.Failure known && "model_idle_timeout".equals(known.safeCode())) return known;
        if (System.currentTimeMillis() >= deadline) return AiErrors.error("execution_timeout");
        if (failure instanceof io.dataease.exception.DEException known) return known;
        return AiErrors.error(connectionFailure(failure));
    }
    private static void clearWorker() {
        io.dataease.permission.util.V3UserUtil.clear();
        io.dataease.utils.CommunityUtils.clear();
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        org.slf4j.MDC.clear();
    }
    /** Shared framing only. Callers retain protocol checks, raw/global budgets and response ownership. */
    private static final class SseFrames {
        private final InputStreamReader reader;
        private final Runnable guard;
        private final StringBuilder line = new StringBuilder(), data = new StringBuilder();
        private boolean previousCr;
        private int frames;
        SseFrames(InputStream input, Runnable guard) {
            var decoder = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            reader = new InputStreamReader(input, decoder);
            this.guard = guard;
        }
        String next() throws IOException {
            for (int value; (value = reader.read()) != -1;) {
                guard.run();
                char ch = (char) value;
                if (previousCr && ch == '\n') { previousCr = false; continue; }
                previousCr = ch == '\r';
                if (ch != '\n' && ch != '\r') {
                    if (line.length() >= 65536) throw AiErrors.error("response_invalid");
                    line.append(ch); continue;
                }
                String field = line.toString(); line.setLength(0);
                if (!field.isEmpty()) {
                    if (field.startsWith("data:")) {
                        String part = field.substring(5); if (part.startsWith(" ")) part = part.substring(1);
                        if (data.length() + part.length() > 65536) throw AiErrors.error("response_invalid");
                        data.append(part).append('\n');
                    }
                    continue;
                }
                if (data.isEmpty()) continue;
                if (++frames > 20000) throw AiErrors.error("response_invalid");
                String event = data.substring(0, data.length() - 1); data.setLength(0);
                return event;
            }
            throw AiErrors.error("response_invalid");
        }
    }
    /** Bounded SSE framing, incrementally decoded UTF-8 including split multibyte characters. */
    private void readEvents(InputStream input, int maxTokens, Runnable guard, java.util.function.Consumer<String> delta, AiToolProtocol.Budget budget, AiModelUsage.Request usage, ExchangeDeadline clock) throws IOException {
        var bounded = new FilterInputStream(input) {
            @Override public int read() throws IOException { int value = super.read(); if (value != -1) budget.raw(1); return value; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException { int count = in.read(bytes, offset, length); if (count > 0) budget.raw(count); return count; }
        };
        var frames = new SseFrames(bounded, guard);
        boolean finished = false, text = false;
        long characters = 0;
        while (true) {
            String event = frames.next(); budget.frame(); guard.run();
            if (event.isBlank()) continue;
            if ("[DONE]".equals(event)) {
                if (!finished || !text) throw AiErrors.error("response_invalid");
                clock.streamEnded();
                return;
            }
            com.fasterxml.jackson.databind.JsonNode root;
            try { root = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(event); }
            catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("response_invalid"); }
            if (root == null || !root.isObject() || root.has("error") || !root.path("choices").isArray()) throw AiErrors.error("response_invalid");
            usage.report(root.get("usage"), maxTokens);
            var choices = root.path("choices");
            if (choices.isEmpty() && root.path("usage").isObject()) continue;
            if (choices.size() != 1 || !choices.get(0).path("index").isInt() || choices.get(0).path("index").asInt() != 0 || finished)
                throw AiErrors.error("response_invalid");
            var choice = choices.get(0); var chunk = choice.path("delta");
            if (!chunk.isObject()) throw AiErrors.error("response_invalid");
            var names = chunk.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (!java.util.Set.of("role", "content", "reasoning_content", "reasoning").contains(name) && !chunk.path(name).isNull()) throw AiErrors.error("unsupported");
            }
            if (chunk.hasNonNull("reasoning_content") && !chunk.path("reasoning_content").isTextual()
                    || chunk.hasNonNull("reasoning") && !chunk.path("reasoning").isTextual()) throw AiErrors.error("response_invalid");
            if (chunk.hasNonNull("role") && !"assistant".equals(chunk.path("role").asText())) throw AiErrors.error("response_invalid");
            if (!chunk.path("reasoning").asText("").isEmpty() || !chunk.path("reasoning_content").asText("").isEmpty()) clock.progress();
            if (chunk.hasNonNull("content")) {
                if (!chunk.path("content").isTextual()) throw AiErrors.error("response_invalid");
                String content = chunk.path("content").asText();
                if (!content.isEmpty()) {
                    clock.progress();
                    characters += content.length(); budget.generated(content.length());
                    if (characters > (maxTokens > 0 ? Math.min(262144L, maxTokens * 16L) : 262144L)) throw AiErrors.error("output_limit");
                    guard.run(); delta.accept(content); text |= !content.isBlank();
                }
            }
            if (choice.hasNonNull("finish_reason")) {
                if ("length".equals(choice.path("finish_reason").asText())) throw AiErrors.error("response_truncated");
                if (!"stop".equals(choice.path("finish_reason").asText())) throw AiErrors.error("response_invalid");
                finished = true;
            }
        }
    }
    /** One timer per exchange. Frequent valid deltas only move the idle deadline in memory. */
    private final class ExchangeDeadline implements AutoCloseable {
        private final long deadline;
        private final long idleMillis;
        private long idleDeadline = Long.MAX_VALUE;
        private HttpUriRequestBase request;
        private ScheduledFuture<?> alarm, drain;
        private String reason;
        private boolean closed;

        ExchangeDeadline(long deadline, long idleMillis) {
            this.deadline = deadline;
            this.idleMillis = idleMillis;
            schedule(deadline);
        }
        synchronized void attach(HttpUriRequestBase request) {
            this.request = request;
            if (expired() != null) request.cancel();
        }
        synchronized void dispatched() {
            check();
            if (idleMillis == 0) return; // Management probes share only their fixed total deadline.
            idleDeadline = System.currentTimeMillis() + idleMillis;
            alarm.cancel(false);
            schedule(Math.min(idleDeadline, deadline));
        }
        synchronized void progress() {
            check();
            if (idleDeadline != Long.MAX_VALUE) idleDeadline = System.currentTimeMillis() + idleMillis;
        }
        synchronized void receivedResult() {
            check();
            idleDeadline = Long.MAX_VALUE;
        }
        synchronized void streamEnded() {
            receivedResult();
            // A valid protocol end does not require the peer to close its HTTP body. Give the
            // normal close a short opportunity to reuse the socket, then abort a blocked drain.
            drain = deadlines.schedule(() -> {
                synchronized (this) { if (!closed && request != null) request.cancel(); }
            }, 100, TimeUnit.MILLISECONDS);
        }
        private void check() {
            String error = expired();
            if (error != null) throw AiErrors.error(error);
        }
        synchronized String expired() {
            if (reason == null && System.currentTimeMillis() >= Math.min(deadline, idleDeadline))
                reason = idleDeadline < deadline ? "model_idle_timeout" : idleMillis == 0 ? "timeout" : "execution_timeout";
            return reason;
        }
        private void schedule(long at) {
            alarm = deadlines.schedule(this::onAlarm, Math.max(1, at - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
        }
        private synchronized void onAlarm() {
            if (closed) return;
            if (expired() == null) schedule(Math.min(deadline, idleDeadline));
            else if (request != null) request.cancel();
        }
        @Override public synchronized void close() {
            closed = true;
            alarm.cancel(false);
            if (drain != null) drain.cancel(false);
        }
    }
    // 注册与取消使用同一把短锁，覆盖超时发生在请求创建之前的竞态；只取消当前请求。
    private static final class RequestCancellation {
        private HttpUriRequestBase request;
        private boolean cancelled;
        synchronized void attach(HttpUriRequestBase request) {
            this.request = request;
            if (cancelled) request.cancel();
        }
        synchronized void cancel() {
            cancelled = true;
            if (request != null) request.cancel();
        }
        synchronized boolean cancelled() { return cancelled; }
    }
    static String connectionFailure(Throwable failure) {
        var causes = new java.util.ArrayList<Throwable>();
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) causes.add(cause);
        // 仅映射异常类型，不透传可能包含地址或凭据的异常消息。
        if (causes.stream().anyMatch(java.net.UnknownHostException.class::isInstance)) return "dns_failed";
        if (causes.stream().anyMatch(javax.net.ssl.SSLException.class::isInstance)) return "tls_failed";
        if (causes.stream().anyMatch(java.net.SocketTimeoutException.class::isInstance)) return "timeout";
        if (causes.stream().anyMatch(cause -> cause instanceof java.net.SocketException
                || cause instanceof org.springframework.web.client.ResourceAccessException)) return "connection_failed";
        return "upstream_failed";
    }
    private static RuntimeException providerError(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        if (status == 400 || status == 422 || status == 429) {
            byte[] body = response.getBody().readNBytes(65537);
            if (body.length <= 65536) {
                try {
                    var root = new ObjectMapper().readTree(body);
                    var error = root == null ? com.fasterxml.jackson.databind.node.NullNode.getInstance() : root.path("error");
                    if (status == 429 && java.util.Set.of("insufficient_quota", "billing_hard_limit_reached", "billing_not_active").contains(error.path("code").asText())) return AiErrors.error("provider_balance");
                    if ("unsupported_parameter".equals(error.path("code").asText()) && "max_tokens".equals(error.path("param").asText())) return AiErrors.error("max_tokens_unsupported");
                } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) { /* 未识别的正文不进入日志或异常。 */ }
            }
        }
        long retryAfter = 0;
        String wait = response.getHeaders().getFirst("Retry-After");
        if (wait != null) try {
            retryAfter = wait.matches("[0-9]{1,8}") ? Long.parseLong(wait) * 1000L
                    : Math.max(0, java.time.ZonedDateTime.parse(wait, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - System.currentTimeMillis());
        } catch (RuntimeException ignored) { }
        return AiErrors.retryAfter(switch (status) {
            case 401, 403 -> "provider_authentication";
            case 402 -> "provider_balance";
            case 429 -> "provider_rate_limit";
            case 400, 404, 405, 422 -> "provider_rejected";
            case 500, 502, 503, 504 -> "provider_unavailable";
            default -> "upstream_failed";
        }, retryAfter);
    }
    private ClientHttpResponse captured(ClientHttpResponse response, io.dataease.ai.audit.AiAuditManage.Exchange capture) {
        return new ClientHttpResponse() {
            private InputStream body;
            public HttpStatusCode getStatusCode() throws IOException { return response.getStatusCode(); }
            public String getStatusText() throws IOException { return response.getStatusText(); }
            public HttpHeaders getHeaders() { return response.getHeaders(); }
            public InputStream getBody() throws IOException { if (body == null) body = capture.capture(response.getBody()); return body; }
            public void close() {
                try { if (body == null || response.getStatusCode().value() >= 300) getBody().transferTo(OutputStream.nullOutputStream()); }
                catch (IOException | RuntimeException ignored) { /* Failed/oversized error bodies remain explicitly incomplete. */ }
                finally { response.close(); }
            }
        };
    }
    private ClientHttpResponse bounded(ClientHttpResponse response, AiAdmission.Permit permit, long deadline,
                                       AiAuditManage.Exchange capture) throws IOException {
        return new ClientHttpResponse() {
            private InputStream body;
            public HttpStatusCode getStatusCode() throws IOException { return response.getStatusCode(); }
            public String getStatusText() throws IOException { return response.getStatusText(); }
            public HttpHeaders getHeaders() { return response.getHeaders(); }
            public InputStream getBody() throws IOException {
                if (body == null) body = new FilterInputStream(response.getBody()) {
                    private long count;
                    private void check(int amount) throws IOException {
                        count += Math.max(0, amount);
                        if (count > MAX_RESPONSE) {
                            // The audit stream never receives the read that exceeded the transport limit.
                            if (capture != null) capture.markTruncated();
                            throw AiErrors.error("response_invalid");
                        }
                        if (System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
                        if (Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
                    }
                    public int read() throws IOException { int value = in.read(); check(value < 0 ? 0 : 1); return value; }
                    public int read(byte[] b, int off, int len) throws IOException { int read = in.read(b, off, Math.min(len, 8192)); check(read); return read; }
                };
                return body;
            }
            public void close() { try { response.close(); } finally { permit.close(); } }
        };
    }
    @PreDestroy public void close() { executor.shutdownNow(); deadlines.shutdownNow(); http.close(org.apache.hc.core5.io.CloseMode.IMMEDIATE); }
}
