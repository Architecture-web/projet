package com.skillquest.sandbox.dto;

/** GET /api/exercises/{exerciseId}/stats : statistiques d'un exercice (auteur du cours ou admin). */
public record ExerciseStats(
        String exerciseId,
        String courseTitle,
        long totalSubmissions,
        long learners,
        long learnersSolved,
        int successRatePercent,
        Double averageScore,
        Integer averageExecutionTimeMs
) {
}
