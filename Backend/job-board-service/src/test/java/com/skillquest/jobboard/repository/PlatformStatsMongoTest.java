package com.skillquest.jobboard.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.PlatformStatsResponse;
import com.skillquest.jobboard.service.PlatformStatsService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * Vérifie les agrégations des statistiques de la plateforme contre une vraie MongoDB locale
 * (base dédiée « skillquest_jobs_it_stats », vidée avant et après). Ignoré si MongoDB ne répond pas.
 */
@DataMongoTest
@TestPropertySource(properties = {
        "spring.data.mongodb.uri=mongodb://root:rootpassword@localhost:27017/skillquest_jobs_it_stats?authSource=admin",
        "spring.data.mongodb.auto-index-creation=false"
})
class PlatformStatsMongoTest {

    @Autowired JobPostingRepository jobs;
    @Autowired JobApplicationRepository applications;
    @Autowired MongoTemplate mongo;

    PlatformStatsService service;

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

    @BeforeEach
    void setUp() {
        mongo.getDb().drop();
        service = new PlatformStatsService(mongo, jobs);
    }

    @AfterEach
    void cleanUp() {
        mongo.getDb().drop();
    }

    private JobPosting job(String title, String company, List<String> skills, boolean open) {
        JobPosting job = new JobPosting("rec-1", company, title, "d", "Tunis", ContractType.CDI, skills, 0);
        if (!open) {
            job.closeJob();
        }
        return jobs.save(job);
    }

    private void apply(JobPosting job, String candidate, int score, ApplicationStatus status) {
        JobApplication application = new JobApplication(job.getId(), candidate, 100, List.of(), score);
        application.updateStatus(status);
        applications.save(application);
    }

    @Test
    void anEmptyPlatformGivesZerosAndNoRankingsInsteadOfAnError() {
        PlatformStatsResponse stats = service.overview();

        assertThat(stats.totalJobs()).isZero();
        assertThat(stats.totalApplications()).isZero();
        assertThat(stats.totalRecruited()).isZero();
        assertThat(stats.recruitmentRate()).isNull();
        assertThat(stats.averageMatchingScore()).isNull();
        assertThat(stats.topRecruitedJobs()).isEmpty();
        assertThat(stats.topCompanies()).isEmpty();
        assertThat(stats.topSkills()).isEmpty();
    }

    @Test
    void rankingsTotalsAndRatesAreComputedFromTheRealData() {
        JobPosting backend = job("Backend Java", "TechScale", List.of("Java", "Spring Boot"), true);
        JobPosting devops = job("DevOps", "TechScale", List.of("docker", "JAVA"), true);
        JobPosting front = job("Frontend", "WebCorp", List.of("React", "Java"), false);
        JobPosting noApplicant = job("Sans candidat", "Solo", List.of("Go"), true);

        // Backend : 4 candidatures actives (2 recrutés, 1 entretien, 1 en examen) + 1 retirée ignorée
        apply(backend, "c1", 90, ApplicationStatus.ACCEPTED);
        apply(backend, "c2", 80, ApplicationStatus.ACCEPTED);
        apply(backend, "c3", 70, ApplicationStatus.INTERVIEW);
        apply(backend, "c4", 60, ApplicationStatus.UNDER_REVIEW);
        apply(backend, "c5", 5, ApplicationStatus.WITHDRAWN);
        // DevOps : 2 candidatures (1 recruté)
        apply(devops, "c1", 100, ApplicationStatus.ACCEPTED);
        apply(devops, "c6", 50, ApplicationStatus.REJECTED);
        // Frontend (fermée) : 3 candidatures, aucun recruté
        apply(front, "c1", 40, ApplicationStatus.UNDER_REVIEW);
        apply(front, "c2", 40, ApplicationStatus.REJECTED);
        apply(front, "c3", 40, ApplicationStatus.INTERVIEW);

        PlatformStatsResponse stats = service.overview();

        // Totaux : 4 offres dont 3 ouvertes ; 9 candidatures actives ; 3 recrutés ; taux = 3 / 9 = 33 %
        assertThat(stats.totalJobs()).isEqualTo(4);
        assertThat(stats.openJobs()).isEqualTo(3);
        assertThat(stats.totalApplications()).isEqualTo(9);
        assertThat(stats.totalRecruited()).isEqualTo(3);
        assertThat(stats.recruitmentRate()).isEqualTo(33);
        // Compatibilité moyenne pondérée : (90+80+70+60 + 100+50 + 40+40+40) / 9 = 570 / 9 = 63
        assertThat(stats.averageMatchingScore()).isEqualTo(63);

        // Classement des offres : le plus de recrutés d'abord, puis le plus de candidatures
        assertThat(stats.topRecruitedJobs()).extracting(r -> r.jobTitle()).containsExactly("Backend Java", "DevOps", "Frontend");
        var top = stats.topRecruitedJobs().get(0);
        assertThat(top.applications()).isEqualTo(4);        // la candidature retirée n'est pas comptée
        assertThat(top.recruited()).isEqualTo(2);
        assertThat(top.shortlisted()).isEqualTo(3);         // 2 acceptés + 1 entretien
        assertThat(top.averageMatchingScore()).isEqualTo(75);
        assertThat(top.open()).isTrue();
        assertThat(stats.topRecruitedJobs().get(2).open()).isFalse();
        assertThat(stats.topRecruitedJobs()).extracting(r -> r.jobTitle()).doesNotContain("Sans candidat");

        // Entreprises : TechScale (2 offres, 6 candidatures, 3 recrutés) devant WebCorp
        assertThat(stats.topCompanies()).extracting(c -> c.companyName()).containsExactly("TechScale", "WebCorp");
        assertThat(stats.topCompanies().get(0).jobs()).isEqualTo(2);
        assertThat(stats.topCompanies().get(0).applications()).isEqualTo(6);
        assertThat(stats.topCompanies().get(0).recruited()).isEqualTo(3);

        // Compétences des offres OUVERTES uniquement, casse ignorée : java x2 (Backend, DevOps), puis les autres
        assertThat(stats.topSkills().get(0).skill()).isEqualToIgnoringCase("java");
        assertThat(stats.topSkills().get(0).jobs()).isEqualTo(2);
        assertThat(stats.topSkills()).extracting(s -> s.skill().toLowerCase())
                .containsExactlyInAnyOrder("java", "spring boot", "docker", "go")
                .doesNotContain("react");   // « Frontend » est fermée
    }

    @Test
    void onlyTheTenBestOffersAreRanked() {
        for (int i = 0; i < 15; i++) {
            JobPosting job = job("Offre " + String.format("%02d", i), "Corp " + i, List.of("Java"), true);
            for (int c = 0; c <= i; c++) {   // l'offre i reçoit i + 1 recrutés : la 14 est la meilleure
                apply(job, "cand-" + i + "-" + c, 50, ApplicationStatus.ACCEPTED);
            }
        }

        PlatformStatsResponse stats = service.overview();

        assertThat(stats.topRecruitedJobs()).hasSize(10);
        assertThat(stats.topRecruitedJobs().get(0).jobTitle()).isEqualTo("Offre 14");
        assertThat(stats.topRecruitedJobs().get(0).recruited()).isEqualTo(15);
        assertThat(stats.topCompanies()).hasSize(10);
        assertThat(stats.totalRecruited()).isEqualTo(120);   // 1 + 2 + ... + 15
    }

    @Test
    void applicationsOfADeletedJobAreIgnoredInRankingsButNotInTotals() {
        JobPosting kept = job("Gardée", "TechScale", List.of("Java"), true);
        apply(kept, "c1", 80, ApplicationStatus.ACCEPTED);
        applications.save(new JobApplication("offre-supprimee", "c2", 100, List.of(), 60));

        PlatformStatsResponse stats = service.overview();

        assertThat(stats.topRecruitedJobs()).extracting(r -> r.jobTitle()).containsExactly("Gardée");
        assertThat(stats.totalApplications()).isEqualTo(2);
    }
}
