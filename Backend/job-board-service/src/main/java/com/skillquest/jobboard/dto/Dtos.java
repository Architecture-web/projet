package com.skillquest.jobboard.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;
import com.skillquest.jobboard.domain.WorkMode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Contrats JSON exposés par l'API REST. */
public final class Dtos {

    private Dtos() {
    }

    /** Corps de {@code POST /api/jobs}. */
    public record CreateJobRequest(
            @NotBlank(message = "title is required") @Size(max = 200) String title,
            @NotBlank(message = "companyName is required") @Size(max = 200) String companyName,
            @NotBlank(message = "location is required") @Size(max = 200) String location,
            /* Facultatif : CDI par défaut. */
            ContractType contractType,
            @NotEmpty(message = "requiredSkills must contain at least one skill")
            @Size(max = 20, message = "requiredSkills cannot contain more than 20 skills")
            List<@NotBlank(message = "a skill cannot be blank") @Size(max = 50, message = "a skill cannot exceed 50 characters") String> requiredSkills,
            @PositiveOrZero(message = "minimumXP must be >= 0") Integer minimumXP,
            @NotBlank(message = "description is required") @Size(max = 5000) String description,
            /* Facultatif : dernier jour pour postuler (AAAA-MM-JJ). Le lendemain, l'offre se ferme toute seule. */
            @FutureOrPresent(message = "la date limite ne peut pas être dans le passé") LocalDate applicationDeadline,
            /* Facultatif : sur place par défaut (ON_SITE, HYBRID ou REMOTE). */
            WorkMode workMode,
            /* Facultatif : position choisie sur la carte par le recruteur ; sinon le lieu est géocodé. */
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude) {

        /** Offre sans position choisie sur la carte. */
        public CreateJobRequest(String title, String companyName, String location, ContractType contractType,
                                List<String> requiredSkills, Integer minimumXP, String description,
                                LocalDate applicationDeadline, WorkMode workMode) {
            this(title, companyName, location, contractType, requiredSkills, minimumXP, description,
                    applicationDeadline, workMode, null, null);
        }

        /** Offre sans mode de travail précisé (sur place). */
        public CreateJobRequest(String title, String companyName, String location, ContractType contractType,
                                List<String> requiredSkills, Integer minimumXP, String description,
                                LocalDate applicationDeadline) {
            this(title, companyName, location, contractType, requiredSkills, minimumXP, description,
                    applicationDeadline, null);
        }

        /** Offre sans date limite. */
        public CreateJobRequest(String title, String companyName, String location, ContractType contractType,
                                List<String> requiredSkills, Integer minimumXP, String description) {
            this(title, companyName, location, contractType, requiredSkills, minimumXP, description, null, null);
        }
    }

    /** Réponse de {@code POST /api/jobs}. */
    public record JobCreatedResponse(String jobId, String status, Instant createdAt) {
    }

    /**
     * {@code applicationDeadline} : dernier jour pour postuler (absent si l'offre n'a pas de date limite).
     * {@code daysLeft} : jours restants jusqu'à cette date (0 = dernier jour, négatif = dépassée).
     * {@code latitude}/{@code longitude} : position du lieu pour la carte (absentes si le lieu est introuvable).
     */
    public record JobResponse(String id, String recruiterId, String companyName, String jobTitle,
                              String description, String location, ContractType contractType,
                              List<String> requiredSkills, Integer minimumRequiredXP, boolean open,
                              Instant postedAt, ModerationStatus moderationStatus, String rejectionReason,
                              LocalDate applicationDeadline, Integer daysLeft, WorkMode workMode,
                              Double latitude, Double longitude) {

        /** Réponse sans position sur la carte. */
        public JobResponse(String id, String recruiterId, String companyName, String jobTitle,
                           String description, String location, ContractType contractType,
                           List<String> requiredSkills, Integer minimumRequiredXP, boolean open,
                           Instant postedAt, ModerationStatus moderationStatus, String rejectionReason,
                           LocalDate applicationDeadline, Integer daysLeft, WorkMode workMode) {
            this(id, recruiterId, companyName, jobTitle, description, location, contractType, requiredSkills,
                    minimumRequiredXP, open, postedAt, moderationStatus, rejectionReason, applicationDeadline,
                    daysLeft, workMode, null, null);
        }

        /** Réponse avec date limite, sans mode de travail (sur place). */
        public JobResponse(String id, String recruiterId, String companyName, String jobTitle,
                           String description, String location, ContractType contractType,
                           List<String> requiredSkills, Integer minimumRequiredXP, boolean open,
                           Instant postedAt, ModerationStatus moderationStatus, String rejectionReason,
                           LocalDate applicationDeadline, Integer daysLeft) {
            this(id, recruiterId, companyName, jobTitle, description, location, contractType, requiredSkills,
                    minimumRequiredXP, open, postedAt, moderationStatus, rejectionReason, applicationDeadline,
                    daysLeft, WorkMode.ON_SITE, null, null);
        }

        /** Réponse sans date limite. */
        public JobResponse(String id, String recruiterId, String companyName, String jobTitle,
                           String description, String location, ContractType contractType,
                           List<String> requiredSkills, Integer minimumRequiredXP, boolean open,
                           Instant postedAt, ModerationStatus moderationStatus, String rejectionReason) {
            this(id, recruiterId, companyName, jobTitle, description, location, contractType, requiredSkills,
                    minimumRequiredXP, open, postedAt, moderationStatus, rejectionReason, null, null);
        }

        public static JobResponse from(JobPosting job) {
            LocalDate deadline = job.getApplicationDeadline();
            Integer daysLeft = deadline == null ? null
                    : (int) ChronoUnit.DAYS.between(LocalDate.now(), deadline);
            return new JobResponse(job.getId(), job.getRecruiterId(), job.getCompanyName(), job.getJobTitle(),
                    job.getDescription(), job.getLocation(), job.getContractType(), job.getRequiredSkills(),
                    job.getMinimumRequiredXP(), job.isOpen(), job.getPostedAt(), job.getModeration(),
                    job.getRejectionReason(), deadline, daysLeft, job.getWorkMode(),
                    job.getLatitude(), job.getLongitude());
        }
    }

    /**
     * Écart entre le profil d'un étudiant et une offre : compétences déjà validées, compétences manquantes et,
     * pour chacune, les cours proposés par course-service. {@code coursesAvailable} est faux quand ce service ne
     * répond pas : l'écart de compétences reste alors fourni, sans suggestion de cours.
     */
    public record SkillGapResponse(String jobId, String jobTitle, int matchingScore, int currentXP, int requiredXP,
                                   boolean meetsMinimumXP, List<String> matchedSkills,
                                   List<MissingSkill> missingSkills, boolean coursesAvailable) {
    }

    /** Une compétence demandée que l'étudiant n'a pas encore validée, avec les cours qui l'enseignent. */
    public record MissingSkill(String skill, List<CourseSuggestion> courses) {
    }

    /** Un cours de course-service qui permet d'acquérir une compétence. */
    public record CourseSuggestion(String id, String title, String difficulty, Integer modulesCount,
                                   Integer totalDurationMinutes, List<String> tags) {
    }

    /**
     * Un étudiant du vivier de talents d'une offre. L'adresse e-mail n'est jamais exposée : le recruteur
     * contacte l'étudiant par l'invitation de la plateforme.
     */
    public record TalentResponse(String candidateId, String fullName, int totalXP, int level, int matchingScore,
                                 List<String> matchedSkills, List<String> missingSkills, List<String> verifiedBadges,
                                 boolean invited, String applicationStatus) {
    }

    /** Vivier de talents d'une offre : {@code examined} étudiants du classement ont été examinés. */
    public record TalentPoolResponse(String jobId, String jobTitle, int examined, List<TalentResponse> talents) {
    }

    /** Réponse à une invitation envoyée à un étudiant du vivier. */
    public record InvitationResponse(String jobId, String candidateId, String candidateName, Instant invitedAt) {
    }

    /** Corps facultatif de {@code PATCH /api/jobs/{id}/reject}. */
    public record RejectJobRequest(@Size(max = 500) String reason) {
    }

    /** Offre recommandée avec son score de compatibilité. */
    public record MatchedJobResponse(JobResponse job, int matchingScore, int matchedSkills) {
    }

    /** Réponse de {@code POST /api/jobs/{id}/apply}. */
    public record ApplyResponse(String applicationId, String jobId, String applicantId,
                                ApplicationStatus status, int matchingScore) {

        public static ApplyResponse from(JobApplication application) {
            return new ApplyResponse(application.getId(), application.getJobPostingId(),
                    application.getCandidateId(), application.getStatus(), application.getMatchingScore());
        }
    }

    /** Vue détaillée d'une candidature (côté recruteur). */
    public record ApplicationResponse(String id, String jobPostingId, String candidateId,
                                      ApplicationStatus status, Integer verifiedCandidateXP,
                                      List<String> verifiedBadges, Integer matchingScore,
                                      Instant appliedAt,
                                      Instant interviewAt, String interviewLocation) {

        /** Sans entretien planifié. */
        public ApplicationResponse(String id, String jobPostingId, String candidateId,
                                   ApplicationStatus status, Integer verifiedCandidateXP,
                                   List<String> verifiedBadges, Integer matchingScore, Instant appliedAt) {
            this(id, jobPostingId, candidateId, status, verifiedCandidateXP, verifiedBadges, matchingScore,
                    appliedAt, null, null);
        }

        public static ApplicationResponse from(JobApplication application) {
            return new ApplicationResponse(application.getId(), application.getJobPostingId(),
                    application.getCandidateId(), application.getStatus(),
                    application.getVerifiedCandidateXP(), application.getVerifiedBadges(),
                    application.getMatchingScore(), application.getAppliedAt(),
                    application.getInterviewAt(), application.getInterviewLocation());
        }
    }

    /**
     * Candidature vue par le candidat, avec un résumé de l'offre. {@code updatedAt} est la date du dernier
     * changement de statut (la date de candidature tant que rien n'a changé).
     */
    public record MyApplicationResponse(String applicationId, String jobId, String jobTitle, String companyName,
                                        String location, boolean jobOpen, ApplicationStatus status,
                                        Integer matchingScore, Instant appliedAt, ContractType contractType,
                                        WorkMode workMode, Instant updatedAt,
                                        Instant interviewAt, String interviewLocation) {

        /** Sans entretien planifié. */
        public MyApplicationResponse(String applicationId, String jobId, String jobTitle, String companyName,
                                     String location, boolean jobOpen, ApplicationStatus status,
                                     Integer matchingScore, Instant appliedAt, ContractType contractType,
                                     WorkMode workMode, Instant updatedAt) {
            this(applicationId, jobId, jobTitle, companyName, location, jobOpen, status, matchingScore, appliedAt,
                    contractType, workMode, updatedAt, null, null);
        }

        /** Sans type de contrat, mode de travail ni date de mise à jour. */
        public MyApplicationResponse(String applicationId, String jobId, String jobTitle, String companyName,
                                     String location, boolean jobOpen, ApplicationStatus status,
                                     Integer matchingScore, Instant appliedAt) {
            this(applicationId, jobId, jobTitle, companyName, location, jobOpen, status, matchingScore, appliedAt,
                    null, null, appliedAt, null, null);
        }

        public static MyApplicationResponse of(JobApplication application, JobPosting job) {
            return new MyApplicationResponse(application.getId(), application.getJobPostingId(),
                    job == null ? "(offre supprimée)" : job.getJobTitle(),
                    job == null ? "" : job.getCompanyName(),
                    job == null ? "" : job.getLocation(),
                    job != null && job.isOpen(), application.getStatus(),
                    application.getMatchingScore(), application.getAppliedAt(),
                    job == null ? null : job.getContractType(),
                    job == null ? null : job.getWorkMode(),
                    application.getUpdatedAt(),
                    application.getInterviewAt(), application.getInterviewLocation());
        }
    }

    /**
     * Corps de {@code PATCH /api/jobs/{id}/applications/{applicationId}/status}. {@code interviewAt} (date et heure,
     * dans le futur) et {@code interviewLocation} (adresse ou lien de visio) ne sont acceptés qu avec le statut
     * INTERVIEW ; l étudiant les reçoit par e-mail avec un lien Google Calendar.
     */
    public record UpdateStatusRequest(@NotNull(message = "status is required") ApplicationStatus status,
                                        Instant interviewAt,
                                        @Size(max = 200) String interviewLocation) {

        public UpdateStatusRequest(ApplicationStatus status) {
            this(status, null, null);
        }
    }

    /**
     * Statistiques d'un recruteur sur ses offres et les candidatures reçues.
     * {@code scoreDistribution} répartit les scores en tranches « 0-49 », « 50-79 » et « 80-100 » (candidatures
     * retirées exclues) ; {@code perJob} détaille chaque offre ; {@code topSkills} classe les compétences les
     * plus demandées dans ses offres.
     */
    public record RecruiterStatsResponse(long openJobs, long closedJobs, long totalApplications,
                                         Map<ApplicationStatus, Long> applicationsByStatus,
                                         Integer averageMatchingScore,
                                         Map<String, Long> scoreDistribution,
                                         List<JobStats> perJob,
                                         List<SkillCount> topSkills) {
    }

    /**
     * Statistiques de toute la plateforme (toutes offres et tous recruteurs confondus, sans donnée personnelle).
     * Un candidat « recruté » est un candidat dont la candidature est au statut ACCEPTED ; les candidatures
     * retirées sont ignorées partout. {@code recruitmentRate} est le pourcentage de recrutés parmi les candidatures.
     */
    public record PlatformStatsResponse(long totalJobs, long openJobs, long totalApplications, long totalRecruited,
                                        Integer recruitmentRate, Integer averageMatchingScore,
                                        List<RankedJob> topRecruitedJobs, List<RankedCompany> topCompanies,
                                        List<SkillCount> topSkills) {
    }

    /** Une offre dans le classement : candidatures, candidats retenus (entretien ou accepté) et recrutés. */
    public record RankedJob(String jobId, String jobTitle, String companyName, boolean open, long applications,
                            long shortlisted, long recruited, Integer averageMatchingScore) {
    }

    /** Une entreprise dans le classement des recrutements. */
    public record RankedCompany(String companyName, long jobs, long applications, long recruited) {
    }

    /** Résultats d'une offre : candidatures reçues, compatibilité moyenne, candidats retenus (entretien ou accepté). */
    public record JobStats(String jobId, String jobTitle, boolean open, long applications,
                           Integer averageMatchingScore, long shortlisted) {
    }

    /** Nombre d'offres du recruteur qui demandent une compétence. */
    public record SkillCount(String skill, long jobs) {
    }

    /** Page de résultats. */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    }
}
