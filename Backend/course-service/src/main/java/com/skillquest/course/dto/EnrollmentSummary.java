package com.skillquest.course.dto;

import com.skillquest.course.domain.DifficultyLevel;

import java.time.Instant;

/** Une ligne de GET /api/courses/enrollments/me : "mes cours". */
public record EnrollmentSummary(
        String courseId,
        String courseTitle,
        DifficultyLevel difficulty,
        int totalLessons,
        int completedLessons,
        int percent,
        String nextLessonTitle,
        Instant enrolledAt,
        Instant completedAt
) {
}
