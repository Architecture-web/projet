package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code community.user.reported})
 * et consommé par auth-service pour la modération automatique.
 */
public record UserReportedAbuseEvent(
        String eventId,
        String eventType,
        String targetUserId,
        String reason,
        String reporterId,
        Instant timestamp) {

    public static UserReportedAbuseEvent create(String targetUserId, String reason, String reporterId) {
        return new UserReportedAbuseEvent(
                "evt_abuse_" + UUID.randomUUID().toString().substring(0, 8),
                "USER_REPORTED_ABUSE",
                targetUserId,
                reason,
                reporterId,
                Instant.now());
    }
}
