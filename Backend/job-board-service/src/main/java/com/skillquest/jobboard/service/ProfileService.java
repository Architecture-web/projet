package com.skillquest.jobboard.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.skillquest.jobboard.client.GamificationClient;
import com.skillquest.jobboard.client.GamificationClient.CertifiedProfile;
import com.skillquest.jobboard.domain.CandidateMatchingProfile;
import com.skillquest.jobboard.domain.CandidateProfileSnapshot;
import com.skillquest.jobboard.exception.GamificationUnavailableException;
import com.skillquest.jobboard.messaging.BadgeUnlockedEvent;
import com.skillquest.jobboard.repository.CandidateProfileSnapshotRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Fournit le {@link CandidateMatchingProfile} d'un candidat à partir de gamification-service,
 * et garde un snapshot local du dernier profil connu.
 */
@Service
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    private final GamificationClient gamificationClient;
    private final CandidateProfileSnapshotRepository snapshots;

    public ProfileService(GamificationClient gamificationClient, CandidateProfileSnapshotRepository snapshots) {
        this.gamificationClient = gamificationClient;
        this.snapshots = snapshots;
    }

    /**
     * Interroge gamification-service en direct (utilisé à la candidature : la vérification doit être réelle).
     * Un candidat inconnu de gamification-service obtient un profil vide.
     *
     * @throws GamificationUnavailableException si gamification-service est injoignable
     */
    public CandidateMatchingProfile fetchLive(String candidateId) {
        Optional<CertifiedProfile> certified = gamificationClient.getCertifiedProfile(candidateId);
        if (certified.isEmpty()) {
            return CandidateMatchingProfile.empty(candidateId);
        }
        CandidateMatchingProfile profile = toProfile(candidateId, certified.get());
        snapshots.save(CandidateProfileSnapshot.from(profile));
        return profile;
    }

    /**
     * Comme {@link #fetchLive} mais retombe sur le dernier snapshot connu si gamification-service
     * est injoignable (utilisé pour les recommandations, qui tolèrent des données un peu anciennes).
     */
    public CandidateMatchingProfile fetchWithFallback(String candidateId) {
        try {
            return fetchLive(candidateId);
        } catch (GamificationUnavailableException ex) {
            Optional<CandidateProfileSnapshot> snapshot = snapshots.findById(candidateId);
            if (snapshot.isPresent()) {
                log.warn("gamification-service indisponible : profil de {} servi depuis le snapshot local", candidateId);
                return snapshot.get().toProfile();
            }
            throw ex;
        }
    }

    /**
     * Réaction à un {@link BadgeUnlockedEvent} : rafraîchit le snapshot du candidat pour que ses
     * recommandations tiennent compte du nouveau badge. L'opération est idempotente.
     */
    public void refreshAfterBadgeUnlocked(BadgeUnlockedEvent event) {
        String candidateId = event.userId().toString();
        try {
            fetchLive(candidateId);
            log.info("[RabbitMQ] Badge '{}' débloqué par {} : profil recalculé depuis gamification-service",
                    event.badgeTitle(), candidateId);
        } catch (GamificationUnavailableException ex) {
            mergeBadgeIntoSnapshot(candidateId, event);
        }
    }

    private void mergeBadgeIntoSnapshot(String candidateId, BadgeUnlockedEvent event) {
        CandidateMatchingProfile current = snapshots.findById(candidateId)
                .map(CandidateProfileSnapshot::toProfile)
                .orElse(CandidateMatchingProfile.empty(candidateId));

        List<String> badges = new ArrayList<>(current.getVerifiedBadges());
        Set<String> tags = new LinkedHashSet<>(current.getVerifiedSkillTags());
        if (event.badgeTitle() != null && !badges.contains(event.badgeTitle())) {
            badges.add(event.badgeTitle());
        }
        addIfPresent(tags, event.badgeCode());
        addIfPresent(tags, event.badgeTitle());

        int xp = Math.max(current.getTotalXP(), event.totalXP());
        snapshots.save(CandidateProfileSnapshot.from(new CandidateMatchingProfile(candidateId, xp, badges, tags)));
        log.info("[RabbitMQ] Badge '{}' débloqué par {} : gamification-service injoignable, snapshot mis à jour avec l'événement",
                event.badgeTitle(), candidateId);
    }

    private static void addIfPresent(Set<String> tags, String value) {
        if (value != null && !value.isBlank()) {
            tags.add(value);
        }
    }

    static CandidateMatchingProfile toProfile(String candidateId, CertifiedProfile certified) {
        List<String> badgeTitles = new ArrayList<>();
        Set<String> tags = new LinkedHashSet<>();
        for (GamificationClient.UserBadge badge : certified.badgesOrEmpty()) {
            if (badge.title() != null) {
                badgeTitles.add(badge.title());
            }
            addIfPresent(tags, badge.codeName());
            addIfPresent(tags, badge.title());
        }
        for (GamificationClient.Certificate certificate : certified.certificatesOrEmpty()) {
            addIfPresent(tags, certificate.courseTitle());
        }
        return new CandidateMatchingProfile(candidateId, certified.totalXP(), badgeTitles, tags);
    }
}
