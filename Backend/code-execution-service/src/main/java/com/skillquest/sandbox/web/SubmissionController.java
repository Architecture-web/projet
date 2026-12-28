package com.skillquest.sandbox.web;

import com.skillquest.sandbox.config.OpenApiConfig;
import com.skillquest.sandbox.ai.AiHintService;
import com.skillquest.sandbox.dto.HintResponse;
import com.skillquest.sandbox.dto.RunResponse;
import com.skillquest.sandbox.dto.SubmissionRequest;
import com.skillquest.sandbox.dto.SubmissionResponse;
import com.skillquest.sandbox.dto.SubmitAccepted;
import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.service.SubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Les 3 routes du blueprint + l'historique. */
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RequestMapping("/api/submissions")
@Tag(name = "Submissions", description = "Execution et evaluation du code des apprenants")
public class SubmissionController {

    private final SubmissionService submissionService;
    private final AiHintService aiHintService;

    public SubmissionController(SubmissionService submissionService, AiHintService aiHintService) {
        this.submissionService = submissionService;
        this.aiHintService = aiHintService;
    }

    @Operation(summary = "Test rapide contre les assertions publiques (synchrone)")
    @PostMapping("/run")
    public RunResponse run(
            @Valid @RequestBody SubmissionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return submissionService.run(request, UserIds.from(jwt), UserIds.roleOf(jwt));   // 200 OK
    }

    @Operation(summary = "Soumission definitive evaluee en tache de fond (202 Accepted)")
    @PostMapping("/submit")
    public ResponseEntity<SubmitAccepted> submit(
            @Valid @RequestBody SubmissionRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        CodeSubmission s = submissionService.submit(request, UserIds.from(jwt), UserIds.roleOf(jwt));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/submissions/{id}").buildAndExpand(s.getId()).toUri();
        // 202 : "requete acceptee, le traitement continue" ; Location indique ou suivre le statut
        return ResponseEntity.accepted().location(location)
                .body(new SubmitAccepted(s.getId(), s.getStatus(),
                        "Soumission en file d'attente : consultez GET /api/submissions/" + s.getId()));
    }

    @Operation(summary = "Statut de l'evaluation et metriques CPU/RAM")
    @GetMapping("/{id}")
    public SubmissionResponse get(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return submissionService.get(id, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Indice de l'assistant IA (modele local Ollama, ou regles si indisponible)")
    @PostMapping("/{id}/hint")
    public HintResponse hint(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {
        return aiHintService.hint(id, UserIds.from(jwt), UserIds.roleOf(jwt));
    }

    @Operation(summary = "Historique des soumissions de l'utilisateur connecte")
    @GetMapping
    public List<SubmissionResponse> history(
            @RequestParam(required = false) String exerciseId,
            @AuthenticationPrincipal Jwt jwt) {
        return submissionService.history(exerciseId, UserIds.from(jwt));
    }
}
