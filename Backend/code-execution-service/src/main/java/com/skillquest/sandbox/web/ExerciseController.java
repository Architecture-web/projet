package com.skillquest.sandbox.web;

import com.skillquest.sandbox.config.OpenApiConfig;
import com.skillquest.sandbox.dto.ExerciseStats;
import com.skillquest.sandbox.dto.MyExerciseStats;
import com.skillquest.sandbox.service.ExerciseStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/exercises/{exerciseId}")
@Tag(name = "Exercise stats", description = "Scores, tentatives et statistiques d'un exercice")
public class ExerciseController {

    private final ExerciseStatsService statsService;

    public ExerciseController(ExerciseStatsService statsService) {
        this.statsService = statsService;
    }

    @Operation(summary = "Ma situation : meilleur score, tentatives restantes, delai")
    @GetMapping("/my-stats")
    public MyExerciseStats myStats(
            @PathVariable String exerciseId,
            @AuthenticationPrincipal Jwt jwt) {
        return statsService.myStats(exerciseId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Statistiques de l'exercice (auteur du cours ou admin)")
    @GetMapping("/stats")
    public ExerciseStats stats(
            @PathVariable String exerciseId,
            @AuthenticationPrincipal Jwt jwt) {
        return statsService.stats(exerciseId, UserIds.from(jwt), UserIds.roleOf(jwt));
    }
}
