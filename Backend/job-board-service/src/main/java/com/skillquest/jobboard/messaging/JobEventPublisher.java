package com.skillquest.jobboard.messaging;

import com.skillquest.jobboard.config.JobBoardProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Publication des événements métier sur l'exchange topic {@code skillquest.events} (AWD Exigence 2). */
@Component
public class JobEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(JobEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final JobBoardProperties props;

    public JobEventPublisher(RabbitTemplate rabbitTemplate, JobBoardProperties props) {
        this.rabbitTemplate = rabbitTemplate;
        this.props = props;
    }

    /** Publie {@link JobMatchFoundEvent} : un étudiant éligible à une nouvelle offre doit être prévenu par e-mail. */
    public void publishJobMatchFound(JobMatchFoundEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    props.messaging().exchange(),
                    props.messaging().jobMatchFoundRoutingKey(),
                    event);
            log.info("[RabbitMQ] JobMatchFoundEvent publié : offre={} étudiant={} score={}",
                    event.jobId(), event.candidateId(), event.matchingScore());
        } catch (AmqpException ex) {
            log.error("[RabbitMQ] Impossible de publier JobMatchFoundEvent (offre={}, étudiant={}) : {}",
                    event.jobId(), event.candidateId(), ex.getMessage());
        }
    }

    /** Clé de routage de {@link JobTalentInvitedEvent} (consommé par notification-service). */
    public static final String TALENT_INVITED_ROUTING_KEY = "job.talent.invited";

    /** Publie {@link JobTalentInvitedEvent} : un recruteur invite un étudiant du vivier à postuler. */
    public void publishTalentInvited(JobTalentInvitedEvent event) {
        try {
            rabbitTemplate.convertAndSend(props.messaging().exchange(), TALENT_INVITED_ROUTING_KEY, event);
            log.info("[RabbitMQ] JobTalentInvitedEvent publié : offre={} étudiant={} score={}",
                    event.jobId(), event.candidateId(), event.matchingScore());
        } catch (AmqpException ex) {
            log.error("[RabbitMQ] Impossible de publier JobTalentInvitedEvent (offre={}, étudiant={}) : {}",
                    event.jobId(), event.candidateId(), ex.getMessage());
        }
    }

    /** Clé de routage de {@link JobOfferReviewedEvent} (consommé par job-notification-service). */
    public static final String OFFER_REVIEWED_ROUTING_KEY = "job.offer.reviewed";

    /** Publie {@link JobOfferReviewedEvent} : l'administrateur a accepté ou refusé l'offre d'un recruteur. */
    public void publishOfferReviewed(JobOfferReviewedEvent event) {
        try {
            rabbitTemplate.convertAndSend(props.messaging().exchange(), OFFER_REVIEWED_ROUTING_KEY, event);
            log.info("[RabbitMQ] JobOfferReviewedEvent publié : offre={} décision={}", event.jobId(), event.decision());
        } catch (AmqpException ex) {
            log.error("[RabbitMQ] Impossible de publier JobOfferReviewedEvent (offre={}) : {}",
                    event.jobId(), ex.getMessage());
        }
    }

    /** Publie {@link JobApplicationStatusChangedEvent} (même tolérance aux pannes que ci-dessous). */
    public void publishStatusChanged(JobApplicationStatusChangedEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    props.messaging().exchange(),
                    props.messaging().jobApplicationStatusChangedRoutingKey(),
                    event);
            log.info("[RabbitMQ] JobApplicationStatusChangedEvent publié : application={} {} -> {}",
                    event.applicationId(), event.previousStatus(), event.newStatus());
        } catch (AmqpException ex) {
            log.error("[RabbitMQ] Impossible de publier JobApplicationStatusChangedEvent (application={}) : {}",
                    event.applicationId(), ex.getMessage());
        }
    }

    /**
     * Publie {@link JobApplicationSubmittedEvent}. La candidature est déjà enregistrée en base :
     * si RabbitMQ est indisponible on journalise l'échec sans faire échouer la requête du candidat.
     */
    public void publishApplicationSubmitted(JobApplicationSubmittedEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    props.messaging().exchange(),
                    props.messaging().jobApplicationSubmittedRoutingKey(),
                    event);
            log.info("[RabbitMQ] JobApplicationSubmittedEvent publié : application={} job={} candidat={} score={}",
                    event.applicationId(), event.jobId(), event.candidateId(), event.matchingScore());
        } catch (AmqpException ex) {
            log.error("[RabbitMQ] Impossible de publier JobApplicationSubmittedEvent (application={}) : {}",
                    event.applicationId(), ex.getMessage());
        }
    }
}
