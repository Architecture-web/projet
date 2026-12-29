package com.skillquest.gamification.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * E-mails envoyés par gamification-service quand un quiz est publié (même approche que auth-service :
 * SMTP direct via JavaMailSender). Un échec pour un étudiant ne bloque pas les autres.
 */
@Service
public class QuizEmailService {

    private static final Logger log = LoggerFactory.getLogger(QuizEmailService.class);
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm").withZone(ZoneId.of("Africa/Tunis"));

    private final JavaMailSender mailSender;
    private final String from;

    public QuizEmailService(JavaMailSender mailSender,
                            @Value("${spring.mail.username:no-reply@skillquest.local}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /** Envoie l'annonce du quiz à chaque étudiant. Retourne le nombre d'e-mails partis. */
    public int sendQuizPublished(String quizTitle, Instant opensAt, Instant closesAt, Iterable<Recipient> recipients) {
        int sent = 0;
        for (Recipient recipient : recipients) {
            try {
                mailSender.send(quizPublishedMessage(quizTitle, opensAt, closesAt, recipient));
                sent++;
            } catch (Exception ex) {
                log.error("E-mail de nouveau quiz « {} » non envoyé à {} : {}", quizTitle, recipient.email(),
                        ex.getMessage());
            }
        }
        log.info("Quiz publié « {} » : {} e-mail(s) envoyé(s)", quizTitle, sent);
        return sent;
    }

    private SimpleMailMessage quizPublishedMessage(String quizTitle, Instant opensAt, Instant closesAt,
                                                   Recipient recipient) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient.email());
        message.setSubject("SkillQuest – Nouveau quiz disponible : " + quizTitle);
        StringBuilder text = new StringBuilder("Bonjour " + recipient.fullName() + ",\n\n")
                .append("Un nouveau quiz « ").append(quizTitle).append(" » vient d'être publié.\n");
        if (opensAt != null) {
            text.append("Ouverture : ").append(WHEN.format(opensAt)).append(" (heure de Tunis)\n");
        }
        if (closesAt != null) {
            text.append("Fermeture : ").append(WHEN.format(closesAt)).append(" (heure de Tunis)\n");
        }
        text.append("\nConnectez-vous à SkillQuest pour passer le quiz et gagner de l'XP.\n\n")
                .append("L'équipe SkillQuest");
        message.setText(text.toString());
        return message;
    }

    /** Destinataire d'un e-mail : identifiant, adresse et nom complet. */
    public record Recipient(String email, String fullName) {
    }
}
