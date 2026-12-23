package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage.Connection;
import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiOutboundPolicy;
import io.dataease.ai.engine.runtime.AiTransport;
import io.dataease.ai.support.AiErrors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class PoolRegression {
    public static void main(String[] args) throws Exception {
        Regression.initializeMessages();
        // Exercise transport capacity independently of business admission and database setup.
        mixedCapacity(null, new CoreAiSetting(), 200);
    }
    public static void run(AiAdmission admission, CoreAiSetting settings) throws Exception {
        rejectedBeforeSend(admission, settings);
        revokedDuringConnect(admission, settings);
        runCase(admission, settings, false);
        runCase(admission, settings, true);
        mixedCapacity(admission, settings, 1);
        System.out.println("PASS shared AI pool TCP reuse across credentials, cookie isolation, parallel timeout/cancellation isolation and recovery");
    }
    private static void rejectedBeforeSend(AiAdmission admission, CoreAiSetting settings) throws Exception {
        var transport = new AiTransport(new AiOutboundPolicy() {
            @Override public java.net.InetAddress[] resolve(String host) throws java.net.UnknownHostException {
                throw new java.net.UnknownHostException();
            }
        }, admission, new ObjectMapper());
        var recovery = new io.dataease.ai.engine.runtime.AiRecovery(settings);
        var failed = new CompletableFuture<Throwable>();
        var options = org.springframework.ai.openai.OpenAiChatOptions.builder().model("allowed").build();
        try (var stream = transport.stream()) {
            stream.start(connection("http://unresolvable.invalid/v1", "test"), settings,
                    new org.springframework.ai.chat.prompt.Prompt("hello", options), System.currentTimeMillis() + 5000,
                    () -> {}, () -> {}, ignored -> {}, () -> failed.complete(null), failed::complete, recovery);
            if (!(failed.get(6, TimeUnit.SECONDS) instanceof AiErrors.Failure failure)
                    || !"dns_failed".equals(failure.safeCode()) || recovery.usage().modelRequests() != 0)
                throw new AssertionError("DNS rejection must leave zero sent model requests, got " + recovery.usage().modelRequests());
        } finally { transport.close(); }
    }
    private static void revokedDuringConnect(AiAdmission admission, CoreAiSetting settings) throws Exception {
        var permitted = new java.util.concurrent.atomic.AtomicBoolean(true);
        var received = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1", exchange -> {
            received.incrementAndGet(); exchange.sendResponseHeaders(403, -1); exchange.close();
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy() {
            @Override public java.net.InetAddress[] resolve(String host) {
                permitted.set(false); return new java.net.InetAddress[]{java.net.InetAddress.getLoopbackAddress()};
            }
        }, admission, new ObjectMapper());
        var recovery = new io.dataease.ai.engine.runtime.AiRecovery(settings);
        try {
            var c = connection("http://test.invalid:" + server.getAddress().getPort() + "/v1", "synthetic");
            var prompt = new org.springframework.ai.chat.prompt.Prompt("hello", org.springframework.ai.openai.OpenAiChatOptions.builder().model("allowed").build());
            try {
                transport.callModel(c, settings, prompt, System.currentTimeMillis() + 5000,
                        () -> { if (!permitted.get()) throw AiErrors.error("forbidden"); }, null, recovery);
                throw new AssertionError("lost ownership during connect");
            } catch (AiErrors.Failure failure) {
                if (!"forbidden".equals(failure.safeCode()) || received.get() != 0 || recovery.usage().modelRequests() != 0)
                    throw new AssertionError("connection established after revocation must send zero requests: " + received.get());
            }
        } finally { transport.close(); server.stop(0); }
    }
    private static void runCase(AiAdmission admission, CoreAiSetting settings, boolean interrupt) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var workers = Executors.newCachedThreadPool();
        var callers = Executors.newFixedThreadPool(2);
        var hanging = new CountDownLatch(1);
        var healthy = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        AtomicInteger firstPort = new AtomicInteger(), reusedPort = new AtomicInteger(), sequence = new AtomicInteger();
        server.setExecutor(workers);
        server.createContext("/v1/models", exchange -> {
            int index = sequence.incrementAndGet();
            if (index == 1) firstPort.set(exchange.getRemoteAddress().getPort());
            if (index == 2) reusedPort.set(exchange.getRemoteAddress().getPort());
            String key = exchange.getRequestHeaders().getFirst("Authorization");
            if (exchange.getRequestHeaders().getFirst("Cookie") != null) throw new AssertionError("shared provider cookie");
            try {
                if (key.endsWith("slow")) { hanging.countDown(); release.await(5, TimeUnit.SECONDS); }
                if (key.endsWith("healthy")) { healthy.countDown(); release.await(5, TimeUnit.SECONDS); }
                byte[] response = "{\"data\":[{\"id\":\"allowed\"}]}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.getResponseHeaders().set("Set-Cookie", "provider=private; Path=/");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy(), admission, new ObjectMapper());
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        try {
            for (int i = 0; i < 2; i++) transport.discover(connection(url, "reuse" + i), settings, System.currentTimeMillis() + 3000, () -> {});
            if (firstPort.get() == 0 || firstPort.get() != reusedPort.get()) throw new AssertionError("TCP connection was not reused across credentials");
            {
                // 两个请求均已到达服务端，再取消其中一个；另一请求仍占用自己的连接。
                var interruptedCode = new java.util.concurrent.atomic.AtomicReference<String>();
                Thread slow = new Thread(() -> {
                    try {
                        transport.discover(connection(url, "slow"), settings, System.currentTimeMillis() + (interrupt ? 3000 : 800), () -> {});
                        interruptedCode.set("unexpected_success");
                    } catch (AiErrors.Failure failure) { interruptedCode.set(failure.safeCode()); }
                });
                slow.start();
                if (!hanging.await(2, TimeUnit.SECONDS)) throw new AssertionError("slow request not started");
                Future<?> good = callers.submit(() -> transport.discover(connection(url, "healthy"), settings, System.currentTimeMillis() + 4000, () -> {}));
                if (!healthy.await(2, TimeUnit.SECONDS)) throw new AssertionError("healthy request not started");
                if (interrupt) slow.interrupt();
                slow.join(2500);
                if (slow.isAlive() || !(interrupt ? "cancelled" : "timeout").equals(interruptedCode.get())) throw new AssertionError("request cancellation failed: " + interruptedCode.get());
                release.countDown();
                good.get(2, TimeUnit.SECONDS);
                transport.discover(connection(url, "after"), settings, System.currentTimeMillis() + 3000, () -> {});
            }
        } finally { release.countDown(); transport.close(); server.stop(0); callers.shutdownNow(); workers.shutdownNow(); }
    }
    private static void mixedCapacity(AiAdmission admission, CoreAiSetting settings, int running) throws Exception {
        var arrived = new CountDownLatch(running);
        var release = new CountDownLatch(1);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 256);
        var handlers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(handlers);
        server.createContext("/v1", exchange -> {
            try {
                boolean discover = "GET".equals(exchange.getRequestMethod());
                if ("Bearer business".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    arrived.countDown();
                    if (!release.await(20, TimeUnit.SECONDS)) return;
                }
                byte[] bytes = (discover ? "{\"data\":[{\"id\":\"allowed\"}]}" :
                        "{\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"OK\"},\"finish_reason\":\"stop\"}]}")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.start();
        var transport = new AiTransport(new AiOutboundPolicy(), admission, new ObjectMapper());
        var callers = Executors.newVirtualThreadPerTaskExecutor();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        var prompt = new org.springframework.ai.chat.prompt.Prompt("hello", org.springframework.ai.openai.OpenAiChatOptions.builder().model("allowed").build());
        try {
            var calls = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < running; i++) {
                calls.add(callers.submit(() -> transport.callModel(connection(url, "business"), settings, prompt,
                        System.currentTimeMillis() + 30000, () -> {}, null, new io.dataease.ai.engine.runtime.AiRecovery(settings))));
            }
            if (!arrived.await(10, TimeUnit.SECONDS))
                throw new AssertionError("only " + (running - arrived.getCount()) + " business requests reached provider out of " + running);
            var management = connection(url, "management");
            if (!transport.discover(management, settings, System.currentTimeMillis() + 3000, () -> {}).contains("allowed")
                    || !"OK".equals(transport.call(management, settings, prompt, System.currentTimeMillis() + 3000,
                    () -> {}).getResult().getOutput().getText())) throw new AssertionError("management requests blocked by business load");
            release.countDown();
            for (var call : calls) call.get(10, TimeUnit.SECONDS);
            System.out.println("PASS one-node transport: business requests at upstream=" + running + ", management discovery and probe both completed");
        } finally { release.countDown(); callers.shutdownNow(); transport.close(); server.stop(0); handlers.shutdownNow(); }
    }
    private static Connection connection(String url, String key) {
        return new Connection(1L, 1, "OPENAI_COMPATIBLE", url, key, "allowed");
    }
}
