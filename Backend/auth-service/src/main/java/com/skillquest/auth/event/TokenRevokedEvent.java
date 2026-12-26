package com.skillquest.auth.event;

import java.time.Instant;

/** Jeton d'accès révoqué à la déconnexion : les autres services doivent le refuser jusqu'à son expiration. */
public record TokenRevokedEvent(String jti, Instant expiresAt) {
}
