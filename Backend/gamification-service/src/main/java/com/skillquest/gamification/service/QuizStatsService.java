package com.skillquest.gamification.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.skillquest.gamification.domain.Quiz;
import com.skillquest.gamification.dto.QuizStatDtos.QuizStatView;
import com.skillquest.gamification.dto.QuizStatDtos.ScoreBand;
import com.skillquest.gamification.repository.QuizAttemptRepository;
import com.skillquest.gamification.repository.QuizRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Statistiques des quiz pour le dashboard administrateur.
 * Chaque joueur compte une fois, avec son meilleur score sur le quiz.
 */
@Service
public class QuizStatsService {

    static final int PASS_PERCENT = 50;

    private static final String[] LABELS = {"Moins de 50 %", "50 à 69 %", "70 à 89 %", "90 à 100 %"};
    private static final int[] MINS = {0, 50, 70, 90};
    private static final int[] MAXS = {49, 69, 89, 100};

    private final QuizRepository quizzes;
    private final QuizAttemptRepository attempts;

    public QuizStatsService(QuizRepository quizzes, QuizAttemptRepository attempts) {
        this.quizzes = quizzes;
        this.attempts = attempts;
    }

    @Transactional(readOnly = true)
    public List<QuizStatView> stats() {
        Map<UUID, List<Integer>> bestByQuiz = new HashMap<>();
        for (Object[] row : attempts.bestScoresPerQuizAndUser()) {
            bestByQuiz.computeIfAbsent((UUID) row[0], k -> new ArrayList<>()).add(((Number) row[2]).intValue());
        }
        return quizzes.findAllByOrderByCourseIdAscCreatedAtAsc().stream()
                .map(quiz -> summarize(quiz, bestByQuiz.getOrDefault(quiz.getId(), List.of())))
                .toList();
    }

    static QuizStatView summarize(Quiz quiz, List<Integer> bestScores) {
        return summarize(quiz.getId(), quiz.getTitle(), bestScores);
    }

    /** Calcul pur (sans base de données), utilisé par {@link #stats()} et par les tests. */
    static QuizStatView summarize(UUID quizId, String title, List<Integer> bestScores) {
        long participants = bestScores.size();
        double average = participants == 0 ? 0.0 : bestScores.stream().mapToInt(Integer::intValue).average().getAsDouble();
        long passed = bestScores.stream().filter(score -> score >= PASS_PERCENT).count();
        List<ScoreBand> bands = new ArrayList<>();
        for (int i = 0; i < LABELS.length; i++) {
            final int min = MINS[i];
            final int max = MAXS[i];
            long count = bestScores.stream().filter(score -> score >= min && score <= max).count();
            double percent = participants == 0 ? 0.0 : round1(100.0 * count / participants);
            bands.add(new ScoreBand(LABELS[i], min, max, count, percent));
        }
        return new QuizStatView(quizId, title, participants, round1(average),
                participants == 0 ? 0.0 : round1(100.0 * passed / participants), bands);
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
