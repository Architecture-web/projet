package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.UUID;

import com.skillquest.jobboard.domain.ApplicationStatus;
import com.skillquest.jobboard.domain.JobApplication;
import com.skillquest.jobboard.domain.JobPosting;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code job.application.status_changed})
 * quand le statut d'une candidature change : notification-service s'en sert pour prévenir le candidat
 * (entretien, acceptation, refus) ou le recruteur (candidature retirée).
 *
 * <p>Quand c'est le recruteur qui change le statut, l'événement porte l'adresse e-mail et le nom du candidat :
 * notification-service peut alors écrire à l'étudiant sans rappeler d'autre service. Ils sont absents
 * (null) quand l'adresse n'a pas pu être lue ou quand c'est le candidat lui-même qui retire sa candidature.
 */
public record JobApplicationStatusChangedEvent(
        UUID eventId,
        String eventType,
        String applicationId,
        String jobId,
        String jobTitle,
        String companyName,
        String recruiterId,
        String candidateId,
        ApplicationStatus previousStatus,
        ApplicationStatus newStatus,
        Instant changedAt,
        String candidateEmail,
        String candidateName,
        /* Entretien fixé par le recruteur (statut INTERVIEW) : date et heure, lieu ou lien de visio. Absents sinon. */
        Instant interviewAt,
        String interviewLocation) {

    public static final String TYPE = "JOB_APPLICATION_STATUS_CHANGED";

    public static JobApplicationStatusChangedEvent of(JobApplication application, JobPosting job,
                                                      ApplicationStatus previousStatus) {
        return of(application, job, previousStatus, null, null);
    }

    public static JobApplicationStatusChangedEvent of(JobApplication application, JobPosting job,
                                                      ApplicationStatus previousStatus,
                                                      String candidateEmail, String candidateName) {
        return new JobApplicationStatusChangedEvent(
                UUID.randomUUID(),
                TYPE,
                application.getId(),
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                job.getRecruiterId(),
                application.getCandidateId(),
                previousStatus,
                application.getStatus(),
                Instant.now(),
                candidateEmail,
                candidateName,
                application.getInterviewAt(),
                application.getInterviewLocation());
    }
}
