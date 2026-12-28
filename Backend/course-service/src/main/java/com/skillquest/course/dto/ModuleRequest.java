package com.skillquest.course.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ModuleRequest(

        @NotBlank(message = "le titre du module est obligatoire")
        @Size(max = 150)
        String title,

        @NotNull(message = "orderIndex est obligatoire")
        @Min(value = 1, message = "orderIndex commence a 1")
        Integer orderIndex
) {
}
