package com.skillquest.course.dto;

import java.time.Instant;

/** Une ligne de GET /api/courses/{id}/learners : avancement d'un apprenant (vue instructeur). */
public record LearnerProgress(
        String userId,
        int completedLessons,
        int totalLessons,
        int percent,
        Instant enrolledAt,
        Instant lastActivityAt,
        Instant completedAt
) {
}
