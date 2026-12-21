package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Événement émis par gamification-service (routing key {@code gamification.badge.unlocked})
 * quand un apprenant débloque un badge. Copie locale du contrat : seuls les champs utiles sont lus.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BadgeUnlockedEvent(
        UUID eventId,
        UUID userId,
        Long badgeId,
        String badgeCode,
        String badgeTitle,
        int totalXP,
        Instant unlockedAt) {
}
