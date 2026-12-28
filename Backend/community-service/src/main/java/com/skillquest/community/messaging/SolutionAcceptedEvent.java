package com.skillquest.community.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code community.solution.accepted})
 * lorsqu'une réponse est validée comme meilleure solution d'un fil Q&amp;A.
 * Consommé par {@code mentorship-service} pour augmenter la réputation communautaire du contributeur.
 */
public record SolutionAcceptedEvent(
        String eventId,
        String eventType,
        String threadId,
        String commentId,
        String authorId,
        String threadTitle,
        Instant timestamp) {

    public static SolutionAcceptedEvent create(String threadId, String commentId, String authorId, String threadTitle) {
        return new SolutionAcceptedEvent(
                "evt_sol_" + UUID.randomUUID().toString().substring(0, 8),
                "SOLUTION_ACCEPTED",
                threadId,
                commentId,
                authorId,
                threadTitle,
                Instant.now());
    }
}
