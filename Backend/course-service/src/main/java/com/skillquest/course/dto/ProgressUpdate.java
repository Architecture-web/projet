package com.skillquest.course.dto;

import jakarta.validation.constraints.NotBlank;

/** Contrat de {@code PUT /api/courses/{courseId}/progress} (Documentation/API_Contracts.md). */
public final class ProgressUpdate {

    private ProgressUpdate() {
    }

    public record Request(@NotBlank(message = "completedLessonId est obligatoire") String completedLessonId) {
    }

    public record Response(String courseId, int completionPercentage, boolean isCompleted) {

        public static Response from(ProgressResponse p) {
            return new Response(p.courseId(), p.percent(), p.completedAt() != null);
        }
    }
}
