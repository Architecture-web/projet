package com.skillquest.gamification.dto;

import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.domain.MetierLevel;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contrats JSON des métiers (parcours débutant et avancé). */
public final class MetierDtos {

    private MetierDtos() {
    }

    public record MetierUpsert(@NotBlank @Size(max = 200) String title,
                               @Size(max = 500) String description,
                               @NotNull MetierLevel level,
                               @Min(0) @Max(100000) Integer requiredXP,
                               @Size(max = 50) List<@NotBlank @Size(max = 100) String> courseIds) {
    }

    public record MetierView(UUID id, String title, String description, MetierLevel level, int requiredXP,
                             List<String> courseIds) {
    }
}
