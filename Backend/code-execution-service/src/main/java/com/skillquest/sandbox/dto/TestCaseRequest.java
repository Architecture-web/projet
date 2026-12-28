package com.skillquest.sandbox.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Corps de POST / PUT /api/exercises/{exerciseId}/test-cases (Instructeur). */
public record TestCaseRequest(

        // ce qui est envoye sur l'entree standard du programme (peut etre vide)
        String inputData,

        @NotNull(message = "expectedOutput est obligatoire")
        String expectedOutput,

        // false par defaut : test public, visible par l'apprenant
        Boolean isHidden,

        @Min(value = 1, message = "timeoutSeconds doit etre entre 1 et 10")
        @Max(value = 10, message = "timeoutSeconds doit etre entre 1 et 10")
        Integer timeoutSeconds
) {
}
