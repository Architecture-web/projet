package com.skillquest.jobboard.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.notification.EligibleStudent;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code job.match.found}), un par étudiant éligible,
 * quand une nouvelle offre est publiée. notification-service s'en sert pour envoyer l'e-mail « Une offre
 * correspond à votre profil » : l'étudiant remplit les règles de recrutement (XP minimum atteinte et au moins une
 * compétence demandée validée). L'événement est autonome : l'e-mail peut être envoyé sans rappeler d'autre service.
 */
public record JobMatchFoundEvent(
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
        int matchedSkills,
        Instant publishedAt,
        /* Dernier jour pour postuler (AAAA-MM-JJ), absent si l'offre n'a pas de date limite. */
        String applicationDeadline) {

    public static final String TYPE = "JOB_MATCH_FOUND";

    public static JobMatchFoundEvent of(JobPosting job, EligibleStudent student) {
        return new JobMatchFoundEvent(
                UUID.randomUUID(),
                TYPE,
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                job.getLocation(),
                job.getContractType() == null ? null : job.getContractType().name(),
                List.copyOf(job.getRequiredSkills()),
                job.getMinimumRequiredXP() == null ? 0 : job.getMinimumRequiredXP(),
                student.userId(),
                student.email(),
                student.fullName(),
                student.matchingScore(),
                student.matchedSkills(),
                job.getPostedAt() == null ? Instant.now() : job.getPostedAt(),
                job.getApplicationDeadline() == null ? null : job.getApplicationDeadline().toString());
    }
}
