package com.skillquest.notification.realtime;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

/**
 * Sessions WebSocket ouvertes sur cette instance, par utilisateur.
 * La présence partagée (nombre de sessions par utilisateur) est tenue dans Redis, pour les autres instances.
 */
@Component
public class SessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(SessionRegistry.class);
    private static final String PRESENCE_PREFIX = "notification:presence:";

    private final Map<String, Set<WebSocketSession>> localSessions = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;

    public SessionRegistry(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void register(String userId, WebSocketSession session) {
        localSessions.computeIfAbsent(userId, id -> ConcurrentHashMap.newKeySet()).add(session);
        try {
            redis.opsForValue().increment(PRESENCE_PREFIX + userId);
        } catch (RuntimeException ex) {
            log.warn("Redis presence not updated for {}: {}", userId, ex.getMessage());
        }
    }

    public void unregister(String userId, WebSocketSession session) {
        Set<WebSocketSession> sessions = localSessions.get(userId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                localSessions.remove(userId, sessions);
            }
        }
        try {
            Long remaining = redis.opsForValue().decrement(PRESENCE_PREFIX + userId);
            if (remaining != null && remaining <= 0) {
                redis.delete(PRESENCE_PREFIX + userId);
            }
        } catch (RuntimeException ex) {
            log.warn("Redis presence not updated for {}: {}", userId, ex.getMessage());
        }
    }

    /** Sessions ouvertes ici pour cet utilisateur (vide si l'utilisateur n'est pas connecté sur cette instance). */
    public List<WebSocketSession> sessionsOf(String userId) {
        Set<WebSocketSession> sessions = localSessions.get(userId);
        return sessions == null ? List.of() : List.copyOf(sessions);
    }
}
