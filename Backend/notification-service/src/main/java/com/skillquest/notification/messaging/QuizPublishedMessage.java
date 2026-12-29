package com.skillquest.notification.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Copie du contrat publié par gamification-service sur {@code quiz.published}. */
public record QuizPublishedMessage(UUID quizId, String quizTitle, Instant opensAt, Instant closesAt,
                                   List<UUID> recipientUserIds) {
}
