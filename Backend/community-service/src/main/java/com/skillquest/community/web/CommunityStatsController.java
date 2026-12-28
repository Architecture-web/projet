package com.skillquest.community.web;

import com.skillquest.community.dto.CommunityDtos.UserCommunityStatsDto;
import com.skillquest.community.service.CommunityStatsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/community")
@Tag(name = "Statistiques Communautaires", description = "Contrat REST synchrone exposé pour mentorship-service")
public class CommunityStatsController {

    private final CommunityStatsService statsService;

    public CommunityStatsController(CommunityStatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/users/{userId}/stats")
    @Operation(summary = "Calculer les statistiques et l'éligibilité mentor d'un utilisateur (appelé par mentorship-service)")
    public UserCommunityStatsDto getUserStats(@PathVariable String userId) {
        return statsService.computeUserStats(userId);
    }
}
