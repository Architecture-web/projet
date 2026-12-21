package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.client.GamificationClient;
import com.skillquest.jobboard.client.GamificationClient.LeaderboardEntry;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.TalentInvitation;
import com.skillquest.jobboard.dto.Dtos.InvitationResponse;
import com.skillquest.jobboard.dto.Dtos.TalentPoolResponse;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.ForbiddenException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.messaging.JobTalentInvitedEvent;
import com.skillquest.jobboard.repository.JobApplicationRepository;
import com.skillquest.jobboard.repository.TalentInvitationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
@org.mockito.junit.jupiter.MockitoSettings(strictness = org.mockito.quality.Strictness.LENIENT)
class TalentPoolServiceTest {

    @Mock JobService jobService;
    @Mock GamificationClient gamification;
    @Mock ProfileService profiles;
    @Mock AuthClient auth;
    @Mock JobApplicationRepository applications;
    @Mock TalentInvitationRepository invitations;
    @Mock JobEventPublisher publisher;

    TalentPoolService service;
    JobPosting job;

    @BeforeEach
    void setUp() {
        JobBoardProperties props = new JobBoardProperties(
                new JobBoardProperties.Gamification("http://x", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Security("secret"),
                new JobBoardProperties.Cors(List.of()),
                new JobBoardProperties.Messaging("e", "a", "b", "m", "q", "k"),
                new JobBoardProperties.Search(100, 500),
                new JobBoardProperties.Auth("http://y", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Notifications(true, 200, 50));
        service = new TalentPoolService(jobService, gamification, profiles, auth, applications, invitations,
                publisher, props);
        job = new JobPosting("rec-1", "TechScale", "Dev Java", "d", "Tunis", ContractType.PFE,
                List.of("java", "spring"), 100);
        job.setId("job-1");
        when(jobService.getEntity("job-1")).thenReturn(job);
    }

    private void student(String id, int xp, String... tags) {
        when(profiles.fetchLive(id)).thenReturn(new CandidateMatchingProfile(id, xp, List.of("Badge " + id), List.of(tags)));
        when(auth.getUser(id)).thenReturn(Optional.of(new UserSummary(id, "Nom " + id, id + "@x.tn", Set.of("ROLE_STUDENT"), true)));
    }

    private static LeaderboardEntry entry(String id, int xp) {
        return new LeaderboardEntry(1, id, xp, 3);
    }

    @Test
    void ranksEligibleStudentsByMatchingScoreThenXpAndHidesTheirEmail() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("half", 900), entry("full", 400), entry("full2", 700)));
        student("half", 900, "java");
        student("full", 400, "java", "spring");
        student("full2", 700, "java", "spring");
        when(applications.findByJobPostingIdOrderByMatchingScoreDesc("job-1")).thenReturn(List.of());
        when(invitations.findByJobId("job-1")).thenReturn(List.of());

        TalentPoolResponse pool = service.findTalents("job-1", "rec-1", false);

        assertThat(pool.talents()).extracting("candidateId").containsExactly("full2", "full", "half");
        assertThat(pool.talents().get(0).matchingScore()).isEqualTo(100);
        assertThat(pool.talents().get(2).matchedSkills()).containsExactly("java");
        assertThat(pool.talents().get(2).missingSkills()).containsExactly("spring");
        assertThat(pool.talents().get(0).fullName()).isEqualTo("Nom full2");
        assertThat(pool.talents().get(0).verifiedBadges()).containsExactly("Badge full2");
        assertThat(pool.examined()).isEqualTo(3);
        assertThat(pool.toString()).doesNotContain("@x.tn");
        verify(jobService).assertCanManage(job, "rec-1", false);
    }

    @Test
    void leavesOutStudentsWhoCannotApplyOrAreNotStudents() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(
                entry("ok", 600), entry("low-xp", 50), entry("no-skill", 300), entry("inactive", 300),
                entry("recruiter", 300), entry("unknown", 300), entry("broken", 300)));
        student("ok", 600, "java");
        student("low-xp", 50, "java");
        student("no-skill", 300, "python");
        student("recruiter", 300, "java");
        when(auth.getUser("recruiter")).thenReturn(Optional.of(new UserSummary("recruiter", "R", "r@x.tn", Set.of("ROLE_RECRUITER"), true)));
        student("inactive", 300, "java");
        when(auth.getUser("inactive")).thenReturn(Optional.of(new UserSummary("inactive", "I", "i@x.tn", Set.of("ROLE_STUDENT"), false)));
        when(profiles.fetchLive("unknown")).thenReturn(new CandidateMatchingProfile("unknown", 300, List.of(), List.of("java")));
        when(auth.getUser("unknown")).thenReturn(Optional.empty());
        when(profiles.fetchLive("broken")).thenThrow(new GamificationUnavailableException("panne", null));
        when(applications.findByJobPostingIdOrderByMatchingScoreDesc("job-1")).thenReturn(List.of());
        when(invitations.findByJobId("job-1")).thenReturn(List.of());

        TalentPoolResponse pool = service.findTalents("job-1", "rec-1", false);

        assertThat(pool.talents()).extracting("candidateId").containsExactly("ok");
    }

    @Test
    void marksStudentsAlreadyInvitedOrAlreadyApplied() {
        when(gamification.getLeaderboard(anyInt())).thenReturn(List.of(entry("a", 500), entry("b", 400), entry("c", 300)));
        student("a", 500, "java");
        student("b", 400, "java");
        student("c", 300, "java");
        JobApplication app = new JobApplication("job-1", "b", 400, List.of(), 70);
        when(applications.findByJobPostingIdOrderByMatchingScoreDesc("job-1")).thenReturn(List.of(app));
        when(invitations.findByJobId("job-1")).thenReturn(List.of(new TalentInvitation("job-1", "a", "rec-1")));

        TalentPoolResponse pool = service.findTalents("job-1", "rec-1", false);

        var byId = pool.talents().stream().collect(java.util.stream.Collectors.toMap(t -> t.candidateId(), t -> t));
        assertThat(byId.get("a").invited()).isTrue();
        assertThat(byId.get("a").applicationStatus()).isNull();
        assertThat(byId.get("b").applicationStatus()).isEqualTo("UNDER_REVIEW");
        assertThat(byId.get("c").invited()).isFalse();
    }

    @Test
    void proposesAtMostTwentyStudents() {
        List<LeaderboardEntry> board = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) {
            board.add(entry("s" + i, 500 + i));
            student("s" + i, 500 + i, "java");
        }
        when(gamification.getLeaderboard(anyInt())).thenReturn(board);
        when(applications.findByJobPostingIdOrderByMatchingScoreDesc("job-1")).thenReturn(List.of());
        when(invitations.findByJobId("job-1")).thenReturn(List.of());

        assertThat(service.findTalents("job-1", "rec-1", false).talents()).hasSize(TalentPoolService.MAX_TALENTS);
    }

    @Test
    void anotherRecruitersOfferIsForbidden() {
        doThrow(new ForbiddenException("autre recruteur")).when(jobService).assertCanManage(job, "rec-2", false);

        assertThatThrownBy(() -> service.findTalents("job-1", "rec-2", false)).isInstanceOf(ForbiddenException.class);
        verify(gamification, never()).getLeaderboard(anyInt());
    }

    @Test
    void anOfferNotYetAcceptedHasNoTalentPool() {
        job.submitForReview();

        assertThatThrownBy(() -> service.findTalents("job-1", "rec-1", false)).isInstanceOf(ConflictException.class);
    }

    @Test
    void gamificationBeingDownIsReportedNotHidden() {
        when(gamification.getLeaderboard(anyInt())).thenThrow(new GamificationUnavailableException("panne", null));

        assertThatThrownBy(() -> service.findTalents("job-1", "rec-1", false))
                .isInstanceOf(GamificationUnavailableException.class);
    }

    // ---- Invitation ----

    @Test
    void invitingPublishesTheEventWithTheStudentsAddress() {
        student("stu-1", 500, "java", "spring");
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "stu-1")).thenReturn(false);
        when(invitations.save(any(TalentInvitation.class))).thenAnswer(i -> i.getArgument(0));

        InvitationResponse response = service.invite("job-1", "stu-1", "rec-1", false);

        assertThat(response.candidateName()).isEqualTo("Nom stu-1");
        ArgumentCaptor<JobTalentInvitedEvent> event = ArgumentCaptor.forClass(JobTalentInvitedEvent.class);
        verify(publisher).publishTalentInvited(event.capture());
        assertThat(event.getValue().candidateEmail()).isEqualTo("stu-1@x.tn");
        assertThat(event.getValue().jobTitle()).isEqualTo("Dev Java");
        assertThat(event.getValue().matchingScore()).isEqualTo(100);
        verify(jobService).assertCanManage(job, "rec-1", false);
    }

    @Test
    void aStudentIsInvitedOnlyOncePerOffer() {
        student("stu-1", 500, "java");
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "stu-1")).thenReturn(false);
        when(invitations.save(any(TalentInvitation.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-1", false)).isInstanceOf(ConflictException.class);
        verify(publisher, never()).publishTalentInvited(any());
    }

    @Test
    void cannotInviteAStudentWhoAlreadyApplied() {
        student("stu-1", 500, "java");
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "stu-1")).thenReturn(true);

        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-1", false)).isInstanceOf(ConflictException.class);
        verify(invitations, never()).save(any());
    }

    @Test
    void cannotInviteAStudentWhoLacksTheMinimumXp() {
        student("stu-1", 20, "java");
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "stu-1")).thenReturn(false);

        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-1", false)).isInstanceOf(ConflictException.class);
        verify(invitations, never()).save(any());
    }

    @Test
    void cannotInviteSomeoneWhoIsNotAnActiveStudent() {
        when(auth.getUser("rec-9")).thenReturn(Optional.of(new UserSummary("rec-9", "R", "r@x.tn", Set.of("ROLE_RECRUITER"), true)));
        when(auth.getUser("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.invite("job-1", "rec-9", "rec-1", false)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.invite("job-1", "ghost", "rec-1", false)).isInstanceOf(ResourceNotFoundException.class);
        verify(publisher, never()).publishTalentInvited(any());
    }

    @Test
    void cannotInviteForAClosedOrExpiredOffer() {
        job.closeJob();
        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-1", false)).isInstanceOf(ConflictException.class);

        job.reopen();
        job.setApplicationDeadline(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-1", false)).isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherRecruiterCannotInvite() {
        doThrow(new ForbiddenException("autre recruteur")).when(jobService).assertCanManage(job, "rec-2", false);

        assertThatThrownBy(() -> service.invite("job-1", "stu-1", "rec-2", false)).isInstanceOf(ForbiddenException.class);
        verify(publisher, never()).publishTalentInvited(any());
    }
}
