package com.skillquest.gamification.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Publié une fois par quiz, environ 24 h avant son ouverture (routing key {@code quiz.reminder.due}).
 * notification-service envoie alors l'e-mail « il reste un jour pour le quiz » à chaque destinataire.
 */
public record QuizReminderEvent(UUID quizId, String quizTitle, String courseId, Instant opensAt,
                                List<Recipient> recipients) {

    public record Recipient(UUID userId, String email, String fullName) {
    }
}
