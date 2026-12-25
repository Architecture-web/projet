package com.skillquest.auth.security;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protection contre les attaques par force brute (login) et limitation de débit (forgot-password / OTP).
 */
@Service
public class LoginAttemptService {

    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private static final int MAX_RESET_REQUESTS = 3;
    private static final Duration RESET_WINDOW = Duration.ofMinutes(15);

    private static class AttemptRecord {
        int count;
        Instant windowStart;
        Instant lockedUntil;

        AttemptRecord(int count, Instant windowStart, Instant lockedUntil) {
            this.count = count;
            this.windowStart = windowStart;
            this.lockedUntil = lockedUntil;
        }
    }

    private final Map<String, AttemptRecord> loginAttempts = new ConcurrentHashMap<>();
    private final Map<String, AttemptRecord> resetRateLimits = new ConcurrentHashMap<>();

    public void checkLoginAllowed(String email, String ip) {
        checkNotLocked(loginAttempts, "email:" + email);
        if (ip != null && !ip.isBlank()) {
            checkNotLocked(loginAttempts, "ip:" + ip);
        }
    }

    public void recordFailedLogin(String email, String ip) {
        incrementAttempt(loginAttempts, "email:" + email, MAX_LOGIN_ATTEMPTS, LOCK_DURATION);
        if (ip != null && !ip.isBlank()) {
            incrementAttempt(loginAttempts, "ip:" + ip, MAX_LOGIN_ATTEMPTS, LOCK_DURATION);
        }
    }

    public void resetLoginAttempts(String email, String ip) {
        loginAttempts.remove("email:" + email);
        if (ip != null && !ip.isBlank()) {
            loginAttempts.remove("ip:" + ip);
        }
    }

    public void checkResetRateLimit(String email, String ip) {
        enforceRateLimit(resetRateLimits, "email:" + email);
        if (ip != null && !ip.isBlank()) {
            enforceRateLimit(resetRateLimits, "ip:" + ip);
        }
    }

    private void checkNotLocked(Map<String, AttemptRecord> store, String key) {
        AttemptRecord record = store.get(key);
        if (record == null || record.lockedUntil == null) {
            return;
        }
        Instant now = Instant.now();
        if (now.isBefore(record.lockedUntil)) {
            long minutesLeft = Math.max(1, Duration.between(now, record.lockedUntil).toMinutes() + 1);
            throw new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "Trop de tentatives échouées. Compte temporairement bloqué (" + minutesLeft + " min restantes)."
            );
        }
        store.remove(key);
    }

    private void incrementAttempt(Map<String, AttemptRecord> store, String key, int maxAttempts, Duration lockDuration) {
        Instant now = Instant.now();
        store.compute(key, (k, existing) -> {
            if (existing == null || (existing.lockedUntil != null && now.isAfter(existing.lockedUntil))) {
                return new AttemptRecord(1, now, null);
            }
            existing.count += 1;
            if (existing.count >= maxAttempts) {
                existing.lockedUntil = now.plus(lockDuration);
            }
            return existing;
        });
    }

    private void enforceRateLimit(Map<String, AttemptRecord> store, String key) {
        Instant now = Instant.now();
        AttemptRecord updated = store.compute(key, (k, existing) -> {
            if (existing == null || now.isAfter(existing.windowStart.plus(RESET_WINDOW))) {
                return new AttemptRecord(1, now, null);
            }
            existing.count += 1;
            return existing;
        });
        if (updated.count > MAX_RESET_REQUESTS) {
            throw new ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "Trop de demandes envoyées. Veuillez patienter 15 minutes avant de réessayer."
            );
        }
    }
}
