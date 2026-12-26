package com.skillquest.jobboard.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.List;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.PageResponse;
import com.skillquest.jobboard.service.JobService;
import com.skillquest.jobboard.service.ProfileService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.test.context.TestPropertySource;

/**
 * Tests contre une vraie MongoDB locale (base dédiée « skillquest_jobs_it », vidée avant et après).
 * Ils vérifient ce que les tests unitaires ne peuvent pas prouver : index texte, filtres, pagination et
 * unicité des candidatures. Ils sont ignorés automatiquement si MongoDB ne répond pas sur localhost:27017.
 */
@DataMongoTest
@TestPropertySource(properties = {
        "spring.data.mongodb.uri=mongodb://root:rootpassword@localhost:27017/skillquest_jobs_it?authSource=admin",
        "spring.data.mongodb.auto-index-creation=true"
})
class JobBoardMongoTest {

    @Autowired JobPostingRepository jobs;
    @Autowired JobApplicationRepository applications;
    @Autowired MongoTemplate mongo;

    JobService service;

    @BeforeAll
    static void mongoMustBeUp() {
        boolean up;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 27017), 1000);
            up = true;
        } catch (Exception e) {
            up = false;
        }
        assumeTrue(up, "MongoDB ne répond pas sur localhost:27017 : tests d'intégration ignorés");
    }

    @AfterEach
    void cleanUp() {
        mongo.getDb().drop();
    }

    @BeforeEach
    void setUp() {
        mongo.getDb().drop();
        // Recrée les VRAIS index déclarés par les annotations des entités (texte, unicité des candidatures)
        var resolver = new MongoPersistentEntityIndexResolver(mongo.getConverter().getMappingContext());
        for (Class<?> entity : List.of(JobPosting.class, JobApplication.class,
                com.skillquest.jobboard.domain.JobNotificationRecord.class)) {
            for (var index : resolver.resolveIndexFor(entity)) {
                mongo.indexOps(entity).ensureIndex(index);
            }
        }

        JobBoardProperties props = new JobBoardProperties(
                new JobBoardProperties.Gamification("http://localhost:8084", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Security("secret"),
                new JobBoardProperties.Cors(List.of()),
                new JobBoardProperties.Messaging("e", "a", "b", "m", "q", "k"),
                new JobBoardProperties.Search(100, 500),
                new JobBoardProperties.Auth("http://localhost:8081", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                new JobBoardProperties.Notifications(true, 200, 50));
        service = new JobService(jobs, mongo, mock(ProfileService.class), props,
                mock(com.skillquest.jobboard.notification.JobNotificationService.class));
    }

    private JobPosting save(String recruiter, String title, String company, String location, ContractType contract,
                            List<String> skills, int minXp, String description) {
        JobPosting job = jobs.save(new JobPosting(recruiter, company, title, description, location, contract, skills, minXp));
        try {
            Thread.sleep(3); // postedAt distincts pour un tri déterministe
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return job;
    }

    private void seedCatalogue() {
        save("rec-1", "Développeur Backend Java", "TechScale", "Paris (Hybride)", ContractType.CDI,
                List.of("Java", "Spring Boot", "RabbitMQ"), 100, "Refonte d'une plateforme en microservices");
        save("rec-1", "Stage Frontend React", "WebCorp", "Tunis", ContractType.INTERNSHIP,
                List.of("React", "TypeScript"), 0, "Interface utilisateur moderne");
        save("rec-2", "DevOps Kubernetes", "CloudDistri", "Tunis", ContractType.FREELANCE,
                List.of("Kubernetes", "Docker"), 500, "Industrialisation des déploiements");
    }

    // ---- date limite ----

    private JobPosting saveWithDeadline(String title, java.time.LocalDate deadline) {
        JobPosting job = new JobPosting("rec-1", "TechScale", title, "d", "Tunis", ContractType.CDI, List.of("Java"), 0);
        job.setApplicationDeadline(deadline);
        return jobs.save(job);
    }

    @Test
    void searchHidesOffersWhoseDeadlineHasPassedEvenBeforeTheyAreClosed() {
        java.time.LocalDate today = java.time.LocalDate.now();
        saveWithDeadline("Sans date limite", null);
        saveWithDeadline("Dernier jour aujourd'hui", today);
        saveWithDeadline("Dans une semaine", today.plusDays(7));
        saveWithDeadline("Expirée hier", today.minusDays(1));

        PageResponse<JobResponse> page = service.search(null, null, null, null, 0, 10);

        assertThat(page.content()).extracting(JobResponse::jobTitle)
                .containsExactlyInAnyOrder("Sans date limite", "Dernier jour aujourd'hui", "Dans une semaine");
        assertThat(page.totalElements()).isEqualTo(3);
    }

    @Test
    void theDeadlineSurvivesASaveAndReadWithTheSameDay() {
        java.time.LocalDate deadline = java.time.LocalDate.of(2027, 3, 31);
        JobPosting saved = saveWithDeadline("Stage PFE", deadline);

        JobPosting read = jobs.findById(saved.getId()).orElseThrow();

        assertThat(read.getApplicationDeadline()).isEqualTo(deadline);
        assertThat(JobResponse.from(read).applicationDeadline()).isEqualTo(deadline);
    }

    @Test
    void closeExpiredJobsClosesOnlyOpenOffersStrictlyAfterTheirDeadline() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 21);
        JobPosting late = saveWithDeadline("En retard", today.minusDays(1));
        JobPosting lastDay = saveWithDeadline("Dernier jour", today);
        JobPosting future = saveWithDeadline("Plus tard", today.plusDays(3));
        JobPosting none = saveWithDeadline("Sans date", null);
        JobPosting alreadyClosed = saveWithDeadline("Déjà fermée", today.minusDays(5));
        alreadyClosed.closeJob();
        jobs.save(alreadyClosed);

        int closed = service.closeExpiredJobs(today);

        assertThat(closed).isEqualTo(1);
        assertThat(jobs.findById(late.getId()).orElseThrow().isOpen()).isFalse();
        assertThat(jobs.findById(lastDay.getId()).orElseThrow().isOpen()).isTrue();
        assertThat(jobs.findById(future.getId()).orElseThrow().isOpen()).isTrue();
        assertThat(jobs.findById(none.getId()).orElseThrow().isOpen()).isTrue();
        assertThat(service.closeExpiredJobs(today)).isZero();
    }

    // ---- recherche ----

    @Test
    void searchWithoutFilterReturnsEveryOpenJobNewestFirst() {
        seedCatalogue();

        PageResponse<JobResponse> page = service.search(null, null, null, null, 0, 10);

        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.content()).extracting(JobResponse::jobTitle)
                .containsExactly("DevOps Kubernetes", "Stage Frontend React", "Développeur Backend Java");
    }

    @Test
    void textSearchMatchesTitleCompanyAndDescription() {
        seedCatalogue();

        assertThat(service.search("kubernetes", null, null, null, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("DevOps Kubernetes");
        assertThat(service.search("WebCorp", null, null, null, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("Stage Frontend React");
        assertThat(service.search("microservices", null, null, null, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("Développeur Backend Java");
        assertThat(service.search("cobol", null, null, null, 0, 10).totalElements()).isZero();
    }

    @Test
    void skillFilterIsExactAndCaseInsensitive() {
        seedCatalogue();

        assertThat(service.search(null, "spring boot", null, null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(service.search(null, "SPRING", null, null, 0, 10).totalElements()).isZero(); // pas de correspondance partielle
        assertThat(service.search(null, "docker", null, null, 0, 10).content())
                .extracting(JobResponse::companyName).containsExactly("CloudDistri");
    }

    @Test
    void locationFilterIsPartialAndCaseInsensitive() {
        seedCatalogue();

        assertThat(service.search(null, null, "tunis", null, 0, 10).totalElements()).isEqualTo(2);
        assertThat(service.search(null, null, "PARIS", null, 0, 10).totalElements()).isEqualTo(1);
    }

    @Test
    void filtersCanBeCombined() {
        seedCatalogue();

        assertThat(service.search(null, null, "tunis", ContractType.FREELANCE, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("DevOps Kubernetes");
        assertThat(service.search("kubernetes", "React", null, null, 0, 10).totalElements()).isZero();
    }

    @Test
    void regexCharactersTypedByUsersAreTreatedAsPlainText() {
        seedCatalogue();

        assertThat(service.search(null, ".*", null, null, 0, 10).totalElements()).isZero();
        assertThat(service.search(null, null, ".*", null, 0, 10).totalElements()).isZero();
        assertThat(service.search(null, null, "[", null, 0, 10).totalElements()).isZero();
        // « ( » est un vrai caractère du lieu « Paris (Hybride) » : trouvé comme texte, sans erreur de regex
        assertThat(service.search(null, null, "(Hybride)", null, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("Développeur Backend Java");
    }

    @Test
    void closedJobsAreHiddenUntilReopened() {
        seedCatalogue();
        JobPosting stage = jobs.findAll().stream().filter(j -> j.getJobTitle().startsWith("Stage")).findFirst().orElseThrow();

        service.close(stage.getId(), "rec-1", false);
        assertThat(service.search(null, null, null, null, 0, 10).totalElements()).isEqualTo(2);
        assertThat(service.listMine("rec-1")).hasSize(2); // toujours visible pour son recruteur

        service.reopen(stage.getId(), "rec-1", false);
        assertThat(service.search(null, null, null, null, 0, 10).totalElements()).isEqualTo(3);
    }

    @Test
    void paginationSplitsTheResults() {
        for (int i = 0; i < 25; i++) {
            save("rec-1", "Offre " + String.format("%02d", i), "Corp", "Tunis", ContractType.CDI, List.of("Java"), 0, "d");
        }

        PageResponse<JobResponse> first = service.search(null, null, null, null, 0, 10);
        PageResponse<JobResponse> last = service.search(null, null, null, null, 2, 10);

        assertThat(first.totalElements()).isEqualTo(25);
        assertThat(first.totalPages()).isEqualTo(3);
        assertThat(first.content()).hasSize(10);
        assertThat(first.content().get(0).jobTitle()).isEqualTo("Offre 24"); // la plus récente d'abord
        assertThat(last.content()).hasSize(5);
        assertThat(service.search(null, null, null, null, 3, 10).content()).isEmpty();
    }

    // ---- recommandations (requête du dépôt) ----

    @Test
    void matchedQueryOnlyReturnsOpenJobsReachableWithTheXp() {
        seedCatalogue();   // XP exigées : 100, 0, 500
        JobPosting closed = save("rec-1", "Fermée", "X", "Tunis", ContractType.CDI, List.of("Java"), 0, "d");
        closed.closeJob();
        jobs.save(closed);

        List<JobPosting> reachable = jobs.findByOpenTrueAndMinimumRequiredXPLessThanEqualOrderByPostedAtDesc(
                150, PageRequest.of(0, 50));

        assertThat(reachable).extracting(JobPosting::getJobTitle)
                .containsExactly("Stage Frontend React", "Développeur Backend Java");
    }

    // ---- candidatures ----

    @Test
    void aCandidateCannotApplyTwiceToTheSameJob() {
        applications.save(new JobApplication("job-1", "cand-1", 100, List.of(), 80));

        assertThatThrownBy(() -> applications.save(new JobApplication("job-1", "cand-1", 100, List.of(), 80)))
                .isInstanceOf(DuplicateKeyException.class);
        // un autre candidat, ou la même personne sur une autre offre, reste possible
        applications.save(new JobApplication("job-1", "cand-2", 100, List.of(), 80));
        applications.save(new JobApplication("job-2", "cand-1", 100, List.of(), 80));
        assertThat(applications.count()).isEqualTo(3);
        assertThat(applications.existsByJobPostingIdAndCandidateId("job-1", "cand-1")).isTrue();
        assertThat(applications.existsByJobPostingIdAndCandidateId("job-2", "cand-2")).isFalse();
    }

    @Test
    void applicationQueriesAreOrderedAndScoped() {
        applications.save(new JobApplication("job-1", "cand-1", 100, List.of(), 40));
        applications.save(new JobApplication("job-1", "cand-2", 100, List.of(), 90));
        applications.save(new JobApplication("job-2", "cand-1", 100, List.of(), 70));
        applications.save(new JobApplication("job-3", "cand-3", 100, List.of(), 10));

        assertThat(applications.findByJobPostingIdOrderByMatchingScoreDesc("job-1"))
                .extracting(JobApplication::getCandidateId).containsExactly("cand-2", "cand-1");
        assertThat(applications.findByCandidateIdOrderByAppliedAtDesc("cand-1"))
                .extracting(JobApplication::getJobPostingId).containsExactlyInAnyOrder("job-1", "job-2");
        assertThat(applications.findByJobPostingIdIn(List.of("job-1", "job-3"))).hasSize(3);
        assertThat(applications.findByJobPostingIdIn(List.of())).isEmpty();
    }

    @Autowired JobNotificationRecordRepository notificationRecords;

    @Test
    void aStudentCanBeNotifiedOnlyOnceForTheSameJob() {
        notificationRecords.save(new com.skillquest.jobboard.domain.JobNotificationRecord("job-1", "cand-1"));

        assertThatThrownBy(() -> notificationRecords.save(new com.skillquest.jobboard.domain.JobNotificationRecord("job-1", "cand-1")))
                .isInstanceOf(DuplicateKeyException.class);
        // un autre étudiant, ou la même personne pour une autre offre, reste notifiable
        notificationRecords.save(new com.skillquest.jobboard.domain.JobNotificationRecord("job-1", "cand-2"));
        notificationRecords.save(new com.skillquest.jobboard.domain.JobNotificationRecord("job-2", "cand-1"));
        assertThat(notificationRecords.countByJobId("job-1")).isEqualTo(2);
        assertThat(notificationRecords.countByJobId("job-2")).isEqualTo(1);
    }

    @Test
    void statusIsPersistedIncludingWithdrawn() {
        JobApplication saved = applications.save(new JobApplication("job-1", "cand-1", 100, List.of("Premiers pas"), 80));

        saved.updateStatus(ApplicationStatus.WITHDRAWN);
        applications.save(saved);

        JobApplication reloaded = applications.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(reloaded.getVerifiedBadges()).containsExactly("Premiers pas");
    }

    // ---- mode de travail (sur place / hybride / télétravail) et PFE ----

    private JobPosting saveWithMode(String title, ContractType contract, com.skillquest.jobboard.domain.WorkMode mode) {
        JobPosting job = new JobPosting("rec-1", "TechScale", title, "d", "Tunis", contract, List.of("Java"), 0);
        if (mode != null) {
            job.setWorkMode(mode);
        }
        return jobs.save(job);
    }

    @Test
    void searchFiltersByWorkModeAndTreatsLegacyOffersAsOnSite() {
        saveWithMode("Sur place", ContractType.CDI, com.skillquest.jobboard.domain.WorkMode.ON_SITE);
        saveWithMode("Hybride", ContractType.CDI, com.skillquest.jobboard.domain.WorkMode.HYBRID);
        saveWithMode("Télétravail", ContractType.CDI, com.skillquest.jobboard.domain.WorkMode.REMOTE);
        // offre publiée avant l'existence du critère : le champ est absent en base
        mongo.getCollection("job_postings").insertOne(new org.bson.Document("jobTitle", "Ancienne offre")
                .append("companyName", "Old").append("description", "d").append("location", "Tunis")
                .append("contractType", "CDI").append("requiredSkills", List.of("Java")).append("open", true));

        assertThat(service.search(null, null, null, null, com.skillquest.jobboard.domain.WorkMode.REMOTE, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("Télétravail");
        assertThat(service.search(null, null, null, null, com.skillquest.jobboard.domain.WorkMode.HYBRID, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactly("Hybride");
        assertThat(service.search(null, null, null, null, com.skillquest.jobboard.domain.WorkMode.ON_SITE, 0, 10).content())
                .extracting(JobResponse::jobTitle).containsExactlyInAnyOrder("Sur place", "Ancienne offre");
        assertThat(service.search(null, null, null, null, null, 0, 10).totalElements()).isEqualTo(4);
    }

    @Test
    void workModeFilterWorksTogetherWithDeadlineAndContractFilters() {
        java.time.LocalDate today = java.time.LocalDate.now();
        JobPosting expired = saveWithMode("Télétravail expiré", ContractType.PFE, com.skillquest.jobboard.domain.WorkMode.REMOTE);
        expired.setApplicationDeadline(today.minusDays(1));
        jobs.save(expired);
        saveWithMode("PFE à distance", ContractType.PFE, com.skillquest.jobboard.domain.WorkMode.REMOTE);
        saveWithMode("Stage à distance", ContractType.INTERNSHIP, com.skillquest.jobboard.domain.WorkMode.REMOTE);

        PageResponse<JobResponse> page = service.search(null, null, null, ContractType.PFE,
                com.skillquest.jobboard.domain.WorkMode.ON_SITE, 0, 10);
        assertThat(page.totalElements()).isZero();

        page = service.search(null, null, null, ContractType.PFE, com.skillquest.jobboard.domain.WorkMode.REMOTE, 0, 10);
        assertThat(page.content()).extracting(JobResponse::jobTitle).containsExactly("PFE à distance");
        assertThat(page.content().get(0).workMode()).isEqualTo(com.skillquest.jobboard.domain.WorkMode.REMOTE);
    }
}
