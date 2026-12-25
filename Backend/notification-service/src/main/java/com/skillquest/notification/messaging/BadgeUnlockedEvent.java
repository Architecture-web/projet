package com.skillquest.notification.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Copie du format publié par gamification-service (routing key {@code gamification.badge.unlocked}).
 * Le format réel fait foi : il diffère du contrat initial (badgeName / xpAwarded).
 */
public record BadgeUnlockedEvent(
        UUID eventId,
        UUID userId,
        Long badgeId,
        String badgeCode,
        String badgeTitle,
        int totalXP,
        Instant unlockedAt) {
}
