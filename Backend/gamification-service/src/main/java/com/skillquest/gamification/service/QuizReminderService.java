package com.skillquest.gamification.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.skillquest.gamification.client.AuthClient;
import com.skillquest.gamification.config.GamificationProperties;
import com.skillquest.gamification.domain.Quiz;
import com.skillquest.gamification.domain.UserProfileGamification;
import com.skillquest.gamification.messaging.QuizReminderEvent;
import com.skillquest.gamification.messaging.QuizReminderEvent.Recipient;
import com.skillquest.gamification.repository.QuizRepository;
import com.skillquest.gamification.repository.UserProfileRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rappel « il reste un jour pour le quiz » : pour chaque quiz qui s'ouvre dans les 24 prochaines heures,
 * publie un {@link QuizReminderEvent} aux étudiants. Chaque quiz n'est rappelé qu'une fois ; si la publication
 * échoue, il sera retenté au passage suivant.
 */
@Service
public class QuizReminderService {

    static final Duration LEAD_TIME = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(QuizReminderService.class);

    private final QuizRepository quizRepository;
    private final UserProfileRepository profileRepository;
    private final AuthClient authClient;
    private final RabbitTemplate rabbitTemplate;
    private final GamificationProperties props;
    private final TransactionTemplate transactionTemplate;

    public QuizReminderService(QuizRepository quizRepository,
                               UserProfileRepository profileRepository,
                               AuthClient authClient,
                               RabbitTemplate rabbitTemplate,
                               GamificationProperties props,
                               PlatformTransactionManager transactionManager) {
        this.quizRepository = quizRepository;
        this.profileRepository = profileRepository;
        this.authClient = authClient;
        this.rabbitTemplate = rabbitTemplate;
        this.props = props;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${gamification.quiz-reminder.interval:PT5M}",
               initialDelayString = "${gamification.quiz-reminder.initial-delay:PT1M}")
    public void scheduledRun() {
        sendDueReminders(Instant.now());
    }

    /** Envoie les rappels dus à l'instant {@code now}. Retourne le nombre de quiz notifiés. */
    public int sendDueReminders(Instant now) {
        List<Quiz> due = quizRepository.findByOpensAtGreaterThanAndOpensAtLessThanEqualAndReminderSentAtIsNull(
                now, now.plus(LEAD_TIME));
        if (due.isEmpty()) {
            return 0;
        }
        List<Recipient> recipients = studentRecipients();
        int notified = 0;
        for (Quiz quiz : due) {
            QuizReminderEvent event = new QuizReminderEvent(quiz.getId(), quiz.getTitle(), quiz.getCourseId(),
                    quiz.getOpensAt(), recipients);
            try {
                rabbitTemplate.convertAndSend(props.messaging().exchange(),
                        props.messaging().quizReminderRoutingKey(), event);
            } catch (AmqpException ex) {
                log.error("Could not publish quiz reminder for quiz {}", quiz.getId(), ex);
                continue;
            }
            transactionTemplate.executeWithoutResult(status ->
                    quizRepository.findById(quiz.getId()).ifPresent(q -> q.markReminderSent(now)));
            log.info("Quiz reminder sent for quiz {} to {} students", quiz.getId(), recipients.size());
            notified++;
        }
        return notified;
    }

    /** Étudiants joignables : profil gamification, rôle ROLE_STUDENT et adresse e-mail connue. */
    private List<Recipient> studentRecipients() {
        return profileRepository.findAll().stream()
                .map(UserProfileGamification::getUserId)
                .map(authClient::fetchUser)
                .flatMap(Optional::stream)
                .filter(u -> u.roles() != null && u.roles().contains("ROLE_STUDENT") && u.email() != null)
                .map(u -> new Recipient(u.id(), u.email(), u.fullName()))
                .toList();
    }
}
