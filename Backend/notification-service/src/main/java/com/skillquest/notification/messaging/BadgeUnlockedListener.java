package com.skillquest.notification.messaging;

import com.skillquest.notification.service.NotificationService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Reçoit les badges débloqués et prévient l'élève (en direct, ou par e-mail s'il est déconnecté). */
@Component
public class BadgeUnlockedListener {

    private static final Logger log = LoggerFactory.getLogger(BadgeUnlockedListener.class);

    private final NotificationService notifications;

    public BadgeUnlockedListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(queues = "${notification.messaging.badge-unlocked-queue}")
    public void onBadgeUnlocked(BadgeUnlockedEvent event) {
        try {
            notifications.onBadgeUnlocked(event);
        } catch (RuntimeException ex) {
            // échec journalisé et non relancé : sinon le message reviendrait en boucle
            log.error("Badge notification {} failed: {}", event.eventId(), ex.getMessage(), ex);
        }
    }
}
