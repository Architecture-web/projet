package com.skillquest.course.dto;

import com.skillquest.course.domain.LessonType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Regles verifiees dans le service selon le type :
 *  TEXT -> contentMarkdown obligatoire
 *  VIDEO -> videoUrl obligatoire
 *  EXERCISE -> exerciseRefId obligatoire (unique dans tout le catalogue),
 *              points (100 par defaut) et maxAttempts (null = illimite) facultatifs
 */
public record LessonRequest(

        @NotBlank(message = "le titre de la lecon est obligatoire")
        @Size(max = 150)
        String title,

        @NotNull(message = "le type est obligatoire (TEXT, VIDEO, EXERCISE)")
        LessonType type,

        String contentMarkdown,

        String videoUrl,

        @Min(value = 0, message = "la duree ne peut pas etre negative")
        Integer durationMinutes,

        String exerciseRefId,

        @Min(value = 1, message = "points doit etre entre 1 et 1000")
        @Max(value = 1000, message = "points doit etre entre 1 et 1000")
        Integer points,

        @Min(value = 1, message = "maxAttempts doit etre entre 1 et 100")
        @Max(value = 100, message = "maxAttempts doit etre entre 1 et 100")
        Integer maxAttempts
) {
}
