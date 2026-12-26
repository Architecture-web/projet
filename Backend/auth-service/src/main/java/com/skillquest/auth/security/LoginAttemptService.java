package com.skillquest.auth.security;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protection contre la force brute. La limite stricte porte sur le compte visé ; celle par adresse IP est large,
 * car toute une classe peut partager la même IP : une seule personne ne doit pas bloquer les autres.
 */
@Service
public class LoginAttemptService {

    static final int MAX_PER_ACCOUNT = 5;
    static final int MAX_PER_IP = 100;
    static final int MAX_EMAILS_PER_ACCOUNT = 3;
    static final int MAX_EMAILS_PER_IP = 60;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private record Attempts(int count, Instant windowStart) {
        boolean isOver(Instant now) {
            return now.isAfter(windowStart.plus(WINDOW));
        }
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public void checkLoginAllowed(String email, String ip) {
        check("login:" + email, MAX_PER_ACCOUNT);
        check("login-ip:" + ip, MAX_PER_IP);
    }

    public void recordFailedLogin(String email, String ip) {
        increment("login:" + email);
        increment("login-ip:" + ip);
    }

    public void resetLoginAttempts(String email) {
        attempts.remove("login:" + email);
    }

    /** Codes à 6 chiffres : la clé contient l'usage et l'e-mail du compte. */
    public void checkCodeAllowed(String key) {
        check("code:" + key, MAX_PER_ACCOUNT);
    }

    public void recordFailedCode(String key) {
        increment("code:" + key);
    }

    public void resetCodeAttempts(String key) {
        attempts.remove("code:" + key);
    }

    /** Limite les e-mails envoyés à la demande (mot de passe oublié, renvoi du code). */
    public void checkResetRateLimit(String email, String ip) {
        check("mail:" + email, MAX_EMAILS_PER_ACCOUNT);
        check("mail-ip:" + ip, MAX_EMAILS_PER_IP);
        increment("mail:" + email);
        increment("mail-ip:" + ip);
    }

    @Scheduled(fixedDelayString = "PT15M")
    void removeExpired() {
        Instant now = Instant.now();
        attempts.values().removeIf(a -> a.isOver(now));
    }

    private void check(String key, int max) {
        Attempts current = attempts.get(key);
        Instant now = Instant.now();
        if (current != null && !current.isOver(now) && current.count() >= max) {
            long minutes = Duration.between(now, current.windowStart().plus(WINDOW)).toMinutes() + 1;
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Trop de tentatives. Réessayez dans " + minutes + " min.");
        }
    }

    private void increment(String key) {
        Instant now = Instant.now();
        // Le blocage dure 15 minutes après le dernier essai compté
        attempts.compute(key, (k, a) -> new Attempts(a == null || a.isOver(now) ? 1 : a.count() + 1, now));
    }
}
