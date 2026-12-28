package com.skillquest.course.dto;

import com.skillquest.course.domain.Course;
import com.skillquest.course.domain.DifficultyLevel;

import java.time.Instant;

/**
 * Representation allegee d'un cours pour la liste (GET /api/courses) :
 * pas de contenu des lecons, seulement des compteurs.
 */
public record CourseSummary(
        String id,
        String title,
        String slug,
        String description,
        DifficultyLevel difficulty,
        String instructorId,
        Boolean isPublished,
        Instant createdAt,
        int moduleCount,
        int lessonCount
) {
    public static CourseSummary from(Course c) {
        return new CourseSummary(
                c.getId(), c.getTitle(), c.getSlug(), c.getDescription(), c.getDifficulty(),
                c.getInstructorId(), c.getIsPublished(), c.getCreatedAt(),
                c.getModules().size(), c.countLessons());
    }
}
