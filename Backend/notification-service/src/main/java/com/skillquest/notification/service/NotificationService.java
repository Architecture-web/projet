package com.skillquest.notification.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillquest.notification.client.AuthClient;
import com.skillquest.notification.domain.UserNotification;
import com.skillquest.notification.dto.NotificationView;
import com.skillquest.notification.email.EmailService;
import com.skillquest.notification.messaging.BadgeUnlockedEvent;
import com.skillquest.notification.messaging.NotificationDispatchPublisher;
import com.skillquest.notification.messaging.NotificationDispatchedEvent;
import com.skillquest.notification.messaging.QuizPublishedMessage;
import com.skillquest.notification.messaging.UserRegisteredEvent;
import com.skillquest.notification.realtime.NotificationWebSocketHandler;
import com.skillquest.notification.repository.NotificationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Historique des alertes, livraison en direct (WebSocket) si l'élève est connecté, sinon e-mail.
 */
@Service
public class NotificationService {

    static final String BADGE_TYPE = "BADGE_UNLOCKED";
    static final String BADGE_TITLE = "Nouveau badge débloqué !";

    static final String QUIZ_TYPE = "QUIZ_PUBLISHED";
    static final String QUIZ_TITLE = "Nouveau quiz disponible";
    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm").withZone(ZoneId.of("Africa/Tunis"));

    static final String WELCOME_TYPE = "WELCOME";
    static final String WELCOME_TITLE = "Bienvenue sur SkillQuest !";

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;
    private final NotificationWebSocketHandler live;
    private final EmailService emails;
    private final AuthClient authClient;
    private final NotificationDispatchPublisher dispatchPublisher;
    private final ObjectMapper objectMapper;

    public NotificationService(NotificationRepository repository, NotificationWebSocketHandler live,
                               EmailService emails, AuthClient authClient,
                               NotificationDispatchPublisher dispatchPublisher, ObjectMapper objectMapper) {
        this.repository = repository;
        this.live = live;
        this.emails = emails;
        this.authClient = authClient;
        this.dispatchPublisher = dispatchPublisher;
        this.objectMapper = objectMapper;
    }

    /** Un même événement n'est traité qu'une fois, même s'il est reçu deux fois. */
    public void onBadgeUnlocked(BadgeUnlockedEvent event) {
        String eventId = event.eventId().toString();
        if (repository.existsBySourceEventId(eventId)) {
            log.info("Badge event {} already handled, skipped", eventId);
            return;
        }
        String message = "Félicitations, vous avez obtenu le badge '" + event.badgeTitle()
                + "' (XP total : " + event.totalXP() + ").";
        Instant at = event.unlockedAt() != null ? event.unlockedAt() : Instant.now();
        UserNotification saved = repository.save(
                new UserNotification(event.userId(), eventId, BADGE_TYPE, BADGE_TITLE, message, at));

        if (pushLive(event.userId(), saved)) {
            dispatchPublisher.publish(NotificationDispatchedEvent.websocket(event.userId().toString(), BADGE_TITLE));
            return;
        }
        Optional<String> email = authClient.fetchUser(event.userId())
                .map(AuthClient.UserContact::email)
                .filter(address -> address != null && !address.isBlank());
        if (email.isPresent()) {
            emails.sendDirect(email.get(), BADGE_TITLE, message);
        } else {
            log.info("Badge {} for {} saved in history only: no live session and no e-mail address",
                    event.badgeCode(), event.userId());
        }
    }

    /** Message de bienvenue : une entrée d'historique et un e-mail, une seule fois par compte. */
    public void onUserRegistered(UserRegisteredEvent event) {
        if (event.eventId() == null || event.userId() == null) {
            throw new IllegalArgumentException("UserRegisteredEvent sans eventId ou userId");
        }
        if (repository.existsBySourceEventId(event.eventId())) {
            log.info("Registration event {} already handled, skipped", event.eventId());
            return;
        }
        String message = "Bonjour " + event.fullName() + ", votre compte SkillQuest a bien été créé.";
        repository.save(new UserNotification(event.userId(), event.eventId(), WELCOME_TYPE, WELCOME_TITLE, message,
                Instant.now()));
        if (event.email() != null && !event.email().isBlank()) {
            emails.sendDirect(event.email(), WELCOME_TITLE, message);
        }
    }

    /**
     * Alerte « nouveau quiz » dans le site, une par étudiant. Pas d'e-mail ici : gamification-service l'envoie déjà.
     * La clé d'unicité (quiz + étudiant) évite de notifier deux fois le même étudiant pour le même quiz.
     */
    public void onQuizPublished(QuizPublishedMessage event) {
        if (event.quizId() == null || event.recipientUserIds() == null) {
            throw new IllegalArgumentException("QuizPublishedMessage sans quizId ou destinataires");
        }
        StringBuilder message = new StringBuilder("Le quiz « ").append(event.quizTitle())
                .append(" » vient d'être publié.");
        if (event.opensAt() != null) {
            message.append(" Ouverture : ").append(WHEN.format(event.opensAt())).append(" (heure de Tunis).");
        }
        Instant at = Instant.now();
        for (UUID userId : event.recipientUserIds()) {
            String sourceEventId = "quiz:" + event.quizId() + ":" + userId;
            if (repository.existsBySourceEventId(sourceEventId)) {
                continue;
            }
            UserNotification saved = repository.save(
                    new UserNotification(userId, sourceEventId, QUIZ_TYPE, QUIZ_TITLE, message.toString(), at));
            if (pushLive(userId, saved)) {
                dispatchPublisher.publish(NotificationDispatchedEvent.websocket(userId.toString(), QUIZ_TITLE));
            }
        }
        log.info("Quiz {} : alerte enregistrée pour {} étudiant(s)", event.quizId(), event.recipientUserIds().size());
    }

    public List<NotificationView> history(UUID userId) {
        return repository.findTop50ByRecipientUserIdOrderByCreatedAtDesc(userId.toString()).stream()
                .map(NotificationView::from)
                .toList();
    }

    /** Vide si l'alerte n'existe pas ou n'appartient pas à cet utilisateur. */
    public Optional<NotificationView> markRead(UUID userId, String id) {
        return repository.findByIdAndRecipientUserId(id, userId.toString()).map(notification -> {
            notification.markRead();
            return NotificationView.from(repository.save(notification));
        });
    }

    private boolean pushLive(UUID userId, UserNotification notification) {
        try {
            return live.push(userId.toString(), objectMapper.writeValueAsString(NotificationView.from(notification)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Notification could not be serialized", ex);
        }
    }
}
