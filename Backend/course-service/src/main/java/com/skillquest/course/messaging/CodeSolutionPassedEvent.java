package com.skillquest.course.messaging;

import java.util.UUID;

/** Emis par code-execution-service quand une solution passe tous les tests (les autres champs sont ignores ici). */
public record CodeSolutionPassedEvent(UUID eventId, UUID userId, String exerciseId) {
}
