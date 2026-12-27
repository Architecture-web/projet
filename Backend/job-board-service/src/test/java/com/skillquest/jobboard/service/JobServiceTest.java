package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;
import com.skillquest.jobboard.dto.Dtos.CreateJobRequest;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.MatchedJobResponse;
import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.ForbiddenException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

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

    private static JobPosting job(String id, List<String> skills, int minimumXP) {
        JobPosting job = new JobPosting("rec-1", "TechScale", "Dev " + id, "Description", "Paris",
                ContractType.CDI, skills, minimumXP);
        job.setId(id);
        return job;
    }

    private static CreateJobRequest request(ContractType contract, List<String> skills) {
        return new CreateJobRequest("  Dev Backend  ", " TechScale ", " Paris ", contract, skills, 300, " Une description ");
    }

    // ---- création ----

    @Test
    void createDefaultsToCdiAndTrimsEverything() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> {
            JobPosting saved = inv.getArgument(0);
            saved.setId("job-1");
            return saved;
        });

        var response = service.create("admin-1", true, request(null, List.of(" Java ", "Spring Boot", "Java")));

        assertThat(response.jobId()).isEqualTo("job-1");
        assertThat(response.status()).isEqualTo("PUBLISHED");
        org.mockito.ArgumentCaptor<JobPosting> saved = org.mockito.ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getContractType()).isEqualTo(ContractType.CDI);
        assertThat(saved.getValue().getJobTitle()).isEqualTo("Dev Backend");
        assertThat(saved.getValue().getDescription()).isEqualTo("Une description");
        assertThat(saved.getValue().getRequiredSkills()).containsExactly("Java", "Spring Boot");
        assertThat(saved.getValue().getRecruiterId()).isEqualTo("admin-1");
        assertThat(saved.getValue().isOpen()).isTrue();
    }

    @Test
    void publishingAJobStartsTheNotificationOfEligibleStudents() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> {
            JobPosting saved = inv.getArgument(0);
            saved.setId("job-1");
            return saved;
        });

        service.create("admin-1", true, request(ContractType.CDI, List.of("Java")));

        org.mockito.ArgumentCaptor<JobPosting> notified = org.mockito.ArgumentCaptor.forClass(JobPosting.class);
        verify(notifications).notifyNewJobAsync(notified.capture());
        assertThat(notified.getValue().getId()).isEqualTo("job-1");
        assertThat(notified.getValue().getRequiredSkills()).containsExactly("Java");
    }

    // ---- validation par l'administrateur ----

    @Test
    void aRecruitersJobWaitsForApprovalAndNotifiesNobody() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create("rec-1", false, request(ContractType.CDI, List.of("Java")));

        assertThat(response.status()).isEqualTo("PENDING_APPROVAL");
        org.mockito.ArgumentCaptor<JobPosting> saved = org.mockito.ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getModeration()).isEqualTo(ModerationStatus.PENDING);
        assertThat(saved.getValue().isOpen()).isFalse();
        verify(notifications, never()).notifyNewJobAsync(any());
    }

    @Test
    void approvingPublishesTheJobAndNotifiesOnce() {
        JobPosting pending = job("job-1", List.of("Java"), 0);
        pending.submitForReview();
        when(jobs.findById("job-1")).thenReturn(Optional.of(pending));
        when(jobs.save(pending)).thenReturn(pending);

        JobResponse approved = service.approve("job-1");

        assertThat(approved.moderationStatus()).isEqualTo(ModerationStatus.APPROVED);
        assertThat(approved.open()).isTrue();
        assertThatThrownBy(() -> service.approve("job-1")).isInstanceOf(ConflictException.class);
        verify(notifications).notifyNewJobAsync(pending);
        verify(notifications).notifyOfferReviewedAsync(pending);
    }

    @Test
    void anOfferEditedByItsRecruiterWaitsForApprovalAgain() {
        JobPosting published = job("job-1", List.of("Java"), 0);
        when(jobs.findById("job-1")).thenReturn(Optional.of(published));
        when(jobs.save(published)).thenReturn(published);

        JobResponse byAdmin = service.update("job-1", "admin-1", true, request(ContractType.CDI, List.of("Java")));
        assertThat(byAdmin.moderationStatus()).isEqualTo(ModerationStatus.APPROVED);

        JobResponse byOwner = service.update("job-1", "rec-1", false, request(ContractType.CDI, List.of("Java")));
        assertThat(byOwner.moderationStatus()).isEqualTo(ModerationStatus.PENDING);
        assertThat(byOwner.open()).isFalse();
    }

    @Test
    void rejectingKeepsTheJobHiddenWithItsReason() {
        JobPosting pending = job("job-1", List.of("Java"), 0);
        pending.submitForReview();
        when(jobs.findById("job-1")).thenReturn(Optional.of(pending));
        when(jobs.save(pending)).thenReturn(pending);

        JobResponse rejected = service.reject("job-1", "  Description trop courte  ");

        assertThat(rejected.moderationStatus()).isEqualTo(ModerationStatus.REJECTED);
        assertThat(rejected.rejectionReason()).isEqualTo("Description trop courte");
        assertThat(rejected.open()).isFalse();
        assertThatThrownBy(() -> service.reject("job-1", null)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.reopen("job-1", "admin-1", true)).isInstanceOf(ConflictException.class);
        verify(notifications, never()).notifyNewJobAsync(any());
    }

    @Test
    void anUnapprovedJobIsVisibleOnlyToItsAuthorAndTheAdmin() {
        JobPosting pending = job("job-1", List.of("Java"), 0);
        pending.submitForReview();
        when(jobs.findById("job-1")).thenReturn(Optional.of(pending));

        assertThat(service.get("job-1", "rec-1", false).id()).isEqualTo("job-1");
        assertThat(service.get("job-1", "admin-1", true).id()).isEqualTo("job-1");
        assertThatThrownBy(() -> service.get("job-1", null, false)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.get("job-1", "rec-2", false)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updatingOrReopeningAJobDoesNotNotifyAgain() {
        JobPosting existing = job("job-1", List.of("Java"), 0);
        when(jobs.findById("job-1")).thenReturn(Optional.of(existing));
        when(jobs.save(existing)).thenReturn(existing);

        service.update("job-1", "admin-1", true, request(ContractType.CDI, List.of("Java")));
        service.reopen("job-1", "admin-1", true);

        verify(notifications, never()).notifyNewJobAsync(any());
    }

    // ---- lecture ----

    @Test
    void getUnknownJobIsNotFound() {
        when(jobs.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("nope", null, false)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listMineMapsTheRecruitersJobs() {
        when(jobs.findByRecruiterIdOrderByPostedAtDesc("rec-1"))
                .thenReturn(List.of(job("a", List.of("Java"), 0), job("b", List.of("Go"), 0)));

        assertThat(service.listMine("rec-1")).extracting(JobResponse::id).containsExactly("a", "b");
    }

    // ---- modification, fermeture, réouverture ----

    @Test
    void ownerCanUpdateHisJobAndTheStateIsKept() {
        JobPosting existing = job("job-1", List.of("Java"), 0);
        existing.closeJob();
        when(jobs.findById("job-1")).thenReturn(Optional.of(existing));
        when(jobs.save(existing)).thenReturn(existing);

        JobResponse updated = service.update("job-1", "rec-1", false, request(ContractType.FREELANCE, List.of("Go", "Rust")));

        assertThat(updated.jobTitle()).isEqualTo("Dev Backend");
        assertThat(updated.contractType()).isEqualTo(ContractType.FREELANCE);
        assertThat(updated.requiredSkills()).containsExactly("Go", "Rust");
        assertThat(updated.minimumRequiredXP()).isEqualTo(300);
        assertThat(updated.recruiterId()).isEqualTo("rec-1");
        assertThat(updated.open()).isFalse(); // la modification ne rouvre pas l'offre
    }

    @Test
    void anotherRecruiterCannotUpdateCloseOrReopen() {
        JobPosting existing = job("job-1", List.of("Java"), 0);
        when(jobs.findById("job-1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update("job-1", "rec-2", false, request(ContractType.CDI, List.of("Java"))))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.close("job-1", "rec-2", false)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reopen("job-1", "rec-2", false)).isInstanceOf(ForbiddenException.class);
        verify(jobs, never()).save(any());
    }

    @Test
    void anAdminCanManageAnyJob() {
        JobPosting existing = job("job-1", List.of("Java"), 0);
        when(jobs.findById("job-1")).thenReturn(Optional.of(existing));
        when(jobs.save(existing)).thenReturn(existing);

        assertThat(service.close("job-1", "admin-1", true).open()).isFalse();
        assertThat(service.reopen("job-1", "admin-1", true).open()).isTrue();
    }

    // ---- recommandations ----

    @Test
    void matchedKeepsOnlyRelevantJobsAndSortsThemByScore() {
        CandidateMatchingProfile profile = new CandidateMatchingProfile("cand-1", 500, List.of("Expert Java"),
                List.of("java", "spring boot"));
        when(profiles.fetchWithFallback("cand-1")).thenReturn(profile);
        JobPosting full = job("A", List.of("Java", "Spring Boot"), 500);   // 100 %
        JobPosting half = job("B", List.of("Java", "Rust"), 0);            // 65 %
        JobPosting none = job("C", List.of("Rust"), 0);                    // écartée : aucune compétence validée
        JobPosting open = job("D", List.of(), 0);                          // 100 % : aucune exigence
        when(jobs.findByOpenTrueAndMinimumRequiredXPLessThanEqualOrderByPostedAtDesc(eq(500), any(Pageable.class)))
                .thenReturn(List.of(full, half, none, open));

        List<MatchedJobResponse> matched = service.matchedFor("cand-1");

        assertThat(matched).extracting(m -> m.job().id()).containsExactly("A", "D", "B");
        assertThat(matched).extracting(MatchedJobResponse::matchingScore).containsExactly(100, 100, 65);
        assertThat(matched.get(2).matchedSkills()).isEqualTo(1);
    }

    @Test
    void matchedPropagatesAGamificationOutageWhenThereIsNoFallback() {
        when(profiles.fetchWithFallback("cand-1")).thenThrow(new GamificationUnavailableException("down", null));

        assertThatThrownBy(() -> service.matchedFor("cand-1")).isInstanceOf(GamificationUnavailableException.class);
    }

    // ---- recherche : validation des paramètres (les requêtes elles-mêmes sont testées sur MongoDB) ----

    @Test
    void searchRejectsInvalidPaging() {
        assertThatThrownBy(() -> service.search(null, null, null, null, -1, 10)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(null, null, null, null, 0, 0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(null, null, null, null, 0, 101)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchRejectsOversizedFilters() {
        String tooLong = "x".repeat(JobService.MAX_FILTER_LENGTH + 1);

        assertThatThrownBy(() -> service.search(tooLong, null, null, null, 0, 10)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(null, tooLong, null, null, 0, 10)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(null, null, tooLong, null, 0, 10)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void regexMetacharactersFromUsersAreEscaped() {
        assertThat(JobService.escapeRegex("C++ (dev)")).isEqualTo("C\\+\\+ \\(dev\\)");
        assertThat(JobService.escapeRegex(".*")).isEqualTo("\\.\\*");
        assertThat(JobService.escapeRegex("a|b[c]{1}")).isEqualTo("a\\|b\\[c\\]\\{1\\}");
        assertThat(JobService.escapeRegex("Tunis")).isEqualTo("Tunis");
    }
}
