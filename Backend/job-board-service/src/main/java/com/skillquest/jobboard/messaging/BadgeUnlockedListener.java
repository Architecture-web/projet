package com.skillquest.jobboard.messaging;

import com.skillquest.jobboard.service.ProfileService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consommation d'un événement métier (AWD Exigence 3) : quand gamification-service signale qu'un
 * élève a débloqué un badge, on recalcule son profil pour que ses offres recommandées
 * ({@code GET /api/jobs/matched}) tiennent compte de sa nouvelle compétence.
 */
@Component
public class BadgeUnlockedListener {

    private static final Logger log = LoggerFactory.getLogger(BadgeUnlockedListener.class);

    private final ProfileService profiles;

    public BadgeUnlockedListener(ProfileService profiles) {
        this.profiles = profiles;
    }

    @RabbitListener(queues = "${jobboard.messaging.badge-unlocked-queue}")
    public void onBadgeUnlocked(BadgeUnlockedEvent event) {
        if (event == null || event.userId() == null) {
            log.warn("[RabbitMQ] BadgeUnlockedEvent ignoré : userId manquant");
            return;
        }
        profiles.refreshAfterBadgeUnlocked(event);
    }
}
