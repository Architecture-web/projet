package com.skillquest.jobboard.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Invitation d'un recruteur à postuler à une offre, envoyée à un étudiant du vivier de talents. L'index unique
 * (offre, étudiant) garantit qu'un étudiant n'est invité qu'une seule fois par offre : un recruteur ne peut pas
 * le harceler en cliquant plusieurs fois.
 */
@Document(collection = "job_invitations")
@CompoundIndex(name = "uniq_job_candidate_invitation", def = "{'jobId': 1, 'candidateId': 1}", unique = true)
public class TalentInvitation {

    @Id
    private String id;

    private String jobId;

    private String candidateId;

    /** Recruteur (ou administrateur) qui a invité. */
    private String invitedBy;

    private Instant invitedAt;

    protected TalentInvitation() {
    }

    public TalentInvitation(String jobId, String candidateId, String invitedBy) {
        this.jobId = jobId;
        this.candidateId = candidateId;
        this.invitedBy = invitedBy;
        this.invitedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public String getJobId() {
        return jobId;
    }

    public String getCandidateId() {
        return candidateId;
    }

    public String getInvitedBy() {
        return invitedBy;
    }

    public Instant getInvitedAt() {
        return invitedAt;
    }
}
