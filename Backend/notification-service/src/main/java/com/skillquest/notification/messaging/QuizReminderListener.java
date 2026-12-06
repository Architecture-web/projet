package com.skillquest.notification.messaging;

import com.skillquest.notification.email.EmailService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Reçoit le rappel de quiz (« il reste un jour ») et envoie un e-mail à chaque étudiant. */
@Component
public class QuizReminderListener {

    private static final Logger log = LoggerFactory.getLogger(QuizReminderListener.class);

    private final EmailService emailService;

    public QuizReminderListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @RabbitListener(queues = "${notification.messaging.quiz-reminder-queue}")
    public void onQuizReminder(QuizReminderEvent event) {
        int sent = emailService.sendQuizReminder(event);
        log.info("Quiz reminder {} : {} e-mail(s) envoyé(s) sur {}", event.quizId(), sent, event.recipients().size());
    }
}
