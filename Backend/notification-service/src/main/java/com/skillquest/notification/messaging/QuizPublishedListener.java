package com.skillquest.notification.messaging;

import com.skillquest.notification.service.NotificationService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Reçoit un quiz publié et crée l'alerte « nouveau quiz » dans le site pour chaque étudiant. */
@Component
public class QuizPublishedListener {

    private static final Logger log = LoggerFactory.getLogger(QuizPublishedListener.class);

    private final NotificationService notifications;

    public QuizPublishedListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(queues = "${notification.messaging.quiz-published-queue}")
    public void onQuizPublished(QuizPublishedMessage message) {
        try {
            notifications.onQuizPublished(message);
        } catch (RuntimeException ex) {
            // journalisé sans relancer : sinon le message reviendrait en boucle
            log.error("Quiz published notification {} failed: {}", message.quizId(), ex.getMessage(), ex);
        }
    }
}
