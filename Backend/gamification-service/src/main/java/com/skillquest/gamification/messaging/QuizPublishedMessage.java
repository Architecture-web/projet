package com.skillquest.gamification.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Publié sur {@code quiz.published} : notification-service crée une alerte dans le site pour chaque étudiant. */
public record QuizPublishedMessage(UUID quizId, String quizTitle, Instant opensAt, Instant closesAt,
                                   List<UUID> recipientUserIds) {
}
