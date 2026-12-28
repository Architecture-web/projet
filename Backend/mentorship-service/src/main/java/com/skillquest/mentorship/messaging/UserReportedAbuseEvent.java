package com.skillquest.mentorship.messaging;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserReportedAbuseEvent(
        String eventId,
        String eventType,
        String targetUserId,
        String reason,
        String reporterId,
        Instant timestamp) {
}
