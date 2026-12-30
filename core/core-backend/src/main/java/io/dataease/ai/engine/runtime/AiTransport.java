package io.dataease.ai.engine.runtime;

import io.dataease.ai.configuration.AiConfigurationManage.Connection;
import io.dataease.ai.audit.AiAuditManage;
import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.config.AiConfigDtos;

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
import com.google.common.io.ByteStreams;
import com.google.common.io.CountingInputStream;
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
    public static final int MANAGEMENT_PER_OPERATION = 2;
    private static final int BUSINESS_WORKERS = AiConfigDtos.MAX_RUNNING_PER_CATEGORY * 2;
    private static final int MANAGEMENT_WORKERS = MANAGEMENT_PER_OPERATION * 2;
    private final ThreadPoolExecutor executor = workers(BUSINESS_WORKERS, "de-ai-http");
    private final ThreadPoolExecutor management = workers(MANAGEMENT_WORKERS, "de-ai-management-http");
    private static ThreadPoolExecutor workers(int count, String name) {
        // A completed exchange can enqueue its continuation just before its worker returns.
        var pool = new ThreadPoolExecutor(count, count, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(count),
                work -> { Thread thread = new Thread(work, name); thread.setDaemon(true); return thread; });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    AiAdmission admission() { return admission; }
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(1, r -> { Thread t = new Thread(r, "de-ai-deadlines"); t.setDaemon(true); return t; });
    private static final String ON_DISPATCH = AiTransport.class.getName() + ".dispatch";
    private static final int MAX_RESPONSE = 4 * 1024 * 1024;
    public AiTransport(AiOutboundPolicy outbound, AiAdmission admission, ObjectMapper json) { this.outbound = outbound; this.admission = admission; this.json = json;
        deadlines.setRemoveOnCancelPolicy(true);
        var manager = PoolingHttpClientConnectionManagerBuilder.create().setMaxConnTotal(BUSINESS_WORKERS + MANAGEMENT_WORKERS)
                .setMaxConnPerRoute(BUSINESS_WORKERS + MANAGEMENT_WORKERS)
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
    public ChatResponse call(Connection connection, CoreAiSetting settings, Prompt prompt, long deadline, Runnable recheck) {
        return completion(connection, settings, prompt, deadline, recheck, null, null);
    }
    ChatResponse streamBusiness(Connection connection, CoreAiSetting settings, Prompt prompt, long deadline,
                                Runnable recheck, AiAuditManage.ModelCapture capture, AiRecovery recovery,
                                java.util.function.Consumer<String> delta) {
        var output = new StringBuilder();
        var finished = new java.util.concurrent.CompletableFuture<Void>();
        try (var stream = stream(true)) {
            stream.businessCapture = capture;
            stream.start(connection, settings, prompt, deadline, recheck, () -> {}, part -> {
                output.append(part);
                delta.accept(part);
            }, () -> finished.complete(null), finished::completeExceptionally, recovery);
            finished.get(Math.max(1, deadline - System.currentTimeMillis()), java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw AiErrors.error("cancelled");
        } catch (java.util.concurrent.TimeoutException timeout) {
            throw AiErrors.error("execution_timeout");
        } catch (java.util.concurrent.ExecutionException failed) {
            throw safeFailure(failed.getCause(), deadline);
        }
        return new ChatResponse(List.of(new org.springframework.ai.chat.model.Generation(
                new org.springframework.ai.chat.messages.AssistantMessage(output.toString()))));
    }

    public ChatResponse callModel(Connection connection, CoreAiSetting settings, Prompt prompt, long deadline,
                                  Runnable recheck, AiAuditManage.ModelCapture audit, AiRecovery recovery) {
        return recovery.model(deadline, () -> {
            if (Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
            if (System.currentTimeMillis() >= deadline) throw AiErrors.error("execution_timeout");
            recovery.usage().requireRemaining();
        }, () -> false, request -> completion(connection, settings, prompt, deadline, recheck, audit, request));
    }
    private ChatResponse completion(Connection connection, CoreAiSetting settings, Prompt prompt, long deadline, Runnable recheck,
                                    AiAuditManage.ModelCapture capture, AiModelUsage.Request request) {
        return execute(connection, settings, deadline, recheck, (client, ignored, clock) -> {
            OpenAiApi api = OpenAiApi.builder().baseUrl(connection.url()).apiKey(connection.key())
                    .completionsPath(outbound.completionPath(connection.url())).restClientBuilder(client).build();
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
        }, capture, request);
    }
    public List<String> discover(Connection connection, CoreAiSetting settings, long deadline, Runnable recheck) {
        return execute(connection, settings, deadline, recheck, (builder, ignored, clock) -> {
            String result = builder.baseUrl(connection.url()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + connection.key()).build()
                    .get().uri(outbound.discoveryPath(connection.url())).retrieve().body(String.class);
            try {
                var array = json.readTree(result).get("data");
                if (array == null || !array.isArray()) throw AiErrors.error("response_invalid");
                java.util.ArrayList<String> ids = new java.util.ArrayList<>();
                for (var item : array) if (item.path("id").isTextual() && item.path("id").asText().length() <= 256) ids.add(item.path("id").asText());
                return ids.stream().distinct().limit(2000).toList();
            } catch (IOException e) { throw AiErrors.error("response_invalid"); }
        }, null, null);
    }
    private interface Work<T> { T run(RestClient.Builder builder, AiModelUsage.Request usage, ExchangeDeadline clock); }
    private <T> T execute(Connection c, CoreAiSetting s, long deadline, Runnable recheck, Work<T> work,
                          AiAuditManage.ModelCapture audit, AiModelUsage.Request usage) {
        String timeout = usage == null ? "timeout" : "execution_timeout";
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0) throw AiErrors.error(timeout);
        Future<T> future;
        RequestCancellation cancellation = new RequestCancellation();
        try {
            future = (usage == null ? management : executor).submit(() -> {
                try {
                    return perform(c, s, deadline, recheck, cancellation, work, audit, usage);
                } finally {
                    clearWorker();
                }
            });
        } catch (RejectedExecutionException e) { throw AiErrors.error("concurrency"); }
        try { return future.get(remaining, TimeUnit.MILLISECONDS); }
        catch (TimeoutException e) { cancellation.cancel(); future.cancel(true); throw cancellation.timeout(timeout); }
        catch (InterruptedException e) { cancellation.cancel(); future.cancel(true); Thread.currentThread().interrupt(); throw AiErrors.error("cancelled"); }
        catch (ExecutionException e) {
            if (cancellation.cancelled() || System.currentTimeMillis() >= deadline) throw cancellation.timeout(timeout);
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
    private <T> T perform(Connection c, CoreAiSetting s, long deadline, Runnable recheck,
                          RequestCancellation cancellation, Work<T> work, AiAuditManage.ModelCapture audit,
                          AiModelUsage.Request usage) {
        return perform(c, s, deadline, recheck, cancellation, work, audit, usage, null);
    }
    private <T> T perform(Connection c, CoreAiSetting s, long deadline, Runnable recheck,
                          RequestCancellation cancellation, Work<T> work, AiAuditManage.ModelCapture audit,
                          AiModelUsage.Request usage, AiReviewImages.Image image) {
        cancellation.providerTimeout = null; // A technical retry owns a new HTTP exchange.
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
            RestClient.Builder builder = RestClient.builder().requestFactory(factory).requestInterceptor((request, bytes, execution) -> {
                if (bytes.length > 4 * 1024 * 1024) throw AiErrors.error("input_limit");
                Runnable dispatch = () -> {
                    if (System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
                    if (cancellation.cancelled() || Thread.currentThread().isInterrupted()) throw AiErrors.error("cancelled");
                    clock.dispatched();
                    if (usage != null) usage.sent();
                };
                onDispatch[0] = () -> {
                    // DNS, TLS or connection acquisition may outlive permission or lease ownership.
                    recheck.run();
                    if (audit == null) dispatch.run();
                    else capture[0] = audit.begin(new String(bytes, java.nio.charset.StandardCharsets.UTF_8), c.key(), dispatch);
                };
                // The audit owns only the text envelope. Attach the server-encoded raster at the last
                // hop and never persist the raw response (including provider error bodies that echo it).
                byte[] wire = image == null ? bytes : image.attach(json, bytes);
                if (wire.length > 4 * 1024 * 1024) throw AiErrors.error("input_limit");
                if (image != null) request.getHeaders().setContentLength(wire.length);
                var response = bounded(execution.execute(request, wire), deadline, image == null ? capture[0] : null);
                var observed = capture[0] == null || image != null ? response : captured(response, capture[0]);
                int status = observed.getStatusCode().value();
                if (status < 300) return observed;
                try (observed) {
                    boolean upstreamTimeout = status == 408 || status == 504;
                    if (upstreamTimeout) {
                        cancellation.providerTimeout = providerError(status, observed.getHeaders(), null);
                        clock.responseEnded();
                    }
                    var failure = providerError(status, observed.getHeaders(), errorBody(observed, clock));
                    if (upstreamTimeout) cancellation.providerTimeout = failure;
                    throw failure;
                }
            });
            T result = work.run(builder, usage, clock);
            clock.receivedResult();
            // 在无请求持久化上下文的传输线程复核，避免请求级实体缓存延续旧配置/资源授权。
            recheck.run();
            if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() >= deadline) throw AiErrors.error("timeout");
            succeeded = true; return result;
        } catch (RuntimeException failure) {
            String expired = clock.expired();
            // Idle cancellation can interrupt an optional error body or a check for a second protocol.
            boolean rejected = "model_idle_timeout".equals(expired) && failure instanceof AiErrors.Failure known
                    && (known.httpStatus() != null && known.httpStatus() >= 300
                    || Set.of("legacy_function_call", "mixed_tool_protocols", "tool_unavailable", "model_refusal", "content_filter").contains(known.safeCode()));
            if (expired != null && !rejected) failure = cancellation.timeout(expired);
            error = failure instanceof AiErrors.Failure ? AiErrors.taskCode(failure) : connectionFailure(failure); throw failure;
        } finally {
            if (usage != null) usage.end();
            clock.close();
            if (capture[0] != null && image != null) {
                var metadata = json.createObjectNode().put("image", image.kind).put("content", "omitted");
                if (usage != null) metadata.set("usage", usage.reportedUsage());
                capture[0].output(metadata.toString());
            }
            if (capture[0] != null) capture[0].finish(succeeded, succeeded ? null : error != null ? error : cancellation.cancelled() ? "cancelled" : "upstream_failed");
        }
    }
    /** One controlled interactive upstream stream. No default WebClient, retry or model-side tool execution. */
    public final class Stream implements AutoCloseable {
        private final boolean includeUsage;
        private final boolean wholeReply;
        private AiAuditManage.ModelCapture businessCapture;

        private Stream(boolean includeUsage, boolean wholeReply) {
            this.includeUsage = includeUsage;
            this.wholeReply = wholeReply;
        }
        private final RequestCancellation cancellation = new RequestCancellation();
        private Future<?> future;
        private boolean started, closed;
        public synchronized void start(Connection c, CoreAiSetting s, Prompt prompt, long deadline, Runnable recheck, Runnable progress,
                                       java.util.function.Consumer<String> delta, Runnable completed,
                                       java.util.function.Consumer<Throwable> failed, AiRecovery recovery) {
            start(c, s, prompt, deadline, recheck, progress, delta, completed, failed, recovery, null);
        }
        synchronized void start(Connection c, CoreAiSetting s, Prompt prompt, long deadline, Runnable recheck, Runnable progress,
                                java.util.function.Consumer<String> delta, Runnable completed,
                                java.util.function.Consumer<Throwable> failed, AiRecovery recovery, AiReviewImages.Image image) {
            start(c, s, prompt, deadline, recheck, progress, delta, completed, failed, recovery, image, 0);
        }
        synchronized void start(Connection c, CoreAiSetting s, Prompt prompt, long deadline, Runnable recheck, Runnable progress,
                                java.util.function.Consumer<String> delta, Runnable completed,
                                java.util.function.Consumer<Throwable> failed, AiRecovery recovery, AiReviewImages.Image image, int planLimit) {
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
                        recovery.model(deadline, guard, () -> image != null || delivered.get(), modelRequest -> perform(c, s, deadline, recheck, cancellation, (builder, usage, clock) -> {
                            var options = (org.springframework.ai.openai.OpenAiChatOptions) prompt.getOptions();
                            var payload = json.createObjectNode();
                            if (includeUsage) payload.putObject("stream_options").put("include_usage", true);
                            payload.put("model", options.getModel()); payload.put("stream", !wholeReply); payload.put("n", 1);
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
                                        // A broken connection must never concatenate two partial plans.
                                        var pending = planLimit > 0 ? new PlanBuffer(planLimit) : null;
                                        java.util.function.Consumer<String> emit = text -> { delivered.set(true); delta.accept(text); };
                                        int max = options.getMaxTokens() != null ? options.getMaxTokens()
                                                : options.getMaxCompletionTokens() != null ? options.getMaxCompletionTokens() : 0;
                                        StreamReader<Boolean> completion = wholeReply && pending != null ? input -> {
                                            readPlanReply(input, max, guard, pending, budget, usage, clock);
                                            return Boolean.TRUE;
                                        } : null;
                                        readResponse(response, clock, input -> {
                                            readEvents(input, max, guard, pending == null ? emit : pending::append, budget, usage, clock);
                                            return Boolean.TRUE;
                                        }, completion);
                                        if (pending != null) {
                                            guard.run();
                                            emit.accept(pending.content.toString());
                                        }
                                        return Boolean.TRUE;
                                    });
                        }, businessCapture != null ? businessCapture : modelCapture(recovery), modelRequest, image));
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
    public Stream stream(boolean includeUsage) { return new Stream(includeUsage, false); }

    // A reasoning-heavy reply can exhaust the wire budget on repeated frame metadata.
    // Request one completion on the compact page retry, with the same byte and token limits.
    Stream planReply() { return new Stream(false, true); }
    public final class ToolStream implements AutoCloseable {
        private ToolStream() { }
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
                                perform(connection, settings, deadline, recheck, cancellation, (builder, usage, clock) -> {
                            return builder.baseUrl(connection.url()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + connection.key()).build()
                                .post().uri(outbound.completionPath(connection.url())).contentType(MediaType.APPLICATION_JSON).body(payload)
                                .exchange((request, response) -> readStream(response, clock, input ->
                                        readToolEvents(input, allocation, budget, guard, text -> { delivered.set(true); delta.accept(text); }, usage, clock)));
                        }, modelCapture(recovery), modelRequest));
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
    private interface StreamReader<T> { T read(InputStream input) throws IOException; }
    private static <T> T readStream(ClientHttpResponse response, ExchangeDeadline clock, StreamReader<T> reader) throws IOException {
        return readResponse(response, clock, reader, null);
    }

    private static <T> T readResponse(ClientHttpResponse response, ExchangeDeadline clock, StreamReader<T> reader,
                                      StreamReader<T> completion) throws IOException {
        int status = response.getStatusCode().value();
        try {
            MediaType type;
            try { type = response.getHeaders().getContentType(); }
            catch (IllegalArgumentException malformed) { throw AiErrors.missingStream(status, null); }
            if (type != null && MediaType.TEXT_EVENT_STREAM.includes(type)) return reader.read(response.getBody());
            String category = type == null ? null : MediaType.TEXT_HTML.includes(type) ? "html"
                    : MediaType.APPLICATION_JSON.includes(type) || type.getSubtype().endsWith("+json") ? "json" : "other";
            if (completion != null && "json".equals(category)) return completion.read(response.getBody());
            throw AiErrors.missingStream(status, category);
        } catch (AiErrors.Failure failure) {
            throw failure.withHttpStatus(status);
        } catch (java.nio.charset.CharacterCodingException invalid) {
            throw AiErrors.diagnostic("response_invalid", "RESPONSE", "frame", "invalid_encoding").withHttpStatus(status);
        } finally {
            // RestClient closes the body after this callback, even when the stream was rejected.
            clock.responseEnded();
        }
    }
    public ToolStream toolStream() { return new ToolStream(); }
    private static AiAuditManage.ModelCapture modelCapture(AiRecovery recovery) {
        var audit = recovery.audit();
        return audit == null ? null : audit::beginModel;
    }
    private JsonNode streamChoice(String event, AiModelUsage.Request usage, int allocation, boolean finished, StreamSignals signals) throws IOException {
        JsonNode root;
        try (var parser = json.getFactory().createParser(event)) {
            if (signals.toolsAllowed) parser.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            root = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser);
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
            throw AiErrors.diagnostic("response_invalid", "RESPONSE", "frame", "invalid_json");
        }
        return responseChoice(root, usage, allocation, finished, signals, "delta");
    }

    private static JsonNode responseChoice(JsonNode root, AiModelUsage.Request usage, int allocation, boolean finished,
                                           StreamSignals signals, String field) {
        if (root == null || !root.isObject()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "frame", "object", root);
        if (root.path("error").isObject()) {
            String reported = root.path("error").path("code").asText();
            throw AiErrors.streamError(SAFE_PROVIDER_CODES.contains(reported) ? reported : null);
        }
        if (root.has("error")) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "error", "object", root.path("error"));
        var choices = root.path("choices");
        if (!choices.isArray()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "choices", "array", choices);
        usage.report(root.get("usage"), allocation);
        if (choices.isEmpty() && root.path("usage").isObject()) return null;
        if (choices.size() != 1) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "choices", "count");
        if (finished) throw AiErrors.diagnostic("response_finish_invalid", "RESPONSE", "finish_reason", "after_finish");
        var choice = choices.get(0);
        if (!choice.isObject()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "choices[]", "object", choice);
        var index = choice.path("index");
        if (!index.isIntegralNumber()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "choices[].index", "integer", index);
        if (!index.isInt() || index.intValue() != 0) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "choices[].index", "out_of_range");
        var delta = choice.path(field);
        if (!signals.accept(choice, delta)) return null;
        if (!delta.isObject()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", field, "object", delta);
        if (delta.hasNonNull("role")) {
            var role = delta.path("role");
            if (!role.isTextual()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", field + ".role", "string", role);
            if (!"assistant".equals(role.textValue())) throw AiErrors.diagnostic("response_invalid", "RESPONSE", field + ".role", "invalid");
        }
        if (delta.hasNonNull("content") && !delta.path("content").isTextual())
            throw AiErrors.diagnostic("response_content_invalid", "RESPONSE", field + ".content", "string", delta.path("content"));
        return choice;
    }
    // streamChoice validates content. Optional reasoning only counts as progress when it is text.
    private static String streamText(JsonNode value) {
        return value.isTextual() ? value.textValue() : "";
    }
    private AiToolProtocol.Step readToolEvents(InputStream input, int allocation, AiToolProtocol.Budget budget, Runnable guard,
                                               java.util.function.Consumer<String> delta, AiModelUsage.Request usage, ExchangeDeadline clock) throws IOException {
        var bounded = new FilterInputStream(input) {
            @Override public int read() throws IOException { int value = super.read(); if (value != -1) budget.raw(1); return value; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException { int count = in.read(bytes, offset, length); if (count > 0) budget.raw(count); return count; }
        };
        var frames = new SseFrames(bounded, guard);
        var text = new StringBuilder();
        var pending = new TreeMap<Integer, StreamedCall>();
        var signals = new StreamSignals(true);
        String finish = null;
        long generated = 0;
        while (true) {
            String event = signals.next(frames); budget.frame(); guard.run();
            if (event.isBlank()) continue;
            if ("[DONE]".equals(event)) {
                signals.requireCompatible();
                if ("stop".equals(finish) && pending.isEmpty() && !text.toString().isBlank()) {
                    return new AiToolProtocol.Step(text.toString(), List.of());
                }
                if ("tool_calls".equals(finish) && !pending.isEmpty()) {
                    var calls = new ArrayList<AiToolProtocol.Call>(pending.size());
                    var ids = new HashSet<String>();
                    for (var entry : pending.entrySet()) {
                        if (entry.getKey() != calls.size())
                            throw AiErrors.diagnostic("tool_order_invalid", "TOOL_VALIDATION", "delta.tool_calls[].index", "gap");
                        var call = entry.getValue().complete();
                        if (!ids.add(call.id()))
                            throw AiToolProtocol.duplicateCallId();
                        calls.add(call);
                    }
                    return new AiToolProtocol.Step(text.toString(), calls);
                }
                if (finish == null) throw AiErrors.diagnostic("response_incomplete", "RESPONSE", "finish_reason", "missing_finish");
                if (!pending.isEmpty() || "tool_calls".equals(finish))
                    throw AiErrors.diagnostic("response_finish_invalid", "RESPONSE", "finish_reason", "conflict");
                throw AiErrors.error("response_empty");
            }
            var choice = streamChoice(event, usage, allocation, finish != null, signals);
            if (choice == null) continue;
            var chunk = choice.path("delta");
            for (String key : List.of("content", "reasoning", "reasoning_content")) {
                String part = streamText(chunk.path(key));
                if (part.isEmpty()) continue;
                clock.progress();
                generated += part.length(); budget.generated(part.length());
                if (generated > (allocation > 0 ? Math.min(262144L, allocation * 16L) : 262144L)) throw AiErrors.error("output_limit");
                if ("content".equals(key)) { text.append(part); delta.accept(part); }
            }
            var calls = chunk.path("tool_calls");
            if (calls.isArray() && !calls.isEmpty()) {
                if (calls.size() > budget.maxCallsPerReply()) throw AiErrors.error("tool_batch_limit");
                var frameIndices = new HashSet<Integer>();
                for (var call : calls) {
                    var index = call.path("index");
                    if (!index.isIntegralNumber())
                        throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", "delta.tool_calls[].index", "integer", index);
                    if (!index.isInt() || index.intValue() < 0 || index.intValue() >= budget.maxCallsPerReply()) {
                        if (index.bigIntegerValue().signum() >= 0 && pending.size() >= budget.maxCallsPerReply())
                            throw AiErrors.error("tool_batch_limit");
                        throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", "delta.tool_calls[].index", "out_of_range");
                    }
                    if (!frameIndices.add(index.intValue()))
                        throw AiErrors.diagnostic("tool_order_invalid", "TOOL_VALIDATION", "delta.tool_calls[].index", "duplicate");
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
                if (!java.util.Set.of("stop", "tool_calls").contains(finish)) throw AiErrors.diagnostic("response_finish_invalid", "RESPONSE", "finish_reason", "unknown_finish");
            }
        }
    }
    /** Once a call is incompatible, only inspect later frames for a refusal, filter or second protocol. */
    private static final class StreamSignals {
        private final boolean toolsAllowed;
        private boolean legacy, modern;

        StreamSignals(boolean toolsAllowed) { this.toolsAllowed = toolsAllowed; }

        String next(SseFrames frames) throws IOException {
            try { return frames.next(); }
            catch (IOException closed) {
                requireCompatible();
                throw closed;
            } catch (AiErrors.Failure failure) {
                if ("response_incomplete".equals(failure.safeCode())) requireCompatible();
                throw failure;
            }
        }

        boolean accept(JsonNode choice, JsonNode delta) {
            String finish = choice.path("finish_reason").textValue();
            if ("content_filter".equals(finish)) throw AiErrors.error("content_filter");
            if (delta.hasNonNull("refusal")) {
                var refusal = delta.path("refusal");
                if (!refusal.isTextual()) throw AiErrors.diagnostic("response_invalid", "RESPONSE", "delta.refusal", "string", refusal);
                if (!refusal.textValue().isBlank()) throw AiErrors.error("model_refusal");
            }
            legacy |= "function_call".equals(finish) || hasLegacyCall(delta.path("function_call"));
            var calls = delta.path("tool_calls");
            if (delta.hasNonNull("tool_calls") && !calls.isArray())
                throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", "delta.tool_calls", "array", calls);
            for (var call : calls) {
                if (!call.isObject()) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", "delta.tool_calls[]", "object", call);
            }
            modern |= calls.isArray() && !calls.isEmpty();
            if (legacy && modern) throw AiErrors.error("mixed_tool_protocols");
            if (choice.hasNonNull("finish_reason")) {
                requireCompatible();
                if (finish == null)
                    throw AiErrors.diagnostic("response_finish_invalid", "RESPONSE", "finish_reason", "string", choice.path("finish_reason"));
            }
            return !legacy && (toolsAllowed || !modern);
        }

        private static boolean hasLegacyCall(JsonNode call) {
            if (call.isObject()) return hasValue(call.path("name")) || hasValue(call.path("arguments"));
            return hasValue(call);
        }

        private static boolean hasValue(JsonNode value) {
            if (value.isMissingNode() || value.isNull()) return false;
            if (value.isArray()) return !value.isEmpty();
            return !value.isTextual() || !value.textValue().isBlank();
        }

        void requireCompatible() {
            if (legacy) throw AiErrors.error("legacy_function_call");
            if (!toolsAllowed && modern)
                throw AiErrors.diagnostic("tool_unavailable", "TOOL_VALIDATION", "delta.tool_calls", "no_tools");
        }
    }
    /** Each index has independent fragments even when several calls share the same response frame. */
    private static final class StreamedCall {
        private final StringBuilder arguments = new StringBuilder();
        private static final String FIELD = "delta.tool_calls[].";
        private String id, type, name;
        private boolean hasFunction;

        int append(JsonNode call, AiToolProtocol.Budget budget) {
            if (call.hasNonNull("id")) {
                id = stable(id, FIELD + "id", call.path("id"), "[A-Za-z0-9_-]{1,128}");
                budget.generated(id.length());
            }
            if (call.hasNonNull("type")) {
                type = stable(type, FIELD + "type", call.path("type"), "function");
                budget.generated(type.length());
            }
            if (!call.hasNonNull("function")) return 0;
            var fn = call.path("function");
            if (!fn.isObject()) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", FIELD + "function", "object", fn);
            hasFunction = true;
            if (fn.hasNonNull("name")) {
                name = stable(name, FIELD + "function.name", fn.path("name"), "[A-Za-z0-9_-]{1,64}");
                budget.generated(name.length());
            }
            if (!fn.hasNonNull("arguments")) return 0;
            var part = fn.path("arguments");
            if (!part.isTextual())
                throw AiErrors.diagnostic("tool_arguments_incomplete", "TOOL_VALIDATION", FIELD + "function.arguments", "string", part);
            if (arguments.length() + part.textValue().length() > AiToolProtocol.MAX_ARGUMENTS)
                throw AiErrors.diagnostic("tool_arguments_incomplete", "TOOL_VALIDATION", FIELD + "function.arguments", "length_limit");
            arguments.append(part.textValue());
            budget.generated(part.textValue().length());
            return part.textValue().length();
        }

        AiToolProtocol.Call complete() {
            if (id == null) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", FIELD + "id", "missing");
            if (type == null) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", FIELD + "type", "missing");
            if (!hasFunction) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", FIELD + "function", "missing");
            if (name == null) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", FIELD + "function.name", "missing");
            if (arguments.isEmpty()) throw AiErrors.diagnostic("tool_arguments_incomplete", "TOOL_VALIDATION", FIELD + "function.arguments", "missing");
            return new AiToolProtocol.Call(id, name, arguments.toString());
        }
    }
    private static String stable(String previous, String field, JsonNode value, String pattern) {
        if (!value.isTextual()) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", field, "string", value);
        if (!value.textValue().matches(pattern)) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", field, "invalid");
        if (previous != null && !previous.equals(value.textValue())) throw AiErrors.diagnostic("tool_call_invalid", "TOOL_VALIDATION", field, "conflict");
        return value.asText();
    }
    public Stream stream() { return stream(false); }
    private RuntimeException safeFailure(Throwable failure, long deadline) {
        if (failure instanceof AiErrors.Failure known && ("model_idle_timeout".equals(known.safeCode())
                || Integer.valueOf(408).equals(known.httpStatus()) || Integer.valueOf(504).equals(known.httpStatus()))) return known;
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
        private boolean previousCr, received;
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
                received = true;
                char ch = (char) value;
                if (previousCr && ch == '\n') { previousCr = false; continue; }
                previousCr = ch == '\r';
                if (ch != '\n' && ch != '\r') {
                    if (line.length() >= 65536) throw AiErrors.diagnostic("response_limit", "RESPONSE", "frame", "frame_limit");
                    line.append(ch); continue;
                }
                String field = line.toString(); line.setLength(0);
                if (!field.isEmpty()) {
                    if (field.startsWith("data:")) {
                        String part = field.substring(5); if (part.startsWith(" ")) part = part.substring(1);
                        if (data.length() + part.length() > 65536) throw AiErrors.diagnostic("response_limit", "RESPONSE", "frame", "frame_limit");
                        data.append(part).append('\n');
                    }
                    continue;
                }
                if (data.isEmpty()) continue;
                if (++frames > 20000) throw AiErrors.diagnostic("response_limit", "RESPONSE", "frame", "frame_count");
                String event = data.substring(0, data.length() - 1); data.setLength(0);
                return event;
            }
            throw AiErrors.diagnostic("response_incomplete", "RESPONSE", null, received ? "missing_end" : "empty_body");
        }
    }
    // A model can keep emitting a broken JSON string indefinitely without
    // hitting the idle timer. Check only buffered visualization plans. A cycle
    // must repeat verbatim for at least 1,024 characters and four periods.
    static final class PlanBuffer {
        static final int DEFAULT_LIMIT = 262144;
        private final int limit;
        private final StringBuilder content = new StringBuilder();
        private int checkpoint = 1536;

        PlanBuffer(int limit) {
            this.limit = Math.min(DEFAULT_LIMIT, limit);
        }

        void append(String chunk) {
            if (content.length() + chunk.length() > limit) {
                if (limit < DEFAULT_LIMIT)
                    throw AiErrors.diagnostic("response_invalid", "RESPONSE", null, "plan_size");
                throw AiErrors.error("output_limit");
            }
            content.append(chunk);
            while (content.length() >= checkpoint) {
                int start = checkpoint - 1024;
                for (int period = 1; period <= 256; period++) {
                    if (content.charAt(start) != content.charAt(start - period)) continue;
                    int i = start;
                    while (i < checkpoint && content.charAt(i) == content.charAt(i - period)) i++;
                    if (i == checkpoint)
                        throw AiErrors.diagnostic("response_invalid", "RESPONSE", null, "repeated_output");
                }
                checkpoint += 512;
            }
        }
    }

    /** Bounded SSE framing, incrementally decoded UTF-8 including split multibyte characters. */
    private void readEvents(InputStream input, int maxTokens, Runnable guard, java.util.function.Consumer<String> delta, AiToolProtocol.Budget budget, AiModelUsage.Request usage, ExchangeDeadline clock) throws IOException {
        var bounded = new FilterInputStream(input) {
            @Override public int read() throws IOException { int value = super.read(); if (value != -1) budget.raw(1); return value; }
            @Override public int read(byte[] bytes, int offset, int length) throws IOException { int count = in.read(bytes, offset, length); if (count > 0) budget.raw(count); return count; }
        };
        var frames = new SseFrames(bounded, guard);
        var signals = new StreamSignals(false);
        boolean finished = false, text = false;
        long characters = 0;
        while (true) {
            String event = signals.next(frames); budget.frame(); guard.run();
            if (event.isBlank()) continue;
            if ("[DONE]".equals(event)) {
                signals.requireCompatible();
                if (!finished) throw AiErrors.diagnostic("response_incomplete", "RESPONSE", "finish_reason", "missing_finish");
                if (!text) throw AiErrors.error("response_empty");
                return;
            }
            var choice = streamChoice(event, usage, maxTokens, finished, signals);
            if (choice == null) continue;
            var chunk = choice.path("delta");
            if (!streamText(chunk.path("reasoning")).isEmpty() || !streamText(chunk.path("reasoning_content")).isEmpty()) {
                usage.progress(false);
                clock.progress();
            }
            if (chunk.hasNonNull("content")) {
                String content = chunk.path("content").asText();
                if (!content.isEmpty()) {
                    usage.progress(true);
                    clock.progress();
                    characters += content.length(); budget.generated(content.length());
                    if (characters > (maxTokens > 0 ? Math.min(262144L, maxTokens * 16L) : 262144L)) throw AiErrors.error("output_limit");
                    guard.run(); delta.accept(content); text |= !content.isBlank();
                }
            }
            if (choice.hasNonNull("finish_reason")) {
                requireStop(choice);
                finished = true;
            }
        }
    }

    private static void requireStop(JsonNode choice) {
        if ("length".equals(choice.path("finish_reason").asText())) throw AiErrors.error("response_truncated");
        if (!"stop".equals(choice.path("finish_reason").asText()))
            throw AiErrors.diagnostic("response_finish_invalid", "RESPONSE", "finish_reason", "unknown_finish");
    }

    private void readPlanReply(InputStream input, int maxTokens, Runnable guard, PlanBuffer pending,
                               AiToolProtocol.Budget budget, AiModelUsage.Request usage, ExchangeDeadline clock) throws IOException {
        guard.run();
        JsonNode root;
        // Input is already bounded by MAX_RESPONSE. Do not forward reasoning or partial JSON.
        try (var parser = json.getFactory().createParser(input)) {
            parser.enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            root = json.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser);
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
            throw AiErrors.diagnostic("response_invalid", "RESPONSE", "message", "invalid_json");
        }
        var signals = new StreamSignals(false);
        var choice = responseChoice(root, usage, maxTokens, false, signals, "message");
        signals.requireCompatible();
        if (choice == null) throw AiErrors.error("response_empty");
        requireStop(choice);
        String text = streamText(choice.path("message").path("content"));
        if (text.isBlank()) throw AiErrors.error("response_empty");
        usage.progress(true);
        clock.progress();
        budget.generated(text.length());
        if (maxTokens > 0 && text.length() > maxTokens * 16L) throw AiErrors.error("output_limit");
        pending.append(text);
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
        synchronized void responseEnded() {
            if (drain != null || expired() != null) return;
            idleDeadline = Long.MAX_VALUE;
            // The result is known. Allow a short diagnostic body read or reusable close,
            // then abort a peer that keeps its HTTP body open.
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
        private volatile RuntimeException providerTimeout;
        RuntimeException timeout(String localCode) {
            var observed = providerTimeout;
            return observed == null ? AiErrors.error(localCode) : observed;
        }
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
    // Only recognized machine codes may leave the provider evidence. Free-form messages can contain credentials.
    private static final Set<String> SAFE_PROVIDER_CODES = Set.of("invalid_api_key", "authentication_error",
            "insufficient_quota", "billing_hard_limit_reached", "billing_not_active", "rate_limit_exceeded",
            "unsupported_parameter", "model_not_found", "context_length_exceeded", "invalid_request_error",
            "server_error", "request_timeout", "gateway_timeout");
    private JsonNode errorBody(ClientHttpResponse response, ExchangeDeadline clock) {
        // A complete JSON object is sufficient to start the short close window, even without EOF.
        CountingInputStream body;
        JsonNode root;
        try {
            body = new CountingInputStream(ByteStreams.limit(response.getBody(), 65537));
            root = json.reader().without(com.fasterxml.jackson.core.JsonParser.Feature.AUTO_CLOSE_SOURCE).readTree(body);
        } catch (IOException incomplete) { return null; }
        finally { clock.responseEnded(); }
        // Trailing bytes count towards the same 64 KiB limit. A stalled peer cannot delay the result.
        try { body.transferTo(OutputStream.nullOutputStream()); }
        catch (IOException ignored) { /* The diagnostic object was already complete. */ }
        return body.getCount() > 65536 ? null : root;
    }
    private static RuntimeException providerError(int status, HttpHeaders headers, JsonNode root) {
        String code = switch (status) {
            case 401, 403 -> "provider_authentication";
            case 402 -> "provider_balance";
            case 429 -> "provider_rate_limit";
            case 400, 404, 405, 422 -> "provider_rejected";
            case 500, 502, 503, 504 -> "provider_unavailable";
            default -> "upstream_failed";
        };
        String providerCode = null;
        if (root != null) {
            var error = root.path("error");
            String reported = error.path("code").asText();
            if (SAFE_PROVIDER_CODES.contains(reported)) providerCode = reported;
            if (status == 429 && Set.of("insufficient_quota", "billing_hard_limit_reached", "billing_not_active").contains(reported))
                code = "provider_balance";
            if ((status == 400 || status == 422 || status == 429) && "unsupported_parameter".equals(reported)
                    && "max_tokens".equals(error.path("param").asText())) code = "max_tokens_unsupported";
        }
        long retryAfter = 0;
        String wait = headers.getFirst("Retry-After");
        if (wait != null) try {
            retryAfter = wait.matches("[0-9]{1,8}") ? Long.parseLong(wait) * 1000L
                    : Math.max(0, java.time.ZonedDateTime.parse(wait, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - System.currentTimeMillis());
        } catch (RuntimeException ignored) { }
        return AiErrors.providerFailure(code, retryAfter, status, providerCode);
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
    private ClientHttpResponse bounded(ClientHttpResponse response, long deadline,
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
                            if (getHeaders().getContentType() != null && MediaType.TEXT_EVENT_STREAM.includes(getHeaders().getContentType()))
                                throw AiErrors.diagnostic("response_limit", "RESPONSE", null, "body_limit");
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
            public void close() { response.close(); }
        };
    }
    @PreDestroy public void close() { executor.shutdownNow(); management.shutdownNow(); deadlines.shutdownNow(); http.close(org.apache.hc.core5.io.CloseMode.IMMEDIATE); }
}
