package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.UUID;

import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.domain.ModerationStatus;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code job.offer.reviewed}) quand l'administrateur
 * accepte ou refuse une offre. job-notification-service s'en sert pour prévenir le recruteur.
 */
public record JobOfferReviewedEvent(
        UUID eventId,
        String eventType,
        String jobId,
        String jobTitle,
        String companyName,
        String recruiterId,
        String recruiterEmail,
        String recruiterName,
        /* APPROVED ou REJECTED */
        ModerationStatus decision,
        /* Motif du refus, absent si l'administrateur n'en a pas donné. */
        String reason,
        Instant reviewedAt) {

    public static final String TYPE = "JOB_OFFER_REVIEWED";

    public static JobOfferReviewedEvent of(JobPosting job, String recruiterEmail, String recruiterName) {
        return new JobOfferReviewedEvent(UUID.randomUUID(), TYPE, job.getId(), job.getJobTitle(), job.getCompanyName(),
                job.getRecruiterId(), recruiterEmail, recruiterName, job.getModeration(), job.getRejectionReason(),
                Instant.now());
    }
}
