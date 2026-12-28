package com.skillquest.mentorship.messaging;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record HelpfulCommentVotedEvent(
        String eventId,
        String eventType,
        String commentId,
        String threadId,
        String authorId,
        String voterId,
        int newScore,
        Instant timestamp) {
}
