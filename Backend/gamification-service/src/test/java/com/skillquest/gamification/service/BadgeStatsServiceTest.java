package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.skillquest.gamification.domain.Badge;
import com.skillquest.gamification.dto.BadgeStatDtos.BadgeStatView;
import com.skillquest.gamification.repository.BadgeRepository;
import com.skillquest.gamification.repository.UserBadgeRepository;
import com.skillquest.gamification.repository.UserProfileRepository;

import org.junit.jupiter.api.Test;

class BadgeStatsServiceTest {

    @Test
    void rarityFollowsTheShareOfPlayers() {
        assertThat(BadgeStatsService.rarity(0, 0.0)).isEqualTo("JAMAIS_DEBLOQUE");
        assertThat(BadgeStatsService.rarity(1, 3.0)).isEqualTo("TRES_RARE");
        assertThat(BadgeStatsService.rarity(2, 10.0)).isEqualTo("RARE");
        assertThat(BadgeStatsService.rarity(9, 45.0)).isEqualTo("COMMUN");
    }

    @Test
    void theViewGivesThePercentageRoundedToOneDecimal() {
        Badge badge = new Badge("ALGO_MASTER", "Algorithmique Avancée", "desc", null, 300);

        BadgeStatView view = BadgeStatsService.view(badge, 1, 3);

        assertThat(view.percentOfPlayers()).isEqualTo(33.3);
        assertThat(view.rarity()).isEqualTo("COMMUN");
        assertThat(view.unlockedCount()).isEqualTo(1);
    }

    @Test
    void noPlayersMeansNoPercentageAndNeverUnlocked() {
        Badge badge = new Badge("NEW", "Nouveau", "desc", null, null);

        BadgeStatView view = BadgeStatsService.view(badge, 0, 0);

        assertThat(view.percentOfPlayers()).isZero();
        assertThat(view.rarity()).isEqualTo("JAMAIS_DEBLOQUE");
    }

}
