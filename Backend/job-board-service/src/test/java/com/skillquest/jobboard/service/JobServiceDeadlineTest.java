package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.CreateJobRequest;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.MatchedJobResponse;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Date limite de candidature : création, acceptation, réouverture, recommandations et fermeture automatique. */
@ExtendWith(MockitoExtension.class)
class JobServiceDeadlineTest {

    @Mock JobPostingRepository jobs;
    @Mock MongoTemplate mongoTemplate;
    @Mock ProfileService profiles;
    @Mock com.skillquest.jobboard.notification.JobNotificationService notifications;

    JobService service;

    @BeforeEach
    void setUp() {
        JobBoardProperties props = new JobBoardProperties(
                new JobBoardProperties.Gamification("http://localhost:8084", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Security("secret"),
                new JobBoardProperties.Cors(List.of()),
                new JobBoardProperties.Messaging("skillquest.events", "job.application.submitted",
                        "job.application.status_changed", "job.match.found", "queue", "gamification.badge.unlocked"),
                new JobBoardProperties.Search(100, 500),
                new JobBoardProperties.Auth("http://localhost:8081", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Notifications(true, 200, 50));
        service = new JobService(jobs, mongoTemplate, profiles, props, notifications);
    }

    private static JobPosting job(String id, LocalDate deadline) {
        JobPosting job = new JobPosting("rec-1", "TechScale", "Dev " + id, "Description", "Paris",
                ContractType.CDI, List.of("Java"), 0);
        job.setId(id);
        job.setApplicationDeadline(deadline);
        return job;
    }

    private static CreateJobRequest request(LocalDate deadline) {
        return new CreateJobRequest("Dev Backend", "TechScale", "Paris", ContractType.CDI,
                List.of("Java"), 0, "Une description", deadline);
    }

    @Test
    void createStoresTheDeadline() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));
        LocalDate deadline = LocalDate.now().plusDays(10);

        service.create("admin-1", true, request(deadline));

        ArgumentCaptor<JobPosting> saved = ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getApplicationDeadline()).isEqualTo(deadline);
    }

    @Test
    void createWithoutDeadlineKeepsItEmpty() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create("admin-1", true, request(null));

        ArgumentCaptor<JobPosting> saved = ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getApplicationDeadline()).isNull();
    }

    @Test
    void updateReplacesTheDeadline() {
        JobPosting job = job("job-1", LocalDate.now().plusDays(2));
        when(jobs.findById("job-1")).thenReturn(java.util.Optional.of(job));
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));
        LocalDate newDeadline = LocalDate.now().plusDays(40);

        JobResponse response = service.update("job-1", "admin-1", true, request(newDeadline));

        assertThat(response.applicationDeadline()).isEqualTo(newDeadline);
        assertThat(response.daysLeft()).isEqualTo(40);
    }

    @Test
    void responseTellsHowManyDaysAreLeft() {
        assertThat(JobResponse.from(job("a", LocalDate.now())).daysLeft()).isZero();
        assertThat(JobResponse.from(job("b", LocalDate.now().plusDays(7))).daysLeft()).isEqualTo(7);
        assertThat(JobResponse.from(job("c", LocalDate.now().minusDays(2))).daysLeft()).isEqualTo(-2);
        assertThat(JobResponse.from(job("d", null)).daysLeft()).isNull();
    }

    @Test
    void approvingAnOfferWhoseDeadlineHasPassedIsAConflict() {
        JobPosting job = job("job-1", LocalDate.now().minusDays(1));
        job.submitForReview();
        when(jobs.findById("job-1")).thenReturn(java.util.Optional.of(job));

        assertThatThrownBy(() -> service.approve("job-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("date limite");
        verify(jobs, never()).save(any());
        verify(notifications, never()).notifyNewJobAsync(any());
    }

    @Test
    void reopeningAnExpiredOfferIsAConflictUntilTheDateIsChanged() {
        JobPosting job = job("job-1", LocalDate.now().minusDays(1));
        job.closeJob();
        when(jobs.findById("job-1")).thenReturn(java.util.Optional.of(job));

        assertThatThrownBy(() -> service.reopen("job-1", "admin-1", true))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("date limite");
        assertThat(job.isOpen()).isFalse();
    }

    @Test
    void reopeningAnOfferWhoseDeadlineIsToday() {
        JobPosting job = job("job-1", LocalDate.now());
        job.closeJob();
        when(jobs.findById("job-1")).thenReturn(java.util.Optional.of(job));
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.reopen("job-1", "admin-1", true).open()).isTrue();
    }

    @Test
    void recommendationsSkipExpiredOffers() {
        when(profiles.fetchWithFallback("cand-1"))
                .thenReturn(new CandidateMatchingProfile("cand-1", 500, List.of(), List.of("Java")));
        JobPosting live = job("live", LocalDate.now().plusDays(3));
        JobPosting expired = job("expired", LocalDate.now().minusDays(1));
        JobPosting noDeadline = job("none", null);
        when(jobs.findByOpenTrueAndMinimumRequiredXPLessThanEqualOrderByPostedAtDesc(anyInt(), any(Pageable.class)))
                .thenReturn(List.of(live, expired, noDeadline));

        List<MatchedJobResponse> matched = service.matchedFor("cand-1");

        assertThat(matched).extracting(m -> m.job().id()).containsExactlyInAnyOrder("live", "none");
    }

    @Test
    void closeExpiredJobsClosesOnlyWhatTheRepositoryReturnsAndSavesThem() {
        LocalDate today = LocalDate.of(2026, 12, 21);
        JobPosting a = job("a", today.minusDays(1));
        JobPosting b = job("b", today.minusDays(10));
        when(jobs.findByOpenTrueAndApplicationDeadlineBefore(today)).thenReturn(List.of(a, b));

        int closed = service.closeExpiredJobs(today);

        assertThat(closed).isEqualTo(2);
        assertThat(a.isOpen()).isFalse();
        assertThat(b.isOpen()).isFalse();
        verify(jobs).saveAll(anyList());
    }

    @Test
    void closeExpiredJobsDoesNothingWhenNoOfferIsLate() {
        LocalDate today = LocalDate.of(2026, 12, 21);
        when(jobs.findByOpenTrueAndApplicationDeadlineBefore(today)).thenReturn(List.of());

        assertThat(service.closeExpiredJobs(today)).isZero();
        verify(jobs, never()).saveAll(anyList());
    }
}
