package io.dataease.ai.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiConversationSubscriptionApi;
import io.dataease.websocket.factory.DeWebSocketHandlerDecorator;
import io.dataease.websocket.handler.DeHandshakeInterceptor;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.*;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.socket.messaging.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Session heartbeats and answer delivery have independent subscriptions on the same authenticated socket. */
@RestController
public class AiConversationSocket implements AiConversationSubscriptionApi {
    private static final String DESTINATION = "/app/ai/conversation";
    private static final int MAX_PER_KIND = 256, MAX_PER_USER = 8, MAX_FRAME_BYTES = 6000;
    private static final long HEARTBEAT_MS = 4000, RECEIPT_TIMEOUT_MS = 15000;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final ScheduledThreadPoolExecutor workers = new ScheduledThreadPoolExecutor(4,
            Thread.ofPlatform().daemon().name("de-ai-delivery-", 0).factory());
    private final MessageChannel outbound;
    private final AiConversationManage manage;

    public AiConversationSocket(@Qualifier("clientOutboundChannel") MessageChannel outbound, AiConversationManage manage) {
        this.outbound = outbound;
        this.manage = manage;
        workers.setRemoveOnCancelPolicy(true);
    }

    private static final class Client {
        final String key = UUID.randomUUID().toString();
        final String session, subscription;
        final long actor;
        final boolean editor;
        final BooleanSupplier authenticated;
        volatile long lastReceipt = System.currentTimeMillis();
        AiConversationManage.EditorBinding binding;
        AiConversationManage.Delivery delivery;
        long after, lastDelivery;
        ScheduledFuture<?> timer;
        Client(String session, String subscription, long actor, BooleanSupplier authenticated, boolean editor) {
            this.session = session; this.subscription = subscription;
            this.actor = actor; this.authenticated = authenticated;
            this.editor = editor;
        }
    }

    @SubscribeMapping("/ai/conversation")
    public Map<String, String> subscribe(@Header("simpSessionId") String session,
            @Header("simpSubscriptionId") String subscription, @Header("simpSessionAttributes") Map<String, Object> attributes) {
        return subscribe(session, subscription, attributes, false);
    }

    @SubscribeMapping("/ai/conversation/session")
    public Map<String, ?> subscribeEditor(@Header("simpSessionId") String session,
            @Header("simpSubscriptionId") String subscription, @Header("simpSessionAttributes") Map<String, Object> attributes) {
        if (!Boolean.TRUE.equals(attributes.get(DeWebSocketHandlerDecorator.WEBSOCKET_TRANSPORT)))
            return Map.of("denied", true);
        return subscribe(session, subscription, attributes, true);
    }

    private Map<String, String> subscribe(String session, String subscription, Map<String, Object> attributes, boolean editor) {
        if (!(attributes.get(DeHandshakeInterceptor.AUTH_USER_ID_ATTRIBUTE) instanceof Long actor)
                || !(attributes.get(DeHandshakeInterceptor.AUTHENTICATED_CONNECTION) instanceof BooleanSupplier authenticated)
                || !authenticated.getAsBoolean()) throw AiErrors.error("forbidden");
        synchronized (clients) {
            var sameKind = clients.values().stream().filter(c -> c.editor == editor).toList();
            if (sameKind.size() >= MAX_PER_KIND || sameKind.stream().filter(c -> c.actor == actor).count() >= MAX_PER_USER)
                throw AiErrors.error("concurrency");
            Client client = new Client(session, subscription, actor, authenticated, editor);
            if (editor) client.binding = new AiConversationManage.EditorBinding(client.key,
                    () -> online(client) && client.authenticated.getAsBoolean());
            clients.put(client.key, client);
            client.timer = editor ? workers.scheduleWithFixedDelay(() -> heartbeat(client), HEARTBEAT_MS, HEARTBEAT_MS, TimeUnit.MILLISECONDS)
                    : workers.schedule(() -> {
                synchronized (client) { if (client.delivery == null) remove(client); }
            }, 10, TimeUnit.SECONDS);
            // SubscribeMapping replies directly to this session and subscription, without a broker topic.
            return Map.of("subscription", client.key);
        }
    }

    private boolean online(Client client) {
        return clients.get(client.key) == client && System.currentTimeMillis() - client.lastReceipt < RECEIPT_TIMEOUT_MS;
    }

    @Override public void bindEditor(String id, BindEditor request) {
        Client client = clients.get(request.subscription());
        if (client == null || !client.editor) throw AiErrors.error("editor_disconnected");
        synchronized (client) {
            manage.bindEditor(id, request.editorId(), client.actor, client.binding);
        }
    }

    private void heartbeat(Client client) {
        synchronized (client) {
            if (clients.get(client.key) != client) return;
            try {
                if (!online(client) || !client.binding.current() || !client.authenticated.getAsBoolean()) {
                    send(client, JSON.writeValueAsBytes(Map.of("denied", true)));
                    remove(client);
                } else {
                    send(client, JSON.writeValueAsBytes(Map.of("heartbeat", true)));
                }
            } catch (Exception disconnected) {
                remove(client);
            }
        }
    }

    @Override public void bind(String id, String execution, Bind request) {
        Client client = clients.get(request.subscription());
        if (client == null || client.editor) throw AiErrors.error("scope_changed");
        synchronized (client) {
            if (clients.get(client.key) != client || client.delivery != null || !client.authenticated.getAsBoolean())
                throw AiErrors.error("scope_changed");
            client.delivery = manage.subscribe(id, execution, request.editorId(), client.actor, request.after());
            client.after = request.after();
            client.timer.cancel(false);
            client.timer = workers.scheduleWithFixedDelay(() -> deliver(client), 0, 180, TimeUnit.MILLISECONDS);
        }
    }

    public record Receipt(String subscription) { }

    @MessageMapping("/ai/conversation/received")
    public void received(@Header("simpSessionId") String session, Receipt receipt) {
        if (receipt == null || receipt.subscription() == null) return;
        Client client = clients.get(receipt.subscription());
        if (client == null || !client.session.equals(session)) return;
        synchronized (client) {
            if (client.editor && online(client)) client.lastReceipt = System.currentTimeMillis();
            if (clients.get(client.key) == client && client.delivery != null && client.authenticated.getAsBoolean())
                client.delivery.renewLease();
        }
    }

    private void deliver(Client client) {
        synchronized (client) {
            if (clients.get(client.key) != client) return;
            try {
                long now = System.currentTimeMillis();
                var page = client.delivery.read(client.after, now - client.lastDelivery >= HEARTBEAT_MS, client.authenticated);
                if (page == null) return;
                byte[] body = JSON.writeValueAsBytes(page);
                if (body.length > MAX_FRAME_BYTES) {
                    // The same authenticated cursor endpoint returns the full result outside the socket buffer.
                    body = JSON.writeValueAsBytes(Map.of("read", true, "cursor", page.cursor(), "executionId", page.executionId()));
                }
                send(client, body);
                client.after = page.cursor();
                client.lastDelivery = now;
                if (!"RUNNING".equals(page.status()) && !"QUEUED".equals(page.status())) remove(client);
            } catch (Exception unavailable) {
                // No protected body or diagnostic is sent after authority or the originating route disappears.
                try { send(client, JSON.writeValueAsBytes(Map.of("denied", true))); }
                catch (Exception disconnected) { /* already disconnected */ }
                finally { remove(client); }
            }
        }
    }

    private void send(Client client, byte[] body) {
        var headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId(client.session);
        headers.setSubscriptionId(client.subscription);
        headers.setDestination(client.editor ? DESTINATION + "/session" : DESTINATION);
        headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
        if (!outbound.send(MessageBuilder.createMessage(body, headers.getMessageHeaders()), 1000))
            throw new IllegalStateException("socket unavailable");
    }

    @EventListener public void unsubscribe(SessionUnsubscribeEvent event) {
        var message = event.getMessage().getHeaders();
        disconnect(SimpMessageHeaderAccessor.getSessionId(message), SimpMessageHeaderAccessor.getSubscriptionId(message));
    }
    @EventListener public void disconnect(SessionDisconnectEvent event) {
        disconnect(event.getSessionId(), null);
    }
    private void disconnect(String session, String subscription) {
        clients.values().stream().filter(c -> c.session.equals(session) && (subscription == null || c.subscription.equals(subscription)))
                .forEach(client -> {
                    synchronized (client) {
                        if (client.delivery != null) client.delivery.renewLease();
                        remove(client);
                    }
                });
    }
    private void remove(Client client) {
        synchronized (client) {
            if (!clients.remove(client.key, client)) return;
            if (client.timer != null) client.timer.cancel(false);
            if (client.binding != null) client.binding.close();
        }
    }
    @PreDestroy public void close() { workers.shutdownNow(); clients.values().forEach(this::remove); }
}
