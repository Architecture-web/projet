package com.skillquest.gamification.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.skillquest.gamification.domain.Badge;
import com.skillquest.gamification.dto.BadgeStatDtos.BadgeStatView;
import com.skillquest.gamification.repository.BadgeRepository;
import com.skillquest.gamification.repository.UserBadgeRepository;
import com.skillquest.gamification.repository.UserProfileRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Statistiques des badges : les plus débloqués en premier, avec la part des joueurs et une rareté.
 */
@Service
public class BadgeStatsService {

    static final double RARE_BELOW_PERCENT = 20.0;
    static final double VERY_RARE_BELOW_PERCENT = 5.0;

    private final BadgeRepository badges;
    private final UserBadgeRepository userBadges;
    private final UserProfileRepository profiles;

    public BadgeStatsService(BadgeRepository badges, UserBadgeRepository userBadges,
                             UserProfileRepository profiles) {
        this.badges = badges;
        this.userBadges = userBadges;
        this.profiles = profiles;
    }

    @Transactional(readOnly = true)
    public List<BadgeStatView> stats() {
        long players = profiles.count();
        Map<Long, Long> unlocks = userBadges.countUnlocksPerBadge().stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return badges.findAll().stream()
                .map(badge -> view(badge, unlocks.getOrDefault(badge.getId(), 0L), players))
                .sorted(Comparator.comparingLong(BadgeStatView::unlockedCount).reversed()
                        .thenComparing(BadgeStatView::title))
                .toList();
    }

    static BadgeStatView view(Badge badge, long unlockedCount, long players) {
        double percent = players == 0 ? 0.0 : 100.0 * unlockedCount / players;
        return new BadgeStatView(badge.getId(), badge.getCodeName(), badge.getTitle(), unlockedCount,
                Math.round(percent * 10) / 10.0, rarity(unlockedCount, percent));
    }

    static String rarity(long unlockedCount, double percent) {
        if (unlockedCount == 0) {
            return "JAMAIS_DEBLOQUE";
        }
        if (percent < VERY_RARE_BELOW_PERCENT) {
            return "TRES_RARE";
        }
        if (percent < RARE_BELOW_PERCENT) {
            return "RARE";
        }
        return "COMMUN";
    }
}
