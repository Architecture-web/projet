package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.skillquest.gamification.domain.QuizSession;
import com.skillquest.gamification.dto.QuizDtos.AttemptResult;
import com.skillquest.gamification.exception.ConflictException;
import com.skillquest.gamification.repository.QuizAttemptRepository;
import com.skillquest.gamification.repository.QuizSessionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuizSessionServiceTest {

    private final UUID user = UUID.randomUUID();
    private final UUID quiz = UUID.randomUUID();
    private final Map<String, QuizSession> store = new HashMap<>();
    private QuizService quizzes;
    private QuizAttemptRepository attempts;
    private QuizSessionService service;

    @BeforeEach
    void setUp() {
        quizzes = mock(QuizService.class);
        attempts = mock(QuizAttemptRepository.class);
        QuizSessionRepository sessions = mock(QuizSessionRepository.class);
        when(sessions.findByUserIdAndQuizId(any(), any())).thenAnswer(inv ->
                Optional.ofNullable(store.get(key(inv.getArgument(0), inv.getArgument(1)))));
        when(sessions.save(any(QuizSession.class))).thenAnswer(inv -> {
            QuizSession s = inv.getArgument(0);
            store.put(key(s.getUserId(), s.getQuizId()), s);
            return s;
        });
        doAnswer(inv -> {
            QuizSession s = inv.getArgument(0);
            store.remove(key(s.getUserId(), s.getQuizId()));
            return null;
        }).when(sessions).delete(any(QuizSession.class));
        service = new QuizSessionService(quizzes, sessions, attempts);
    }

    @Test
    void openingTheQuizElsewhereClosesTheFirstWindow() {
        String first = service.start(user, quiz);
        String second = service.start(user, quiz);

        assertThatThrownBy(() -> service.ping(user, quiz, first)).isInstanceOf(ConflictException.class);
        assertThatCode(() -> service.ping(user, quiz, second)).doesNotThrowAnyException();
    }

    @Test
    void aClosedWindowCannotSubmit() {
        String first = service.start(user, quiz);
        service.start(user, quiz);

        assertThatThrownBy(() -> service.submit(user, quiz, first, List.of()))
                .isInstanceOf(ConflictException.class);
        verify(quizzes, never()).submit(any(), any(), anyList());
    }

    @Test
    void theQuizCanBePlayedOnlyOnce() {
        when(attempts.existsByUserIdAndQuizId(user, quiz)).thenReturn(true);

        assertThatThrownBy(() -> service.start(user, quiz)).isInstanceOf(ConflictException.class);
    }

    @Test
    void submittingEndsTheSession() {
        String token = service.start(user, quiz);
        when(quizzes.submit(any(), any(), anyList())).thenReturn(mock(AttemptResult.class));

        service.submit(user, quiz, token, List.of());

        assertThatThrownBy(() -> service.ping(user, quiz, token)).isInstanceOf(ConflictException.class);
    }

    @Test
    void aMissingTokenIsRefused() {
        assertThatThrownBy(() -> service.submit(user, quiz, null, List.of()))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.ping(user, quiz, "jeton-inconnu"))
                .isInstanceOf(ConflictException.class);
    }

    private static String key(Object user, Object quiz) {
        return user + "|" + quiz;
    }
}
