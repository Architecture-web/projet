package com.skillquest.gamification.service;

import java.time.Instant;
import java.util.UUID;

/** Un quiz vient d'être créé : publié après le commit pour avertir les étudiants (e-mail et alerte dans le site). */
public record QuizPublishedEvent(UUID quizId, String quizTitle, Instant opensAt, Instant closesAt) {
}
