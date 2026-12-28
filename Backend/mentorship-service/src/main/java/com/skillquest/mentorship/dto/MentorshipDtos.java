package com.skillquest.mentorship.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.mentorship.domain.MentorStatus;
import com.skillquest.mentorship.domain.SessionStatus;
import com.skillquest.mentorship.domain.SlotStatus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public final class MentorshipDtos {

    private MentorshipDtos() {
    }

    public record ApplyMentorRequest(
            String userId,
            String displayName,
            @NotBlank(message = "La biographie est obligatoire") String bio,
            @NotEmpty(message = "Au moins une spécialité est requise") List<String> specialties) {
    }

    public record MentorProfileDto(
            UUID id,
            String userId,
            String displayName,
            String avatarUrl,
            String bio,
            List<String> specialties,
            MentorStatus status,
            int communityReputationScore,
            int acceptedSolutionsCount,
            double averageRating,
            int ratingsCount,
            int completedSessionsCount,
            boolean available,
            boolean syncedFromCommunityService,
            boolean enrichedFromAuthService,
            Instant createdAt,
            Instant updatedAt) {
    }

    /**
     * Contrat synchrone REST consommé par community-service : GET /api/mentorship/mentors/{userId}/status
     */
    public record MentorStatusDto(
            String userId,
            boolean isMentor,
            boolean verified,
            MentorStatus status,
            double averageRating,
            int completedSessionsCount,
            boolean available,
            List<String> specialties) {
    }

    public record CreateSlotRequest(
            @NotBlank(message = "Le sujet du créneau est obligatoire") String topic,
            @NotNull(message = "La date de début est obligatoire") Instant startTime,
            @NotNull(message = "La date de fin est obligatoire") Instant endTime) {
    }

    public record AvailabilitySlotDto(
            UUID id,
            UUID mentorProfileId,
            String mentorUserId,
            String topic,
            Instant startTime,
            Instant endTime,
            SlotStatus status,
            Instant createdAt) {
    }

    public record BookSlotRequest(
            String menteeUserId,
            String menteeName,
            String topic,
            String communityThreadId,
            String studyGroupId) {
    }

    public record CompleteSessionRequest(
            @Min(value = 1, message = "La note doit être comprise entre 1 et 5")
            @Max(value = 5, message = "La note doit être comprise entre 1 et 5")
            Integer rating,
            String feedback,
            @NotBlank(message = "Le résumé de la session est obligatoire") String summaryMarkdown) {
    }

    public record MentorshipSessionDto(
            UUID id,
            UUID slotId,
            String mentorUserId,
            String mentorName,
            String menteeUserId,
            String menteeName,
            String topic,
            String communityThreadId,
            String studyGroupId,
            String meetingLink,
            SessionStatus status,
            Integer rating,
            String feedback,
            String summaryMarkdown,
            boolean eventPublishedToRabbitMq,
            Instant scheduledAt,
            Instant completedAt) {
    }

    // ---- Contrats CRUD & Backoffice Admin ----

    public record AdminCreateMentorRequest(
            @NotBlank(message = "L'identifiant utilisateur est obligatoire") String userId,
            @NotBlank(message = "Le nom complet est obligatoire") String displayName,
            String avatarUrl,
            @NotBlank(message = "La biographie est obligatoire") String bio,
            @NotEmpty(message = "Au moins une spécialité est requise") List<String> specialties,
            MentorStatus status,
            Boolean available) {
    }

    public record UpdateMentorRequest(
            @NotBlank(message = "Le nom complet est obligatoire") String displayName,
            @NotBlank(message = "La biographie est obligatoire") String bio,
            @NotEmpty(message = "Au moins une spécialité est requise") List<String> specialties,
            MentorStatus status,
            Boolean available) {
    }

    public record UpdateSlotRequest(
            @NotBlank(message = "Le sujet du créneau est obligatoire") String topic,
            @NotNull(message = "La date de début est obligatoire") Instant startTime,
            @NotNull(message = "La date de fin est obligatoire") Instant endTime,
            SlotStatus status) {
    }

    public record UpdateSessionRequest(
            @NotBlank(message = "Le sujet est obligatoire") String topic,
            String meetingLink,
            SessionStatus status,
            @Min(1) @Max(5) Integer rating,
            String feedback,
            String summaryMarkdown) {
    }

    public record MentorshipAdminOverviewDto(
            long totalMentors,
            long verifiedMentors,
            long pendingMentors,
            long suspendedMentors,
            long openSlots,
            long bookedSlots,
            long scheduledSessions,
            long completedSessions,
            double averageGlobalRating) {
    }
}
