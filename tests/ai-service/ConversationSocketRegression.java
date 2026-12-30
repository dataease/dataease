package io.dataease.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.server.AiSqlGenerateServer;
import io.dataease.auth.interceptor.CorsConfig;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.websocket.WebSocketAuthService;
import io.dataease.websocket.config.WsConfig;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.tomcat.websocket.server.WsSci;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.context.annotation.*;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Real loopback editor HTTP, platform STOMP and the independently controlled upstream model. */
public final class ConversationSocketRegression {
    @Configuration
    @EnableWebMvc
    @EnableWebSocketMessageBroker
    static class WebConfiguration { }
    private static final ThreadLocal<Long> workspace = new ThreadLocal<>();
    static Long workspace() { return workspace.get(); }
    static final ObjectMapper json = new ObjectMapper();

    static class EditorHttp {
        private final HttpClient client = HttpClient.newHttpClient();

        HttpResponse<String> request(String method, String path, Object body, String user, String workspace) throws Exception {
            var builder = HttpRequest.newBuilder(URI.create(path)).header("X-Test-Identity", user)
                    .header("X-DE-Error-Contract", "2").header("Content-Type", "application/json");
            if (workspace != null) builder.header("X-Test-Scope", workspace);
            return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body))).build(), HttpResponse.BodyHandlers.ofString());
        }

        JsonNode ok(String method, String path, Object body) throws Exception {
            var response = request(method, path, body, "writer", null);
            if (response.statusCode() != 200) throw new AssertionError(method + " " + path + " -> " + response.statusCode() + " " + response.body());
            return json.readTree(response.body());
        }

        void expectStatus(String session, String editor, String user, String scope, int expected) throws Exception {
            var reply = request("GET", session + "/status?editorId=" + editor, null, user, scope);
            var body = json.readTree(reply.body());
            boolean matches = switch (expected) {
                case 200 -> reply.body().isEmpty();
                case 403 -> "i18n_ai_forbidden".equals(body.path("messageKey").asText());
                case 404 -> "i18n_ai_editor_ended".equals(body.path("messageKey").asText());
                case 502 -> "i18n_ai_execution_route_unavailable".equals(body.path("messageKey").asText());
                default -> false;
            };
            if (reply.statusCode() != expected || !matches || body.hasNonNull("data") || reply.body().contains("星河")
                    || !"no-store".equals(reply.headers().firstValue("Cache-Control").orElse("")))
                throw new AssertionError("expected uncached editor status " + expected + ", got " + reply.statusCode() + " " + reply.body());
        }

        String startTurn(String session, String version, String text) throws Exception {
            String path = session + "/executions";
            return path + "/" + ok("POST", path, Map.of("contextVersion", version, "text", text)).path("executionId").asText();
        }

        JsonNode finish(String run) throws Exception {
            for (int i = 0; i < 240; i++) {
                var events = ok("GET", run + "/events?after=0", null);
                if (!"RUNNING".equals(events.path("status").asText())) return events;
                Thread.sleep(20);
            }
            throw new AssertionError("no terminal event for " + run);
        }

        JsonNode ask(String base, JsonNode session, String text) throws Exception {
            return finish(startTurn(base + "/" + session.path("sessionId").asText(), session.path("contextVersion").asText(), text));
        }
    }

    /** History fixtures drive one real editor at a time, including its authenticated STOMP binding. */
    static class ConnectedEditorHttp extends EditorHttp implements AutoCloseable {
        private final WebSocketStompClient sockets = new WebSocketStompClient(new StandardWebSocketClient());
        private Tab editor;

        ConnectedEditorHttp() {
            sockets.setMessageConverter(new MappingJackson2MessageConverter());
        }

        @Override JsonNode ok(String method, String path, Object body) throws Exception {
            if ("POST".equals(method) && path.endsWith("/conversations")) {
                if (editor == null || !json.valueToTree(body).hasNonNull("previousSessionId")) {
                    if (editor != null) editor.close();
                    editor = Tab.editor(URI.create(path).getPort(), sockets, "writer");
                }
                var session = super.ok(method, path, body);
                editor.bind(path + "/" + session.path("sessionId").asText(), session.path("editorId").asText(), true);
                return session;
            }
            if ("POST".equals(method) && (path.endsWith("/executions") || path.endsWith("/turns") || path.endsWith("/retry"))) {
                com.fasterxml.jackson.databind.node.ObjectNode request = json.valueToTree(body);
                body = request.put("subscription", editor.challenge);
            }
            return super.ok(method, path, body);
        }

        JsonNode follow(String session, JsonNode opened, String executionId) throws Exception {
            String run = session + "/executions/" + executionId;
            try (var delivery = Tab.open(URI.create(session).getPort(), sockets, "writer", true)) {
                var accepted = new Accepted(session, run, opened.path("editorId").asText(), opened.path("contextVersion").asText());
                var first = bindAndRead(accepted, delivery, 0);
                if (!executionId.equals(first.path("executionId").asText()))
                    throw new AssertionError("Execution subscription delivered a different answer");
                return finish(run);
            }
        }

        @Override public void close() {
            if (editor != null) editor.close();
            sockets.stop();
        }
    }

    private static final java.util.concurrent.atomic.AtomicReference<Runnable> slowAuth = new java.util.concurrent.atomic.AtomicReference<>();

    static Long actor(String token) {
        if ("slow-writer".equals(token)) {
            var pending = slowAuth.getAndSet(null);
            if (pending != null) pending.run();
            return 1L;
        }
        return "writer".equals(token) ? 1L : "other".equals(token) ? 2L : null;
    }

    static JsonNode post(String url, Object body, boolean allowed) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                .header("X-Test-Identity", "writer").POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body))).build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        if (allowed != (response.statusCode() == 200))
            throw new AssertionError("unexpected HTTP " + response.statusCode() + " for " + URI.create(url).getPath());
        return allowed && !response.body().isEmpty() ? json.readTree(response.body()) : null;
    }

    private record Tab(StompSession socket, BlockingQueue<JsonNode> messages, String challenge) implements AutoCloseable {
        static Tab open(int port, WebSocketStompClient client, String actor) throws Exception {
            return open(port, client, actor, false);
        }
        static Tab open(int port, WebSocketStompClient client, String actor, boolean acknowledge) throws Exception {
            return open(port, client, actor, acknowledge, "/app/ai/conversation");
        }
        static Tab editor(int port, WebSocketStompClient client, String actor) throws Exception {
            return open(port, client, actor, true, "/app/ai/conversation/session");
        }
        static Tab open(int port, WebSocketStompClient client, String actor, boolean acknowledge, String destination) throws Exception {
            var socket = client.connectAsync("ws://127.0.0.1:" + port + "/websocket/websocket?token=" + actor,
                    new StompSessionHandlerAdapter() {}).get(8, TimeUnit.SECONDS);
            var messages = new LinkedBlockingQueue<JsonNode>();
            var binding = new java.util.concurrent.atomic.AtomicReference<String>();
            socket.subscribe(destination, new StompFrameHandler() {
                public Type getPayloadType(StompHeaders headers) { return JsonNode.class; }
                public void handleFrame(StompHeaders headers, Object body) {
                    var frame = (JsonNode) body;
                    if (frame.has("subscription")) binding.set(frame.path("subscription").asText());
                    if (acknowledge && ("RUNNING".equals(frame.path("status").asText()) || frame.path("heartbeat").asBoolean()))
                        synchronized (socket) {
                            if (socket.isConnected())
                                socket.send("/app/ai/conversation/received", Map.of("subscription", binding.get()));
                        }
                    messages.add(frame);
                }
            });
            var ready = messages.poll(5, TimeUnit.SECONDS);
            if (ready == null || !ready.hasNonNull("subscription")) throw new AssertionError("the originating tab must receive its private binding challenge");
            return new Tab(socket, messages, ready.path("subscription").asText());
        }
        public void close() {
            // Tomcat's client cannot write a disconnect concurrently with a heartbeat receipt.
            synchronized (socket) {
                if (socket.isConnected()) socket.disconnect();
            }
        }
        void bind(String session, String editor, boolean allowed) throws Exception {
            post(session + "/subscriptions", Map.of("subscription", challenge, "editorId", editor), allowed);
        }
    }

    private record Accepted(String session, String execution, String editor, String version) { }

    private static void slowRebind(EditorHttp http, String base, int port, WebSocketStompClient client, AtomicLong clock) throws Exception {
        var opened = http.ok("POST", base, Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "slow"));
        String session = base + "/" + opened.path("sessionId").asText();
        try (var editor = Tab.editor(port, client, "writer")) {
            editor.bind(session, "slow", true);
            disconnect(http, editor, session, "slow");
        }
        clock.addAndGet(299_999);
        try (var late = Tab.editor(port, client, "slow-writer")) {
            slowAuth.set(clock::incrementAndGet);
            var bind = Map.of("subscription", late.challenge, "editorId", "slow");
            var reply = http.request("POST", session + "/subscriptions", bind, "writer", null);
            if (reply.statusCode() != 404 || !reply.body().contains("i18n_ai_editor_ended"))
                throw new AssertionError("socket authentication completed at the deadline and must not revive a lost editor");
            http.ok("DELETE", session, null);
        } finally { slowAuth.set(null); }
        System.out.println("PASS slow socket authorization cannot cross the expiry boundary");
    }

    private static void httpFallback(EditorHttp http, int port) throws Exception {
        String path = "http://127.0.0.1:" + port + "/websocket/000/" + UUID.randomUUID() + "/";
        String poll = path + "xhr?token=writer", send = path + "xhr_send?token=writer";
        if (!http.request("POST", poll, null, "writer", null).body().startsWith("o"))
            throw new AssertionError("open authenticated SockJS HTTP fallback");
        http.request("POST", send, List.of("CONNECT\naccept-version:1.2\nhost:localhost\n\n\0"), "writer", null);
        if (!http.request("POST", poll, null, "writer", null).body().contains("CONNECTED"))
            throw new AssertionError("ordinary STOMP still connects over HTTP");
        http.request("POST", send, List.of("SUBSCRIBE\nid:editor\ndestination:/app/ai/conversation/session\n\n\0"), "writer", null);
        String result = http.request("POST", poll, null, "writer", null).body();
        if (!result.contains("denied") || result.contains("\\\"subscription\\\""))
            throw new AssertionError("HTTP fallback cannot maintain a WebSocket editor binding");
        System.out.println("PASS authenticated SockJS HTTP fallback cannot keep editors online");
    }

    private static void capacity(EditorHttp http, String base, int port, WebSocketStompClient client, AtomicLong clock) throws Exception {
        var sockets = new ArrayList<Tab>();
        var sessions = new ArrayList<String>();
        try {
            for (int i = 0; i < 4; i++) {
                String editor = "occupied-" + i;
                var opened = http.ok("POST", base, Map.of("scene", i % 2 == 0 ? "dataset-sql" : "dataset-calc-field",
                        "resourceId", "11", "editorId", editor));
                String id = base + "/" + opened.path("sessionId").asText();
                sessions.add(id);
                var socket = Tab.editor(port, client, "writer");
                sockets.add(socket);
                socket.bind(id, editor, true);
            }
            disconnect(http, sockets.getFirst(), sessions.getFirst(), "occupied-0");
            clock.addAndGet(299_999);
            var fifth = Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "waiting");
            var full = http.request("POST", base, fifth, "writer", null);
            if (full.statusCode() != 409 || !full.body().contains("i18n_ai_session_capacity"))
                throw new AssertionError("the fifth editor must get an explicit capacity error: " + full.body());
            clock.incrementAndGet();
            sessions.add(base + "/" + http.ok("POST", base, fifth).path("sessionId").asText());
            for (int i = 1; i < 4; i++) sockets.get(i).bind(sessions.get(i), "occupied-" + i, true);
            System.out.println("PASS four occupied editors, fifth refused until exact expiry, siblings remain bound");
        } finally {
            sockets.forEach(Tab::close);
            for (String id : sessions) http.ok("DELETE", id, null);
        }
    }

    private static void cancelOpening(EditorHttp http, String base) throws Exception {
        var body = Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "lost", "openKey", "lost");
        var opened = http.ok("POST", base, body);
        String cancel = base + "/openings/lost";
        http.request("DELETE", cancel, null, "writer", "workspace");
        if (!http.ok("POST", base, body).equals(opened)) throw new AssertionError("foreign cleanup touched the original opening");
        http.ok("DELETE", cancel, null);
        http.ok("DELETE", cancel, null);
        if (http.request("POST", base, body, "writer", null).statusCode() == 200)
            throw new AssertionError("lost opening survived cancellation");
        http.ok("DELETE", base + "/openings/late", null);
        var late = new HashMap<>(body);
        late.put("openKey", "late");
        if (http.request("POST", base, late, "writer", null).statusCode() == 200)
            throw new AssertionError("a late opening must not recreate the closed editor");
        var ids = new ArrayList<String>();
        try {
            for (int i = 0; i < 4; i++) {
                var fresh = Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "fresh-" + i);
                ids.add(http.ok("POST", base, fresh).path("sessionId").asText());
            }
        } finally {
            for (String id : ids) http.ok("DELETE", base + "/" + id, null);
        }
        System.out.println("PASS owner-scoped cleanup before or after open, duplicate close and immediate slot reuse");
    }

    private static void abandonedOpenings(EditorHttp http, String base, int port, WebSocketStompClient client) throws Exception {
        var request = new HashMap<>(Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "abandoned"));
        var ids = new ArrayList<String>();
        try (var tab = Tab.editor(port, client, "writer")) {
            for (int i = 0; i < 60; i++) {
                request.put("openKey", "abandoned-" + i);
                String id = http.ok("POST", base, request).path("sessionId").asText();
                ids.add(id);
                if (i == 1) tab.bind(base + "/" + id, "abandoned", true);
                request.put("previousSessionId", id);
            }
            tab.bind(base + "/" + ids.get(2), "abandoned", false);
            tab.bind(base + "/" + ids.get(1), "abandoned", true);
            tab.bind(base + "/" + ids.getLast(), "abandoned", true);
            request.put("openKey", "abandoned-2");
            request.put("previousSessionId", ids.get(1));
            if (http.request("POST", base, request, "writer", null).statusCode() == 200)
                throw new AssertionError("a discarded opening must not be recreated by replay");
            System.out.println("PASS unused contexts are reclaimed without losing the bound or current editor");
        } finally {
            for (String id : ids) http.ok("DELETE", base + "/" + id, null);
        }
    }

    private static void fullRegistry(EditorHttp http, String base, int port, WebSocketStompClient client) throws Exception {
        var owners = new HashMap<String, String>();
        var editor = Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "full");
        try (var tab = Tab.editor(port, client, "writer")) {
            String first = http.ok("POST", base, editor).path("sessionId").asText();
            owners.put(first, null);
            tab.bind(base + "/" + first, "full", true);
            for (int i = 1; i < 200; i++) {
                String workspace = "capacity-" + i;
                var reply = http.request("POST", base, editor, "writer", workspace);
                if (reply.statusCode() != 200) throw new AssertionError("cannot fill editor registry: " + reply.body());
                owners.put(json.readTree(reply.body()).path("sessionId").asText(), workspace);
            }
            var extra = http.request("POST", base, editor, "writer", "capacity-200");
            if (extra.statusCode() != 409 || !extra.body().contains("i18n_ai_session_capacity"))
                throw new AssertionError("only new activities should be refused when full");
            var next = new HashMap<>(editor);
            next.put("previousSessionId", first);
            next.put("openKey", "full-followup");
            var current = http.ok("POST", base, next);
            String id = current.path("sessionId").asText();
            owners.put(id, null);
            tab.bind(base + "/" + id, "full", true);
            var answer = http.ok("POST", base + "/" + id + "/turns", Map.of("subscription", tab.challenge,
                    "contextVersion", current.path("contextVersion").asText(), "text", "continue at capacity"));
            if (!"COMPLETED".equals(answer.path("status").asText())) throw new AssertionError(answer);
            System.out.println("PASS full process admits follow-up contexts and questions while refusing new editors");
        } finally {
            for (var entry : owners.entrySet()) http.request("DELETE", base + "/" + entry.getKey(), null, "writer", entry.getValue());
        }
    }

    private static void disconnect(EditorHttp http, Tab tab, String session, String editor) throws Exception {
        tab.close();
        var body = Map.of("subscription", tab.challenge, "editorId", editor);
        // Freeze the test clock until the server has observed the asynchronous STOMP disconnect.
        for (int i = 0; i < 100; i++) {
            var reply = http.request("POST", session + "/subscriptions", body, "writer", null);
            if (reply.statusCode() == 409 && reply.body().contains("i18n_ai_editor_disconnected")) return;
            Thread.sleep(20);
        }
        throw new AssertionError("server did not release the original socket");
    }

    private static void lifetime(EditorHttp http, String base, int port, WebSocketStompClient client,
                                 AtomicLong clock, String scene) throws Exception {
        String first = base + "/" + http.ok("POST", base, Map.of("scene", scene, "resourceId", "11", "editorId", scene))
                .path("sessionId").asText();
        var next = Map.of("scene", scene, "resourceId", "11", "editorId", scene, "openKey", "next-" + scene,
                "previousSessionId", first.substring(base.length() + 1));
        try (var original = Tab.editor(port, client, "writer")) {
            original.bind(first, scene, true);
            var second = http.ok("POST", base, next);
            String session = base + "/" + second.path("sessionId").asText();
            original.bind(session, scene, true);
            disconnect(http, original, session, scene);
            clock.addAndGet(299_999);
            try (var restored = Tab.editor(port, client, "writer")) {
                restored.bind(session, scene, true);
                try (var replacement = Tab.editor(port, client, "writer")) {
                    replacement.bind(session, scene, true);
                    disconnect(http, restored, session, scene);
                    clock.addAndGet(TimeUnit.MINUTES.toMillis(31));
                    if (!http.ok("POST", base, next).equals(second)) throw new AssertionError("late disconnect ended replacement");
                    replacement.bind(first, scene, true);
                    replacement.bind(session, scene, true);
                    disconnect(http, replacement, session, scene);
                }
            }
            clock.addAndGet(299_999);
            if (!http.ok("POST", base, next).equals(second)) throw new AssertionError("lost context before deadline");
            http.expectStatus(session, scene, "writer", null, 200);
            clock.incrementAndGet();
            http.expectStatus(session, scene, "writer", null, 404);
            http.expectStatus(session, "different", "writer", null, 403);
            try (var late = Tab.editor(port, client, "writer")) {
                for (String id : List.of(session, first)) {
                    var bind = Map.of("subscription", late.challenge, "editorId", scene);
                    var reply = http.request("POST", id + "/subscriptions", bind, "writer", null);
                    if (reply.statusCode() != 404 || !reply.body().contains("i18n_ai_editor_ended"))
                        throw new AssertionError("HTTP reads cannot renew either turn at 300000 ms: " + reply.body());
                    if (http.request("POST", id + "/subscriptions", bind, "writer", "workspace").statusCode() != 403)
                        throw new AssertionError("changed workspace cannot obtain the original recovery result");
                }
            }
            var replay = http.request("POST", base, next, "writer", null);
            if (replay.statusCode() != 404 || !replay.body().contains("i18n_ai_editor_ended"))
                throw new AssertionError("a late replay must never recreate the original opening");
        }
        System.out.println("PASS " + scene + " shared lifetime, late disconnect, 299999 ms reconnect, 300000 ms expiry without status renewal and HTTP isolation");
    }
    private static Accepted start(WebSocketStompClient client, String base, String editor, String question) throws Exception {
        var session = post(base, Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", editor), true);
        String url = base + "/" + session.path("sessionId").asText();
        String version = session.path("contextVersion").asText();
        try (var binding = Tab.editor(URI.create(base).getPort(), client, "writer")) {
            binding.bind(url, editor, true);
            var run = post(url + "/executions", Map.of("contextVersion", version, "text", question, "subscription", binding.challenge), true);
            return new Accepted(url, url + "/executions/" + run.path("executionId").asText(), editor, version);
        }
    }

    private static JsonNode read(Accepted run, long cursor) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(run.execution + "/events?after=" + cursor))
                .header("X-Test-Identity", "writer").GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new AssertionError("original execution must remain readable: " + response.statusCode());
        return json.readTree(response.body());
    }

    private static JsonNode bindAndRead(Accepted run, Tab tab, long after) throws Exception {
        post(run.execution + "/subscriptions", Map.of("subscription", tab.challenge, "editorId", run.editor, "after", after), true);
        for (;;) {
            var page = tab.messages.poll(5, TimeUnit.SECONDS);
            if (page == null) throw new AssertionError("missing original execution after reconnect");
            if (!page.path("events").isEmpty() || !"RUNNING".equals(page.path("status").asText())) return page;
        }
    }

    private static void close(Accepted run) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(run.session)).header("X-Test-Identity", "writer").DELETE().build();
        if (HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding()).statusCode() != 200)
            throw new AssertionError("editor close must retire its context");
    }

    private static void reconcile(EditorHttp http, String base, int port, WebSocketStompClient client,
                                  AtomicLong clock, List<JsonNode> modelRequests, String scene,
                                  java.util.concurrent.atomic.AtomicReference<CountDownLatch> release,
                                  java.util.function.Consumer<Boolean> enable) throws Exception {
        int before = modelRequests.size();
        var opening = Map.of("scene", scene, "resourceId", "11", "editorId", scene, "openKey", "opening-" + scene);
        var opened = http.ok("POST", base, opening);
        String session = base + "/" + opened.path("sessionId").asText();
        String path = session + "/executions";
        String version = opened.path("contextVersion").asText();
        var question = Map.of("contextVersion", version, "text", "hold beyond grace", "submissionKey", "question-" + scene);
        release.set(new CountDownLatch(1));
        try (var original = Tab.editor(port, client, "writer");
             var restored = Tab.editor(port, client, "writer")) {
            original.bind(session, scene, true);
            expectMissing(http, path, question);
            var start = new HashMap<>(question);
            start.put("subscription", original.challenge);
            var run = http.ok("POST", path, start);
            String first = path + "/" + run.path("executionId").asText();
            enable.accept(false);
            if (!opened.equals(http.ok("POST", base, opening))) throw new AssertionError("lost opening must survive disable");
            restored.bind(session, scene, true);
            start.put("submissionKey", "late-" + scene);
            var late = http.request("POST", path, start, "writer", null);
            if (late.statusCode() != 409 || !late.body().contains("i18n_ai_editor_disconnected"))
                throw new AssertionError("the superseded binding must exclude late admission");
            expectReplay(http, path, question, run);
            try (var delivery = Tab.open(port, client, "writer")) {
                bindAndRead(new Accepted(session, first, scene, version), delivery, 0);
            }
            http.ok("POST", first + "/stop", null);
            release.get().countDown();
            var retry = Map.of("expectedAttemptId", run.path("attemptId").asText(), "retryKey", "retry-" + scene);
            expectMissing(http, first + "/retry", retry);
            enable.accept(true);
            var retryStart = new HashMap<>(retry);
            retryStart.put("subscription", restored.challenge);
            var accepted = http.ok("POST", first + "/retry", retryStart);
            enable.accept(false);
            disconnect(http, restored, session, scene);
            clock.addAndGet(299_999);
            expectReplay(http, first + "/retry", retry, accepted);
            String retried = path + "/" + accepted.path("executionId").asText();
            if (!"星河继续".equals(http.finish(retried).at("/result/text").asText())
                    || modelRequests.size() - before != 2)
                throw new AssertionError("HTTP must recover the original retry, with one model call per explicit submission");
            clock.incrementAndGet();
            var expired = http.request("GET", retried + "/events?after=0", null, "writer", null);
            if (expired.statusCode() != 404 || !expired.body().contains("i18n_ai_editor_ended"))
                throw new AssertionError("neither lookup nor cursor reads extend the editor lifetime");
        } finally {
            release.get().countDown();
            enable.accept(true);
            http.ok("DELETE", session, null);
        }
        System.out.println("PASS " + scene + " disabled same-key question and retry, late admission excluded, HTTP recovery without renewal");
    }

    private static void expectMissing(EditorHttp http, String path, Object body) throws Exception {
        var miss = http.request("POST", path, body, "writer", null);
        if (miss.statusCode() != 409 || !miss.body().contains("i18n_ai_editor_disconnected"))
            throw new AssertionError("An early lookup cannot start an execution");
    }

    private static void expectReplay(EditorHttp http, String path, Object body, JsonNode original) throws Exception {
        for (int i = 0; i < 2; i++) {
            var found = http.ok("POST", path, body);
            for (String field : List.of("executionId", "attemptId", "deadline"))
                if (!original.hasNonNull(field) || !found.path(field).equals(original.path(field)))
                    throw new AssertionError("Lookup changed " + field);
        }
    }

    private static void grace(String base, int port, WebSocketStompClient client, AtomicLong clock, List<JsonNode> modelRequests,
                              java.util.concurrent.atomic.AtomicReference<CountDownLatch> release) throws Exception {
        int before = modelRequests.size();
        release.set(new CountDownLatch(1));
        Accepted expires = start(client, base, "lost-route", "hold beyond grace");
        Accepted resumes = start(client, base, "resumed-route", "hold beyond grace");
        Accepted live = start(client, base, "live-route", "hold beyond grace");
        Accepted queued = start(client, base, "queued-route", "Waiting for live editors");
        try (var tab = Tab.open(port, client, "writer")) {
            var page = bindAndRead(queued, tab, 0);
            if (!"QUEUED".equals(page.path("status").asText()) || page.path("acceptedAt").asLong() <= 0)
                throw new AssertionError("Socket must report live waiting status");
            try (var reconnect = Tab.open(port, client, "writer")) {
                var replay = bindAndRead(queued, reconnect, 0);
                if (!page.path("queueDeadline").equals(replay.path("queueDeadline"))) throw new AssertionError("Reconnect reset waiting time");
            }
        } finally { close(queued); }
        var http = new EditorHttp();
        long resumeAfter;
        try (var silent = Tab.open(port, client, "writer"); var liveTab = Tab.open(port, client, "writer", true)) {
            if (!bindAndRead(expires, silent, 0).toString().contains("星河")) throw new AssertionError("first partial answer");
            bindAndRead(live, liveTab, 0);
            try (var second = Tab.open(port, client, "writer")) {
                resumeAfter = bindAndRead(resumes, second, 0).path("cursor").asLong();
            }
            Thread.sleep(18000);
            http.expectStatus(expires.session, expires.editor, "writer", null, 200);
            if (!"RUNNING".equals(read(resumes, resumeAfter).path("status").asText())) throw new AssertionError("original run survives 18 seconds offline");
            Thread.sleep(13000);
            var interrupted = read(expires, 0);
            if (!"FAILED".equals(interrupted.path("status").asText()) || !interrupted.toString().contains("星河")
                    || !interrupted.toString().contains("connection_interrupted") || !interrupted.path("retryEligible").asBoolean())
                throw new AssertionError("sending to a silent socket cannot renew the grace period");
            if (!"RUNNING".equals(read(live, 0).path("status").asText()))
                throw new AssertionError("the original editor's receipts keep a healthy execution alive");
        }
        release.get().countDown();
        try (var restored = Tab.open(port, client, "writer")) {
            var page = bindAndRead(resumes, restored, resumeAfter);
            if (!"COMPLETED".equals(read(resumes, 0).path("status").asText())
                    || page.path("events").get(0).path("sequence").asLong() != resumeAfter + 1)
                throw new AssertionError("completed original run replays only unread events");
        }
        if (modelRequests.size() - before != 3) throw new AssertionError("three accepted questions produce exactly three model requests");
        String fourth = http.ok("POST", base, Map.of("scene", "dataset-calc-field", "resourceId", "11", "editorId", "fourth"))
                .path("sessionId").asText();
        var fifth = http.request("POST", base, Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "fifth"), "writer", null);
        if (fifth.statusCode() != 409 || !fifth.body().contains("i18n_ai_session_capacity"))
            throw new AssertionError("an interrupted answer still occupies its editor slot");
        http.ok("DELETE", base + "/" + fourth, null);
        clock.addAndGet(299_999);
        if (!read(expires, 0).toString().contains("星河")) throw new AssertionError("read interrupted answer before expiry");
        clock.incrementAndGet();
        var lost = http.request("GET", expires.execution + "/events?after=0", null, "writer", null);
        if (lost.statusCode() != 404 || !lost.body().contains("i18n_ai_editor_ended") || lost.body().contains("星河"))
            throw new AssertionError("HTTP replay cannot renew the editor or recover a discarded answer");
        close(expires); close(resumes); close(live);
        System.out.println("PASS real 18s reconnect, 31s silent socket interruption, healthy socket receipts, one model request per accepted question");
    }

    private static void crossNode(String base, int origin, WebSocketStompClient client, List<JsonNode> modelRequests,
                                  java.util.concurrent.atomic.AtomicReference<CountDownLatch> release) throws Exception {
        Path ready = Files.createTempFile("ai-recovery-peer", ".port");
        var peer = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dai.test.conversationSocket=true", "-Dai.test.conversationOnly=true", "-Dai.test.peerFile=" + ready,
                "-cp", System.getProperty("java.class.path"), Regression.class.getName()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
        try {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);
            while (Files.size(ready) == 0 && peer.isAlive() && System.nanoTime() < end) Thread.sleep(100);
            int other = Integer.parseInt(Files.readString(ready));
            int before = modelRequests.size();
            release.set(new CountDownLatch(1));
            Accepted run = start(client, base, "origin-node-tab", "routed editor");
            long cursor;
            try (var owner = Tab.open(origin, client, "writer"); var misplaced = Tab.open(other, client, "writer")) {
                cursor = bindAndRead(run, owner, 0).path("cursor").asLong();
                post(run.execution + "/subscriptions", Map.of("subscription", misplaced.challenge, "editorId", run.editor, "after", cursor), false);
                var wrongRoute = URI.create(run.execution.replace(":" + origin + "/", ":" + other + "/") + "/events?after=0");
                var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(wrongRoute).header("X-DE-Error-Contract", "2")
                        .header("X-Test-Identity", "writer").GET().build(), HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 502 || !response.body().contains("i18n_ai_execution_route_unavailable")
                        || response.body().contains("星河") || misplaced.messages.peek() != null)
                    throw new AssertionError("a different JVM must report a temporary route failure without disclosing execution state");
            }
            var otherSession = URI.create(run.session.replace(":" + origin + "/", ":" + other + "/"));
            new EditorHttp().expectStatus(otherSession.toString(), run.editor, "writer", null, 502);
            var closeOnPeer = HttpClient.newHttpClient().send(HttpRequest.newBuilder(otherSession)
                    .header("X-DE-Error-Contract", "2").header("X-Test-Identity", "writer").DELETE().build(), HttpResponse.BodyHandlers.ofString());
            if (closeOnPeer.statusCode() != 502 || !closeOnPeer.body().contains("i18n_ai_execution_route_unavailable"))
                throw new AssertionError("closing on a peer must report that the origin session is still open");
            release.get().countDown();
            try (var restored = Tab.open(origin, client, "writer")) {
                var page = bindAndRead(run, restored, cursor);
                if (!page.toString().contains("继续") || page.path("events").get(0).path("sequence").asLong() != cursor + 1)
                    throw new AssertionError("restoring the origin route resumes the same cursor");
            }
            close(run); close(run);
            if (modelRequests.size() - before != 1) throw new AssertionError("cross-node repair regenerated an answer");
            String peerBase = base.replace(":" + origin + "/", ":" + other + "/");
            Accepted community = start(client, peerBase, "community-owner", "community scope");
            try (var writer = Tab.open(other, client, "writer")) {
                if (!bindAndRead(community, writer, 0).toString().contains("星河")) throw new AssertionError("community owner reads own answer");
                for (String token : List.of("other", "writer")) {
                    var request = HttpRequest.newBuilder(URI.create(community.execution + "/events?after=0")).header("X-Test-Identity", token);
                    if ("writer".equals(token)) request.header("X-Test-Scope", "proxy");
                    var deny = HttpClient.newHttpClient().send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
                    if (deny.statusCode() != 403 || deny.body().contains("星河")) throw new AssertionError("community ownership/unsupported proxy");
                }
            }
            System.out.println("PASS independent community-mode node, owner delivery, different user and unsupported proxy refused, one accepted model request");
            System.out.println("PASS two independent JVM HTTP/STOMP nodes, origin delivery, wrong route rejected and cursor replay, one accepted model request");
        } finally {
            peer.getOutputStream().close();
            try {
                if (!peer.waitFor(8, TimeUnit.SECONDS)) peer.destroyForcibly().waitFor();
            }
            finally { Files.deleteIfExists(ready); }
        }
        if (peer.exitValue() != 0) throw new AssertionError("independent node failed its model-count check");
    }

    private static void changedScope(String base, int port, WebSocketStompClient client, List<JsonNode> modelRequests,
                                     java.util.concurrent.atomic.AtomicReference<CountDownLatch> release) throws Exception {
        int before = modelRequests.size();
        for (String context : List.of("workspace", "proxy")) {
            release.set(new CountDownLatch(1));
            Accepted run = start(client, base, "changed-" + context, "context switch");
            try (var tab = Tab.open(port, client, "writer")) {
                long cursor = bindAndRead(run, tab, 0).path("cursor").asLong();
                var request = HttpRequest.newBuilder(URI.create(run.execution + "/events?after=" + cursor))
                        .header("X-Test-Identity", "writer").header("X-Test-Scope", context).GET().build();
                var denied = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
                if (denied.statusCode() != 403 || denied.body().contains("星河")) throw new AssertionError("changed " + context + " cannot read original execution");
                release.get().countDown();
                var notice = tab.messages.poll(5, TimeUnit.SECONDS);
                if (notice == null || !notice.path("denied").asBoolean() || notice.has("events"))
                    throw new AssertionError("changed " + context + " retires original socket");
                try (var reconnect = Tab.editor(port, client, "writer")) {
                    var bind = Map.of("subscription", reconnect.challenge, "editorId", run.editor);
                    var retry = new EditorHttp().request("POST", run.session + "/subscriptions", bind, "writer", null);
                    if (retry.statusCode() != 403) throw new AssertionError("revocation must never become a recoverable history notice");
                }
            }
        }
        if (modelRequests.size() - before != 2) throw new AssertionError("workspace/proxy switch caused a new generation");
        System.out.println("PASS actual HTTP/STOMP rejects changed workspace and proxy identities, two questions / two model requests");
    }

    static void browserSuite(int port, String spec) throws Exception {
        var browser = new ProcessBuilder("node", "node_modules/@playwright/test/cli.js", "test", "-c",
                "playwright.dataset-calc-assistant.config.cjs", spec);
        browser.directory(new java.io.File("tests/browser"));
        browser.environment().put("DATASET_ASSISTANT_BACKEND", "http://127.0.0.1:" + port);
        var process = browser.inheritIO().start();
        // The transport suite exercises both drawers serially against a paced model.
        int seconds = spec.equals("dataset-calc-assistant-transport.spec.cjs") ? 360 : 200;
        if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("editor timeout: " + spec);
        }
        if (process.exitValue() != 0) throw new AssertionError("editor browser exited " + process.exitValue() + ": " + spec);
    }

    static org.springframework.boot.web.server.WebServer editorServer(AiConversationManage manage) throws Exception {
        return editorServer(manage, 0);
    }

    private static org.springframework.boot.web.server.WebServer editorServer(AiConversationManage manage, int port) throws Exception {
        var factory = new TomcatServletWebServerFactory(port);
        factory.setAddress(InetAddress.getByName("127.0.0.1"));
        factory.addContextCustomizers(ctx -> ctx.addServletContainerInitializer(new WsSci(), Set.of()));
        return factory.getWebServer(servlet -> {
            var context = new GenericWebApplicationContext(servlet);
            context.getBeanFactory().registerSingleton("conversation", manage);
            context.getBeanFactory().registerSingleton("socketIdentity", (WebSocketAuthService) ConversationSocketRegression::actor);
            new AnnotatedBeanDefinitionReader(context).register(WebConfiguration.class, CorsConfig.class, io.dataease.exception.GlobalExceptionHandler.class, WsConfig.class, AiConversationServer.class, AiSqlGenerateServer.class, io.dataease.ai.server.AiConversationSocket.class);
            var mvc = servlet.addServlet("editor", new DispatcherServlet(context));
            mvc.setAsyncSupported(true);
            mvc.setLoadOnStartup(1); mvc.addMapping("/");
            var filter = servlet.addFilter("owned-identities", (Filter) (req, res, chain) -> {
                String token = ((HttpServletRequest) req).getHeader("X-Test-Identity");
                Long uid = actor(token);
                if (uid == null) { ((HttpServletResponse) res).sendError(401); return; }
                V3UserUtil.setUid(uid);
                String scope = ((HttpServletRequest) req).getHeader("X-Test-Scope");
                if ("proxy".equals(scope)) V3UserUtil.setProxy(9001L);
                if ("workspace".equals(scope)) workspace.set(9002L);
                if (scope != null && scope.startsWith("capacity-")) workspace.set(Long.valueOf(scope.substring(9)));
                try { chain.doFilter(req, res); } finally { V3UserUtil.clear(); workspace.remove(); }
            });
            filter.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST), false, "/de2api/*");
        });
    }

    private static void restart(java.util.function.Supplier<AiConversationManage> create, WebSocketStompClient client) throws Exception {
        var http = new EditorHttp();
        var old = create.get();
        var service = editorServer(old);
        int port;
        String session;
        try {
            service.start();
            port = service.getPort();
            String base = "http://127.0.0.1:" + port + "/de2api/ai/conversations";
            session = base + "/" + http.ok("POST", base, Map.of("scene", "dataset-sql", "editorId", "restart", "resourceId", "11"))
                    .path("sessionId").asText();
            try (var editor = Tab.editor(port, client, "writer")) { editor.bind(session, "restart", true); }
        } finally { service.stop(); service.destroy(); old.destroy(); }
        var fresh = create.get();
        service = editorServer(fresh, port);
        try {
            service.start();
            http.expectStatus(session, "restart", "writer", null, 404);
            http.expectStatus(session, "restart", "writer", "workspace", 403);
            try (var editor = Tab.editor(port, client, "writer")) {
                var bind = Map.of("subscription", editor.challenge, "editorId", "restart");
                var reply = http.request("POST", session + "/subscriptions", bind, "writer", null);
                if (reply.statusCode() != 404 || !reply.body().contains("i18n_ai_editor_ended"))
                    throw new AssertionError("the restarted origin confirms its lost editor: " + reply.body());
                for (String scope : List.of("workspace", "proxy")) {
                    if (http.request("POST", session + "/subscriptions", bind, "writer", scope).statusCode() != 403)
                        throw new AssertionError("restart cannot identify a lost conversation across " + scope);
                }
                editor.bind(session, "different", false);
            }
            System.out.println("PASS same endpoint restart distinguishes a lost editor from a changed identity");
        } finally { service.stop(); service.destroy(); fresh.destroy(); }
    }

    static void run(AiConversationManage manage, java.util.function.Supplier<AiConversationManage> create, AtomicLong editorMillis,
                    AtomicBoolean resourceAllowed, List<JsonNode> modelRequests, java.util.concurrent.atomic.AtomicReference<CountDownLatch> release,
                    java.util.function.Consumer<Boolean> enable, java.util.function.Consumer<String> modelMode, java.util.function.IntConsumer timeout) throws Exception {
        var service = editorServer(manage);
        var client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());
        try {
            service.start();
            if ("1".equals(System.getenv("AI_EDITOR_LANGUAGE_BROWSER"))) {
                browserSuite(service.getPort(), "dataset-calc-assistant-language.spec.cjs");
                if (modelRequests.size() != 20) throw new AssertionError("unexpected language model requests: " + modelRequests.size());
                System.out.println("PASS 6 Chrome editor/locale combinations, 20 actual conversation HTTP/model requests, scoped directives and new-conversation reset");
                return;
            }
            String ready = System.getProperty("ai.test.peerFile");
            if (ready != null) {
                Files.writeString(Path.of(ready), Integer.toString(service.getPort()));
                System.in.read();
                if (modelRequests.size() != 1) throw new AssertionError("peer serves only its own explicit community request");
                return;
            }
            String base = "http://127.0.0.1:" + service.getPort() + "/de2api/ai/conversations";
            var http = new EditorHttp();
            cancelOpening(http, base);
            abandonedOpenings(http, base, service.getPort(), client);
            fullRegistry(http, base, service.getPort(), client);
            int beforeUnbound = modelRequests.size();
            httpFallback(http, service.getPort());
            slowRebind(http, base, service.getPort(), client, editorMillis);
            restart(create, client);
            capacity(http, base, service.getPort(), client, editorMillis);
            for (String scene : List.of("dataset-sql", "dataset-calc-field")) {
                var open = Map.of("scene", scene, "resourceId", "11", "editorId", scene, "openKey", scene);
                var opening = http.ok("POST", base, open);
                String session = base + "/" + opening.path("sessionId").asText();
                http.expectStatus(session, scene, "other", null, 403);
                http.expectStatus(session, "different", "writer", null, 403);
                http.expectStatus(session, scene, "writer", null, 200);
                var question = Map.of("contextVersion", opening.path("contextVersion").asText(), "text", "offline");
                var response = http.request("POST", session + "/executions", question, "writer", null);
                if (response.statusCode() != 409 || !response.body().contains("i18n_ai_editor_disconnected") || modelRequests.size() != beforeUnbound)
                    throw new AssertionError(scene + " must refuse an unbound question before model admission");
                try (var delayed = Tab.editor(service.getPort(), client, "writer");
                     var editor = Tab.editor(service.getPort(), client, "writer");
                     var other = Tab.editor(service.getPort(), client, "other")) {
                    other.bind(session, scene, false);
                    editor.bind(session, "different-editor", false);
                    editor.bind(session, scene, true);
                    editorMillis.addAndGet(TimeUnit.MINUTES.toMillis(31));
                    if (opening.path("expiresAt").asLong(-1) != 0 || !http.ok("POST", base, open).equals(opening))
                        throw new AssertionError("online editor retains its opening beyond 30 minutes without a fixed expiry");
                    delayed.bind(session, scene, false);
                    var heartbeat = editor.messages.poll(6, TimeUnit.SECONDS);
                    if (heartbeat == null || !heartbeat.path("heartbeat").asBoolean())
                        throw new AssertionError("the bound editor stays connected without an active answer");
                }
                resourceAllowed.set(false);
                try { http.expectStatus(session, scene, "writer", null, 403); }
                finally { resourceAllowed.set(true); }
                http.ok("DELETE", session, null);
                lifetime(http, base, service.getPort(), client, editorMillis, scene);
            }
            System.out.println("PASS both editors require an authenticated session binding before admission");
            try (var original = Tab.open(service.getPort(), client, "writer");
                 var sibling = Tab.open(service.getPort(), client, "writer");
                 var other = Tab.open(service.getPort(), client, "other")) {
                var session = post(base, Map.of("scene","visualization-read","resourceId","11","editorId","first-tab"), true);
                String sessionUrl = base + "/" + session.path("sessionId").asText();
                http.expectStatus(sessionUrl, "first-tab", "writer", null, 403);
                var accepted = post(sessionUrl + "/executions", Map.of("contextVersion",session.path("contextVersion").asText(),"text","stream slowly"), true);
                String execution = sessionUrl + "/executions/" + accepted.path("executionId").asText();
                post(execution + "/subscriptions", Map.of("subscription",other.challenge,"editorId","first-tab","after",0), false);
                post(execution + "/subscriptions", Map.of("subscription",sibling.challenge,"editorId","other-tab","after",0), false);
                post(execution + "/subscriptions", Map.of("subscription",original.challenge,"editorId","first-tab","after",0), true);
                CompletableFuture.delayedExecutor(10, TimeUnit.SECONDS).execute(() -> release.get().countDown());
                long sequence = 0; int batches = 0; StringBuilder text = new StringBuilder();
                while (true) {
                    var page = original.messages.poll(6, TimeUnit.SECONDS);
                    if (page == null || !page.path("executionId").equals(accepted.path("executionId")))
                        throw new AssertionError("original tab receives its accepted execution");
                    if (!page.path("events").isEmpty()) batches++;
                    for (var event : page.path("events")) {
                        if (event.path("sequence").asLong() != ++sequence) throw new AssertionError("missing or repeated event");
                        text.append(event.path("text").asText(""));
                    }
                    if (page.path("status").asText().equals("COMPLETED")) break;
                }
                if (batches < 2 || !text.toString().equals("星河继续") || modelRequests.size() != beforeUnbound + 1
                        || sibling.messages.peek() != null || other.messages.peek() != null)
                    throw new AssertionError("one accepted model call incrementally reaches exactly its original tab");
                try (var revoked = Tab.open(service.getPort(), client, "writer")) {
                    release.set(new CountDownLatch(1));
                    var second = post(sessionUrl + "/executions", Map.of("contextVersion",session.path("contextVersion").asText(),"text","revoke"), true);
                    String secondUrl = sessionUrl + "/executions/" + second.path("executionId").asText();
                    post(secondUrl + "/subscriptions", Map.of("subscription",revoked.challenge,"editorId","first-tab","after",0), true);
                    while (true) {
                        var page = revoked.messages.poll(4, TimeUnit.SECONDS);
                        if (page == null) throw new AssertionError("expected first permitted batch");
                        if (!page.path("events").isEmpty()) break;
                    }
                    resourceAllowed.set(false);
                    var denied = revoked.messages.poll(5, TimeUnit.SECONDS);
                    if (denied == null || !denied.path("denied").asBoolean() || denied.has("events"))
                        throw new AssertionError("revocation stops protected content at the next delivery");
                }
            }
            // Reuse the controlled tool protocol and public run lifecycle, including its failure terminal.
            resourceAllowed.set(true);
            release.get().countDown();
            modelMode.accept("unknown-write");
            try (var toolTab = Tab.open(service.getPort(), client, "writer");
                 var editor = Tab.editor(service.getPort(), client, "writer")) {
                var session = post(base, Map.of("scene", "dataset-sql", "resourceId", "11", "editorId", "tool-tab"), true);
                editor.bind(base + "/" + session.path("sessionId").asText(), "tool-tab", true);
                String path = base + "/" + session.path("sessionId").asText() + "/executions";
                var execution = post(path, Map.of("contextVersion", session.path("contextVersion").asText(), "text", "use tool", "subscription", editor.challenge), true);
                post(path + "/" + execution.path("executionId").asText() + "/subscriptions",
                        Map.of("subscription", toolTab.challenge, "editorId", "tool-tab", "after", 0), true);
                var statuses = new ArrayList<String>();
                long sequence = 0;
                while (true) {
                    var page = toolTab.messages.poll(6, TimeUnit.SECONDS);
                    if (page == null) throw new AssertionError("tool batch missing");
                    for (var event : page.path("events")) {
                        if (event.path("sequence").asLong() != ++sequence) throw new AssertionError("noncontiguous tool events");
                        if (event.hasNonNull("tool") && event.at("/tool/stepNumber").asInt() != 1)
                            throw new AssertionError("The same tool must retain step 1 on each delivery");
                        statuses.add(event.hasNonNull("tool") ? event.path("tool").path("status").asText() : event.path("type").asText());
                    }
                    if (!"RUNNING".equals(page.path("status").asText())) break;
                }
                if (!statuses.equals(List.of("STARTED", "RUNNING", "FAILED", "FAILED")))
                    throw new AssertionError("each state of the real tool and the final execution appear once: " + statuses);
                modelMode.accept("step-status");
                String sessionUrl = base + "/" + session.path("sessionId").asText();
                String version = session.path("contextVersion").asText();
                int beforeStatus = modelRequests.size();
                var followup = post(path, Map.of("contextVersion", version, "text", "第 1 步完成了吗", "subscription", editor.challenge), true);
                var current = new Accepted(sessionUrl, path + "/" + followup.path("executionId").asText(), "tool-tab", version);
                for (int i = 0; i < 200 && "RUNNING".equals(read(current, 0).path("status").asText()); i++) Thread.sleep(30);
                var answer = read(current, 0);
                var initial = modelRequests.get(beforeStatus).path("messages");
                var messages = modelRequests.getLast().path("messages");
                var last = messages.get(messages.size() - 1);
                var first = initial.get(initial.size() - 1);
                String firstText = first.path("content").asText();
                if (modelRequests.size() != beforeStatus + 2 || !"user".equals(first.path("role").asText())
                        || firstText.startsWith("{") && json.readTree(firstText).has("historicalStep")
                        || initial.toString().contains("tool_call_id") || !"tool".equals(last.path("role").asText())
                        || !"history-step".equals(last.path("tool_call_id").asText()))
                    throw new AssertionError("The initial request must ask the question and the continuation must carry the lookup result");
                var step = json.readTree(last.path("content").asText());
                if (!answer.toString().contains("步骤状态 FAILED") || !"COMPLETED".equals(answer.path("status").asText())
                        || step.path("stepNumber").asInt() != 1 || !"FAILED".equals(step.path("status").asText()))
                    throw new AssertionError("Public HTTP follow-up must locate the failed step, without replaying its protocol");
                close(current);
                System.out.println("PASS stable numbered tool states over STOMP and a status-only follow-up over HTTP");
            } finally { modelMode.accept("normal"); }
            for (String scene : List.of("dataset-sql", "dataset-calc-field"))
                reconcile(http, base, service.getPort(), client, editorMillis, modelRequests, scene, release, enable);
            grace(base, service.getPort(), client, editorMillis, modelRequests, release);
            changedScope(base, service.getPort(), client, modelRequests, release);
            crossNode(base, service.getPort(), client, modelRequests, release);
            timeout.accept(10);
            release.set(new CountDownLatch(1));
            int beforeTimeout = modelRequests.size();
            Accepted limited = start(client, base, "short-deadline", "hold beyond grace");
            try (var tab = Tab.open(service.getPort(), client, "writer")) { bindAndRead(limited, tab, 0); }
            Thread.sleep(10500);
            var timedOut = read(limited, 0);
            if (!"FAILED".equals(timedOut.path("status").asText()) || !timedOut.toString().contains("timeout")
                    || modelRequests.size() - beforeTimeout != 1) throw new AssertionError("original deadline wins during disconnect");
            close(limited); timeout.accept(60);
            System.out.println("PASS original 10s execution deadline during the 30s grace, one model request");
            if ("1".equals(System.getenv("AI_SOCKET_BROWSER"))) {
                resourceAllowed.set(true);
                release.get().countDown();
                release.set(new CountDownLatch(1));
                int before = modelRequests.size();
                browserSuite(service.getPort(), "dataset-calc-assistant-transport.spec.cjs");
                int calls = modelRequests.size() - before;
                if (calls != 23)
                    throw new AssertionError("expected twenty-two editor starts and one explicit retry; actual: " + calls);
                System.out.println("PASS both real editors, independent notifications, stream delivery, recovery and cancellation; 22 starts + 1 manual retry = 23 model requests");
            }
            System.out.println("PASS authenticated HTTP/STOMP, ten-second controlled generation, private tabs, foreign user and resource revocation");
        } finally { release.get().countDown(); resourceAllowed.set(true); client.stop(); service.stop(); service.destroy(); manage.destroy(); }
    }
}
