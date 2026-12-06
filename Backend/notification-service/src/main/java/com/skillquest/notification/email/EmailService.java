package com.skillquest.notification.email;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import com.skillquest.notification.messaging.QuizReminderEvent;
import com.skillquest.notification.messaging.QuizReminderEvent.Recipient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/** Envoi des e-mails transactionnels. Un échec pour un destinataire ne bloque pas les autres. */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm").withZone(ZoneId.of("Africa/Tunis"));

    /** Pause entre deux envois : le plan gratuit Mailtrap refuse les envois trop rapprochés (550). */
    private static final long RETRY_DELAY_MS = 2000;

    private final JavaMailSender mailSender;
    private final String from;
    private final long sendIntervalMs;

    public EmailService(JavaMailSender mailSender,
                        @Value("${notification.mail-from}") String from,
                        @Value("${notification.mail.send-interval-ms:1500}") long sendIntervalMs) {
        this.mailSender = mailSender;
        this.from = from;
        this.sendIntervalMs = sendIntervalMs;
    }

    /** Retourne le nombre d'e-mails envoyés avec succès. Une seule nouvelle tentative par destinataire. */
    public int sendQuizReminder(QuizReminderEvent event) {
        int sent = 0;
        boolean first = true;
        for (Recipient recipient : event.recipients()) {
            if (!first) {
                pause(sendIntervalMs);
            }
            first = false;
            if (send(event, recipient)) {
                sent++;
            }
        }
        return sent;
    }

    private boolean send(QuizReminderEvent event, Recipient recipient) {
        try {
            mailSender.send(quizReminderMessage(event, recipient));
            return true;
        } catch (MailException firstAttempt) {
            log.warn("Quiz reminder {} to {} failed, retrying once: {}", event.quizId(), recipient.email(),
                    firstAttempt.getMessage());
            pause(RETRY_DELAY_MS);
            try {
                mailSender.send(quizReminderMessage(event, recipient));
                return true;
            } catch (MailException secondAttempt) {
                log.error("Could not send quiz reminder {} to {}", event.quizId(), recipient.email(), secondAttempt);
                return false;
            }
        }
    }

    private static void pause(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    SimpleMailMessage quizReminderMessage(QuizReminderEvent event, Recipient recipient) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient.email());
        message.setSubject("Il reste un jour pour le quiz « " + event.quizTitle() + " »");
        message.setText("Bonjour " + recipient.fullName() + ",\n\n"
                + "Le quiz « " + event.quizTitle() + " » (cours " + event.courseId() + ") ouvre demain, le "
                + WHEN.format(event.opensAt()) + " (heure de Tunis).\n"
                + "Tous les étudiants passent le quiz au même moment : connectez-vous à l'heure d'ouverture.\n\n"
                + "L'équipe SkillQuest");
        return message;
    }
}
