package com.skillquest.mentorship.web;

import java.util.List;
import java.util.UUID;

import com.skillquest.mentorship.config.OpenApiConfig;
import com.skillquest.mentorship.domain.SessionStatus;
import com.skillquest.mentorship.dto.MentorshipDtos.BookSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.CompleteSessionRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipSessionDto;
import com.skillquest.mentorship.service.MentorshipService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mentorship")
@Tag(name = "Sessions de Mentorat", description = "Réservation ACID anti-double-booking, clôture notée et partage du résumé via RabbitMQ")
public class SessionController {

    private final MentorshipService mentorshipService;
    private final CurrentUserResolver userResolver;

    public SessionController(MentorshipService mentorshipService, CurrentUserResolver userResolver) {
        this.mentorshipService = mentorshipService;
        this.userResolver = userResolver;
    }

    @PostMapping("/slots/{slotId}/book")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Réserver un créneau (transaction ACID + verrou pessimiste + publie MentorshipSessionBookedEvent)")
    public ResponseEntity<MentorshipSessionDto> bookSlot(
            @PathVariable UUID slotId,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @RequestBody(required = false) BookSlotRequest request) {
        String bodyMentee = request == null ? null : request.menteeUserId();
        String menteeUserId = userResolver.resolveUserId(authentication, gatewayUserId, bodyMentee);
        return ResponseEntity.status(HttpStatus.CREATED).body(mentorshipService.bookSlot(slotId, menteeUserId, request));
    }

    @GetMapping("/sessions")
    @Operation(summary = "Lister les sessions de mentorat")
    public List<MentorshipSessionDto> listSessions(
            @RequestParam(required = false) String mentorUserId,
            @RequestParam(required = false) String menteeUserId,
            @RequestParam(required = false) SessionStatus status) {
        return mentorshipService.listSessions(mentorUserId, menteeUserId, status);
    }

    @PatchMapping("/sessions/{sessionId}/complete")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Clôturer une session avec note et résumé (publie MentorshipSessionCompletedEvent vers community-service)")
    public MentorshipSessionDto completeSession(
            @PathVariable UUID sessionId,
            @Valid @RequestBody CompleteSessionRequest request) {
        return mentorshipService.completeSession(sessionId, request);
    }

    @PatchMapping("/sessions/{sessionId}/cancel")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Annuler une session et libérer le créneau")
    public MentorshipSessionDto cancelSession(@PathVariable UUID sessionId) {
        return mentorshipService.cancelSession(sessionId);
    }
}
