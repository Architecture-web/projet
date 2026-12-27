package com.skillquest.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Component
public class JwtProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtProvider.class);

    private final SecretKey key;
    private final long jwtExpirationMs;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtProvider(
        @Value("${app.jwt.secret:skillquest_super_secret_jwt_key_2026_at_least_256_bits_long}") String secret,
        @Value("${app.jwt.expiration-ms:900000}") long jwtExpirationMs,
        TokenBlacklistService tokenBlacklistService
    ) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.jwtExpirationMs = jwtExpirationMs;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    public String generateAccessToken(UUID userId, String email, Set<String> roles) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(userId.toString())
            .claim("email", email)
            .claim("roles", roles)
            .issuedAt(now)
            .expiration(expiryDate)
            .signWith(key)
            .compact();
    }

    public Claims getClaims(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public String getUserIdFromToken(String token) {
        return getClaims(token).getSubject();
    }

    public Instant getExpirationFromToken(String token) {
        return getClaims(token).getExpiration().toInstant();
    }

    public boolean validateToken(String token) {
        if (tokenBlacklistService.isBlacklisted(token)) {
            log.warn("Rejected blacklisted JWT token");
            return false;
        }
        try {
            // Un jeton est refusé après une déconnexion (jeton entier) ou un blocage du compte (identifiant du jeton)
            return !tokenBlacklistService.isBlacklisted(getClaims(token).getId());
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }
}
