package com.skillquest.mentorship.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client HTTP synchrone (REST) vers community-service : {@code GET /api/community/users/{userId}/stats}.
 * Permet à mentorship-service de vérifier la réputation communautaire réelle d'un candidat mentor.
 */
@Component
public class CommunityClient {

    private static final Logger log = LoggerFactory.getLogger(CommunityClient.class);

    private final RestClient restClient;

    public CommunityClient(RestClient communityServiceRestClient) {
        this.restClient = communityServiceRestClient;
    }

    public CommunityUserStats fetchUserStats(String userId) {
        if (userId == null || userId.isBlank()) {
            return CommunityUserStats.fallback(userId);
        }
        try {
            CommunityStatsResponse resp = restClient.get()
                    .uri("/api/community/users/{userId}/stats", userId)
                    .retrieve()
                    .body(CommunityStatsResponse.class);
            if (resp == null) {
                return CommunityUserStats.fallback(userId);
            }
            log.info("[REST Synchrone] Stats communautaires récupérées depuis community-service pour userId={} -> score={} eligible={}",
                    userId, resp.reputationScore(), resp.eligibleForMentorship());
            return new CommunityUserStats(
                    userId,
                    resp.threadsCount(),
                    resp.commentsCount(),
                    resp.acceptedSolutionsCount(),
                    resp.totalUpvotes(),
                    resp.sharedResourcesCount(),
                    resp.abuseReportsAgainstCount(),
                    resp.reputationScore(),
                    resp.eligibleForMentorship(),
                    true);
        } catch (RestClientException ex) {
            log.warn("[REST Synchrone] community-service indisponible pour userId={} ({})", userId, ex.getMessage());
            return CommunityUserStats.fallback(userId);
        }
    }

    public record CommunityUserStats(
            String userId,
            int threadsCount,
            int commentsCount,
            int acceptedSolutionsCount,
            int totalUpvotes,
            int sharedResourcesCount,
            int abuseReportsAgainstCount,
            int reputationScore,
            boolean eligibleForMentorship,
            boolean syncedFromCommunityService) {

        public static CommunityUserStats fallback(String userId) {
            return new CommunityUserStats(userId, 0, 0, 0, 0, 0, 0, 0, false, false);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CommunityStatsResponse(
            String userId,
            int threadsCount,
            int commentsCount,
            int acceptedSolutionsCount,
            int totalUpvotes,
            int sharedResourcesCount,
            int abuseReportsAgainstCount,
            int reputationScore,
            boolean eligibleForMentorship) {
    }
}
