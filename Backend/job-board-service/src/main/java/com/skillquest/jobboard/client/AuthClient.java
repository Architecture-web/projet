package com.skillquest.jobboard.client;

import java.util.Optional;
import java.util.Set;

import com.skillquest.jobboard.config.JobBoardProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Communication synchrone REST vers auth-service : retrouve le nom, l'e-mail et le rôle d'un utilisateur
 * pour pouvoir lui envoyer une notification.
 */
@Component
public class AuthClient {

    private static final Logger log = LoggerFactory.getLogger(AuthClient.class);

    private final RestClient restClient;

    public AuthClient(JobBoardProperties props,
                      @Value("${INTERNAL_API_KEY:skillquest-dev-internal-key}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.auth().connectTimeout().toMillis());
        factory.setReadTimeout((int) props.auth().readTimeout().toMillis());
        this.restClient = RestClient.builder().baseUrl(props.auth().baseUrl()).requestFactory(factory)
                .defaultHeader("X-Internal-Key", internalKey).build();
    }

    /**
     * Appelle {@code GET /api/auth/users/{id}/summary}. Renvoie vide si l'utilisateur est inconnu ou si
     * auth-service est injoignable : un étudiant en erreur ne doit pas bloquer la notification des autres.
     */
    public Optional<UserSummary> getUser(String userId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/api/auth/users/{id}/summary", userId)
                    .retrieve()
                    .body(UserSummary.class));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientException ex) {
            log.warn("auth-service : impossible de lire l'utilisateur {} : {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }

    /** Résumé d'un utilisateur renvoyé par auth-service (seuls les champs utiles sont lus). */
    public record UserSummary(String id, String fullName, String email, Set<String> roles, Boolean isActive) {

        /** Nom à afficher : le nom complet, sinon l'adresse e-mail. */
        public String displayName() {
            return fullName == null || fullName.isBlank() ? email : fullName;
        }

        /** Compte actif, avec le rôle étudiant et une adresse e-mail : peut recevoir une notification d'offre. */
        public boolean canReceiveJobNotifications() {
            return Boolean.TRUE.equals(isActive) && roles != null && roles.contains("ROLE_STUDENT")
                    && email != null && !email.isBlank();
        }
    }
}
