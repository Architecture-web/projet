package com.skillquest.notification.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Copie du contrat publié par gamification-service sur {@code quiz.reminder.due}. */
public record QuizReminderEvent(UUID quizId, String quizTitle, String courseId, Instant opensAt,
                                List<Recipient> recipients) {

    public record Recipient(UUID userId, String email, String fullName) {
    }
}
