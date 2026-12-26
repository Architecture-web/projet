package com.skillquest.jobboard.client;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.skillquest.jobboard.config.JobBoardProperties;
import com.skillquest.jobboard.exception.GamificationUnavailableException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Communication synchrone REST (AWD Exigence 1) : demande à gamification-service le profil certifié
 * d'un candidat (XP, badges, certificats) pour vérifier son niveau réel au moment de postuler.
 */
@Component
public class GamificationClient {

    private static final Logger log = LoggerFactory.getLogger(GamificationClient.class);

    private final RestClient restClient;

    public GamificationClient(JobBoardProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.gamification().connectTimeout().toMillis());
        factory.setReadTimeout((int) props.gamification().readTimeout().toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(props.gamification().baseUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * Appelle {@code GET /api/certifications/{userId}}.
     *
     * @return le profil, ou vide si gamification-service ne connaît pas ce candidat (404)
     * @throws GamificationUnavailableException si le service est injoignable ou en erreur
     */
    public Optional<CertifiedProfile> getCertifiedProfile(String userId) {
        try {
            log.info("[REST Synchrone] GET /api/certifications/{} vers gamification-service", userId);
            CertifiedProfile profile = restClient.get()
                    .uri("/api/certifications/{userId}", userId)
                    .retrieve()
                    .body(CertifiedProfile.class);
            return Optional.ofNullable(profile);
        } catch (HttpClientErrorException.NotFound ex) {
            log.info("[REST Synchrone] Aucun profil gamification pour {}", userId);
            return Optional.empty();
        } catch (RestClientException ex) {
            log.warn("[REST Synchrone] gamification-service indisponible : {}", ex.getMessage());
            throw new GamificationUnavailableException("gamification-service est injoignable", ex);
        }
    }

    /**
     * Appelle {@code GET /api/gamification/leaderboard?limit=N} : les étudiants classés par XP décroissante
     * (50 au maximum côté gamification-service).
     *
     * @throws GamificationUnavailableException si le service est injoignable ou en erreur
     */
    public List<LeaderboardEntry> getLeaderboard(int limit) {
        try {
            List<LeaderboardEntry> board = restClient.get()
                    .uri("/api/gamification/leaderboard?limit={limit}", Math.min(Math.max(limit, 1), 50))
                    .retrieve()
                    .body(new org.springframework.core.ParameterizedTypeReference<List<LeaderboardEntry>>() { });
            return board == null ? List.of() : board;
        } catch (RestClientException ex) {
            log.warn("[REST Synchrone] classement gamification indisponible : {}", ex.getMessage());
            throw new GamificationUnavailableException("gamification-service est injoignable", ex);
        }
    }

    /** Une ligne du classement de gamification-service. */
    public record LeaderboardEntry(int rank, String userId, int totalXP, int currentLevel) {
    }

    /** Profil certifié renvoyé par gamification-service (seuls les champs utiles sont lus). */
    public record CertifiedProfile(String userId, int totalXP, int currentLevel,
                                   List<UserBadge> badges, List<Certificate> certificates) {

        public List<UserBadge> badgesOrEmpty() {
            return badges == null ? List.of() : badges;
        }

        public List<Certificate> certificatesOrEmpty() {
            return certificates == null ? List.of() : certificates;
        }
    }

    public record UserBadge(Long badgeId, String codeName, String title, String description,
                            String iconUrl, Instant unlockedAt) {
    }

    public record Certificate(String id, String userId, String courseId, String studentFullName,
                              String courseTitle, String certificateHash, Instant issuedAt) {
    }
}
