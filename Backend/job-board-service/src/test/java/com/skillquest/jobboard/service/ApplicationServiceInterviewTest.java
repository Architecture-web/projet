package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.ApplicationResponse;
import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.messaging.JobApplicationStatusChangedEvent;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.repository.JobApplicationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** Date et lieu d'entretien fixés par le recruteur quand il convoque un candidat. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApplicationServiceInterviewTest {

    @Mock JobService jobService;
    @Mock ProfileService profiles;
    @Mock JobApplicationRepository applications;
    @Mock JobEventPublisher publisher;
    @Mock com.skillquest.jobboard.client.AuthClient auth;
    @InjectMocks ApplicationService service;

    JobPosting job;
    JobApplication application;
    final Instant inThreeDays = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);

    @BeforeEach
    void setUp() {
        job = new JobPosting("recruiter-1", "TechScale", "Dev", "d", "Tunis", ContractType.PFE, List.of("Java"), 0);
        job.setId("job-1");
        application = new JobApplication("job-1", "cand-1", 100, List.of(), 80);
        application.setId("app-1");
        when(jobService.getEntity("job-1")).thenReturn(job);
        when(applications.findById("app-1")).thenReturn(Optional.of(application));
        when(applications.save(application)).thenReturn(application);
        when(auth.getUser("cand-1")).thenReturn(Optional.empty());
    }

    @Test
    void convokingACandidateStoresTheDateAndPlaceAndTellsTheCandidate() {
        ApplicationResponse response = service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW,
                inThreeDays, "  https://meet.google.com/abc  ", "recruiter-1", false);

        assertThat(response.interviewAt()).isEqualTo(inThreeDays);
        assertThat(response.interviewLocation()).isEqualTo("https://meet.google.com/abc");
        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().interviewAt()).isEqualTo(inThreeDays);
        assertThat(event.getValue().interviewLocation()).isEqualTo("https://meet.google.com/abc");
    }

    @Test
    void movingTheInterviewNotifiesAgainEvenThoughTheStatusIsTheSame() {
        application.updateStatus(ApplicationStatus.INTERVIEW);
        application.scheduleInterview(inThreeDays, "Salle 4");

        service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, inThreeDays.plus(1, ChronoUnit.DAYS), null,
                "recruiter-1", false);

        ArgumentCaptor<JobApplicationStatusChangedEvent> event = ArgumentCaptor.forClass(JobApplicationStatusChangedEvent.class);
        verify(publisher).publishStatusChanged(event.capture());
        assertThat(event.getValue().interviewAt()).isEqualTo(inThreeDays.plus(1, ChronoUnit.DAYS));
        assertThat(event.getValue().interviewLocation()).isEqualTo("Salle 4"); // le lieu n'a pas été retapé
    }

    @Test
    void resendingTheSameInterviewDoesNotNotifyAgain() {
        application.updateStatus(ApplicationStatus.INTERVIEW);
        application.scheduleInterview(inThreeDays, "Salle 4");

        service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, inThreeDays, "Salle 4", "recruiter-1", false);

        verify(publisher, never()).publishStatusChanged(any());
    }

    @Test
    void theInterviewDateMustBeInTheFuture() {
        assertThatThrownBy(() -> service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW,
                Instant.now().minus(1, ChronoUnit.HOURS), null, "recruiter-1", false))
                .isInstanceOf(BadRequestException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void anInterviewDateOnlyMakesSenseForTheInterviewStatus() {
        assertThatThrownBy(() -> service.updateStatus("job-1", "app-1", ApplicationStatus.ACCEPTED,
                inThreeDays, null, "recruiter-1", false)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.updateStatus("job-1", "app-1", ApplicationStatus.REJECTED,
                null, "Salle 4", "recruiter-1", false)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void convokingWithoutADateStillWorks() {
        ApplicationResponse response = service.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW,
                "recruiter-1", false);

        assertThat(response.status()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(response.interviewAt()).isNull();
        verify(publisher).publishStatusChanged(any());
    }

    @Test
    void backToReviewOrRejectionForgetsTheInterview() {
        application.updateStatus(ApplicationStatus.INTERVIEW);
        application.scheduleInterview(inThreeDays, "Salle 4");

        ApplicationResponse response = service.updateStatus("job-1", "app-1", ApplicationStatus.REJECTED,
                "recruiter-1", false);

        assertThat(response.interviewAt()).isNull();
        assertThat(response.interviewLocation()).isNull();
    }

    @Test
    void acceptedKeepsTheInterviewForReference() {
        application.updateStatus(ApplicationStatus.INTERVIEW);
        application.scheduleInterview(inThreeDays, "Salle 4");

        ApplicationResponse response = service.updateStatus("job-1", "app-1", ApplicationStatus.ACCEPTED,
                "recruiter-1", false);

        assertThat(response.interviewAt()).isEqualTo(inThreeDays);
    }
}
