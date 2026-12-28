package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement consommé depuis {@code skillquest.events} (routing key {@code gamification.badge.unlocked})
 * émis par gamification-service lorsqu'un apprenant débloque un badge.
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
