package com.skillquest.community.messaging;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Événement consommé depuis {@code mentorship-service} ({@code mentorship.session.completed}).
 * Permet à community-service d'archiver automatiquement le résumé d'une session comme fiche partagée.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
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
}
