package com.skillquest.sandbox.dto;

/**
 * Reponse de GET /api/courses/exercises/{exerciseId}.
 * Copie locale du format JSON du Course Service (chaque service garde ses classes).
 */
public record ExerciseInfo(
        String exerciseId,
        String courseId,
        String courseTitle,
        boolean coursePublished,
        String instructorId,
        String moduleId,
        String lessonId,
        String lessonTitle,
        int points,
        Integer maxAttempts,
        boolean enrolled,
        boolean locked,
        boolean completed,
        String previousLessonTitle
) {
}
