package com.skillquest.sandbox.messaging;

import java.util.UUID;

/** Emis par course-service quand un enseignant ajoute un exercice a un cours. */
public record ExerciseCreatedEvent(UUID eventId, String courseId, String exerciseId) {
}
