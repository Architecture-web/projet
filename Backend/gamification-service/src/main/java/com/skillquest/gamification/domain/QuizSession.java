package com.skillquest.gamification.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Session de passage d'un quiz par un étudiant. Une seule session active par étudiant et par quiz :
 * ouvrir le quiz ailleurs (autre onglet ou autre appareil) remplace le jeton, et l'ancienne session est fermée.
 */
@Entity
@Table(name = "quiz_session", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "quiz_id"}))
public class QuizSession {

    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "quiz_id", nullable = false)
    private UUID quizId;

    @Column(nullable = false, length = 64)
    private String token;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    protected QuizSession() {
    }

    public QuizSession(UUID userId, UUID quizId) {
        this.userId = userId;
        this.quizId = quizId;
    }

    public void renew(String token, Instant at) {
        this.token = token;
        this.startedAt = at;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getQuizId() {
        return quizId;
    }

    public String getToken() {
        return token;
    }

    public Instant getStartedAt() {
        return startedAt;
    }
}
