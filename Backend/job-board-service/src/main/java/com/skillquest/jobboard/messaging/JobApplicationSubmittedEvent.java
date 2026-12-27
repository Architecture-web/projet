package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.UUID;

import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code job.application.submitted})
 * quand un candidat dépose son dossier. job-notification-service s'en sert pour prévenir le recruteur.
 */
public record JobApplicationSubmittedEvent(
        UUID eventId,
        String eventType,
        String applicationId,
        String jobId,
        String jobTitle,
        String companyName,
        String recruiterId,
        String candidateId,
        int matchingScore,
        int verifiedCandidateXP,
        Instant appliedAt,
        /* Adresse et noms lus auprès de auth-service ; absents s'il ne répond pas. */
        String recruiterEmail,
        String recruiterName,
        String candidateName) {

    public static final String TYPE = "JOB_APPLICATION_SUBMITTED";

    public static JobApplicationSubmittedEvent of(JobApplication application, JobPosting job,
                                                 String recruiterEmail, String recruiterName, String candidateName) {
        return new JobApplicationSubmittedEvent(
                UUID.randomUUID(),
                TYPE,
                application.getId(),
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                job.getRecruiterId(),
                application.getCandidateId(),
                application.getMatchingScore() == null ? 0 : application.getMatchingScore(),
                application.getVerifiedCandidateXP() == null ? 0 : application.getVerifiedCandidateXP(),
                application.getAppliedAt(),
                recruiterEmail,
                recruiterName,
                candidateName);
    }
}
