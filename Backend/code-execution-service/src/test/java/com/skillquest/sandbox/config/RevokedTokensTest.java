package com.skillquest.sandbox.config;

import java.time.Instant;
import java.util.UUID;

import com.nimbusds.jwt.SignedJWT;
import com.skillquest.sandbox.support.TestJwt;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Un jeton révoqué à la déconnexion est refusé, les autres restent acceptés. */
class RevokedTokensTest {

    private final RevokedTokens revokedTokens = new RevokedTokens();
    private final JwtDecoder decoder = new SecurityConfig().jwtDecoder(TestJwt.DEFAULT_SECRET, revokedTokens);

    @Test
    void aTokenIsRefusedOnceItsSessionIsClosed() throws Exception {
        String closed = TestJwt.token(UUID.randomUUID(), "ROLE_STUDENT");
        String other = TestJwt.token(UUID.randomUUID(), "ROLE_STUDENT");
        assertThat(decoder.decode(closed).getId()).isNotNull();

        String jti = SignedJWT.parse(closed).getJWTClaimsSet().getJWTID();
        revokedTokens.onTokenRevoked(new RevokedTokens.TokenRevokedEvent(jti, Instant.now().plusSeconds(600)));

        assertThatThrownBy(() -> decoder.decode(closed)).isInstanceOf(JwtValidationException.class);
        assertThat(decoder.decode(other).getId()).isNotNull();
    }
}
