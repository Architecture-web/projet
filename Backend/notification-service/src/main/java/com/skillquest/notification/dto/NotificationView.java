package com.skillquest.notification.dto;

import java.time.Instant;

import com.skillquest.notification.domain.UserNotification;

/** Alerte telle que renvoyée par l'API et poussée sur le WebSocket. */
public record NotificationView(String id, String type, String title, String message, boolean read, Instant createdAt) {

    public static NotificationView from(UserNotification notification) {
        return new NotificationView(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getMessage(), notification.isRead(), notification.getCreatedAt());
    }
}
