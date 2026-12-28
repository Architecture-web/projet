package com.skillquest.course.client;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Appel synchrone REST vers auth-service : {@code GET /api/auth/users/{id}/summary} (nom imprime sur le certificat). */
@Component
public class AuthClient {

    private static final Logger log = LoggerFactory.getLogger(AuthClient.class);

    private final RestClient restClient;

    public AuthClient(RestClient authServiceRestClient) {
        this.restClient = authServiceRestClient;
    }

    /** Vide si auth-service est injoignable ou si l'utilisateur est inconnu : la fin du cours n'est pas bloquee. */
    public Optional<String> fetchFullName(String userId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/api/auth/users/{id}/summary", userId)
                    .retrieve()
                    .body(UserSummary.class))
                    .map(UserSummary::fullName);
        } catch (RestClientException ex) {
            log.warn("Call to auth-service failed for user {}: {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UserSummary(String fullName) {
    }
}
