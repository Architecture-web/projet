package com.skillquest.mentorship.web;

import java.util.List;

import com.skillquest.mentorship.config.OpenApiConfig;
import com.skillquest.mentorship.domain.MentorStatus;
import com.skillquest.mentorship.dto.MentorshipDtos.ApplyMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.AvailabilitySlotDto;
import com.skillquest.mentorship.dto.MentorshipDtos.CreateSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorProfileDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorStatusDto;
import com.skillquest.mentorship.messaging.MentorshipEventPublisher;
import com.skillquest.mentorship.messaging.MentorshipEventPublisher.EventLogEntry;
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
@Tag(name = "Mentors & Créneaux", description = "Candidature mentor (vérifiée via community-service REST), validation et créneaux de coaching")
public class MentorController {

    private final MentorshipService mentorshipService;
    private final MentorshipEventPublisher eventPublisher;
    private final CurrentUserResolver userResolver;

    public MentorController(
            MentorshipService mentorshipService,
            MentorshipEventPublisher eventPublisher,
            CurrentUserResolver userResolver) {
        this.mentorshipService = mentorshipService;
        this.eventPublisher = eventPublisher;
        this.userResolver = userResolver;
    }

    @GetMapping("/mentors")
    @Operation(summary = "Lister les mentors", description = "Filtrable par spécialité, statut et disponibilité")
    public List<MentorProfileDto> listMentors(
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) MentorStatus status,
            @RequestParam(defaultValue = "false") boolean availableOnly) {
        return mentorshipService.listMentors(specialty, status, availableOnly);
    }

    @GetMapping("/mentors/{userId}")
    @Operation(summary = "Consulter le profil détaillé d'un mentor")
    public MentorProfileDto getMentor(@PathVariable String userId) {
        return mentorshipService.getMentor(userId);
    }

    @GetMapping("/mentors/{userId}/status")
    @Operation(summary = "Statut rapide d'un mentor (contrat REST synchrone appelé par community-service)")
    public MentorStatusDto getMentorStatus(@PathVariable String userId) {
        return mentorshipService.getMentorStatus(userId);
    }

    @PostMapping("/mentors/apply")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Candidater comme mentor (appelle community-service en REST synchrone pour vérifier la réputation)")
    public ResponseEntity<MentorProfileDto> applyAsMentor(
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String gatewayUserId,
            @Valid @RequestBody ApplyMentorRequest request) {
        String userId = userResolver.resolveUserId(authentication, gatewayUserId, request.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(mentorshipService.applyAsMentor(userId, request));
    }

    @PatchMapping("/mentors/{userId}/verify")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Valider un profil mentor (publie MentorVerifiedEvent sur RabbitMQ vers community-service)")
    public MentorProfileDto verifyMentor(@PathVariable String userId) {
        return mentorshipService.verifyMentor(userId);
    }

    @PostMapping("/mentors/{userId}/slots")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @Operation(summary = "Ouvrir un créneau de disponibilité pour un mentor vérifié")
    public ResponseEntity<AvailabilitySlotDto> createSlot(
            @PathVariable String userId,
            @Valid @RequestBody CreateSlotRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mentorshipService.createSlot(userId, request));
    }

    @GetMapping("/slots")
    @Operation(summary = "Lister les créneaux de coaching (tous ou uniquement OPEN)")
    public List<AvailabilitySlotDto> listSlots(
            @RequestParam(required = false) String mentorUserId,
            @RequestParam(defaultValue = "false") boolean openOnly) {
        return mentorshipService.listSlots(mentorUserId, openOnly);
    }

    @GetMapping("/events")
    @Operation(summary = "Journal des événements RabbitMQ publiés et consommés par mentorship-service")
    public List<EventLogEntry> listEvents() {
        return eventPublisher.getHistory();
    }
}
