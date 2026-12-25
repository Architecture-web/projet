package com.skillquest.gamification.dto;

/**
 * Statistique d'un badge : combien de joueurs l'ont débloqué, et sa rareté.
 * rarity : COMMUN, RARE (moins de 20 % des joueurs), TRES_RARE (moins de 5 %), JAMAIS_DEBLOQUE.
 */
public final class BadgeStatDtos {

    private BadgeStatDtos() {
    }

    public record BadgeStatView(Long badgeId, String codeName, String title, long unlockedCount,
                                double percentOfPlayers, String rarity) {
    }
}
