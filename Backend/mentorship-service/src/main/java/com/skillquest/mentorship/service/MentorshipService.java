package com.skillquest.mentorship.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.mentorship.client.AuthClient;
import com.skillquest.mentorship.client.AuthClient.AuthUserSummary;
import com.skillquest.mentorship.client.CommunityClient;
import com.skillquest.mentorship.client.CommunityClient.CommunityUserStats;
import com.skillquest.mentorship.domain.AvailabilitySlot;
import com.skillquest.mentorship.domain.MentorProfile;
import com.skillquest.mentorship.domain.MentorStatus;
import com.skillquest.mentorship.domain.MentorshipSession;
import com.skillquest.mentorship.domain.ProcessedEvent;
import com.skillquest.mentorship.domain.SessionStatus;
import com.skillquest.mentorship.domain.SlotStatus;
import com.skillquest.mentorship.dto.MentorshipDtos.AdminCreateMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.ApplyMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.AvailabilitySlotDto;
import com.skillquest.mentorship.dto.MentorshipDtos.BookSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.CompleteSessionRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.CreateSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorProfileDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorStatusDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipAdminOverviewDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipSessionDto;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateSessionRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.UpdateSlotRequest;
import com.skillquest.mentorship.exception.BadRequestException;
import com.skillquest.mentorship.exception.ConflictException;
import com.skillquest.mentorship.exception.ForbiddenException;
import com.skillquest.mentorship.exception.ResourceNotFoundException;
import com.skillquest.mentorship.messaging.MentorVerifiedEvent;
import com.skillquest.mentorship.messaging.MentorshipEventPublisher;
import com.skillquest.mentorship.messaging.MentorshipSessionBookedEvent;
import com.skillquest.mentorship.messaging.MentorshipSessionCompletedEvent;
import com.skillquest.mentorship.repository.AvailabilitySlotRepository;
import com.skillquest.mentorship.repository.MentorProfileRepository;
import com.skillquest.mentorship.repository.MentorshipSessionRepository;
import com.skillquest.mentorship.repository.ProcessedEventRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logique métier du service de mentorat :
 * - Candidature et vérification des mentors (REST synchrone vers community-service &amp; auth-service)
 * - Réservation ACID de créneaux avec verrou pessimiste anti-double-booking
 * - Clôture de session avec notation et publication asynchrone RabbitMQ vers community-service
 * - Consommation idempotente des événements communautaires (votes, solutions acceptées, signalements d'abus)
 */
@Service
public class MentorshipService {

    private final MentorProfileRepository mentorRepo;
    private final AvailabilitySlotRepository slotRepo;
    private final MentorshipSessionRepository sessionRepo;
    private final ProcessedEventRepository processedEventRepo;
    private final CommunityClient communityClient;
    private final AuthClient authClient;
    private final MentorshipEventPublisher eventPublisher;

    public MentorshipService(
            MentorProfileRepository mentorRepo,
            AvailabilitySlotRepository slotRepo,
            MentorshipSessionRepository sessionRepo,
            ProcessedEventRepository processedEventRepo,
            CommunityClient communityClient,
            AuthClient authClient,
            MentorshipEventPublisher eventPublisher) {
        this.mentorRepo = mentorRepo;
        this.slotRepo = slotRepo;
        this.sessionRepo = sessionRepo;
        this.processedEventRepo = processedEventRepo;
        this.communityClient = communityClient;
        this.authClient = authClient;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<MentorProfileDto> listMentors(String specialty, MentorStatus status, boolean availableOnly) {
        List<MentorProfile> mentors = status != null
                ? mentorRepo.findByStatusOrderByAverageRatingDescCompletedSessionsCountDesc(status)
                : mentorRepo.findAllByOrderByAverageRatingDescCommunityReputationScoreDesc();

        return mentors.stream()
                .filter(m -> !availableOnly || (m.isAvailable() && m.getStatus() == MentorStatus.VERIFIED))
                .filter(m -> specialty == null || specialty.isBlank()
                        || m.getSpecialties().stream().anyMatch(s -> s.equalsIgnoreCase(specialty.trim())))
                .map(m -> toMentorDto(m, false, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public MentorProfileDto getMentor(String userId) {
        MentorProfile mentor = mentorRepo.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable pour l'utilisateur : " + userId));
        return toMentorDto(mentor, false, false);
    }

    /**
     * Endpoint synchrone REST appelé par community-service pour afficher le badge Mentor Vérifié.
     */
    @Transactional(readOnly = true)
    public MentorStatusDto getMentorStatus(String userId) {
        return mentorRepo.findByUserId(userId)
                .map(m -> new MentorStatusDto(
                        m.getUserId(),
                        true,
                        m.getStatus() == MentorStatus.VERIFIED,
                        m.getStatus(),
                        m.getAverageRating(),
                        m.getCompletedSessionsCount(),
                        m.isAvailable(),
                        List.copyOf(m.getSpecialties())))
                .orElseGet(() -> new MentorStatusDto(userId, false, false, null, 0.0, 0, false, List.of()));
    }

    /**
     * Candidature d'un apprenant au rôle de mentor :
     * appelle en REST synchrone {@code community-service} (stats &amp; réputation) et {@code auth-service} (identité).
     * Auto-vérifie immédiatement le mentor si son activité communautaire le rend éligible.
     */
    @Transactional
    public MentorProfileDto applyAsMentor(String userId, ApplyMentorRequest request) {
        if (mentorRepo.existsByUserId(userId)) {
            throw new ConflictException("Un profil mentor existe déjà pour l'utilisateur : " + userId);
        }

        CommunityUserStats communityStats = communityClient.fetchUserStats(userId);
        if (communityStats.abuseReportsAgainstCount() > 0) {
            throw new ForbiddenException("Candidature refusée : des signalements d'abus sont enregistrés dans community-service");
        }

        AuthUserSummary authSummary = authClient.fetchUserSummary(userId, request.displayName());
        MentorStatus initialStatus = communityStats.eligibleForMentorship()
                ? MentorStatus.VERIFIED
                : MentorStatus.PENDING;

        List<String> cleanSpecialties = request.specialties().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (cleanSpecialties.isEmpty()) {
            throw new BadRequestException("Veuillez fournir au moins une spécialité valide");
        }

        MentorProfile profile = new MentorProfile(
                userId,
                authSummary.fullName(),
                authSummary.avatarUrl(),
                request.bio().trim(),
                cleanSpecialties,
                initialStatus,
                communityStats.reputationScore(),
                communityStats.acceptedSolutionsCount());

        MentorProfile saved = mentorRepo.save(profile);

        if (saved.getStatus() == MentorStatus.VERIFIED) {
            eventPublisher.publishMentorVerified(MentorVerifiedEvent.create(
                    saved.getUserId(),
                    saved.getDisplayName(),
                    saved.getSpecialties(),
                    saved.getCommunityReputationScore()));
        }

        return toMentorDto(saved, communityStats.syncedFromCommunityService(), authSummary.enrichedFromAuthService());
    }

    @Transactional
    public MentorProfileDto verifyMentor(String userId) {
        MentorProfile mentor = mentorRepo.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable : " + userId));
        mentor.verify();
        MentorProfile saved = mentorRepo.save(mentor);

        eventPublisher.publishMentorVerified(MentorVerifiedEvent.create(
                saved.getUserId(),
                saved.getDisplayName(),
                saved.getSpecialties(),
                saved.getCommunityReputationScore()));

        return toMentorDto(saved, false, false);
    }

    @Transactional
    public AvailabilitySlotDto createSlot(String mentorUserId, CreateSlotRequest request) {
        MentorProfile mentor = mentorRepo.findByUserId(mentorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable : " + mentorUserId));
        if (mentor.getStatus() != MentorStatus.VERIFIED) {
            throw new ForbiddenException("Seul un mentor VERIFIED peut ouvrir des créneaux de coaching");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BadRequestException("La date de fin doit être postérieure à la date de début");
        }
        AvailabilitySlot slot = new AvailabilitySlot(
                mentor.getId(),
                mentor.getUserId(),
                request.topic().trim(),
                request.startTime(),
                request.endTime());
        return toSlotDto(slotRepo.save(slot));
    }

    @Transactional(readOnly = true)
    public List<AvailabilitySlotDto> listSlots(String mentorUserId, boolean openOnly) {
        List<AvailabilitySlot> slots;
        if (mentorUserId != null && !mentorUserId.isBlank()) {
            slots = openOnly
                    ? slotRepo.findByMentorUserIdAndStatusOrderByStartTimeAsc(mentorUserId, SlotStatus.OPEN)
                    : slotRepo.findByMentorUserIdOrderByStartTimeAsc(mentorUserId);
        } else {
            slots = openOnly
                    ? slotRepo.findByStatusOrderByStartTimeAsc(SlotStatus.OPEN)
                    : slotRepo.findAll();
        }
        return slots.stream().map(this::toSlotDto).toList();
    }

    /**
     * Réservation ACID d'un créneau avec verrou pessimiste ({@code SELECT ... FOR UPDATE})
     * garantissant qu'un même créneau ne peut jamais être réservé deux fois en concurrence.
     */
    @Transactional
    public MentorshipSessionDto bookSlot(UUID slotId, String menteeUserId, BookSlotRequest request) {
        AvailabilitySlot slot = slotRepo.findByIdForUpdate(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("Créneau introuvable : " + slotId));
        if (slot.getStatus() != SlotStatus.OPEN) {
            throw new ConflictException("Ce créneau n'est plus disponible (statut : " + slot.getStatus() + ")");
        }
        if (slot.getMentorUserId().equals(menteeUserId)) {
            throw new BadRequestException("Un mentor ne peut pas réserver son propre créneau");
        }

        MentorProfile mentor = mentorRepo.findByUserId(slot.getMentorUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Mentor introuvable : " + slot.getMentorUserId()));
        if (mentor.getStatus() != MentorStatus.VERIFIED) {
            throw new ForbiddenException("Ce mentor est actuellement indisponible ou suspendu");
        }

        AuthUserSummary mentee = authClient.fetchUserSummary(menteeUserId, request == null ? null : request.menteeName());
        String topic = (request != null && request.topic() != null && !request.topic().isBlank())
                ? request.topic().trim()
                : slot.getTopic();

        slot.markBooked();
        slotRepo.save(slot);

        MentorshipSession session = new MentorshipSession(
                slot.getId(),
                mentor.getUserId(),
                mentor.getDisplayName(),
                mentee.id(),
                mentee.fullName(),
                topic,
                request == null ? null : request.communityThreadId(),
                request == null ? null : request.studyGroupId(),
                slot.getStartTime());
        MentorshipSession saved = sessionRepo.save(session);

        boolean published = eventPublisher.publishSessionBooked(MentorshipSessionBookedEvent.create(
                saved.getId(),
                saved.getMentorUserId(),
                saved.getMenteeUserId(),
                saved.getTopic(),
                saved.getStudyGroupId(),
                saved.getMeetingLink(),
                saved.getScheduledAt()));

        return toSessionDto(saved, published);
    }

    @Transactional(readOnly = true)
    public List<MentorshipSessionDto> listSessions(String mentorUserId, String menteeUserId, SessionStatus status) {
        List<MentorshipSession> sessions;
        if (mentorUserId != null && !mentorUserId.isBlank()) {
            sessions = sessionRepo.findByMentorUserIdOrderByScheduledAtDesc(mentorUserId);
        } else if (menteeUserId != null && !menteeUserId.isBlank()) {
            sessions = sessionRepo.findByMenteeUserIdOrderByScheduledAtDesc(menteeUserId);
        } else if (status != null) {
            sessions = sessionRepo.findByStatusOrderByScheduledAtDesc(status);
        } else {
            sessions = sessionRepo.findAllByOrderByScheduledAtDesc();
        }
        return sessions.stream().map(s -> toSessionDto(s, false)).toList();
    }

    /**
     * Clôture d'une session : met à jour la note moyenne du mentor en transaction ACID
     * et publie {@code MentorshipSessionCompletedEvent} sur RabbitMQ (consommé par community-service
     * pour publier automatiquement le compte-rendu en ressource partagée).
     */
    @Transactional
    public MentorshipSessionDto completeSession(UUID sessionId, CompleteSessionRequest request) {
        MentorshipSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable : " + sessionId));
        if (session.getStatus() != SessionStatus.SCHEDULED) {
            throw new ConflictException("La session ne peut pas être clôturée depuis le statut : " + session.getStatus());
        }

        session.complete(request.rating(), request.feedback(), request.summaryMarkdown().trim());
        MentorshipSession saved = sessionRepo.save(session);

        mentorRepo.findByUserIdForUpdate(session.getMentorUserId()).ifPresent(mentor -> {
            mentor.recordCompletedSession(request.rating());
            mentorRepo.save(mentor);
        });

        boolean published = eventPublisher.publishSessionCompleted(MentorshipSessionCompletedEvent.create(
                saved.getId(),
                saved.getMentorUserId(),
                saved.getMentorName(),
                saved.getMenteeUserId(),
                saved.getTopic(),
                saved.getStudyGroupId(),
                saved.getCommunityThreadId(),
                saved.getRating(),
                saved.getSummaryMarkdown()));

        return toSessionDto(saved, published);
    }

    @Transactional
    public MentorshipSessionDto cancelSession(UUID sessionId) {
        MentorshipSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable : " + sessionId));
        if (session.getStatus() != SessionStatus.SCHEDULED) {
            throw new ConflictException("Impossible d'annuler une session au statut : " + session.getStatus());
        }
        session.cancel();
        MentorshipSession saved = sessionRepo.save(session);

        slotRepo.findByIdForUpdate(session.getSlotId()).ifPresent(slot -> {
            if (slot.getStartTime().isAfter(Instant.now())) {
                slot.reopen();
                slotRepo.save(slot);
            }
        });
        return toSessionDto(saved, false);
    }

    /**
     * Traitement idempotent de {@code HelpfulCommentVotedEvent} (+5 pts réputation communautaire).
     */
    @Transactional
    public boolean onHelpfulCommentVoted(String eventId, String authorId) {
        if (processedEventRepo.existsById(eventId)) {
            return false;
        }
        boolean updated = mentorRepo.findByUserIdForUpdate(authorId).map(mentor -> {
            mentor.addCommunityReputation(5, false);
            mentorRepo.save(mentor);
            return true;
        }).orElse(false);
        processedEventRepo.save(new ProcessedEvent(eventId, "HELPFUL_COMMENT_VOTED"));
        return updated;
    }

    /**
     * Traitement idempotent de {@code SolutionAcceptedEvent} (+20 pts &amp; +1 solution acceptée).
     * Promeut automatiquement un profil PENDING en VERIFIED dès que son score atteint 20.
     */
    @Transactional
    public boolean onSolutionAccepted(String eventId, String authorId) {
        if (processedEventRepo.existsById(eventId)) {
            return false;
        }
        boolean updated = mentorRepo.findByUserIdForUpdate(authorId).map(mentor -> {
            mentor.addCommunityReputation(20, true);
            boolean newlyVerified = false;
            if (mentor.getStatus() == MentorStatus.PENDING && mentor.getCommunityReputationScore() >= 20) {
                mentor.verify();
                newlyVerified = true;
            }
            MentorProfile saved = mentorRepo.save(mentor);
            if (newlyVerified) {
                eventPublisher.publishMentorVerified(MentorVerifiedEvent.create(
                        saved.getUserId(),
                        saved.getDisplayName(),
                        saved.getSpecialties(),
                        saved.getCommunityReputationScore()));
            }
            return true;
        }).orElse(false);
        processedEventRepo.save(new ProcessedEvent(eventId, "SOLUTION_ACCEPTED"));
        return updated;
    }

    /**
     * Traitement idempotent de {@code UserReportedAbuseEvent} : suspend immédiatement le mentor signalé.
     */
    @Transactional
    public boolean onUserReportedAbuse(String eventId, String targetUserId, String reason) {
        if (processedEventRepo.existsById(eventId)) {
            return false;
        }
        boolean suspended = mentorRepo.findByUserIdForUpdate(targetUserId).map(mentor -> {
            mentor.suspend();
            mentorRepo.save(mentor);
            return true;
        }).orElse(false);
        processedEventRepo.save(new ProcessedEvent(eventId, "USER_REPORTED_ABUSE:" + reason));
        return suspended;
    }

    // ---- Opérations CRUD & Backoffice Administrateur ----

    @Transactional(readOnly = true)
    public MentorshipAdminOverviewDto getAdminOverview() {
        List<MentorProfile> mentors = mentorRepo.findAll();
        long verified = mentors.stream().filter(m -> m.getStatus() == MentorStatus.VERIFIED).count();
        long pending = mentors.stream().filter(m -> m.getStatus() == MentorStatus.PENDING).count();
        long suspended = mentors.stream().filter(m -> m.getStatus() == MentorStatus.SUSPENDED).count();

        List<AvailabilitySlot> slots = slotRepo.findAll();
        long openSlots = slots.stream().filter(s -> s.getStatus() == SlotStatus.OPEN).count();
        long bookedSlots = slots.stream().filter(s -> s.getStatus() == SlotStatus.BOOKED).count();

        List<MentorshipSession> sessions = sessionRepo.findAll();
        long scheduled = sessions.stream().filter(s -> s.getStatus() == SessionStatus.SCHEDULED).count();
        long completed = sessions.stream().filter(s -> s.getStatus() == SessionStatus.COMPLETED).count();

        double avgRating = mentors.stream()
                .filter(m -> m.getRatingsCount() > 0)
                .mapToDouble(MentorProfile::getAverageRating)
                .average()
                .orElse(0.0);
        avgRating = Math.round(avgRating * 100.0) / 100.0;

        return new MentorshipAdminOverviewDto(
                mentors.size(), verified, pending, suspended,
                openSlots, bookedSlots, scheduled, completed, avgRating);
    }

    @Transactional
    public MentorProfileDto adminCreateMentor(AdminCreateMentorRequest request) {
        if (mentorRepo.existsByUserId(request.userId().trim())) {
            throw new ConflictException("Un profil mentor existe déjà pour : " + request.userId());
        }
        MentorStatus status = request.status() == null ? MentorStatus.VERIFIED : request.status();
        MentorProfile profile = new MentorProfile(
                request.userId().trim(),
                request.displayName().trim(),
                request.avatarUrl(),
                request.bio().trim(),
                request.specialties().stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList(),
                status,
                0,
                0);
        if (request.available() != null) {
            profile.setAvailable(request.available());
        }
        MentorProfile saved = mentorRepo.save(profile);
        if (saved.getStatus() == MentorStatus.VERIFIED) {
            eventPublisher.publishMentorVerified(MentorVerifiedEvent.create(
                    saved.getUserId(), saved.getDisplayName(), saved.getSpecialties(), saved.getCommunityReputationScore()));
        }
        return toMentorDto(saved, false, false);
    }

    @Transactional
    public MentorProfileDto updateMentor(String userId, UpdateMentorRequest request) {
        MentorProfile mentor = mentorRepo.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable : " + userId));
        MentorStatus previousStatus = mentor.getStatus();
        mentor.setDisplayName(request.displayName().trim());
        mentor.setBio(request.bio().trim());
        mentor.setSpecialties(request.specialties().stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList());
        if (request.status() == MentorStatus.VERIFIED) {
            mentor.verify();
        } else if (request.status() == MentorStatus.SUSPENDED) {
            mentor.suspend();
        }
        if (request.available() != null) {
            mentor.setAvailable(request.available());
        }
        MentorProfile saved = mentorRepo.save(mentor);
        if (previousStatus != MentorStatus.VERIFIED && saved.getStatus() == MentorStatus.VERIFIED) {
            eventPublisher.publishMentorVerified(MentorVerifiedEvent.create(
                    saved.getUserId(), saved.getDisplayName(), saved.getSpecialties(), saved.getCommunityReputationScore()));
        }
        return toMentorDto(saved, false, false);
    }

    @Transactional
    public MentorProfileDto suspendMentor(String userId) {
        MentorProfile mentor = mentorRepo.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable : " + userId));
        mentor.suspend();
        return toMentorDto(mentorRepo.save(mentor), false, false);
    }

    @Transactional
    public void deleteMentor(String userId) {
        MentorProfile mentor = mentorRepo.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Profil mentor introuvable : " + userId));
        List<AvailabilitySlot> slots = slotRepo.findByMentorUserIdOrderByStartTimeAsc(userId);
        for (AvailabilitySlot slot : slots) {
            if (slot.getStatus() != SlotStatus.BOOKED) {
                slotRepo.delete(slot);
            }
        }
        mentorRepo.delete(mentor);
    }

    @Transactional
    public AvailabilitySlotDto updateSlot(UUID slotId, UpdateSlotRequest request) {
        AvailabilitySlot slot = slotRepo.findByIdForUpdate(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("Créneau introuvable : " + slotId));
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BadRequestException("La date de fin doit être postérieure à la date de début");
        }
        slot.update(request.topic(), request.startTime(), request.endTime(), request.status());
        return toSlotDto(slotRepo.save(slot));
    }

    @Transactional
    public void deleteSlot(UUID slotId) {
        AvailabilitySlot slot = slotRepo.findByIdForUpdate(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("Créneau introuvable : " + slotId));
        if (slot.getStatus() == SlotStatus.BOOKED) {
            throw new ConflictException("Impossible de supprimer un créneau déjà réservé ; annulez d'abord la session");
        }
        slotRepo.delete(slot);
    }

    @Transactional
    public MentorshipSessionDto updateSession(UUID sessionId, UpdateSessionRequest request) {
        MentorshipSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable : " + sessionId));
        session.updateDetails(
                request.topic(),
                request.meetingLink(),
                request.status(),
                request.rating(),
                request.feedback(),
                request.summaryMarkdown());
        return toSessionDto(sessionRepo.save(session), false);
    }

    @Transactional
    public void deleteSession(UUID sessionId) {
        MentorshipSession session = sessionRepo.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Session introuvable : " + sessionId));
        UUID slotId = session.getSlotId();
        sessionRepo.delete(session);
        slotRepo.findByIdForUpdate(slotId).ifPresent(slot -> {
            if (slot.getStatus() == SlotStatus.BOOKED) {
                slot.reopen();
                slotRepo.save(slot);
            }
        });
    }

    private MentorProfileDto toMentorDto(MentorProfile m, boolean syncedCommunity, boolean enrichedAuth) {
        return new MentorProfileDto(
                m.getId(),
                m.getUserId(),
                m.getDisplayName(),
                m.getAvatarUrl(),
                m.getBio(),
                List.copyOf(m.getSpecialties()),
                m.getStatus(),
                m.getCommunityReputationScore(),
                m.getAcceptedSolutionsCount(),
                m.getAverageRating(),
                m.getRatingsCount(),
                m.getCompletedSessionsCount(),
                m.isAvailable(),
                syncedCommunity,
                enrichedAuth,
                m.getCreatedAt(),
                m.getUpdatedAt());
    }

    private AvailabilitySlotDto toSlotDto(AvailabilitySlot s) {
        return new AvailabilitySlotDto(
                s.getId(),
                s.getMentorProfileId(),
                s.getMentorUserId(),
                s.getTopic(),
                s.getStartTime(),
                s.getEndTime(),
                s.getStatus(),
                s.getCreatedAt());
    }

    private MentorshipSessionDto toSessionDto(MentorshipSession s, boolean eventPublished) {
        return new MentorshipSessionDto(
                s.getId(),
                s.getSlotId(),
                s.getMentorUserId(),
                s.getMentorName(),
                s.getMenteeUserId(),
                s.getMenteeName(),
                s.getTopic(),
                s.getCommunityThreadId(),
                s.getStudyGroupId(),
                s.getMeetingLink(),
                s.getStatus(),
                s.getRating(),
                s.getFeedback(),
                s.getSummaryMarkdown(),
                eventPublished,
                s.getScheduledAt(),
                s.getCompletedAt());
    }
}
