package com.skillquest.sandbox.dto;

import java.util.UUID;

/** GET /api/exercises/{exerciseId}/my-stats : la situation de l'apprenant connecte sur un exercice. */
public record MyExerciseStats(
        String exerciseId,
        String courseId,
        String courseTitle,
        String lessonTitle,
        int maxScore,
        Integer bestScore,
        UUID bestSubmissionId,
        boolean solved,
        long attemptsUsed,
        Integer maxAttempts,
        Integer attemptsLeft,
        long cooldownRemainingSeconds,
        boolean enrolled,
        boolean locked,
        String previousLessonTitle
) {
}
