package com.skillquest.auth.service;

import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.RefreshTokenRepository;
import com.skillquest.auth.security.TokenBlacklistService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class SessionService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenBlacklistService tokenBlacklistService;
    private final ApplicationEventPublisher events;

    public SessionService(RefreshTokenRepository refreshTokenRepository, TokenBlacklistService tokenBlacklistService,
                          ApplicationEventPublisher events) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenBlacklistService = tokenBlacklistService;
        this.events = events;
    }

    /** Ferme immédiatement toutes les sessions : les jetons d'accès encore valables sont refusés par tous les services. */
    @Transactional
    public void closeAll(User user) {
        refreshTokenRepository.findByUserAndAccessExpiresAtAfter(user, Instant.now()).forEach(session -> {
            tokenBlacklistService.blacklist(session.getAccessJti(), session.getAccessExpiresAt());
            events.publishEvent(new TokenRevokedEvent(session.getAccessJti(), session.getAccessExpiresAt()));
        });
        refreshTokenRepository.revokeAllByUser(user);
    }
}
