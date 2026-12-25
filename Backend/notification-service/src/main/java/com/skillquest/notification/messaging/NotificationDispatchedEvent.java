package com.skillquest.notification.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Publié sur {@code skillquest.events} (clé {@code notification.alert.dispatched}) à chaque e-mail remis,
 * pour tracer la livraison des alertes.
 */
public record NotificationDispatchedEvent(
        UUID eventId,
        String eventType,
        String channel,
        String recipient,
        String subject,
        Instant timestamp) {

    public static final String TYPE = "NOTIFICATION_DISPATCHED";

    public static NotificationDispatchedEvent email(String recipient, String subject) {
        return new NotificationDispatchedEvent(UUID.randomUUID(), TYPE, "EMAIL", recipient, subject, Instant.now());
    }

    /** Alerte poussée en direct sur le WebSocket de l'utilisateur (recipient = son identifiant). */
    public static NotificationDispatchedEvent websocket(String userId, String title) {
        return new NotificationDispatchedEvent(UUID.randomUUID(), TYPE, "WEBSOCKET", userId, title, Instant.now());
    }
}
