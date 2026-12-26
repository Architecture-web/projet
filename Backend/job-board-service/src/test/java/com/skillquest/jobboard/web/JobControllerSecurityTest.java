package com.skillquest.jobboard.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.config.SecurityConfig;
import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.dto.Dtos.ApplyResponse;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.dto.Dtos.JobCreatedResponse;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.MatchedJobResponse;
import com.skillquest.jobboard.dto.Dtos.MyApplicationResponse;
import com.skillquest.jobboard.dto.Dtos.PageResponse;
import com.skillquest.jobboard.dto.Dtos.RecruiterStatsResponse;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.EligibilityNotMetException;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.service.ApplicationService;
import com.skillquest.jobboard.service.JobService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(JobController.class)
@EnableConfigurationProperties(JobBoardProperties.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class JobControllerSecurityTest {

    private static final String VALID_JOB = """
            {"title":"Développeur Backend Java","companyName":"TechScale","location":"Paris",
             "requiredSkills":["Java","Spring Boot"],"minimumXP":1500,"description":"Refonte microservices"}
            """;

    @Autowired MockMvc mvc;
    @MockBean JobService jobService;
    @MockBean ApplicationService applicationService;
    @MockBean com.skillquest.jobboard.service.PlatformStatsService platformStatsService;
    @MockBean com.skillquest.jobboard.service.SkillGapService skillGapService;
    @MockBean com.skillquest.jobboard.service.TalentPoolService talentPoolService;

    private static org.springframework.test.web.servlet.request.RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(j -> j.subject(subject)).authorities(new SimpleGrantedAuthority(role));
    }

    @Test
    void searchIsPublic() throws Exception {
        when(jobService.search(any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/jobs")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void searchPassesTheContractAndWorkModeFilters() throws Exception {
        when(jobService.search(any(), any(), any(), org.mockito.ArgumentMatchers.eq(ContractType.PFE),
                org.mockito.ArgumentMatchers.eq(com.skillquest.jobboard.domain.WorkMode.REMOTE),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 7, 1));

        mvc.perform(get("/api/jobs").param("contractType", "PFE").param("workMode", "REMOTE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(7));
    }

    @Test
    void anUnknownWorkModeIsRejectedWith400() throws Exception {
        mvc.perform(get("/api/jobs").param("workMode", "ON_THE_MOON")).andExpect(status().isBadRequest());
    }

    @Test
    void matchedRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/jobs/matched")).andExpect(status().isUnauthorized());
    }

    @Test
    void matchedReturnsRecommendationsForTheLoggedInStudent() throws Exception {
        when(jobService.matchedFor("student-1")).thenReturn(List.<MatchedJobResponse>of());

        mvc.perform(get("/api/jobs/matched").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isOk());
    }

    @Test
    void recruiterCanCreateAJob() throws Exception {
        when(jobService.create(anyString(), anyBoolean(), any()))
                .thenReturn(new JobCreatedResponse("job-1", "PENDING_APPROVAL", Instant.parse("2026-11-08T11:00:00Z")));

        mvc.perform(post("/api/jobs").with(as("rec-1", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JOB))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobId").value("job-1"))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
    }

    @Test
    void studentCannotCreateAJob() throws Exception {
        mvc.perform(post("/api/jobs").with(as("student-1", "ROLE_STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JOB))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotCreateAJob() throws Exception {
        mvc.perform(post("/api/jobs").contentType(MediaType.APPLICATION_JSON).content(VALID_JOB))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJobIsABadRequest() throws Exception {
        mvc.perform(post("/api/jobs").with(as("rec-1", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentCanReadTheSkillGapOfAnOffer() throws Exception {
        when(skillGapService.analyse("job-1", "student-1")).thenReturn(new com.skillquest.jobboard.dto.Dtos.SkillGapResponse(
                "job-1", "Dev Backend", 40, 300, 1000, false, List.of("Java"),
                List.of(new com.skillquest.jobboard.dto.Dtos.MissingSkill("Docker", List.of(
                        new com.skillquest.jobboard.dto.Dtos.CourseSuggestion("crs-1", "Docker pour les devs",
                                "INTERMEDIATE", 6, 360, List.of("Docker"))))),
                true));

        mvc.perform(get("/api/jobs/job-1/skill-gap").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchedSkills[0]").value("Java"))
                .andExpect(jsonPath("$.missingSkills[0].skill").value("Docker"))
                .andExpect(jsonPath("$.missingSkills[0].courses[0].title").value("Docker pour les devs"))
                .andExpect(jsonPath("$.coursesAvailable").value(true));
    }

    @Test
    void skillGapRequiresAStudent() throws Exception {
        mvc.perform(get("/api/jobs/job-1/skill-gap")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/jobs/job-1/skill-gap").with(as("rec-1", "ROLE_RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/job-1/skill-gap").with(as("admin-1", "ROLE_ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void aDeadlineInThePastIsRejectedAndAFutureOneAccepted() throws Exception {
        String past = VALID_JOB.replace("\"description\"", "\"applicationDeadline\":\"2020-01-01\",\"description\"");
        String future = VALID_JOB.replace("\"description\"", "\"applicationDeadline\":\"2999-01-01\",\"description\"");
        when(jobService.create(anyString(), anyBoolean(), any()))
                .thenReturn(new JobCreatedResponse("job-1", "PENDING_APPROVAL", Instant.parse("2026-11-08T11:00:00Z")));

        mvc.perform(post("/api/jobs").with(as("rec-1", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON).content(past))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/jobs").with(as("rec-1", "ROLE_RECRUITER"))
                        .contentType(MediaType.APPLICATION_JSON).content(future))
                .andExpect(status().isCreated());
    }

    @Test
    void studentCanApply() throws Exception {
        when(applicationService.apply("job-1", "student-1"))
                .thenReturn(new ApplyResponse("app-1", "job-1", "student-1", ApplicationStatus.UNDER_REVIEW, 92));

        mvc.perform(post("/api/jobs/job-1/apply").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationId").value("app-1"))
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.matchingScore").value(92));
    }

    @Test
    void recruiterCannotApply() throws Exception {
        mvc.perform(post("/api/jobs/job-1/apply").with(as("rec-1", "ROLE_RECRUITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void applyErrorsAreMappedToHttpStatuses() throws Exception {
        when(applicationService.apply("dup", "student-1")).thenThrow(new ConflictException("déjà postulé"));
        when(applicationService.apply("poor", "student-1")).thenThrow(new EligibilityNotMetException("XP insuffisante"));
        when(applicationService.apply("down", "student-1")).thenThrow(new GamificationUnavailableException("down", null));

        mvc.perform(post("/api/jobs/dup/apply").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/jobs/poor/apply").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/jobs/down/apply").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void studentCannotCloseAJobOrListApplications() throws Exception {
        mvc.perform(patch("/api/jobs/job-1/close").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/job-1/applications").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void recruiterCannotManageTheOffersThemselves() throws Exception {
        var recruiter = as("rec-1", "ROLE_RECRUITER");
        mvc.perform(patch("/api/jobs/job-1/close").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/reopen").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/approve").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/reject").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/review").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(put("/api/jobs/job-1").with(recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JOB)).andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(jobService, applicationService);
        // (voir recruiterManagesTheApplicationsOfHisOwnOffers pour les candidatures)
    }

    @Test
    void adminReviewsAcceptsAndRejects() throws Exception {
        var admin = as("admin-1", "ROLE_ADMIN");
        when(jobService.listForReview(com.skillquest.jobboard.domain.ModerationStatus.PENDING))
                .thenReturn(List.of(sampleJob(false)));
        when(jobService.approve("job-1")).thenReturn(sampleJob(true));
        when(jobService.reject("job-1", "Incomplète")).thenReturn(sampleJob(false));
        when(jobService.reject("job-1", null)).thenReturn(sampleJob(false));

        mvc.perform(get("/api/jobs/review?status=PENDING").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value("job-1"));
        mvc.perform(patch("/api/jobs/job-1/approve").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.open").value(true));
        mvc.perform(patch("/api/jobs/job-1/reject").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Incomplète\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/jobs/job-1/reject").with(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/jobs/review")).andExpect(status().isUnauthorized());
    }

    @Test
    void recruiterSeesHisOwnJobs() throws Exception {
        when(jobService.listMine("rec-1")).thenReturn(List.of());

        mvc.perform(get("/api/jobs/mine").with(as("rec-1", "ROLE_RECRUITER"))).andExpect(status().isOk());
        org.mockito.Mockito.verify(jobService).listMine("rec-1");
    }

    @Test
    void mineIsReservedToRecruiters() throws Exception {
        mvc.perform(get("/api/jobs/mine").with(as("student-1", "ROLE_STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void webPageIsPublicButApiStillProtected() throws Exception {
        // La page web du module est publique (aucun token), l'API reste protégée
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        mvc.perform(get("/api/unknown")).andExpect(status().isUnauthorized());
    }

    private static JobResponse sampleJob(boolean open) {
        return new JobResponse("job-1", "rec-1", "TechScale", "Dev Backend", "desc", "Paris", ContractType.CDI,
                List.of("Java"), 0, open, Instant.parse("2026-12-06T10:00:00Z"),
                com.skillquest.jobboard.domain.ModerationStatus.APPROVED, null);
    }

    @Test
    void statsAreReservedToTheAdmin() throws Exception {
        when(applicationService.statsFor("admin-1")).thenReturn(new RecruiterStatsResponse(2, 1, 3,
                java.util.Map.of(ApplicationStatus.UNDER_REVIEW, 3L), 72,
                java.util.Map.of("80-100", 3L),
                List.of(new com.skillquest.jobboard.dto.Dtos.JobStats("job-1", "Dev Backend", true, 3, 72, 1)),
                List.of(new com.skillquest.jobboard.dto.Dtos.SkillCount("Java", 2))));

        mvc.perform(get("/api/jobs/stats").with(as("admin-1", "ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openJobs").value(2))
                .andExpect(jsonPath("$.totalApplications").value(3))
                .andExpect(jsonPath("$.averageMatchingScore").value(72))
                .andExpect(jsonPath("$.scoreDistribution['80-100']").value(3))
                .andExpect(jsonPath("$.perJob[0].jobTitle").value("Dev Backend"))
                .andExpect(jsonPath("$.perJob[0].shortlisted").value(1))
                .andExpect(jsonPath("$.topSkills[0].skill").value("Java"));
        mvc.perform(get("/api/jobs/stats").with(as("student-1", "ROLE_STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/stats").with(as("rec-1", "ROLE_RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void platformStatsAreVisibleToTheAdminOnly() throws Exception {
        when(platformStatsService.overview()).thenReturn(new com.skillquest.jobboard.dto.Dtos.PlatformStatsResponse(
                10, 6, 40, 8, 20, 71,
                List.of(new com.skillquest.jobboard.dto.Dtos.RankedJob("job-1", "Dev Backend", "TechScale", true, 12, 5, 4, 77)),
                List.of(new com.skillquest.jobboard.dto.Dtos.RankedCompany("TechScale", 3, 20, 5)),
                List.of(new com.skillquest.jobboard.dto.Dtos.SkillCount("Java", 7))));

        mvc.perform(get("/api/jobs/stats/overview").with(as("admin-1", "ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRecruited").value(8))
                .andExpect(jsonPath("$.recruitmentRate").value(20))
                .andExpect(jsonPath("$.topRecruitedJobs[0].jobTitle").value("Dev Backend"))
                .andExpect(jsonPath("$.topRecruitedJobs[0].recruited").value(4))
                .andExpect(jsonPath("$.topCompanies[0].companyName").value("TechScale"))
                .andExpect(jsonPath("$.topSkills[0].skill").value("Java"));
        for (String role : new String[] { "ROLE_STUDENT", "ROLE_RECRUITER" }) {
            mvc.perform(get("/api/jobs/stats/overview").with(as("user-1", role))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/jobs/stats/overview")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentSeesHisApplicationsAndOthersDoNot() throws Exception {
        when(applicationService.listMine("student-1")).thenReturn(List.of(new MyApplicationResponse("app-1", "job-1",
                "Dev Backend", "TechScale", "Paris", true, ApplicationStatus.INTERVIEW, 88, Instant.parse("2026-12-06T10:00:00Z"))));

        mvc.perform(get("/api/jobs/applications/mine").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobTitle").value("Dev Backend"))
                .andExpect(jsonPath("$[0].status").value("INTERVIEW"));
        mvc.perform(get("/api/jobs/applications/mine").with(as("rec-1", "ROLE_RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/applications/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentCanWithdrawButRecruiterCannot() throws Exception {
        when(applicationService.withdraw("app-1", "student-1")).thenReturn(new MyApplicationResponse("app-1", "job-1",
                "Dev Backend", "TechScale", "Paris", true, ApplicationStatus.WITHDRAWN, 88, Instant.parse("2026-12-06T10:00:00Z")));

        mvc.perform(delete("/api/jobs/applications/app-1").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));
        mvc.perform(delete("/api/jobs/applications/app-1").with(as("rec-1", "ROLE_RECRUITER"))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/jobs/applications/app-1")).andExpect(status().isUnauthorized());
    }

    @Test
    void withdrawingADecidedApplicationIsAConflict() throws Exception {
        when(applicationService.withdraw("app-9", "student-1")).thenThrow(new ConflictException("décision déjà prise"));

        mvc.perform(delete("/api/jobs/applications/app-9").with(as("student-1", "ROLE_STUDENT")))
                .andExpect(status().isConflict());
    }

    @Test
    void adminCanUpdateAndReopenButStudentCannot() throws Exception {
        when(jobService.update(anyString(), anyString(), anyBoolean(), any())).thenReturn(sampleJob(true));
        when(jobService.reopen("job-1", "admin-1", true)).thenReturn(sampleJob(true));

        mvc.perform(put("/api/jobs/job-1").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JOB))
                .andExpect(status().isOk()).andExpect(jsonPath("$.jobTitle").value("Dev Backend"));
        mvc.perform(patch("/api/jobs/job-1/reopen").with(as("admin-1", "ROLE_ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.open").value(true));

        mvc.perform(put("/api/jobs/job-1").with(as("student-1", "ROLE_STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_JOB)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/reopen").with(as("student-1", "ROLE_STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/jobs/job-1").contentType(MediaType.APPLICATION_JSON).content(VALID_JOB))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void updateValidatesTheBodyAndSkillLimits() throws Exception {
        String tooManySkills = "[" + String.join(",", java.util.Collections.nCopies(21, "\"Java\"")) + "]";
        String body = VALID_JOB.replace("[\"Java\",\"Spring Boot\"]", tooManySkills);

        mvc.perform(put("/api/jobs/job-1").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/jobs/job-1").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void statusUpdateConflictsAndBadRequestsAreMapped() throws Exception {
        when(applicationService.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, null, null, "admin-1", true))
                .thenThrow(new ConflictException("candidature retirée"));
        when(applicationService.updateStatus("job-1", "app-1", ApplicationStatus.WITHDRAWN, null, null, "admin-1", true))
                .thenThrow(new com.skillquest.jobboard.exception.BadRequestException("réservé au candidat"));

        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"WITHDRAWN\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(as("admin-1", "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"NOT_A_STATUS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aDatabaseOutageIsReportedAs503WithoutTechnicalDetails() throws Exception {
        when(jobService.search(any(), any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("mongodb://root:secret@localhost timed out"));

        mvc.perform(get("/api/jobs"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
    }

    @Test
    void anUnexpectedErrorBecomesAJson500WithoutLeakingDetails() throws Exception {
        when(jobService.get("boom", null, false)).thenThrow(new IllegalStateException("NullPointer dans MaClasseInterne"));

        mvc.perform(get("/api/jobs/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Erreur interne du serveur"));
    }

    @Test
    void unknownRoutesKeepTheirNormalStatus() throws Exception {
        mvc.perform(post("/api/jobs/job-1").with(as("admin-1", "ROLE_ADMIN"))).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void adminIsRecognisedAsAdmin() throws Exception {
        when(applicationService.listForJob(anyString(), anyString(), anyBoolean())).thenReturn(List.of());

        mvc.perform(get("/api/jobs/job-1/applications").with(as("admin-1", "ROLE_ADMIN")))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(applicationService).listForJob("job-1", "admin-1", true);
    }

    @Test
    void recruiterManagesTheApplicationsOfHisOwnOffers() throws Exception {
        var recruiter = as("rec-1", "ROLE_RECRUITER");
        when(applicationService.listForJob("job-1", "rec-1", false)).thenReturn(List.of());
        when(applicationService.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, null, null, "rec-1", false))
                .thenReturn(new com.skillquest.jobboard.dto.Dtos.ApplicationResponse("app-1", "job-1", "cand-1",
                        ApplicationStatus.INTERVIEW, 450, List.of(), 80, Instant.parse("2026-12-21T10:00:00Z")));

        mvc.perform(get("/api/jobs/job-1/applications").with(recruiter)).andExpect(status().isOk());
        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INTERVIEW"));
        org.mockito.Mockito.verify(applicationService).listForJob("job-1", "rec-1", false);
    }

    @Test
    void recruiterCanSendAnInterviewDateAndPlaceWithTheStatus() throws Exception {
        var recruiter = as("rec-1", "ROLE_RECRUITER");
        Instant at = Instant.parse("2027-01-15T09:30:00Z");
        when(applicationService.updateStatus("job-1", "app-1", ApplicationStatus.INTERVIEW, at, "Salle 4", "rec-1", false))
                .thenReturn(new com.skillquest.jobboard.dto.Dtos.ApplicationResponse("app-1", "job-1", "cand-1",
                        ApplicationStatus.INTERVIEW, 450, List.of(), 80, Instant.parse("2026-12-21T10:00:00Z"), at, "Salle 4"));

        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(recruiter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INTERVIEW\",\"interviewAt\":\"2027-01-15T09:30:00Z\",\"interviewLocation\":\"Salle 4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interviewAt").value("2027-01-15T09:30:00Z"))
                .andExpect(jsonPath("$.interviewLocation").value("Salle 4"));
    }

    @Test
    void recruiterSeesTheTalentPoolOfHisOffersAndInvitesStudentsButAStudentCannot() throws Exception {
        var recruiter = as("rec-1", "ROLE_RECRUITER");
        var student = as("stu-1", "ROLE_STUDENT");
        when(talentPoolService.findTalents("job-1", "rec-1", false))
                .thenReturn(new com.skillquest.jobboard.dto.Dtos.TalentPoolResponse("job-1", "Dev", 3, List.of()));
        when(talentPoolService.invite("job-1", "stu-1", "rec-1", false))
                .thenReturn(new com.skillquest.jobboard.dto.Dtos.InvitationResponse("job-1", "stu-1", "Sarra", Instant.parse("2026-12-21T10:00:00Z")));

        mvc.perform(get("/api/jobs/job-1/talents").with(recruiter))
                .andExpect(status().isOk()).andExpect(jsonPath("$.examined").value(3));
        mvc.perform(post("/api/jobs/job-1/talents/stu-1/invite").with(recruiter))
                .andExpect(status().isOk()).andExpect(jsonPath("$.candidateName").value("Sarra"));
        mvc.perform(get("/api/jobs/job-1/talents").with(student)).andExpect(status().isForbidden());
        mvc.perform(post("/api/jobs/job-1/talents/stu-1/invite").with(student)).andExpect(status().isForbidden());
        mvc.perform(get("/api/jobs/job-1/talents")).andExpect(status().isUnauthorized());
    }

    @Test
    void recruiterCannotTouchTheApplicationsOfAnotherRecruitersOffer() throws Exception {
        var recruiter = as("rec-2", "ROLE_RECRUITER");
        when(applicationService.listForJob("job-1", "rec-2", false))
                .thenThrow(new com.skillquest.jobboard.exception.ForbiddenException("Cette offre appartient à un autre recruteur"));
        when(applicationService.updateStatus("job-1", "app-1", ApplicationStatus.REJECTED, null, null, "rec-2", false))
                .thenThrow(new com.skillquest.jobboard.exception.ForbiddenException("Cette offre appartient à un autre recruteur"));

        mvc.perform(get("/api/jobs/job-1/applications").with(recruiter)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(recruiter)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aStudentCannotListOrDecideOnApplications() throws Exception {
        var student = as("student-1", "ROLE_STUDENT");
        mvc.perform(get("/api/jobs/job-1/applications").with(student)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/jobs/job-1/applications/app-1/status").with(student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isForbidden());
    }
}
