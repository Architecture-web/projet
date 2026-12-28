package com.skillquest.mentorship.messaging;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SolutionAcceptedEvent(
        String eventId,
        String eventType,
        String threadId,
        String commentId,
        String authorId,
        String threadTitle,
        Instant timestamp) {
}
