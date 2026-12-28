package com.skillquest.community.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client HTTP synchrone optionnel vers gamification-service : {@code GET /api/certifications/{userId}}.
 */
@Component
public class GamificationClient {

    private static final Logger log = LoggerFactory.getLogger(GamificationClient.class);

    private final RestClient restClient;

    public GamificationClient(RestClient gamificationServiceRestClient) {
        this.restClient = gamificationServiceRestClient;
    }

    public CertificationSummary fetchCertificationSummary(String userId) {
        if (userId == null || userId.isBlank()) {
            return CertificationSummary.empty();
        }
        try {
            CertificationApiResponse response = restClient.get()
                    .uri("/api/certifications/{userId}", userId)
                    .retrieve()
                    .body(CertificationApiResponse.class);
            if (response == null) {
                return CertificationSummary.empty();
            }
            int badgeCount = response.verifiedBadges() == null ? 0 : response.verifiedBadges().size();
            log.info("[REST Synchrone] Badges récupérés depuis gamification-service pour userId={} (XP={}, badges={})",
                    userId, response.totalXP(), badgeCount);
            return new CertificationSummary(response.totalXP(), badgeCount, true);
        } catch (RestClientException ex) {
            log.debug("[REST Synchrone] gamification-service indisponible pour userId={} ({})", userId, ex.getMessage());
            return CertificationSummary.empty();
        }
    }

    public record CertificationSummary(int totalXP, int verifiedBadgesCount, boolean syncedFromGamification) {
        public static CertificationSummary empty() {
            return new CertificationSummary(0, 0, false);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CertificationApiResponse(int totalXP, List<Object> verifiedBadges) {
    }
}
