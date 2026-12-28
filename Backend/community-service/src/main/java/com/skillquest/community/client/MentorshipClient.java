package com.skillquest.community.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client HTTP synchrone (REST) vers mentorship-service : {@code GET /api/mentorship/mentors/{userId}/status}.
 * Enrichit les discussions du forum avec le statut Mentor Vérifié et la note moyenne en temps réel.
 */
@Component
public class MentorshipClient {

    private static final Logger log = LoggerFactory.getLogger(MentorshipClient.class);

    private final RestClient restClient;

    public MentorshipClient(RestClient mentorshipServiceRestClient) {
        this.restClient = mentorshipServiceRestClient;
    }

    public MentorStatusSummary fetchMentorStatus(String userId) {
        if (userId == null || userId.isBlank()) {
            return MentorStatusSummary.empty();
        }
        try {
            MentorStatusApiResponse resp = restClient.get()
                    .uri("/api/mentorship/mentors/{userId}/status", userId)
                    .retrieve()
                    .body(MentorStatusApiResponse.class);
            if (resp == null) {
                return MentorStatusSummary.empty();
            }
            log.info("[REST Synchrone] Statut mentor récupéré depuis mentorship-service pour userId={} -> verified={} note={}",
                    userId, resp.verified(), resp.averageRating());
            return new MentorStatusSummary(
                    resp.isMentor(),
                    resp.verified(),
                    resp.averageRating(),
                    resp.completedSessionsCount(),
                    true);
        } catch (RestClientException ex) {
            log.debug("[REST Synchrone] mentorship-service indisponible pour userId={} ({})", userId, ex.getMessage());
            return MentorStatusSummary.empty();
        }
    }

    public record MentorStatusSummary(
            boolean isMentor,
            boolean verified,
            double averageRating,
            int completedSessionsCount,
            boolean syncedFromMentorshipService) {

        public static MentorStatusSummary empty() {
            return new MentorStatusSummary(false, false, 0.0, 0, false);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MentorStatusApiResponse(
            String userId,
            boolean isMentor,
            boolean verified,
            double averageRating,
            int completedSessionsCount,
            List<String> specialties) {
    }
}
