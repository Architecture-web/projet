package com.skillquest.course.dto;

import com.skillquest.course.domain.DifficultyLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Corps de POST /api/courses et PUT /api/courses/{id}.
 * Le client n'envoie ni id, ni instructorId (pris du JWT), ni createdAt.
 */
public record CourseRequest(

        @NotBlank(message = "le titre est obligatoire")
        @Size(max = 150, message = "le titre ne doit pas depasser 150 caracteres")
        String title,

        // facultatif : genere depuis le titre s'il est absent
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
                message = "le slug ne contient que des minuscules, chiffres et tirets (ex : java-pour-debutants)")
        String slug,

        @Size(max = 5000, message = "la description ne doit pas depasser 5000 caracteres")
        String description,

        @NotNull(message = "la difficulte est obligatoire (BEGINNER, INTERMEDIATE, ADVANCED)")
        DifficultyLevel difficulty
) {
}
