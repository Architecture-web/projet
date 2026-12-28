package com.skillquest.mentorship.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code mentorship.mentor.verified})
 * et consommé par community-service pour promouvoir le mentor dans ses groupes d'étude.
 */
public record MentorVerifiedEvent(
        String eventId,
        String eventType,
        String userId,
        String displayName,
        List<String> specialties,
        int communityReputationScore,
        Instant timestamp) {

    public static MentorVerifiedEvent create(String userId, String displayName, List<String> specialties, int score) {
        return new MentorVerifiedEvent(
                "evt_mentor_" + UUID.randomUUID().toString().substring(0, 8),
                "MENTOR_VERIFIED",
                userId,
                displayName,
                specialties == null ? List.of() : List.copyOf(specialties),
                score,
                Instant.now());
    }
}
