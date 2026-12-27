package com.skillquest.jobboard.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobNotificationRecord;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.messaging.JobMatchFoundEvent;
import com.skillquest.jobboard.repository.JobNotificationRecordRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
class JobNotificationServiceTest {

    @Mock EligibleStudentFinder finder;
    @Mock JobNotificationRecordRepository records;
    @Mock JobEventPublisher publisher;
    @Mock AuthClient auth;

    JobPosting job;

    @BeforeEach
    void setUp() {
        job = new JobPosting("rec-1", "TechScale", "Développeur Backend", "d", "Paris", ContractType.INTERNSHIP,
                List.of("Java", "RabbitMQ"), 100);
        job.setId("job-1");
    }

    private JobNotificationService service(boolean enabled) {
        JobBoardProperties props = new JobBoardProperties(
                new JobBoardProperties.Gamification("http://x", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Security("secret"),
                new JobBoardProperties.Cors(List.of()),
                new JobBoardProperties.Messaging("e", "a", "b", "m", "q", "k"),
                new JobBoardProperties.Search(100, 500),
                new JobBoardProperties.Auth("http://y", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Notifications(enabled, 200, 50));
        return new JobNotificationService(finder, records, publisher, props, auth);
    }

    @Test
    void theRecruiterLearnsWhyTheOfferWasRejected() {
        job.submitForReview();
        job.reject("Trop vague");
        when(auth.getUser("rec-1")).thenReturn(java.util.Optional.of(
                new AuthClient.UserSummary("rec-1", " ", "rh@techscale.tn", java.util.Set.of("ROLE_RECRUITER"), true)));

        service(true).notifyOfferReviewedAsync(job);

        var event = org.mockito.ArgumentCaptor.forClass(com.skillquest.jobboard.messaging.JobOfferReviewedEvent.class);
        verify(publisher).publishOfferReviewed(event.capture());
        assertThat(event.getValue().decision()).isEqualTo(com.skillquest.jobboard.domain.ModerationStatus.REJECTED);
        assertThat(event.getValue().reason()).isEqualTo("Trop vague");
        assertThat(event.getValue().recruiterEmail()).isEqualTo("rh@techscale.tn");
        assertThat(event.getValue().recruiterName()).isEqualTo("rh@techscale.tn");
    }

    private static EligibleStudent student(String id, int score) {
        return new EligibleStudent(id, id + "@example.com", "Étudiant " + id, score, 1);
    }

    @Test
    void oneEventIsPublishedForEachEligibleStudent() {
        when(finder.findFor(job)).thenReturn(List.of(student("s1", 90), student("s2", 65)));

        int notified = service(true).notifyEligibleStudents(job);

        assertThat(notified).isEqualTo(2);
        ArgumentCaptor<JobMatchFoundEvent> event = ArgumentCaptor.forClass(JobMatchFoundEvent.class);
        verify(publisher, times(2)).publishJobMatchFound(event.capture());
        JobMatchFoundEvent first = event.getAllValues().get(0);
        assertThat(first.eventType()).isEqualTo("JOB_MATCH_FOUND");
        assertThat(first.jobId()).isEqualTo("job-1");
        assertThat(first.jobTitle()).isEqualTo("Développeur Backend");
        assertThat(first.companyName()).isEqualTo("TechScale");
        assertThat(first.location()).isEqualTo("Paris");
        assertThat(first.contractType()).isEqualTo("INTERNSHIP");
        assertThat(first.requiredSkills()).containsExactly("Java", "RabbitMQ");
        assertThat(first.minimumRequiredXP()).isEqualTo(100);
        assertThat(first.candidateId()).isEqualTo("s1");
        assertThat(first.candidateEmail()).isEqualTo("s1@example.com");
        assertThat(first.candidateName()).isEqualTo("Étudiant s1");
        assertThat(first.matchingScore()).isEqualTo(90);
        assertThat(event.getAllValues().get(1).candidateId()).isEqualTo("s2");
        assertThat(event.getAllValues()).extracting(JobMatchFoundEvent::eventId).doesNotHaveDuplicates();
        verify(records, times(2)).save(any(JobNotificationRecord.class));
    }

    @Test
    void aStudentAlreadyNotifiedForTheSameJobIsSkipped() {
        when(finder.findFor(job)).thenReturn(List.of(student("s1", 90), student("s2", 65)));
        when(records.save(any(JobNotificationRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0))
                .thenThrow(new DuplicateKeyException("déjà notifié"));

        int notified = service(true).notifyEligibleStudents(job);

        assertThat(notified).isEqualTo(1);
        ArgumentCaptor<JobMatchFoundEvent> event = ArgumentCaptor.forClass(JobMatchFoundEvent.class);
        verify(publisher).publishJobMatchFound(event.capture());
        assertThat(event.getValue().candidateId()).isEqualTo("s1");
    }

    @Test
    void nothingIsSentWhenNotificationsAreDisabledOrTheJobIsClosed() {
        assertThat(service(false).notifyEligibleStudents(job)).isZero();
        job.closeJob();
        assertThat(service(true).notifyEligibleStudents(job)).isZero();

        verify(finder, never()).findFor(any());
        verify(publisher, never()).publishJobMatchFound(any());
    }

    @Test
    void noEligibleStudentMeansNoEvent() {
        when(finder.findFor(job)).thenReturn(List.of());

        assertThat(service(true).notifyEligibleStudents(job)).isZero();
        verify(publisher, never()).publishJobMatchFound(any());
    }

    @Test
    void aFailureInTheBackgroundNotificationNeverReachesTheRecruiter() {
        when(finder.findFor(job)).thenThrow(new IllegalStateException("panne"));

        assertThatCode(() -> service(true).notifyNewJobAsync(job)).doesNotThrowAnyException();
    }
}
