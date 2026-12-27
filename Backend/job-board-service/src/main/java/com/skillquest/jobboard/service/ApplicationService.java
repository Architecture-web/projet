package com.skillquest.jobboard.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.dto.Dtos.ApplicationResponse;
import com.skillquest.jobboard.dto.Dtos.ApplyResponse;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.JobStats;
import com.skillquest.jobboard.dto.Dtos.SkillCount;
import com.skillquest.jobboard.dto.Dtos.MyApplicationResponse;
import com.skillquest.jobboard.dto.Dtos.RecruiterStatsResponse;
import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.EligibilityNotMetException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.messaging.JobApplicationStatusChangedEvent;
import com.skillquest.jobboard.messaging.JobApplicationSubmittedEvent;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.repository.JobApplicationRepository;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class ApplicationService {

    private final JobService jobService;
    private final ProfileService profiles;
    private final JobApplicationRepository applications;
    private final JobEventPublisher publisher;
    private final AuthClient auth;

    public ApplicationService(JobService jobService, ProfileService profiles,
                              JobApplicationRepository applications, JobEventPublisher publisher,
                              AuthClient auth) {
        this.jobService = jobService;
        this.profiles = profiles;
        this.applications = applications;
        this.publisher = publisher;
        this.auth = auth;
    }

    /**
     * Événement de changement de statut décidé par le recruteur : il porte l'adresse e-mail du candidat (lue
     * auprès de auth-service) pour que notification-service puisse le prévenir. Si auth-service ne répond pas,
     * l'événement part quand même, sans adresse : le changement de statut n'échoue jamais pour cette raison.
     */
    private JobApplicationStatusChangedEvent statusEventForCandidate(JobApplication saved, JobPosting job,
                                                                     ApplicationStatus previous) {
        Optional<UserSummary> candidate = auth.getUser(saved.getCandidateId());
        return JobApplicationStatusChangedEvent.of(saved, job, previous,
                candidate.map(UserSummary::email).orElse(null),
                candidate.map(UserSummary::displayName).orElse(null));
    }

    /**
     * Postuler à une offre : vérifie en direct le profil du candidat auprès de gamification-service,
     * calcule le score de matching, enregistre la candidature puis publie l'événement.
     */
    public ApplyResponse apply(String jobId, String candidateId) {
        JobPosting job = jobService.getEntity(jobId);
        if (!job.isPublished()) {
            throw new ResourceNotFoundException("Offre introuvable : " + jobId);
        }
        if (!job.isOpen()) {
            throw new ConflictException("Cette offre est fermée");
        }
        if (job.isExpired(LocalDate.now())) {
            throw new ConflictException("La date limite de candidature de cette offre est dépassée");
        }
        if (applications.existsByJobPostingIdAndCandidateId(jobId, candidateId)) {
            throw new ConflictException("Vous avez déjà postulé à cette offre");
        }

        CandidateMatchingProfile profile = profiles.fetchLive(candidateId);
        if (!profile.meetsMinimumXP(job)) {
            throw new EligibilityNotMetException("XP insuffisante : " + profile.getTotalXP()
                    + " XP validés, " + job.getMinimumRequiredXP() + " XP exigés");
        }

        JobApplication application = new JobApplication(jobId, candidateId, profile.getTotalXP(),
                profile.getVerifiedBadges(), profile.calculateMatch(job));
        JobApplication saved;
        try {
            saved = applications.save(application);
        } catch (DuplicateKeyException ex) {
            // Deux requêtes concurrentes : l'index unique (offre, candidat) a départagé.
            throw new ConflictException("Vous avez déjà postulé à cette offre");
        }

        Optional<UserSummary> recruiter = auth.getUser(job.getRecruiterId());
        publisher.publishApplicationSubmitted(JobApplicationSubmittedEvent.of(saved, job,
                recruiter.map(UserSummary::email).orElse(null),
                recruiter.map(UserSummary::displayName).orElse(null),
                auth.getUser(candidateId).map(UserSummary::displayName).orElse(null)));
        return ApplyResponse.from(saved);
    }

    /** Candidatures reçues par une offre, les mieux notées d'abord (recruteur propriétaire ou admin). */
    public List<ApplicationResponse> listForJob(String jobId, String requesterId, boolean admin) {
        JobPosting job = jobService.getEntity(jobId);
        jobService.assertCanManage(job, requesterId, admin);
        return applications.findByJobPostingIdOrderByMatchingScoreDesc(jobId).stream()
                .map(ApplicationResponse::from)
                .toList();
    }

    public ApplicationResponse updateStatus(String jobId, String applicationId, ApplicationStatus newStatus,
                                            String requesterId, boolean admin) {
        return updateStatus(jobId, applicationId, newStatus, null, null, requesterId, admin);
    }

    /**
     * Change le statut d'une candidature ; avec INTERVIEW, le recruteur peut fixer la date et le lieu de l'entretien.
     * Le candidat est prévenu (événement) quand le statut change ou quand l'entretien est déplacé.
     */
    public ApplicationResponse updateStatus(String jobId, String applicationId, ApplicationStatus newStatus,
                                            Instant interviewAt, String interviewLocation,
                                            String requesterId, boolean admin) {
        JobPosting job = jobService.getEntity(jobId);
        jobService.assertCanManage(job, requesterId, admin);
        if (newStatus == ApplicationStatus.WITHDRAWN) {
            throw new BadRequestException("Le statut WITHDRAWN est réservé au candidat qui retire sa candidature");
        }
        if ((interviewAt != null || interviewLocation != null) && newStatus != ApplicationStatus.INTERVIEW) {
            throw new BadRequestException("La date et le lieu d'entretien ne s'appliquent qu'au statut INTERVIEW");
        }
        if (interviewAt != null && !interviewAt.isAfter(Instant.now())) {
            throw new BadRequestException("La date de l'entretien doit être dans le futur");
        }

        JobApplication application = applications.findById(applicationId)
                .filter(a -> a.getJobPostingId().equals(jobId))
                .orElseThrow(() -> new ResourceNotFoundException("Candidature introuvable : " + applicationId));
        if (application.getStatus() == ApplicationStatus.WITHDRAWN) {
            throw new ConflictException("Cette candidature a été retirée par le candidat");
        }

        ApplicationStatus previous = application.getStatus();
        application.updateStatus(newStatus);
        boolean rescheduled = newStatus == ApplicationStatus.INTERVIEW
                && application.scheduleInterview(interviewAt, interviewLocation);
        JobApplication saved = applications.save(application);
        if (previous != newStatus || rescheduled) {
            publisher.publishStatusChanged(statusEventForCandidate(saved, job, previous));
        }
        return ApplicationResponse.from(saved);
    }

    /**
     * Statistiques du recruteur : offres ouvertes/fermées, candidatures par statut et compatibilité moyenne
     * (les candidatures retirées ne comptent pas dans la moyenne).
     */
    public RecruiterStatsResponse statsFor(String recruiterId) {
        List<JobResponse> mine = jobService.listMine(recruiterId);
        long open = mine.stream().filter(JobResponse::open).count();
        List<String> jobIds = mine.stream().map(JobResponse::id).toList();
        List<JobApplication> received = jobIds.isEmpty() ? List.of() : applications.findByJobPostingIdIn(jobIds);

        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            byStatus.put(status, 0L);
        }
        received.forEach(a -> byStatus.merge(a.getStatus(), 1L, Long::sum));

        Map<String, Long> distribution = new LinkedHashMap<>();
        distribution.put("0-49", 0L);
        distribution.put("50-79", 0L);
        distribution.put("80-100", 0L);
        received.stream().filter(ApplicationService::countsForScores).forEach(a -> {
            int score = a.getMatchingScore();
            distribution.merge(score >= 80 ? "80-100" : score >= 50 ? "50-79" : "0-49", 1L, Long::sum);
        });

        Map<String, List<JobApplication>> byJob = new HashMap<>();
        received.forEach(a -> byJob.computeIfAbsent(a.getJobPostingId(), k -> new ArrayList<>()).add(a));
        List<JobStats> perJob = mine.stream()
                .map(job -> {
                    List<JobApplication> apps = byJob.getOrDefault(job.id(), List.of());
                    long shortlisted = apps.stream().filter(a -> a.getStatus() == ApplicationStatus.INTERVIEW
                            || a.getStatus() == ApplicationStatus.ACCEPTED).count();
                    return new JobStats(job.id(), job.jobTitle(), job.open(), apps.size(), averageScore(apps), shortlisted);
                })
                .sorted(Comparator.comparingLong(JobStats::applications).reversed().thenComparing(JobStats::jobTitle))
                .toList();

        return new RecruiterStatsResponse(open, mine.size() - open, received.size(), byStatus,
                averageScore(received), distribution, perJob, topSkills(mine));
    }

    private static boolean countsForScores(JobApplication application) {
        return application.getStatus() != ApplicationStatus.WITHDRAWN && application.getMatchingScore() != null;
    }

    /** Compatibilité moyenne arrondie (candidatures retirées exclues), ou null s'il n'y en a aucune. */
    private static Integer averageScore(List<JobApplication> apps) {
        return apps.stream().filter(ApplicationService::countsForScores)
                .mapToInt(JobApplication::getMatchingScore).average()
                .stream().mapToObj(avg -> (int) Math.round(avg)).findFirst().orElse(null);
    }

    /** Compétences les plus demandées dans les offres du recruteur (sans tenir compte de la casse), 8 au maximum. */
    private static List<SkillCount> topSkills(List<JobResponse> jobs) {
        Map<String, String> display = new HashMap<>();
        Map<String, Long> counts = new HashMap<>();
        for (JobResponse job : jobs) {
            for (String skill : job.requiredSkills()) {
                String key = skill.trim().toLowerCase(java.util.Locale.ROOT);
                display.putIfAbsent(key, skill.trim());
                counts.merge(key, 1L, Long::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(8)
                .map(e -> new SkillCount(display.get(e.getKey()), e.getValue()))
                .toList();
    }

    /** Candidatures du candidat connecté, les plus récentes d'abord, avec un résumé de chaque offre. */
    public List<MyApplicationResponse> listMine(String candidateId) {
        List<JobApplication> mine = applications.findByCandidateIdOrderByAppliedAtDesc(candidateId);
        Map<String, JobPosting> jobsById = jobService.getEntities(
                mine.stream().map(JobApplication::getJobPostingId).distinct().toList());
        return mine.stream()
                .map(a -> MyApplicationResponse.of(a, jobsById.get(a.getJobPostingId())))
                .toList();
    }

    /**
     * Le candidat retire sa candidature. Impossible une fois la décision prise (acceptée ou refusée) ;
     * retirer deux fois est sans effet. Le recruteur est prévenu par un événement.
     */
    public MyApplicationResponse withdraw(String applicationId, String candidateId) {
        JobApplication application = applications.findById(applicationId)
                .filter(a -> a.getCandidateId().equals(candidateId))
                .orElseThrow(() -> new ResourceNotFoundException("Candidature introuvable : " + applicationId));
        JobPosting job = jobService.getEntity(application.getJobPostingId());

        ApplicationStatus previous = application.getStatus();
        if (previous == ApplicationStatus.WITHDRAWN) {
            return MyApplicationResponse.of(application, job);
        }
        if (previous == ApplicationStatus.ACCEPTED || previous == ApplicationStatus.REJECTED) {
            throw new ConflictException("Une décision a déjà été prise sur cette candidature : elle ne peut plus être retirée");
        }
        application.updateStatus(ApplicationStatus.WITHDRAWN);
        JobApplication saved = applications.save(application);
        publisher.publishStatusChanged(JobApplicationStatusChangedEvent.of(saved, job, previous));
        return MyApplicationResponse.of(saved, job);
    }
}
