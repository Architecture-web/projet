package com.skillquest.notification.realtime;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Connexion persistante du navigateur : enregistre la session, et la retire à la fermeture. */
@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationWebSocketHandler.class);

    private final SessionRegistry sessions;

    public NotificationWebSocketHandler(SessionRegistry sessions) {
        this.sessions = sessions;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.register(userIdOf(session), session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.unregister(userIdOf(session), session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // le canal est sortant uniquement : les messages du client sont ignorés
    }

    /** Envoie le message à toutes les sessions ouvertes de l'utilisateur ; vrai si au moins une a reçu. */
    public boolean push(String userId, String json) {
        boolean delivered = false;
        for (WebSocketSession session : sessions.sessionsOf(userId)) {
            if (!session.isOpen()) {
                continue;
            }
            try {
                session.sendMessage(new TextMessage(json));
                delivered = true;
            } catch (IOException ex) {
                log.warn("Live notification not sent to {}: {}", userId, ex.getMessage());
            }
        }
        return delivered;
    }

    private static String userIdOf(WebSocketSession session) {
        return String.valueOf(session.getAttributes().get(JwtHandshakeInterceptor.USER_ID_ATTRIBUTE));
    }
}
