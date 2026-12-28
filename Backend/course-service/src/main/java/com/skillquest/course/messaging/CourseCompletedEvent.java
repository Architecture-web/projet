package com.skillquest.course.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Publie quand un apprenant termine toutes les lecons d'un cours ; gamification-service delivre le certificat. */
public record CourseCompletedEvent(
        UUID eventId,
        UUID userId,
        String courseId,
        String courseTitle,
        String studentFullName,
        Instant occurredAt) {

    /** eventId stable par (apprenant, cours) : une seconde publication est reconnue comme un doublon. */
    public static CourseCompletedEvent of(String userId, String courseId, String courseTitle,
                                          String studentFullName, Instant occurredAt) {
        UUID eventId = UUID.nameUUIDFromBytes(("course.completed:" + userId + ":" + courseId)
                .getBytes(StandardCharsets.UTF_8));
        return new CourseCompletedEvent(eventId, UUID.fromString(userId), courseId, courseTitle,
                studentFullName, occurredAt);
    }
}
