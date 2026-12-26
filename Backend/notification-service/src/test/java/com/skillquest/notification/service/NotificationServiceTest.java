package com.skillquest.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.notification.client.AuthClient;
import com.skillquest.notification.client.AuthClient.UserContact;
import com.skillquest.notification.domain.UserNotification;
import com.skillquest.notification.email.EmailService;
import com.skillquest.notification.messaging.BadgeUnlockedEvent;
import com.skillquest.notification.messaging.NotificationDispatchPublisher;
import com.skillquest.notification.messaging.NotificationDispatchedEvent;
import com.skillquest.notification.messaging.UserRegisteredEvent;
import com.skillquest.notification.realtime.NotificationWebSocketHandler;
import com.skillquest.notification.repository.NotificationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationServiceTest {

    private static final UUID USER = UUID.fromString("23ba6253-bb51-4954-b9d2-fb2fcc6c44e4");
    private static final Instant AT = Instant.parse("2026-12-07T10:00:00Z");

    private NotificationRepository repository;
    private NotificationWebSocketHandler live;
    private EmailService emails;
    private AuthClient authClient;
    private NotificationDispatchPublisher publisher;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        live = mock(NotificationWebSocketHandler.class);
        emails = mock(EmailService.class);
        authClient = mock(AuthClient.class);
        publisher = mock(NotificationDispatchPublisher.class);
        when(repository.save(any(UserNotification.class))).thenAnswer(inv -> inv.getArgument(0));
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        service = new NotificationService(repository, live, emails, authClient, publisher, mapper);
    }

    @Test
    void aNewAccountIsWelcomedOnlyOnce() {
        UserRegisteredEvent event = new UserRegisteredEvent("evt_auth_1", USER, "lina@esprit.tn", "Lina Ben", "ROLE_STUDENT");
        when(repository.existsBySourceEventId("evt_auth_1")).thenReturn(false, true);

        service.onUserRegistered(event);
        service.onUserRegistered(event);

        verify(repository).save(any(UserNotification.class));
        verify(emails).sendDirect(org.mockito.ArgumentMatchers.eq("lina@esprit.tn"), anyString(), anyString());
    }

    @Test
    void aConnectedStudentGetsTheAlertLiveAndNoEmail() {
        when(live.push(anyString(), anyString())).thenReturn(true);

        service.onBadgeUnlocked(badge(UUID.randomUUID()));

        verify(repository).save(any(UserNotification.class));
        verify(emails, never()).sendDirect(anyString(), anyString(), anyString());
        ArgumentCaptor<NotificationDispatchedEvent> dispatched = ArgumentCaptor.forClass(NotificationDispatchedEvent.class);
        verify(publisher).publish(dispatched.capture());
        assertThat(dispatched.getValue().channel()).isEqualTo("WEBSOCKET");
    }

    @Test
    void anOfflineStudentGetsAnEmailWithTheBadgeTitle() {
        when(live.push(anyString(), anyString())).thenReturn(false);
        when(authClient.fetchUser(USER)).thenReturn(Optional.of(
                new UserContact(USER, "Ada", "ada@example.tn", java.util.Set.of("ROLE_STUDENT"))));

        service.onBadgeUnlocked(badge(USER));

        verify(emails).sendDirect(
                org.mockito.ArgumentMatchers.eq("ada@example.tn"),
                org.mockito.ArgumentMatchers.eq("Nouveau badge débloqué !"),
                org.mockito.ArgumentMatchers.contains("'Algorithmique Avancée' (XP total : 350)"));
    }

    @Test
    void anOfflineStudentWithoutKnownEmailKeepsTheAlertInHistoryOnly() {
        when(live.push(anyString(), anyString())).thenReturn(false);
        when(authClient.fetchUser(USER)).thenReturn(Optional.empty());

        service.onBadgeUnlocked(badge(USER));

        verify(repository).save(any(UserNotification.class));
        verify(emails, never()).sendDirect(anyString(), anyString(), anyString());
    }

    @Test
    void aBadgeEventReceivedTwiceIsHandledOnce() {
        BadgeUnlockedEvent event = badge(USER);
        when(repository.existsBySourceEventId(event.eventId().toString())).thenReturn(true);

        service.onBadgeUnlocked(event);

        verify(repository, never()).save(any(UserNotification.class));
        verify(live, never()).push(anyString(), anyString());
    }

    @Test
    void markingAnotherUsersAlertAsReadFindsNothing() {
        when(repository.findByIdAndRecipientUserId("n1", USER.toString())).thenReturn(Optional.empty());

        assertThat(service.markRead(USER, "n1")).isEmpty();
    }

    private static BadgeUnlockedEvent badge(UUID user) {
        return new BadgeUnlockedEvent(UUID.randomUUID(), user, 7L, "ALGO_MASTER", "Algorithmique Avancée", 350, AT);
    }
}
