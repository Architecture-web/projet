package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.ApplyResponse;
import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.EligibilityNotMetException;
import com.skillquest.jobboard.exception.ForbiddenException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.messaging.JobApplicationStatusChangedEvent;
import com.skillquest.jobboard.messaging.JobApplicationSubmittedEvent;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.repository.JobApplicationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock JobService jobService;
    @Mock ProfileService profiles;
    @Mock JobApplicationRepository applications;
    @Mock JobEventPublisher publisher;
    @Mock com.skillquest.jobboard.client.AuthClient auth;
    @InjectMocks ApplicationService service;

    private JobPosting job;

    @BeforeEach
    void setUp() {
        job = new JobPosting("recruiter-1", "TechScale", "Dev Backend", "Description", "Paris",
                ContractType.CDI, List.of("Java", "Spring Boot"), 1500);
        job.setId("job-1");
    }

    private void givenSavedApplicationGetsId() {
        when(applications.save(any(JobApplication.class))).thenAnswer(invocation -> {
            JobApplication a = invocation.getArgument(0);
            a.setId("app-1");
            return a;
        });
    }

    @Test
    void applyStoresApplicationWithMatchingScoreAndPublishesEvent() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "cand-1")).thenReturn(false);
        when(profiles.fetchLive("cand-1")).thenReturn(new CandidateMatchingProfile("cand-1", 2000,
                List.of("Expert Spring Boot"), List.of("Expert Spring Boot", "Java Avancé")));
        givenSavedApplicationGetsId();
        when(auth.getUser("cand-1")).thenReturn(Optional.empty());
        when(auth.getUser("recruiter-1")).thenReturn(Optional.of(new com.skillquest.jobboard.client.AuthClient.UserSummary(
                "recruiter-1", "Rania RH", "rh@techscale.tn", java.util.Set.of("ROLE_RECRUITER"), true)));

        ApplyResponse response = service.apply("job-1", "cand-1");

        assertThat(response.applicationId()).isEqualTo("app-1");
        assertThat(response.jobId()).isEqualTo("job-1");
        assertThat(response.applicantId()).isEqualTo("cand-1");
        assertThat(response.status()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        assertThat(response.matchingScore()).isEqualTo(100);

        ArgumentCaptor<JobApplicationSubmittedEvent> event = ArgumentCaptor.forClass(JobApplicationSubmittedEvent.class);
        verify(publisher).publishApplicationSubmitted(event.capture());
        assertThat(event.getValue().recruiterId()).isEqualTo("recruiter-1");
        assertThat(event.getValue().recruiterEmail()).isEqualTo("rh@techscale.tn");
        // auth-service ne connaît pas le candidat : la candidature passe quand même, sans nom
        assertThat(event.getValue().candidateName()).isNull();
        assertThat(event.getValue().candidateId()).isEqualTo("cand-1");
        assertThat(event.getValue().matchingScore()).isEqualTo(100);
        assertThat(event.getValue().eventType()).isEqualTo("JOB_APPLICATION_SUBMITTED");
    }

    @Test
    void applyToUnknownJobIsNotFound() {
        when(jobService.getEntity("nope")).thenThrow(new ResourceNotFoundException("Offre introuvable : nope"));

        assertThatThrownBy(() -> service.apply("nope", "cand-1")).isInstanceOf(ResourceNotFoundException.class);
        verify(publisher, never()).publishApplicationSubmitted(any());
    }

    @Test
    void applyToClosedJobIsConflict() {
        job.closeJob();
        when(jobService.getEntity("job-1")).thenReturn(job);

        assertThatThrownBy(() -> service.apply("job-1", "cand-1")).isInstanceOf(ConflictException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void applyAfterTheDeadlineIsConflictAndDoesNotCallGamification() {
        job.setApplicationDeadline(java.time.LocalDate.now().minusDays(1));
        when(jobService.getEntity("job-1")).thenReturn(job);

        assertThatThrownBy(() -> service.apply("job-1", "cand-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("date limite");
        verify(profiles, never()).fetchLive(any());
        verify(applications, never()).save(any());
    }

    @Test
    void applyOnTheDeadlineDayIsStillAccepted() {
        job.setApplicationDeadline(java.time.LocalDate.now());
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "cand-1")).thenReturn(false);
        when(profiles.fetchLive("cand-1")).thenReturn(new CandidateMatchingProfile("cand-1", 2000,
                List.of("Expert Spring Boot"), List.of("Expert Spring Boot", "Java Avancé")));
        givenSavedApplicationGetsId();

        assertThat(service.apply("job-1", "cand-1").applicationId()).isEqualTo("app-1");
    }

    @Test
    void applyTwiceIsConflictAndDoesNotCallGamification() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.existsByJobPostingIdAndCandidateId("job-1", "cand-1")).thenReturn(true);

        assertThatThrownBy(() -> service.apply("job-1", "cand-1")).isInstanceOf(ConflictException.class);
        verify(profiles, never()).fetchLive(any());
    }

    @Test
    void concurrentDuplicateIsReportedAsConflict() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(profiles.fetchLive("cand-1")).thenReturn(new CandidateMatchingProfile("cand-1", 2000, List.of(), List.of()));
        when(applications.save(any(JobApplication.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.apply("job-1", "cand-1")).isInstanceOf(ConflictException.class);
        verify(publisher, never()).publishApplicationSubmitted(any());
    }

    @Test
    void insufficientXpIsRejected() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(profiles.fetchLive("cand-1")).thenReturn(new CandidateMatchingProfile("cand-1", 100, List.of(), List.of()));

        assertThatThrownBy(() -> service.apply("job-1", "cand-1")).isInstanceOf(EligibilityNotMetException.class);
        verify(applications, never()).save(any());
        verify(publisher, never()).publishApplicationSubmitted(any());
    }

    @Test
    void applyFailsWhenGamificationIsDown() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(profiles.fetchLive("cand-1")).thenThrow(new GamificationUnavailableException("down", null));

        assertThatThrownBy(() -> service.apply("job-1", "cand-1")).isInstanceOf(GamificationUnavailableException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void recruiterCanChangeStatusOfApplicationOfHisJob() {
        JobApplication application = new JobApplication("job-1", "cand-1", 2000, List.of(), 90);
        application.setId("app-1");
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);

        var response = service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, "recruiter-1", false);

        assertThat(response.status()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    private JobApplication existingApplication(ApplicationStatus status) {
        JobApplication application = new JobApplication("job-1", "cand-1", 2000, List.of(), 90);
        application.setId("app-1");
        if (status != ApplicationStatus.UNDER_REVIEW) {
            application.updateStatus(status);
        }
        return application;
    }

    @Test
    void statusChangePublishesAnEventForTheCandidate() {
        JobApplication application = existingApplication(ApplicationStatus.UNDER_REVIEW);
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);

        service.updateStatus("job-1", "app-1", ApplicationStatus.ACCEPTED, "recruiter-1", false);

        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().candidateId()).isEqualTo("cand-1");
        assertThat(event.getValue().previousStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        assertThat(event.getValue().newStatus()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(event.getValue().eventType()).isEqualTo("JOB_APPLICATION_STATUS_CHANGED");
    }

    @Test
    void settingTheSameStatusPublishesNothing() {
        JobApplication application = existingApplication(ApplicationStatus.INTERVIEW);
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);

        service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, "recruiter-1", false);

        verify(publisher, never()).publishStatusChanged(any());
    }

    @Test
    void recruiterCannotSetWithdrawnNorChangeAWithdrawnApplication() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        assertThatThrownBy(() -> service.updateStatus("job-1", "app-1", ApplicationStatus.WITHDRAWN, "recruiter-1", false))
                .isInstanceOf(BadRequestException.class);

        when(applications.findById("app-1")).thenReturn(Optional.of(existingApplication(ApplicationStatus.WITHDRAWN)));
        assertThatThrownBy(() -> service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, "recruiter-1", false))
                .isInstanceOf(ConflictException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void candidateWithdrawsHisApplicationAndTheRecruiterIsNotified() {
        JobApplication application = existingApplication(ApplicationStatus.INTERVIEW);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.save(application)).thenReturn(application);

        var response = service.withdraw("app-1", "cand-1");

        assertThat(response.status()).isEqualTo(ApplicationStatus.WITHDRAWN);
        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().previousStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(event.getValue().newStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(event.getValue().recruiterId()).isEqualTo("recruiter-1");
    }

    @Test
    void withdrawingTwiceIsHarmless() {
        when(applications.findById("app-1")).thenReturn(Optional.of(existingApplication(ApplicationStatus.WITHDRAWN)));
        when(jobService.getEntity("job-1")).thenReturn(job);

        assertThat(service.withdraw("app-1", "cand-1").status()).isEqualTo(ApplicationStatus.WITHDRAWN);
        verify(applications, never()).save(any());
        verify(publisher, never()).publishStatusChanged(any());
    }

    @Test
    void cannotWithdrawOnceTheDecisionIsTaken() {
        when(applications.findById("app-1")).thenReturn(Optional.of(existingApplication(ApplicationStatus.ACCEPTED)));
        when(jobService.getEntity("job-1")).thenReturn(job);

        assertThatThrownBy(() -> service.withdraw("app-1", "cand-1")).isInstanceOf(ConflictException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void cannotWithdrawSomeoneElsesApplication() {
        when(applications.findById("app-1")).thenReturn(Optional.of(existingApplication(ApplicationStatus.UNDER_REVIEW)));

        assertThatThrownBy(() -> service.withdraw("app-1", "intruder")).isInstanceOf(ResourceNotFoundException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void myApplicationsListsEachWithItsJobSummary() {
        when(applications.findByCandidateIdOrderByAppliedAtDesc("cand-1"))
                .thenReturn(List.of(existingApplication(ApplicationStatus.UNDER_REVIEW)));
        when(jobService.getEntities(any())).thenReturn(java.util.Map.of("job-1", job));

        var list = service.listMine("cand-1");

        assertThat(list).hasSize(1);
        assertThat(list.get(0).jobTitle()).isEqualTo("Dev Backend");
        assertThat(list.get(0).companyName()).isEqualTo("TechScale");
        assertThat(list.get(0).jobOpen()).isTrue();
        assertThat(list.get(0).status()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
    }

    @Test
    void myApplicationsSurvivesAJobThatNoLongerExists() {
        when(applications.findByCandidateIdOrderByAppliedAtDesc("cand-1"))
                .thenReturn(List.of(existingApplication(ApplicationStatus.UNDER_REVIEW)));
        when(jobService.getEntities(any())).thenReturn(java.util.Map.of());

        var list = service.listMine("cand-1");

        assertThat(list).hasSize(1);
        assertThat(list.get(0).jobOpen()).isFalse();
    }

    private static com.skillquest.jobboard.dto.Dtos.JobResponse jobResponse(String id, String title, boolean open, List<String> skills) {
        return new com.skillquest.jobboard.dto.Dtos.JobResponse(id, "recruiter-1", "TechScale", title, "d", "Paris",
                ContractType.CDI, skills, 0, open, java.time.Instant.parse("2026-12-06T10:00:00Z"), com.skillquest.jobboard.domain.ModerationStatus.APPROVED, null);
    }

    private static JobApplication application(String jobId, String candidate, int score, ApplicationStatus status) {
        JobApplication a = new JobApplication(jobId, candidate, 100, List.of(), score);
        a.updateStatus(status);
        return a;
    }

    @Test
    void statsAggregateOffersStatusesScoresAndSkills() {
        when(jobService.listMine("recruiter-1")).thenReturn(List.of(
                jobResponse("job-1", "Backend", true, List.of("Java", "Spring Boot")),
                jobResponse("job-2", "Frontend", false, List.of("react", "JAVA")),
                jobResponse("job-3", "Vide", true, List.of("Go"))));
        when(applications.findByJobPostingIdIn(any())).thenReturn(List.of(
                application("job-1", "c1", 90, ApplicationStatus.INTERVIEW),
                application("job-1", "c2", 60, ApplicationStatus.UNDER_REVIEW),
                application("job-1", "c3", 20, ApplicationStatus.WITHDRAWN),   // exclue des scores
                application("job-2", "c4", 85, ApplicationStatus.ACCEPTED)));

        var stats = service.statsFor("recruiter-1");

        assertThat(stats.openJobs()).isEqualTo(2);
        assertThat(stats.closedJobs()).isEqualTo(1);
        assertThat(stats.totalApplications()).isEqualTo(4);
        assertThat(stats.applicationsByStatus().get(ApplicationStatus.WITHDRAWN)).isEqualTo(1);
        assertThat(stats.applicationsByStatus().get(ApplicationStatus.REJECTED)).isZero();
        assertThat(stats.averageMatchingScore()).isEqualTo(78);   // (90 + 60 + 85) / 3, la candidature retirée ne compte pas
        assertThat(stats.scoreDistribution()).containsEntry("80-100", 2L).containsEntry("50-79", 1L).containsEntry("0-49", 0L);

        assertThat(stats.perJob()).extracting(com.skillquest.jobboard.dto.Dtos.JobStats::jobTitle)
                .containsExactly("Backend", "Frontend", "Vide");           // triées par nombre de candidatures
        var backend = stats.perJob().get(0);
        assertThat(backend.applications()).isEqualTo(3);
        assertThat(backend.shortlisted()).isEqualTo(1);
        assertThat(backend.averageMatchingScore()).isEqualTo(75);
        assertThat(stats.perJob().get(2).averageMatchingScore()).isNull();

        // « Java » est demandée par 2 offres malgré les casses différentes ; premières graphies conservées
        assertThat(stats.topSkills().get(0).skill()).isEqualTo("Java");
        assertThat(stats.topSkills().get(0).jobs()).isEqualTo(2);
        assertThat(stats.topSkills()).hasSize(4);
    }

    @Test
    void statsOfARecruiterWithoutAnyOfferAreEmptyNotAnError() {
        when(jobService.listMine("recruiter-1")).thenReturn(List.of());

        var stats = service.statsFor("recruiter-1");

        assertThat(stats.openJobs()).isZero();
        assertThat(stats.totalApplications()).isZero();
        assertThat(stats.averageMatchingScore()).isNull();
        assertThat(stats.perJob()).isEmpty();
        assertThat(stats.topSkills()).isEmpty();
        assertThat(stats.scoreDistribution().values()).containsOnly(0L);
        verify(applications, never()).findByJobPostingIdIn(any());
    }

    @Test
    void otherRecruiterCannotManageApplications() {
        when(jobService.getEntity("job-1")).thenReturn(job);
        org.mockito.Mockito.doThrow(new ForbiddenException("autre recruteur"))
                .when(jobService).assertCanManage(job, "recruiter-2", false);

        assertThatThrownBy(() -> service.listForJob("job-1", "recruiter-2", false))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void theStatusEventCarriesTheCandidateEmailAndNameSoTheStudentCanBeWarned() {
        JobApplication application = existingApplication(ApplicationStatus.UNDER_REVIEW);
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);
        when(auth.getUser("cand-1")).thenReturn(Optional.of(new com.skillquest.jobboard.client.AuthClient.UserSummary(
                "cand-1", "Sarra Benali", "sarra@example.com", java.util.Set.of("ROLE_STUDENT"), true)));

        service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, "recruiter-1", false);

        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().candidateEmail()).isEqualTo("sarra@example.com");
        assertThat(event.getValue().candidateName()).isEqualTo("Sarra Benali");
    }

    @Test
    void theStatusChangeStillGoesThroughWhenTheCandidateEmailCannotBeRead() {
        JobApplication application = existingApplication(ApplicationStatus.UNDER_REVIEW);
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);
        when(auth.getUser("cand-1")).thenReturn(Optional.empty());

        var response = service.updateStatus("job-1", "app-1", ApplicationStatus.REJECTED, "recruiter-1", false);

        assertThat(response.status()).isEqualTo(ApplicationStatus.REJECTED);
        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().candidateEmail()).isNull();
        assertThat(event.getValue().candidateName()).isNull();
    }

    @Test
    void whenTheCandidateWithdrawsNoEmailIsLookedUp() {
        JobApplication application = existingApplication(ApplicationStatus.INTERVIEW);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.save(application)).thenReturn(application);

        service.withdraw("app-1", "cand-1");

        org.mockito.Mockito.verifyNoInteractions(auth);
    }
}
