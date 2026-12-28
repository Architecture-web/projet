package com.skillquest.course.messaging;

import java.time.Instant;
import java.util.UUID;

/** Publie quand un enseignant ajoute un exercice ; code-execution-service prepare ses images Docker. */
public record ExerciseCreatedEvent(UUID eventId, String courseId, String lessonId, String exerciseId,
                                   String title, Instant occurredAt) {
}
