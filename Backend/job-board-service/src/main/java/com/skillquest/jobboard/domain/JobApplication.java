package com.skillquest.jobboard.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Dossier de postulation d'un apprenant. L'index unique (offre, candidat) garantit
 * qu'un candidat ne postule qu'une seule fois à la même offre, même en cas de requêtes concurrentes.
 */
@Document(collection = "job_applications")
@CompoundIndex(name = "uniq_job_candidate", def = "{'jobPostingId': 1, 'candidateId': 1}", unique = true)
public class JobApplication {

    @Id
    private String id;

    private String jobPostingId;

    @Indexed
    private String candidateId;

    private ApplicationStatus status;

    private Integer verifiedCandidateXP;

    private List<String> verifiedBadges = new ArrayList<>();

    private Integer matchingScore;

    private Instant appliedAt;

    /** Dernier changement de statut ; absent tant que la candidature n'a pas bougé. */
    private Instant updatedAt;

    /** Date et heure de l'entretien fixées par le recruteur (statut INTERVIEW) ; absentes sinon. */
    private Instant interviewAt;

    /** Adresse ou lien de visio de l'entretien. */
    private String interviewLocation;

    protected JobApplication() {
    }

    public JobApplication(String jobPostingId, String candidateId, Integer verifiedCandidateXP,
                          List<String> verifiedBadges, Integer matchingScore) {
        this.jobPostingId = jobPostingId;
        this.candidateId = candidateId;
        this.status = ApplicationStatus.UNDER_REVIEW;
        this.verifiedCandidateXP = verifiedCandidateXP;
        this.verifiedBadges = verifiedBadges == null ? new ArrayList<>() : new ArrayList<>(verifiedBadges);
        this.matchingScore = matchingScore;
        this.appliedAt = Instant.now();
    }

    public void updateStatus(ApplicationStatus newStatus) {
        if (newStatus != this.status) {
            this.updatedAt = Instant.now();
        }
        this.status = newStatus;
        // Un dossier remis en examen ou refusé n'a plus d'entretien prévu
        if (newStatus == ApplicationStatus.UNDER_REVIEW || newStatus == ApplicationStatus.REJECTED) {
            this.interviewAt = null;
            this.interviewLocation = null;
        }
    }

    /**
     * Fixe (ou déplace) l'entretien. Renvoie vrai si la date ou le lieu a réellement changé. Une valeur absente
     * garde l'ancienne : on peut changer le lieu sans retaper la date.
     */
    public boolean scheduleInterview(Instant at, String location) {
        Instant newAt = at != null ? at : this.interviewAt;
        String newLocation = location != null ? (location.isBlank() ? null : location.trim()) : this.interviewLocation;
        boolean changed = !java.util.Objects.equals(newAt, this.interviewAt)
                || !java.util.Objects.equals(newLocation, this.interviewLocation);
        this.interviewAt = newAt;
        this.interviewLocation = newLocation;
        return changed;
    }

    public Instant getInterviewAt() {
        return interviewAt;
    }

    public String getInterviewLocation() {
        return interviewLocation;
    }

    /** Date du dernier changement de statut ; la date de candidature tant que le statut n'a pas bougé. */
    public Instant getUpdatedAt() {
        return updatedAt == null ? appliedAt : updatedAt;
    }

    public String getId() {
        return id;
    }

    public String getJobPostingId() {
        return jobPostingId;
    }

    public String getCandidateId() {
        return candidateId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public Integer getVerifiedCandidateXP() {
        return verifiedCandidateXP;
    }

    public List<String> getVerifiedBadges() {
        return verifiedBadges;
    }

    public Integer getMatchingScore() {
        return matchingScore;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    /** Pour les tests : fixe l'identifiant sans passer par MongoDB. */
    public void setId(String id) {
        this.id = id;
    }
}
