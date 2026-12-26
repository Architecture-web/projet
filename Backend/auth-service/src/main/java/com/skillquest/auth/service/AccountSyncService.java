package com.skillquest.auth.service;

import com.skillquest.auth.client.GamificationClient;
import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.event.UserCreated;
import com.skillquest.auth.event.UserRegisteredEvent;
import com.skillquest.auth.messaging.EventBusManager;
import com.skillquest.auth.model.User;
import com.skillquest.auth.repository.UserRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Prévient les autres services après la création d'un compte : profil joueur (REST) et UserRegisteredEvent (RabbitMQ).
 * Ce qui échoue reste marqué « à faire » en base et est retenté : une panne passagère ne fait rien perdre.
 */
@Service
public class AccountSyncService {

    private final UserRepository users;
    private final GamificationClient gamification;
    private final EventBusManager events;

    public AccountSyncService(UserRepository users, GamificationClient gamification, EventBusManager events) {
        this.users = users;
        this.gamification = gamification;
        this.events = events;
    }

    @Async
    @TransactionalEventListener
    public void onUserCreated(UserCreated event) {
        users.findById(event.userId()).ifPresent(this::sync);
    }

    @Async
    @TransactionalEventListener
    public void onTokenRevoked(TokenRevokedEvent event) {
        events.publishTokenRevoked(event);
    }

    @Scheduled(initialDelayString = "${app.sync.interval:PT30S}", fixedDelayString = "${app.sync.interval:PT30S}")
    public void retryPending() {
        users.findTop50ByProfileSyncedFalseOrRegistrationPublishedFalseOrderByCreatedAtAsc().forEach(this::sync);
    }

    void sync(User user) {
        if (!Boolean.TRUE.equals(user.getProfileSynced()) && gamification.createPlayerProfile(user.getId())) {
            users.markProfileSynced(user.getId());
        }
        if (!Boolean.TRUE.equals(user.getRegistrationPublished()) && events.publishUserRegistered(toEvent(user))) {
            users.markRegistrationPublished(user.getId());
        }
    }

    private static UserRegisteredEvent toEvent(User user) {
        String role = user.getRoles().stream().findFirst().map(r -> r.getCode().name()).orElse("ROLE_STUDENT");
        UserRegisteredEvent event = new UserRegisteredEvent(user.getId(), user.getEmail(), user.getFullName(), role);
        // Identifiant stable : si l'événement est publié deux fois, le consommateur reconnaît le doublon
        event.setEventId("evt_auth_" + user.getId());
        return event;
    }
}
