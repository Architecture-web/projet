package com.skillquest.community.client;

import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client HTTP synchrone (REST) vers auth-service : {@code GET /api/auth/users/{id}/summary}.
 */
@Component
public class AuthClient {

    private static final Logger log = LoggerFactory.getLogger(AuthClient.class);

    private final RestClient restClient;

    public AuthClient(RestClient authServiceRestClient) {
        this.restClient = authServiceRestClient;
    }

    /**
     * Récupère le profil résumé de l'auteur en direct depuis auth-service.
     * En cas d'indisponibilité de auth-service, retourne un repli explicite ({@code enrichedFromAuthService=false}).
     */
    public AuthUserSummary fetchUserSummary(String userId, String fallbackName) {
        if (userId == null || userId.isBlank()) {
            return AuthUserSummary.fallback("anonymous", fallbackName);
        }
        try {
            UserSummaryApiResponse response = restClient.get()
                    .uri("/api/auth/users/{id}/summary", userId)
                    .retrieve()
                    .body(UserSummaryApiResponse.class);
            if (response == null || response.fullName() == null || response.fullName().isBlank()) {
                log.warn("[REST Synchrone] Réponse vide de auth-service pour userId={}", userId);
                return AuthUserSummary.fallback(userId, fallbackName);
            }
            log.info("[REST Synchrone] Profil récupéré depuis auth-service pour userId={} -> {}", userId, response.fullName());
            return new AuthUserSummary(
                    userId,
                    response.fullName(),
                    response.avatarUrl(),
                    response.roles() == null ? Set.of() : response.roles(),
                    response.isActive() == null || response.isActive(),
                    true);
        } catch (RestClientException ex) {
            log.warn("[REST Synchrone] Appel auth-service échoué pour userId={} ({})", userId, ex.getMessage());
            return AuthUserSummary.fallback(userId, fallbackName);
        }
    }

    public record AuthUserSummary(
            String id,
            String fullName,
            String avatarUrl,
            Set<String> roles,
            boolean active,
            boolean enrichedFromAuthService) {

        public static AuthUserSummary fallback(String userId, String fallbackName) {
            String displayName = (fallbackName != null && !fallbackName.isBlank())
                    ? fallbackName
                    : "Membre #" + (userId.length() > 8 ? userId.substring(0, 8) : userId);
            return new AuthUserSummary(userId, displayName, null, Set.of(), true, false);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UserSummaryApiResponse(
            String id,
            String fullName,
            String email,
            Set<String> roles,
            Boolean isActive,
            String avatarUrl) {
    }
}
