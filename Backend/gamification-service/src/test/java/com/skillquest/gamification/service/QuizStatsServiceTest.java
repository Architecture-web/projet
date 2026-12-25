package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.dto.QuizStatDtos.QuizStatView;

import org.junit.jupiter.api.Test;

class QuizStatsServiceTest {

    @Test
    void summarizesBestScoresIntoBandsAndPassRate() {
        QuizStatView view = QuizStatsService.summarize(UUID.randomUUID(), "Quiz test",
                List.of(10, 55, 75, 95, 100));

        assertThat(view.participants()).isEqualTo(5);
        assertThat(view.averageScore()).isEqualTo(67.0);
        assertThat(view.passRate()).isEqualTo(80.0);
        assertThat(view.bands()).hasSize(4);
        assertThat(view.bands().get(0).count()).isEqualTo(1);   // 10
        assertThat(view.bands().get(1).count()).isEqualTo(1);   // 55
        assertThat(view.bands().get(2).count()).isEqualTo(1);   // 75
        assertThat(view.bands().get(3).count()).isEqualTo(2);   // 95, 100
        assertThat(view.bands().get(3).percent()).isEqualTo(40.0);
    }

    @Test
    void boundaryScoresFallInTheRightBand() {
        QuizStatView view = QuizStatsService.summarize(UUID.randomUUID(), "Bornes", List.of(49, 50, 69, 70, 89, 90));

        assertThat(view.bands().get(0).count()).isEqualTo(1);
        assertThat(view.bands().get(1).count()).isEqualTo(2);
        assertThat(view.bands().get(2).count()).isEqualTo(2);
        assertThat(view.bands().get(3).count()).isEqualTo(1);
    }

    @Test
    void quizWithoutAttemptsHasZeroPercentages() {
        QuizStatView view = QuizStatsService.summarize(UUID.randomUUID(), "Vide", List.of());

        assertThat(view.participants()).isZero();
        assertThat(view.averageScore()).isZero();
        assertThat(view.passRate()).isZero();
        assertThat(view.bands()).allSatisfy(band -> assertThat(band.percent()).isZero());
    }
}
