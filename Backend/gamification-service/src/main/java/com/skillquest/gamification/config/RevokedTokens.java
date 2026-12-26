package com.skillquest.gamification.config;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Jetons révoqués à la déconnexion, annoncés par auth-service (clé auth.token.revoked).
 * Chaque instance a sa propre file temporaire. La liste est en mémoire : après un redémarrage, un jeton révoqué
 * auparavant redevient accepté jusqu'à son expiration (15 minutes au plus).
 */
public class RevokedTokens implements OAuth2TokenValidator<Jwt> {

    private final Map<String, Instant> revoked = new ConcurrentHashMap<>();

    public record TokenRevokedEvent(String jti, Instant expiresAt) {
    }

    @RabbitListener(bindings = @QueueBinding(value = @Queue, key = "auth.token.revoked",
            exchange = @Exchange(name = "skillquest.events", type = "topic")))
    public void onTokenRevoked(TokenRevokedEvent event) {
        if (event.jti() == null || event.expiresAt() == null) {
            return;
        }
        revoked.values().removeIf(expiry -> expiry.isBefore(Instant.now()));
        revoked.put(event.jti(), event.expiresAt());
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        return jwt.getId() != null && revoked.containsKey(jwt.getId())
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Session fermée", null))
                : OAuth2TokenValidatorResult.success();
    }
}
