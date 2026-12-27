package com.skillquest.jobboard.notification;

import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.client.AuthClient;
import com.skillquest.jobboard.client.AuthClient.UserSummary;
import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.domain.JobNotificationRecord;
import com.skillquest.jobboard.domain.JobPosting;
import com.skillquest.jobboard.messaging.JobEventPublisher;
import com.skillquest.jobboard.messaging.JobMatchFoundEvent;
import com.skillquest.jobboard.messaging.JobOfferReviewedEvent;
import com.skillquest.jobboard.repository.JobNotificationRecordRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Notifie les étudiants éligibles quand une offre est publiée : un {@link JobMatchFoundEvent} par étudiant,
 * publié sur RabbitMQ pour notification-service, sans jamais notifier deux fois le même étudiant pour la même offre.
 */
@Service
public class JobNotificationService {

    private static final Logger log = LoggerFactory.getLogger(JobNotificationService.class);

    private final EligibleStudentFinder finder;
    private final JobNotificationRecordRepository records;
    private final JobEventPublisher publisher;
    private final JobBoardProperties props;
    private final AuthClient auth;

    public JobNotificationService(EligibleStudentFinder finder, JobNotificationRecordRepository records,
                                  JobEventPublisher publisher, JobBoardProperties props, AuthClient auth) {
        this.finder = finder;
        this.records = records;
        this.publisher = publisher;
        this.props = props;
        this.auth = auth;
    }

    /**
     * Lance la notification en arrière-plan : le recruteur n'attend pas la fin de l'envoi, et une panne d'un
     * service voisin n'empêche jamais la publication de l'offre.
     */
    @Async("notificationExecutor")
    public void notifyNewJobAsync(JobPosting job) {
        try {
            notifyEligibleStudents(job);
        } catch (RuntimeException ex) {
            log.error("Notification des étudiants éligibles échouée pour l'offre {} : {}", job.getId(), ex.getMessage(), ex);
        }
    }

    /** Prévient le recruteur que son offre a été acceptée ou refusée, sans faire attendre l'administrateur. */
    @Async("notificationExecutor")
    public void notifyOfferReviewedAsync(JobPosting job) {
        Optional<UserSummary> recruiter = auth.getUser(job.getRecruiterId());
        publisher.publishOfferReviewed(JobOfferReviewedEvent.of(job,
                recruiter.map(UserSummary::email).orElse(null),
                recruiter.map(UserSummary::displayName).orElse(null)));
    }

    /** Version synchrone (utilisée par les tests) : renvoie le nombre d'étudiants effectivement notifiés. */
    public int notifyEligibleStudents(JobPosting job) {
        if (!props.notifications().enabled() || !job.isOpen()) {
            return 0;
        }
        List<EligibleStudent> students = finder.findFor(job);
        int notified = 0;
        for (EligibleStudent student : students) {
            try {
                records.save(new JobNotificationRecord(job.getId(), student.userId()));
            } catch (DuplicateKeyException ex) {
                log.info("Étudiant {} déjà notifié pour l'offre {} : ignoré", student.userId(), job.getId());
                continue;
            }
            publisher.publishJobMatchFound(JobMatchFoundEvent.of(job, student));
            notified++;
        }
        log.info("Offre {} : {} étudiant(s) notifié(s)", job.getId(), notified);
        return notified;
    }
}
