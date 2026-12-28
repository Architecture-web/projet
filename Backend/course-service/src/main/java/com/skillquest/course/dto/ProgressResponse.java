package com.skillquest.course.dto;

import java.time.Instant;
import java.util.List;

/** Reponse de GET /api/courses/{id}/progress : avancement de l'apprenant connecte. */
public record ProgressResponse(
        String courseId,
        String courseTitle,
        String userId,
        Instant enrolledAt,
        Instant completedAt,
        int totalLessons,
        int completedLessons,
        int percent,
        String nextLessonId,
        List<LessonProgress> lessons
) {
}
