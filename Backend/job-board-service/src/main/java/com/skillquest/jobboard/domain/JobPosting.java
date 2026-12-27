package com.skillquest.jobboard.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.index.TextIndexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Annonce d'emploi ou de stage publiée par une entreprise, avec ses critères d'éligibilité
 * (XP minimum et compétences demandées).
 */
@Document(collection = "job_postings")
public class JobPosting {

    @Id
    private String id;

    @Indexed
    private String recruiterId;

    @TextIndexed(weight = 2)
    private String companyName;

    @TextIndexed(weight = 3)
    private String jobTitle;

    @TextIndexed
    private String description;

    @Indexed
    private String location;

    @Indexed
    private ContractType contractType;

    /** Position du lieu sur la carte : absente tant que le lieu n'a pas été géocodé (ou s'il est introuvable). */
    private Double latitude;
    private Double longitude;

    /** Sur place, hybride ou télétravail ; absent sur les offres publiées avant ce critère (= sur place). */
    @Indexed
    private WorkMode workMode;

    @Indexed
    private List<String> requiredSkills = new ArrayList<>();

    private Integer minimumRequiredXP = 0;

    @Indexed
    private boolean open = true;

    @Indexed
    private Instant postedAt;

    /** Décision de l'administrateur ; absente sur les offres publiées avant la validation. */
    @Indexed
    private ModerationStatus moderation;

    private String rejectionReason;

    /**
     * Dernier jour où l'on peut postuler (inclus), facultatif. Le lendemain, l'offre se ferme toute seule
     * (voir {@code JobExpirationScheduler}) ; en attendant, elle n'est déjà plus proposée ni ouverte aux candidatures.
     */
    @Indexed
    private LocalDate applicationDeadline;

    protected JobPosting() {
    }

    public JobPosting(String recruiterId, String companyName, String jobTitle, String description,
                      String location, ContractType contractType, List<String> requiredSkills,
                      Integer minimumRequiredXP) {
        this.recruiterId = recruiterId;
        this.companyName = companyName;
        this.jobTitle = jobTitle;
        this.description = description;
        this.location = location;
        this.contractType = contractType;
        this.requiredSkills = requiredSkills == null ? new ArrayList<>() : new ArrayList<>(requiredSkills);
        this.minimumRequiredXP = minimumRequiredXP == null ? 0 : minimumRequiredXP;
        this.open = true;
        this.postedAt = Instant.now();
        this.moderation = ModerationStatus.APPROVED;
    }

    /** Offre proposée ou modifiée par un recruteur : elle reste invisible jusqu'à la décision de l'administrateur. */
    public void submitForReview() {
        this.moderation = ModerationStatus.PENDING;
        this.rejectionReason = null;
        this.open = false;
    }

    /** L'administrateur accepte l'offre : elle est publiée à cet instant. */
    public void approve() {
        this.moderation = ModerationStatus.APPROVED;
        this.rejectionReason = null;
        this.open = true;
        this.postedAt = Instant.now();
    }

    /** L'administrateur refuse l'offre, avec un motif facultatif visible par le recruteur. */
    public void reject(String reason) {
        this.moderation = ModerationStatus.REJECTED;
        this.rejectionReason = reason;
        this.open = false;
    }

    public ModerationStatus getModeration() {
        return moderation == null ? ModerationStatus.APPROVED : moderation;
    }

    public boolean isPublished() {
        return getModeration() == ModerationStatus.APPROVED;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    /** Ferme l'offre : elle n'apparaît plus dans la recherche et n'accepte plus de candidatures. */
    public void closeJob() {
        this.open = false;
    }

    /** Rouvre une offre fermée. */
    public void reopen() {
        this.open = true;
    }

    /** La date limite de candidature est-elle dépassée ? (sans date limite, une offre n'expire jamais) */
    public boolean isExpired(LocalDate today) {
        return applicationDeadline != null && applicationDeadline.isBefore(today);
    }

    /** Ouverte, publiée et pas encore expirée : on peut y postuler à cette date. */
    public boolean acceptsApplications(LocalDate today) {
        return open && isPublished() && !isExpired(today);
    }

    public LocalDate getApplicationDeadline() {
        return applicationDeadline;
    }

    public void setApplicationDeadline(LocalDate applicationDeadline) {
        this.applicationDeadline = applicationDeadline;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setCoordinates(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public WorkMode getWorkMode() {
        return workMode == null ? WorkMode.ON_SITE : workMode;
    }

    public void setWorkMode(WorkMode workMode) {
        this.workMode = workMode == null ? WorkMode.ON_SITE : workMode;
    }

    /** Modifie le contenu de l'offre, sa date limite et son mode de travail ; le recruteur, la date de publication et l'état ouvert/fermé sont conservés. */
    public void update(String companyName, String jobTitle, String description, String location,
                       ContractType contractType, List<String> requiredSkills, Integer minimumRequiredXP,
                       LocalDate applicationDeadline, WorkMode workMode) {
        update(companyName, jobTitle, description, location, contractType, requiredSkills, minimumRequiredXP,
                applicationDeadline);
        setWorkMode(workMode);
    }

    /** Modifie le contenu de l'offre et sa date limite ; le recruteur, la date de publication et l'état ouvert/fermé sont conservés. */
    public void update(String companyName, String jobTitle, String description, String location,
                       ContractType contractType, List<String> requiredSkills, Integer minimumRequiredXP,
                       LocalDate applicationDeadline) {
        update(companyName, jobTitle, description, location, contractType, requiredSkills, minimumRequiredXP);
        this.applicationDeadline = applicationDeadline;
    }

    /** Modifie le contenu de l'offre ; le recruteur, la date de publication et l'état ouvert/fermé sont conservés. */
    public void update(String companyName, String jobTitle, String description, String location,
                       ContractType contractType, List<String> requiredSkills, Integer minimumRequiredXP) {
        this.companyName = companyName;
        this.jobTitle = jobTitle;
        this.description = description;
        if (this.location == null || !this.location.equalsIgnoreCase(location)) {
            // Le lieu change : l'ancienne position ne correspond plus, elle sera recalculée
            this.latitude = null;
            this.longitude = null;
        }
        this.location = location;
        this.contractType = contractType;
        this.requiredSkills = requiredSkills == null ? new ArrayList<>() : new ArrayList<>(requiredSkills);
        this.minimumRequiredXP = minimumRequiredXP == null ? 0 : minimumRequiredXP;
    }

    public String getId() {
        return id;
    }

    public String getRecruiterId() {
        return recruiterId;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public ContractType getContractType() {
        return contractType;
    }

    public List<String> getRequiredSkills() {
        return requiredSkills;
    }

    public Integer getMinimumRequiredXP() {
        return minimumRequiredXP;
    }

    public boolean isOpen() {
        return open;
    }

    public Instant getPostedAt() {
        return postedAt;
    }

    /** Pour les tests : fixe l'identifiant sans passer par MongoDB. */
    public void setId(String id) {
        this.id = id;
    }
}
