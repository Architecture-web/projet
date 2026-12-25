package com.skillquest.gamification.client;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Appel synchrone REST vers auth-service : {@code GET /api/auth/users/{id}/summary} (e-mail, nom, rôles). */
@Component
public class AuthClient {

    private static final Logger log = LoggerFactory.getLogger(AuthClient.class);

    private final RestClient restClient;

    public AuthClient(RestClient authServiceRestClient) {
        this.restClient = authServiceRestClient;
    }

    /** Vide si auth-service est injoignable ou si l'utilisateur est inconnu : on ne bloque pas l'envoi des autres rappels. */
    public Optional<UserContact> fetchUser(UUID userId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/api/auth/users/{id}/summary", userId)
                    .retrieve()
                    .body(UserContact.class));
        } catch (RestClientException ex) {
            log.warn("Call to auth-service failed for user {}: {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserContact(UUID id, String fullName, String email, Set<String> roles) {
    }
}
