package com.skillquest.gamification.messaging;

import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.client.AuthClient.UserContact;
import com.skillquest.gamification.config.GamificationProperties;
import com.skillquest.gamification.service.QuizEmailService;
import com.skillquest.gamification.service.QuizPublishedEvent;
import com.skillquest.gamification.service.StudentDirectory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Après le commit de la création d'un quiz : envoie l'e-mail à chaque étudiant (SMTP direct, comme auth-service)
 * et publie l'alerte « nouveau quiz » dans le site (notification-service). Un échec de l'un ne bloque pas l'autre.
 */
@Component
public class QuizPublicationNotifier {

    private static final Logger log = LoggerFactory.getLogger(QuizPublicationNotifier.class);

    private final StudentDirectory students;
    private final QuizEmailService emails;
    private final RabbitTemplate rabbitTemplate;
    private final GamificationProperties props;

    public QuizPublicationNotifier(StudentDirectory students, QuizEmailService emails,
                                   RabbitTemplate rabbitTemplate, GamificationProperties props) {
        this.students = students;
        this.emails = emails;
        this.rabbitTemplate = rabbitTemplate;
        this.props = props;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQuizPublished(QuizPublishedEvent event) {
        List<UserContact> recipients;
        try {
            recipients = students.students();
        } catch (RuntimeException ex) {
            log.error("Liste des étudiants indisponible pour le quiz « {} »", event.quizTitle(), ex);
            return;
        }
        if (recipients.isEmpty()) {
            return;
        }

        emails.sendQuizPublished(event.quizTitle(), event.opensAt(), event.closesAt(),
                recipients.stream()
                        .map(u -> new QuizEmailService.Recipient(u.email(), u.fullName()))
                        .toList());

        List<UUID> userIds = recipients.stream().map(UserContact::id).toList();
        try {
            rabbitTemplate.convertAndSend(props.messaging().exchange(),
                    props.messaging().quizPublishedRoutingKey(),
                    new QuizPublishedMessage(event.quizId(), event.quizTitle(), event.opensAt(), event.closesAt(),
                            userIds));
        } catch (AmqpException ex) {
            log.error("Alerte « nouveau quiz » non publiée pour le quiz {}", event.quizId(), ex);
        }
    }
}
