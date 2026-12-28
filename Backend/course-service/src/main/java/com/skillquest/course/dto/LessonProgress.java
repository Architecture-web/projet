package com.skillquest.course.dto;

import com.skillquest.course.domain.LessonType;

/** Etat d'une lecon pour un apprenant : terminee ? verrouillee (prerequis) ? */
public record LessonProgress(
        String lessonId,
        String moduleId,
        String title,
        LessonType type,
        boolean completed,
        boolean locked
) {
}
