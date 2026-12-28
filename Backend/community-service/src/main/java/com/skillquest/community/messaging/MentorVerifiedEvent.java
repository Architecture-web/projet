package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Événement consommé depuis {@code mentorship-service} ({@code mentorship.mentor.verified}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MentorVerifiedEvent(
        String eventId,
        String eventType,
        String userId,
        String displayName,
        List<String> specialties,
        int communityReputationScore,
        Instant timestamp) {
}
