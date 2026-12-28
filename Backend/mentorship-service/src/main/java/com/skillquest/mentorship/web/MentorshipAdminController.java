package com.skillquest.mentorship.web;

import java.util.List;
import java.util.UUID;

import com.skillquest.mentorship.config.OpenApiConfig;
import com.skillquest.mentorship.dto.MentorshipDtos.AdminCreateMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.AvailabilitySlotDto;
import com.skillquest.mentorship.dto.MentorshipDtos.CreateSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorProfileDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipAdminOverviewDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipSessionDto;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateSessionRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateSlotRequest;
import com.skillquest.mentorship.service.MentorshipService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API Backoffice Administrateur pour mentorship-service.
 * Réservée au rôle {@code ROLE_ADMIN} (voir {@code SecurityConfig}).
 */
@RestController
@RequestMapping("/api/mentorship/admin")
@Tag(name = "Administration Mentorship", description = "Backoffice CRUD complet (Mentors, Créneaux, Sessions) — ROLE_ADMIN")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expiré"),
        @ApiResponse(responseCode = "403", description = "Rôle ROLE_ADMIN requis")
})
public class MentorshipAdminController {

    private final MentorshipService mentorshipService;

    public MentorshipAdminController(MentorshipService mentorshipService) {
        this.mentorshipService = mentorshipService;
    }

    @GetMapping("/overview")
    @Operation(summary = "Indicateurs KPI du backoffice Mentorship")
    public MentorshipAdminOverviewDto overview() {
        return mentorshipService.getAdminOverview();
    }

    // ---- CRUD Mentors ----

    @GetMapping("/mentors")
    @Operation(summary = "Lister tous les mentors")
    public List<MentorProfileDto> listMentors() {
        return mentorshipService.listMentors(null, null, false);
    }

    @PostMapping("/mentors")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un profil mentor directement depuis le backoffice")
    public MentorProfileDto createMentor(@Valid @RequestBody AdminCreateMentorRequest request) {
        return mentorshipService.adminCreateMentor(request);
    }

    @PutMapping("/mentors/{userId}")
    @Operation(summary = "Modifier un profil mentor")
    public MentorProfileDto updateMentor(@PathVariable String userId, @Valid @RequestBody UpdateMentorRequest request) {
        return mentorshipService.updateMentor(userId, request);
    }

    @PatchMapping("/mentors/{userId}/verify")
    @Operation(summary = "Valider un mentor (publie MentorVerifiedEvent sur RabbitMQ)")
    public MentorProfileDto verifyMentor(@PathVariable String userId) {
        return mentorshipService.verifyMentor(userId);
    }

    @PatchMapping("/mentors/{userId}/suspend")
    @Operation(summary = "Suspendre un mentor")
    public MentorProfileDto suspendMentor(@PathVariable String userId) {
        return mentorshipService.suspendMentor(userId);
    }

    @DeleteMapping("/mentors/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un profil mentor et ses créneaux libres")
    public void deleteMentor(@PathVariable String userId) {
        mentorshipService.deleteMentor(userId);
    }

    // ---- CRUD Créneaux ----

    @GetMapping("/slots")
    @Operation(summary = "Lister tous les créneaux")
    public List<AvailabilitySlotDto> listSlots() {
        return mentorshipService.listSlots(null, false);
    }

    @PostMapping("/mentors/{userId}/slots")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un créneau pour un mentor")
    public AvailabilitySlotDto createSlot(@PathVariable String userId, @Valid @RequestBody CreateSlotRequest request) {
        return mentorshipService.createSlot(userId, request);
    }

    @PutMapping("/slots/{slotId}")
    @Operation(summary = "Modifier un créneau de disponibilité")
    public AvailabilitySlotDto updateSlot(@PathVariable UUID slotId, @Valid @RequestBody UpdateSlotRequest request) {
        return mentorshipService.updateSlot(slotId, request);
    }

    @DeleteMapping("/slots/{slotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un créneau non réservé")
    public void deleteSlot(@PathVariable UUID slotId) {
        mentorshipService.deleteSlot(slotId);
    }

    // ---- CRUD Sessions ----

    @GetMapping("/sessions")
    @Operation(summary = "Lister toutes les sessions de mentorat")
    public List<MentorshipSessionDto> listSessions() {
        return mentorshipService.listSessions(null, null, null);
    }

    @PutMapping("/sessions/{sessionId}")
    @Operation(summary = "Modifier une session de mentorat")
    public MentorshipSessionDto updateSession(
            @PathVariable UUID sessionId,
            @Valid @RequestBody UpdateSessionRequest request) {
        return mentorshipService.updateSession(sessionId, request);
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une session et libérer le créneau associé")
    public void deleteSession(@PathVariable UUID sessionId) {
        mentorshipService.deleteSession(sessionId);
    }
}
