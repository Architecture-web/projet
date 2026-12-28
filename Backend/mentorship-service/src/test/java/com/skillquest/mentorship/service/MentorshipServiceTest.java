package com.skillquest.mentorship.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.skillquest.mentorship.client.AuthClient;
import com.skillquest.mentorship.client.AuthClient.AuthUserSummary;
import com.skillquest.mentorship.client.CommunityClient;
import com.skillquest.mentorship.client.CommunityClient.CommunityUserStats;
import com.skillquest.mentorship.domain.MentorStatus;
import com.skillquest.mentorship.domain.SessionStatus;
import com.skillquest.mentorship.domain.SlotStatus;
import com.skillquest.mentorship.dto.MentorshipDtos.ApplyMentorRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.AvailabilitySlotDto;
import com.skillquest.mentorship.dto.MentorshipDtos.BookSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.CompleteSessionRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.CreateSlotRequest;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorProfileDto;
import com.skillquest.mentorship.dto.MentorshipDtos.MentorshipSessionDto;
import com.skillquest.mentorship.exception.ConflictException;
import com.skillquest.mentorship.exception.ForbiddenException;
import com.skillquest.mentorship.messaging.MentorshipEventPublisher;
import com.skillquest.mentorship.repository.AvailabilitySlotRepository;
import com.skillquest.mentorship.repository.MentorProfileRepository;
import com.skillquest.mentorship.repository.MentorshipSessionRepository;
import com.skillquest.mentorship.repository.ProcessedEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class MentorshipServiceTest {

    @Autowired private MentorshipService mentorshipService;
    @Autowired private MentorProfileRepository mentorRepo;
    @Autowired private AvailabilitySlotRepository slotRepo;
    @Autowired private MentorshipSessionRepository sessionRepo;
    @Autowired private ProcessedEventRepository processedEventRepo;

    @MockitoBean private CommunityClient communityClient;
    @MockitoBean private AuthClient authClient;
    @MockitoBean private MentorshipEventPublisher eventPublisher;

    @BeforeEach
    void cleanDb() {
        sessionRepo.deleteAll();
        slotRepo.deleteAll();
        mentorRepo.deleteAll();
        processedEventRepo.deleteAll();
        when(eventPublisher.publishMentorVerified(any())).thenReturn(true);
        when(eventPublisher.publishSessionBooked(any())).thenReturn(true);
        when(eventPublisher.publishSessionCompleted(any())).thenReturn(true);
    }

    @Test
    void applyAsMentor_autoVerifiesWhenCommunityStatsEligible() {
        String userId = "usr-sarah";
        when(communityClient.fetchUserStats(userId)).thenReturn(
                new CommunityUserStats(userId, 2, 5, 2, 18, 1, 0, 55, true, true));
        when(authClient.fetchUserSummary(eq(userId), any())).thenReturn(
                new AuthUserSummary(userId, "Sarah Benali", "https://avatar/sarah", true));

        MentorProfileDto dto = mentorshipService.applyAsMentor(
                userId,
                new ApplyMentorRequest(userId, "Sarah", "Experte Spring & RabbitMQ", List.of("Spring", "RabbitMQ")));

        assertThat(dto.status()).isEqualTo(MentorStatus.VERIFIED);
        assertThat(dto.syncedFromCommunityService()).isTrue();
        assertThat(dto.communityReputationScore()).isEqualTo(55);
        verify(eventPublisher).publishMentorVerified(any());
    }

    @Test
    void applyAsMentor_rejectsWhenUserHasAbuseReportsInCommunity() {
        String userId = "usr-bad";
        when(communityClient.fetchUserStats(userId)).thenReturn(
                new CommunityUserStats(userId, 1, 1, 0, 0, 0, 2, 0, false, true));

        assertThatThrownBy(() -> mentorshipService.applyAsMentor(
                userId,
                new ApplyMentorRequest(userId, "Bad", "Bio", List.of("Java"))))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void bookSlot_preventsDoubleBookingAndCompletesWithRating() {
        String mentorId = "usr-mentor";
        String mentee1 = "usr-mentee-1";
        String mentee2 = "usr-mentee-2";

        when(communityClient.fetchUserStats(mentorId)).thenReturn(
                new CommunityUserStats(mentorId, 1, 3, 1, 10, 1, 0, 35, true, true));
        when(authClient.fetchUserSummary(eq(mentorId), any())).thenReturn(
                new AuthUserSummary(mentorId, "Anas Mentor", null, true));
        when(authClient.fetchUserSummary(eq(mentee1), any())).thenReturn(
                new AuthUserSummary(mentee1, "Etudiant 1", null, true));

        mentorshipService.applyAsMentor(mentorId,
                new ApplyMentorRequest(mentorId, "Anas", "Mentor Spring", List.of("Spring")));

        Instant start = Instant.now().plus(2, ChronoUnit.HOURS);
        AvailabilitySlotDto slot = mentorshipService.createSlot(
                mentorId, new CreateSlotRequest("Debug RabbitMQ", start, start.plus(1, ChronoUnit.HOURS)));

        MentorshipSessionDto session = mentorshipService.bookSlot(
                slot.id(), mentee1, new BookSlotRequest(mentee1, "Etudiant 1", "Aide RabbitMQ", "thr_1", "grp_demo_1"));

        assertThat(session.status()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(slotRepo.findById(slot.id()).orElseThrow().getStatus()).isEqualTo(SlotStatus.BOOKED);

        // Tentative de double réservation -> 409 Conflict
        assertThatThrownBy(() -> mentorshipService.bookSlot(
                slot.id(), mentee2, new BookSlotRequest(mentee2, "Etudiant 2", null, null, null)))
                .isInstanceOf(ConflictException.class);

        // Clôture + note -> met à jour la moyenne et publie MentorshipSessionCompletedEvent
        MentorshipSessionDto completed = mentorshipService.completeSession(
                session.id(),
                new CompleteSessionRequest(5, "Explication très claire", "Résumé: configurer TopicExchange + DLQ"));

        assertThat(completed.status()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(completed.rating()).isEqualTo(5);
        assertThat(mentorshipService.getMentor(mentorId).averageRating()).isEqualTo(5.0);
        assertThat(mentorshipService.getMentor(mentorId).completedSessionsCount()).isEqualTo(1);
        verify(eventPublisher).publishSessionCompleted(any());
    }

    @Test
    void asyncCommunityEvents_areIdempotentAndSuspendAbusiveMentor() {
        String userId = "usr-pending";
        when(communityClient.fetchUserStats(userId)).thenReturn(
                new CommunityUserStats(userId, 0, 1, 0, 2, 0, 0, 5, false, true));
        when(authClient.fetchUserSummary(eq(userId), any())).thenReturn(
                new AuthUserSummary(userId, "Karim", null, true));

        MentorProfileDto pending = mentorshipService.applyAsMentor(
                userId, new ApplyMentorRequest(userId, "Karim", "Développeur Java", List.of("Java")));
        assertThat(pending.status()).isEqualTo(MentorStatus.PENDING);

        // Solution acceptée -> +20 pts (total 25 >= 20) -> auto-vérifié
        assertThat(mentorshipService.onSolutionAccepted("evt-sol-1", userId)).isTrue();
        // Re-livraison du même eventId -> ignorée (idempotence)
        assertThat(mentorshipService.onSolutionAccepted("evt-sol-1", userId)).isFalse();

        MentorProfileDto afterSolution = mentorshipService.getMentor(userId);
        assertThat(afterSolution.status()).isEqualTo(MentorStatus.VERIFIED);
        assertThat(afterSolution.communityReputationScore()).isEqualTo(25);

        // Signalement d'abus -> suspension automatique
        assertThat(mentorshipService.onUserReportedAbuse("evt-abuse-1", userId, "Spam")).isTrue();
        assertThat(mentorshipService.getMentor(userId).status()).isEqualTo(MentorStatus.SUSPENDED);
        assertThat(mentorshipService.getMentor(userId).available()).isFalse();
    }
}
