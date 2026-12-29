package com.skillquest.jobboard.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobNotificationRecord;
import com.skillquest.jobboard.domain.TalentInvitation;
import com.skillquest.jobboard.domain.ContractType;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;
import com.skillquest.jobboard.domain.WorkMode;
import com.skillquest.jobboard.dto.Dtos.CreateJobRequest;
import com.skillquest.jobboard.dto.Dtos.JobCreatedResponse;
import com.skillquest.jobboard.dto.Dtos.JobResponse;
import com.skillquest.jobboard.dto.Dtos.MatchedJobResponse;
import com.skillquest.jobboard.dto.Dtos.PageResponse;
import com.skillquest.jobboard.exception.BadRequestException;
import com.skillquest.jobboard.exception.ConflictException;
import com.skillquest.jobboard.exception.ForbiddenException;
import com.skillquest.jobboard.exception.ResourceNotFoundException;
import com.skillquest.jobboard.notification.JobNotificationService;
import com.skillquest.jobboard.repository.JobPostingRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.stereotype.Service;

@Service
public class JobService {

    /** Longueur maximale d'un filtre de recherche (texte, compétence, ville). */
    static final int MAX_FILTER_LENGTH = 100;

    private final JobPostingRepository jobs;
    private final MongoTemplate mongoTemplate;
    private final ProfileService profiles;
    private final JobBoardProperties props;
    private final JobNotificationService notifications;

    public JobService(JobPostingRepository jobs, MongoTemplate mongoTemplate, ProfileService profiles,
                      JobBoardProperties props, JobNotificationService notifications) {
        this.jobs = jobs;
        this.mongoTemplate = mongoTemplate;
        this.profiles = profiles;
        this.props = props;
        this.notifications = notifications;
    }

    /**
     * Dépôt d'une offre. Celle d'un recruteur attend la décision d'un administrateur ; celle d'un administrateur
     * est publiée immédiatement.
     */
    public JobCreatedResponse create(String recruiterId, boolean admin, CreateJobRequest request) {
        ContractType contractType = request.contractType() == null ? ContractType.CDI : request.contractType();
        JobPosting job = new JobPosting(recruiterId, request.companyName().trim(), request.title().trim(),
                request.description().trim(), request.location().trim(), contractType,
                cleanSkills(request.requiredSkills()), request.minimumXP());
        job.setApplicationDeadline(request.applicationDeadline());
        job.setWorkMode(request.workMode());
        applyChosenPosition(job, request);
        if (!admin) {
            job.submitForReview();
        }
        JobPosting saved = jobs.save(job);
        if (saved.isPublished()) {
            // Prévient en arrière-plan les étudiants qui remplissent les règles de recrutement de cette offre
            notifications.notifyNewJobAsync(saved);
        }
        return new JobCreatedResponse(saved.getId(), saved.isPublished() ? "PUBLISHED" : "PENDING_APPROVAL",
                saved.getPostedAt());
    }

    /** Accepte une offre en attente (ou refusée auparavant) : elle est publiée et les étudiants sont prévenus. */
    public JobResponse approve(String jobId) {
        JobPosting job = getEntity(jobId);
        if (job.isPublished()) {
            throw new ConflictException("Cette offre est déjà acceptée");
        }
        if (job.isExpired(LocalDate.now())) {
            throw new ConflictException("La date limite de cette offre est dépassée : modifiez-la avant de l'accepter");
        }
        job.approve();
        JobPosting saved = jobs.save(job);
        notifications.notifyNewJobAsync(saved);
        notifications.notifyOfferReviewedAsync(saved);
        return JobResponse.from(saved);
    }

    /** Refuse une offre en attente. Pour retirer une offre déjà publiée, il faut la fermer. */
    public JobResponse reject(String jobId, String reason) {
        JobPosting job = getEntity(jobId);
        if (job.getModeration() != ModerationStatus.PENDING) {
            throw new ConflictException("Seule une offre en attente peut être refusée");
        }
        job.reject(hasText(reason) ? reason.trim() : null);
        JobPosting saved = jobs.save(job);
        notifications.notifyOfferReviewedAsync(saved);
        return JobResponse.from(saved);
    }

    /** Toutes les offres de la plateforme pour l'administrateur, éventuellement filtrées par décision. */
    public List<JobResponse> listForReview(ModerationStatus status) {
        return jobs.findAll(Sort.by(Sort.Direction.DESC, "postedAt")).stream()
                .filter(job -> status == null || job.getModeration() == status)
                .map(JobResponse::from)
                .toList();
    }

    public JobPosting getEntity(String jobId) {
        return jobs.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Offre introuvable : " + jobId));
    }

    /** Détail d'une offre. Une offre non acceptée n'est visible que par son auteur et l'administrateur. */
    public JobResponse get(String jobId, String requesterId, boolean admin) {
        JobPosting job = getEntity(jobId);
        if (!job.isPublished() && !admin && !job.getRecruiterId().equals(requesterId)) {
            throw new ResourceNotFoundException("Offre introuvable : " + jobId);
        }
        return JobResponse.from(job);
    }

    /**
     * Recherche paginée des offres ouvertes : texte libre (titre, description, entreprise),
     * compétence exacte, ville, type de contrat et mode de travail. Les plus récentes d'abord.
     */
    public PageResponse<JobResponse> search(String text, String skill, String location,
                                            ContractType contractType, int page, int size) {
        return search(text, skill, location, contractType, null, page, size);
    }

    public PageResponse<JobResponse> search(String text, String skill, String location,
                                            ContractType contractType, WorkMode workMode, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page doit être >= 0");
        }
        int maxSize = props.search().maxPageSize();
        if (size < 1 || size > maxSize) {
            throw new BadRequestException("size doit être compris entre 1 et " + maxSize);
        }

        for (String value : new String[] { text, skill, location }) {
            if (value != null && value.length() > MAX_FILTER_LENGTH) {
                throw new BadRequestException("Les filtres de recherche ne peuvent pas dépasser " + MAX_FILTER_LENGTH + " caractères");
            }
        }

        Query query = hasText(text)
                ? TextQuery.queryText(TextCriteria.forDefaultLanguage().matchingAny(text.trim().split("\\s+")))
                : new Query();
        query.addCriteria(Criteria.where("open").is(true));
        // Une offre dont la date limite est dépassée n'est plus proposée, même avant le passage du fermeur automatique
        query.addCriteria(new Criteria().orOperator(
                Criteria.where("applicationDeadline").is(null),
                Criteria.where("applicationDeadline").gte(LocalDate.now())));
        if (hasText(skill)) {
            query.addCriteria(Criteria.where("requiredSkills").regex("^" + escapeRegex(skill.trim()) + "$", "i"));
        }
        if (hasText(location)) {
            query.addCriteria(Criteria.where("location").regex(escapeRegex(location.trim()), "i"));
        }
        if (contractType != null) {
            query.addCriteria(Criteria.where("contractType").is(contractType));
        }
        if (workMode == WorkMode.ON_SITE) {
            // Les offres publiées avant ce critère n'ont pas de mode de travail : elles sont sur place
            // ($in avec null couvre aussi le champ absent ; un second $or entrerait en conflit avec celui de la date limite)
            query.addCriteria(Criteria.where("workMode").in(WorkMode.ON_SITE, null));
        } else if (workMode != null) {
            query.addCriteria(Criteria.where("workMode").is(workMode));
        }

        long total = mongoTemplate.count(Query.of(query).limit(-1).skip(-1), JobPosting.class);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "postedAt"));
        List<JobResponse> content = mongoTemplate.find(query.with(pageable), JobPosting.class).stream()
                .map(JobResponse::from)
                .toList();
        int totalPages = (int) Math.ceil((double) total / size);
        return new PageResponse<>(content, page, size, total, totalPages);
    }

    /**
     * Offres recommandées : l'XP du candidat atteint le minimum exigé et il a validé au moins une
     * compétence demandée (ou l'offre n'en demande aucune). Classées par score décroissant.
     */
    public List<MatchedJobResponse> matchedFor(String candidateId) {
        CandidateMatchingProfile profile = profiles.fetchWithFallback(candidateId);
        List<JobPosting> candidates = jobs.findByOpenTrueAndMinimumRequiredXPLessThanEqualOrderByPostedAtDesc(
                profile.getTotalXP(), PageRequest.of(0, props.search().matchingCandidatePool()));

        LocalDate today = LocalDate.now();
        return candidates.stream()
                .filter(job -> !job.isExpired(today))
                .filter(job -> job.getRequiredSkills().isEmpty() || profile.countMatchedSkills(job) > 0)
                .map(job -> new MatchedJobResponse(JobResponse.from(job), profile.calculateMatch(job),
                        profile.countMatchedSkills(job)))
                .sorted(Comparator.comparingInt(MatchedJobResponse::matchingScore).reversed())
                .toList();
    }

    /** Toutes les offres du recruteur connecté, y compris celles qu'il a fermées. */
    public List<JobResponse> listMine(String recruiterId) {
        return jobs.findByRecruiterIdOrderByPostedAtDesc(recruiterId).stream()
                .map(JobResponse::from)
                .toList();
    }

    /**
     * Modifie une offre (recruteur propriétaire ou admin). Les candidatures déjà reçues sont conservées.
     * Modifiée par un recruteur, l'offre attend de nouveau la décision de l'administrateur : sinon il suffirait de
     * faire accepter une offre puis d'en changer le contenu.
     */
    public JobResponse update(String jobId, String requesterId, boolean admin, CreateJobRequest request) {
        JobPosting job = getEntity(jobId);
        assertCanManage(job, requesterId, admin);
        ContractType contractType = request.contractType() == null ? ContractType.CDI : request.contractType();
        job.update(request.companyName().trim(), request.title().trim(), request.description().trim(),
                request.location().trim(), contractType, cleanSkills(request.requiredSkills()), request.minimumXP(),
                request.applicationDeadline(), request.workMode());
        applyChosenPosition(job, request);
        if (!admin) {
            job.submitForReview();
        }
        return JobResponse.from(jobs.save(job));
    }

    public JobResponse reopen(String jobId, String requesterId, boolean admin) {
        JobPosting job = getEntity(jobId);
        assertCanManage(job, requesterId, admin);
        if (!job.isPublished()) {
            throw new ConflictException("Cette offre n'a pas été acceptée : elle ne peut pas être ouverte");
        }
        if (job.isExpired(LocalDate.now())) {
            throw new ConflictException("La date limite de cette offre est dépassée : modifiez-la avant de rouvrir l'offre");
        }
        job.reopen();
        return JobResponse.from(jobs.save(job));
    }

    /** Charge plusieurs offres d'un coup, indexées par identifiant. */
    public Map<String, JobPosting> getEntities(Collection<String> jobIds) {
        Map<String, JobPosting> byId = new HashMap<>();
        jobs.findAllById(jobIds).forEach(job -> byId.put(job.getId(), job));
        return byId;
    }

    public JobResponse close(String jobId, String requesterId, boolean admin) {
        JobPosting job = getEntity(jobId);
        assertCanManage(job, requesterId, admin);
        job.closeJob();
        return JobResponse.from(jobs.save(job));
    }

    /**
     * Ferme toutes les offres ouvertes dont la date limite est passée (lancé au démarrage puis à intervalle
     * régulier par {@code JobExpirationScheduler}).
     *
     * @return le nombre d'offres fermées
     */
    public int closeExpiredJobs(LocalDate today) {
        List<JobPosting> expired = jobs.findByOpenTrueAndApplicationDeadlineBefore(today);
        expired.forEach(JobPosting::closeJob);
        if (!expired.isEmpty()) {
            jobs.saveAll(expired);
        }
        return expired.size();
    }

    /**
     * Supprime une offre avec ses candidatures, ses invitations de talents et ses notifications.
     * Seul le recruteur propriétaire ou un administrateur peut la supprimer.
     */
    public void delete(String jobId, String requesterId, boolean admin) {
        JobPosting job = getEntity(jobId);
        assertCanManage(job, requesterId, admin);
        mongoTemplate.remove(Query.query(Criteria.where("jobPostingId").is(jobId)), JobApplication.class);
        mongoTemplate.remove(Query.query(Criteria.where("jobId").is(jobId)), TalentInvitation.class);
        mongoTemplate.remove(Query.query(Criteria.where("jobId").is(jobId)), JobNotificationRecord.class);
        jobs.delete(job);
    }

    /** Seul le recruteur propriétaire de l'offre (ou un administrateur) peut la gérer. */
    public void assertCanManage(JobPosting job, String requesterId, boolean admin) {
        if (!admin && !job.getRecruiterId().equals(requesterId)) {
            throw new ForbiddenException("Cette offre appartient à un autre recruteur");
        }
    }

    /** La position placée à la main sur la carte prime sur le géocodage automatique du lieu. */
    private static void applyChosenPosition(JobPosting job, CreateJobRequest request) {
        if (request.latitude() != null && request.longitude() != null) {
            job.setCoordinates(request.latitude(), request.longitude());
        }
    }

    private static List<String> cleanSkills(List<String> skills) {
        return skills.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** Échappe les métacaractères regex d'une saisie utilisateur. */
    static String escapeRegex(String input) {
        return Pattern.compile("[\\\\.^$|?*+()\\[\\]{}]").matcher(input).replaceAll("\\\\$0");
    }
}
