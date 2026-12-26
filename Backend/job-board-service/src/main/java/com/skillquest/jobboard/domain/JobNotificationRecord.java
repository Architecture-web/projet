package com.skillquest.jobboard.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Trace d'une notification « nouvelle offre » envoyée à un étudiant. L'index unique (offre, étudiant) garantit
 * qu'un même étudiant n'est jamais notifié deux fois pour la même offre, même si la publication est rejouée.
 */
@Document(collection = "job_notifications")
@CompoundIndex(name = "uniq_job_candidate_notification", def = "{'jobId': 1, 'candidateId': 1}", unique = true)
public class JobNotificationRecord {

    @Id
    private String id;

    private String jobId;

    private String candidateId;

    private Instant sentAt;

    protected JobNotificationRecord() {
    }

    public JobNotificationRecord(String jobId, String candidateId) {
        this.jobId = jobId;
        this.candidateId = candidateId;
        this.sentAt = Instant.now();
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

    public Instant getSentAt() {
        return sentAt;
    }
}
