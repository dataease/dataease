package io.dataease.websocket.factory;

import io.dataease.websocket.util.WsUtil;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import java.util.Optional;

public class DeWebSocketHandlerDecorator extends WebSocketHandlerDecorator {
    public static final String WEBSOCKET_TRANSPORT = DeWebSocketHandlerDecorator.class.getName() + ".WEBSOCKET_TRANSPORT";

    public DeWebSocketHandlerDecorator(WebSocketHandler delegate) {
        super(delegate);
    }


    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        // Both raw and SockJS WebSocket sessions expose the native transport. HTTP fallbacks do not.
        session.getAttributes().put(WEBSOCKET_TRANSPORT, session instanceof NativeWebSocketSession);
        Optional.ofNullable(session.getPrincipal()).ifPresent(principal -> {
            String name = principal.getName();
            if(name != null){
                Long userId = Long.parseLong(name);
                WsUtil.onLine(userId);
            }
        });
        super.afterConnectionEstablished(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
        Optional.ofNullable(session.getPrincipal()).ifPresent(principal -> {
            String name = principal.getName();
            if(name != null){
                Long userId = Long.parseLong(name);
                WsUtil.offLine(userId);
            }
        });

        super.afterConnectionClosed(session, closeStatus);
    }

}
