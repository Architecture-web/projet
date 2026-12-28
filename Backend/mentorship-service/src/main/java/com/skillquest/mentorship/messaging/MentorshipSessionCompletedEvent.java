package com.skillquest.mentorship.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code mentorship.session.completed})
 * et consommé par community-service pour archiver le résumé comme ressource partagée du groupe d'étude.
 */
public record MentorshipSessionCompletedEvent(
        String eventId,
        String eventType,
        String sessionId,
        String mentorUserId,
        String mentorName,
        String menteeUserId,
        String topic,
        String studyGroupId,
        String communityThreadId,
        Integer rating,
        String summaryMarkdown,
        Instant completedAt) {

    public static MentorshipSessionCompletedEvent create(
            UUID sessionId,
            String mentorUserId,
            String mentorName,
            String menteeUserId,
            String topic,
            String studyGroupId,
            String communityThreadId,
            Integer rating,
            String summaryMarkdown) {
        return new MentorshipSessionCompletedEvent(
                "evt_sess_" + UUID.randomUUID().toString().substring(0, 8),
                "MENTORSHIP_SESSION_COMPLETED",
                sessionId.toString(),
                mentorUserId,
                mentorName,
                menteeUserId,
                topic,
                studyGroupId,
                communityThreadId,
                rating,
                summaryMarkdown,
                Instant.now());
    }
}
