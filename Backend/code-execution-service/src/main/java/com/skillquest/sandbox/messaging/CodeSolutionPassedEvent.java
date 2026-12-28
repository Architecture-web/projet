package com.skillquest.sandbox.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import com.skillquest.sandbox.domain.CodeSubmission;

/**
 * Publie quand une soumission reussit tous ses tests. Consommateurs : gamification-service
 * (eventId, userId, challengeId, occurredAt) et course-service (userId, exerciseId).
 * {@code challengeId} et {@code exerciseId} ont la meme valeur : chaque consommateur lit le nom qu'il connait.
 */
public record CodeSolutionPassedEvent(
        UUID eventId,
        UUID userId,
        String challengeId,
        String exerciseId,
        String courseId,
        UUID submissionId,
        String language,
        Integer executionTimeMs,
        Double memoryUsedMb,
        Integer score,
        Integer maxScore,
        Instant occurredAt) {

    /**
     * eventId stable par (apprenant, exercice) : gamification-service ignore un eventId deja traite,
     * donc re-soumettre un exercice deja reussi ne rapporte pas une seconde fois les 50 XP.
     */
    public static CodeSolutionPassedEvent of(CodeSubmission s) {
        UUID eventId = UUID.nameUUIDFromBytes(("code.solution.passed:" + s.getUserId() + ":" + s.getExerciseId())
                .getBytes(StandardCharsets.UTF_8));
        return new CodeSolutionPassedEvent(eventId, UUID.fromString(s.getUserId()), s.getExerciseId(),
                s.getExerciseId(), s.getCourseId(), s.getId(), s.getLanguage().name(), s.getExecutionTimeMs(),
                s.getMemoryUsedMb(), s.getScore(), s.getMaxScore(), Instant.now());
    }
}
