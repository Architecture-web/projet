package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.jobboard.domain.JobPosting;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code job.talent.invited}) quand un recruteur invite
 * un étudiant du vivier de talents à postuler à son offre. notification-service s'en sert pour envoyer l'e-mail
 * d'invitation. L'événement est autonome (offre, nom et adresse de l'étudiant) : l'adresse e-mail ne passe jamais
 * par le navigateur du recruteur.
 */
public record JobTalentInvitedEvent(
        UUID eventId,
        String eventType,
        String jobId,
        String jobTitle,
        String companyName,
        String location,
        String contractType,
        List<String> requiredSkills,
        int minimumRequiredXP,
        String candidateId,
        String candidateEmail,
        String candidateName,
        int matchingScore,
        Instant invitedAt,
        /* Dernier jour pour postuler (AAAA-MM-JJ), absent si l'offre n'a pas de date limite. */
        String applicationDeadline) {

    public static final String TYPE = "JOB_TALENT_INVITED";

    public static JobTalentInvitedEvent of(JobPosting job, String candidateId, String email, String name,
                                           int matchingScore) {
        return new JobTalentInvitedEvent(
                UUID.randomUUID(),
                TYPE,
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                job.getLocation(),
                job.getContractType() == null ? null : job.getContractType().name(),
                List.copyOf(job.getRequiredSkills()),
                job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP(),
                candidateId,
                email,
                name,
                matchingScore,
                Instant.now(),
                job.getApplicationDeadline() == null ? null : job.getApplicationDeadline().toString());
    }
}
