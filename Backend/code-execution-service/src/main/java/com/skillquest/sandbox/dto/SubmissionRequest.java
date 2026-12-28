package com.skillquest.sandbox.dto;

import com.skillquest.sandbox.domain.ProgrammingLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/submissions/run et /api/submissions/submit. */
public record SubmissionRequest(

        @NotBlank(message = "exerciseId est obligatoire")
        String exerciseId,

        @NotNull(message = "le langage est obligatoire (JAVA, PYTHON, JAVASCRIPT)")
        ProgrammingLanguage language,

        @NotBlank(message = "le code source est obligatoire")
        @Size(max = 50000, message = "le code ne doit pas depasser 50 000 caracteres")
        String sourceCode
) {
}
