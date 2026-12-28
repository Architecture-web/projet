package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code community.comment.upvoted})
 * lorsqu'une réponse reçoit un vote positif.
 */
public record HelpfulCommentVotedEvent(
        String eventId,
        String eventType,
        String commentId,
        String threadId,
        String authorId,
        String voterId,
        int newScore,
        Instant timestamp) {

    public static HelpfulCommentVotedEvent create(String commentId, String threadId,
                                                  String authorId, String voterId, int newScore) {
        return new HelpfulCommentVotedEvent(
                "evt_vote_" + UUID.randomUUID().toString().substring(0, 8),
                "HELPFUL_COMMENT_VOTED",
                commentId,
                threadId,
                authorId,
                voterId,
                newScore,
                Instant.now());
    }
}
