package com.skillquest.community.web;

import java.util.List;

import com.skillquest.community.config.OpenApiConfig;
import com.skillquest.community.dto.CommunityDtos.AbuseReportResponse;
import com.skillquest.community.dto.CommunityDtos.CreateAbuseReportRequest;
import com.skillquest.community.service.ModerationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/community")
@Tag(name = "Modération", description = "Signalement d'abus et publication vers auth-service via RabbitMQ")
public class ModerationController {

    private final ModerationService moderationService;
    private final CurrentUserResolver userResolver;

    public ModerationController(ModerationService moderationService, CurrentUserResolver userResolver) {
        this.moderationService = moderationService;
        this.userResolver = userResolver;
    }

    @PostMapping("/reports")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Signaler un comportement abusif (publie UserReportedAbuseEvent sur RabbitMQ)")
    public ResponseEntity<AbuseReportResponse> reportAbuse(
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody CreateAbuseReportRequest request) {
        String reporterId = userResolver.resolveUserId(authentication, gatewayUserId, request.reporterId());
        return ResponseEntity.status(HttpStatus.CREATED).body(moderationService.reportAbuse(reporterId, request));
    }

    @GetMapping("/reports")
    @Operation(summary = "Consulter l'historique des signalements")
    public List<AbuseReportResponse> listReports() {
        return moderationService.listReports();
    }
}
