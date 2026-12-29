package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.dto.QuizDtos.AdminQuizView;
import com.skillquest.gamification.dto.QuizDtos.AnswerRequest;
import com.skillquest.gamification.dto.QuizDtos.AttemptResult;
import com.skillquest.gamification.dto.QuizDtos.OptionUpsert;
import com.skillquest.gamification.dto.QuizDtos.QuestionUpsert;
import com.skillquest.gamification.dto.QuizDtos.QuizUpsert;
import com.skillquest.gamification.exception.BadRequestException;
import com.skillquest.gamification.exception.ConflictException;
import com.skillquest.gamification.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Fenêtre d'ouverture d'un quiz : tous les étudiants le passent dans le même créneau. */
class QuizWindowTest extends IntegrationTestBase {

    @Autowired
    private AdminService admin;
    @Autowired
    private QuizService quizService;

    @Test
    void quizCannotBeReadOrPlayedBeforeItOpens() {
        AdminQuizView quiz = create(Instant.now().plus(Duration.ofHours(2)), Instant.now().plus(Duration.ofHours(3)));
        UUID student = UUID.randomUUID();

        assertThatThrownBy(() -> quizService.get(quiz.id()))
                .isInstanceOf(ConflictException.class).hasMessageContaining("ouvrira");
        assertThatThrownBy(() -> quizService.submit(student, quiz.id(), answers(quiz)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("ouvrira");
    }

    @Test
    void quizCanBePlayedInsideItsWindow() {
        AdminQuizView quiz = create(Instant.now().minus(Duration.ofHours(1)), Instant.now().plus(Duration.ofHours(1)));

        assertThat(quizService.get(quiz.id()).opensAt()).isNotNull();
        AttemptResult result = quizService.submit(UUID.randomUUID(), quiz.id(), answers(quiz));
        assertThat(result.totalQuestions()).isEqualTo(2);
    }

    @Test
    void quizCannotBePlayedAfterItCloses() {
        AdminQuizView quiz = create(Instant.now().minus(Duration.ofHours(2)), Instant.now().minus(Duration.ofHours(1)));

        assertThatThrownBy(() -> quizService.get(quiz.id()))
                .isInstanceOf(ConflictException.class).hasMessageContaining("fermé");
    }

    @Test
    void closingTimeMustBeAfterOpeningTime() {
        Instant opens = Instant.now().plus(Duration.ofHours(2));
        assertThatThrownBy(() -> create(opens, opens.minus(Duration.ofMinutes(5))))
                .isInstanceOf(BadRequestException.class);
    }

    private AdminQuizView create(Instant opensAt, Instant closesAt) {
        return admin.createQuiz(new QuizUpsert("c-window", "Quiz fenêtre", null, 10, List.of(
                new QuestionUpsert("Q1 ?", List.of(new OptionUpsert("A", true), new OptionUpsert("B", false))),
                new QuestionUpsert("Q2 ?", List.of(new OptionUpsert("A", true), new OptionUpsert("B", false)))),
                opensAt, closesAt, null));
    }

    private static List<AnswerRequest> answers(AdminQuizView quiz) {
        return quiz.questions().stream()
                .map(q -> new AnswerRequest(q.id(), q.options().get(0).id()))
                .toList();
    }
}
