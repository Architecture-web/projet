package com.skillquest.gamification.dto;

import java.util.List;
import java.util.UUID;

/**
 * Statistiques d'un quiz : nombre de participants (meilleur score de chacun), moyenne,
 * taux de réussite (score &gt;= 50 %) et répartition des scores en tranches pour le graphique circulaire.
 */
public final class QuizStatDtos {

    private QuizStatDtos() {
    }

    public record QuizStatView(UUID quizId, String title, long participants, double averageScore,
                               double passRate, List<ScoreBand> bands) {
    }

    /** Une tranche du graphique : nombre de participants dont le meilleur score est dans [min, max]. */
    public record ScoreBand(String label, int min, int max, long count, double percent) {
    }
}
