package com.skillquest.gamification.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.domain.QuizSession;
import com.skillquest.gamification.dto.QuizDtos.AnswerRequest;
import com.skillquest.gamification.dto.QuizDtos.AttemptResult;
import com.skillquest.gamification.exception.ConflictException;
import com.skillquest.gamification.repository.QuizAttemptRepository;
import com.skillquest.gamification.repository.QuizSessionRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Règles de passage d'un quiz : une seule tentative par étudiant, et une seule fenêtre active à la fois.
 */
@Service
public class QuizSessionService {

    static final String CLOSED_ELSEWHERE = "Quiz fermé : il a été ouvert dans une autre fenêtre ou sur un autre appareil";
    static final String ALREADY_PLAYED = "Quiz déjà passé : une seule tentative est autorisée";

    private final QuizService quizzes;
    private final QuizSessionRepository sessions;
    private final QuizAttemptRepository attempts;

    public QuizSessionService(QuizService quizzes, QuizSessionRepository sessions, QuizAttemptRepository attempts) {
        this.quizzes = quizzes;
        this.sessions = sessions;
        this.attempts = attempts;
    }

    /** Ouvre le quiz : renvoie le jeton de cette fenêtre. Une ouverture précédente est fermée. */
    @Transactional
    public String start(UUID userId, UUID quizId) {
        quizzes.get(quizId); // quiz inconnu ou fenêtre fermée
        if (attempts.existsByUserIdAndQuizId(userId, quizId)) {
            throw new ConflictException(ALREADY_PLAYED);
        }
        String token = UUID.randomUUID().toString();
        QuizSession session = sessions.findByUserIdAndQuizId(userId, quizId)
                .orElseGet(() -> new QuizSession(userId, quizId));
        session.renew(token, Instant.now());
        sessions.save(session);
        return token;
    }

    /** Vérifie que cette fenêtre est toujours la fenêtre active du quiz. */
    @Transactional(readOnly = true)
    public void ping(UUID userId, UUID quizId, String token) {
        requireActive(userId, quizId, token);
    }

    public AttemptResult submit(UUID userId, UUID quizId, String token, List<AnswerRequest> answers) {
        requireActive(userId, quizId, token);
        if (attempts.existsByUserIdAndQuizId(userId, quizId)) {
            throw new ConflictException(ALREADY_PLAYED);
        }
        AttemptResult result = quizzes.submit(userId, quizId, answers);
        sessions.findByUserIdAndQuizId(userId, quizId).ifPresent(sessions::delete);
        return result;
    }

    private void requireActive(UUID userId, UUID quizId, String token) {
        boolean active = token != null && sessions.findByUserIdAndQuizId(userId, quizId)
                .map(s -> s.getToken().equals(token)).orElse(false);
        if (!active) {
            throw new ConflictException(CLOSED_ELSEWHERE);
        }
    }
}
