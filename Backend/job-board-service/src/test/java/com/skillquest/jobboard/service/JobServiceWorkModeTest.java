package com.skillquest.jobboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.WorkMode;
import com.skillquest.jobboard.dto.Dtos.CreateJobRequest;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Type de contrat (dont PFE) et mode de travail (sur place, hybride, télétravail) d'une offre. */
@ExtendWith(MockitoExtension.class)
class JobServiceWorkModeTest {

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

    private static CreateJobRequest request(ContractType contract, WorkMode mode) {
        return new CreateJobRequest("Projet de fin d'études", "TechScale", "Tunis", contract,
                List.of("Java"), 0, "Une description", LocalDate.now().plusDays(10), mode);
    }

    private JobPosting createdWith(ContractType contract, WorkMode mode) {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));
        service.create("admin-1", true, request(contract, mode));
        ArgumentCaptor<JobPosting> saved = ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void createStoresPfeAndRemoteWork() {
        JobPosting job = createdWith(ContractType.PFE, WorkMode.REMOTE);

        assertThat(job.getContractType()).isEqualTo(ContractType.PFE);
        assertThat(job.getWorkMode()).isEqualTo(WorkMode.REMOTE);
    }

    @Test
    void anOfferWithoutWorkModeIsOnSite() {
        assertThat(createdWith(ContractType.INTERNSHIP, null).getWorkMode()).isEqualTo(WorkMode.ON_SITE);
    }

    @Test
    void anOfferStoredBeforeTheWorkModeExistedIsOnSite() {
        JobPosting legacy = new JobPosting("rec-1", "Old", "Ancienne offre", "d", "Tunis", ContractType.CDI,
                List.of("Java"), 0);

        assertThat(legacy.getWorkMode()).isEqualTo(WorkMode.ON_SITE);
        assertThat(JobResponse.from(legacy).workMode()).isEqualTo(WorkMode.ON_SITE);
    }

    @Test
    void updateReplacesTheWorkMode() {
        JobPosting job = new JobPosting("rec-1", "TechScale", "Dev", "d", "Tunis", ContractType.CDI, List.of("Java"), 0);
        job.setId("job-1");
        when(jobs.findById("job-1")).thenReturn(Optional.of(job));
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        JobResponse response = service.update("job-1", "admin-1", true, request(ContractType.PFE, WorkMode.HYBRID));

        assertThat(response.workMode()).isEqualTo(WorkMode.HYBRID);
        assertThat(response.contractType()).isEqualTo(ContractType.PFE);
    }

    @Test
    void positionChosenOnTheMapIsKept() {
        when(jobs.save(any(JobPosting.class))).thenAnswer(inv -> inv.getArgument(0));
        service.create("rec-1", false, new CreateJobRequest("Dev", "TechScale", "Sousse", ContractType.CDI,
                List.of("Java"), 0, "Une description", null, WorkMode.ON_SITE, 35.8256, 10.6084));

        ArgumentCaptor<JobPosting> saved = ArgumentCaptor.forClass(JobPosting.class);
        verify(jobs).save(saved.capture());
        assertThat(saved.getValue().getLatitude()).isEqualTo(35.8256);
        assertThat(saved.getValue().getLongitude()).isEqualTo(10.6084);
    }
}
