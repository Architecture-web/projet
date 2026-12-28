package com.skillquest.course.dto;

/**
 * Reponse de GET /api/courses/exercises/{exerciseId}.
 * Appelee par le Code Execution Service (REST synchrone) pour savoir
 * si l'exercice existe, a quel cours il appartient, ses points, son nombre de tentatives
 * et si l'utilisateur (JWT) y a acces : inscrit ? lecon deverrouillee ?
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
