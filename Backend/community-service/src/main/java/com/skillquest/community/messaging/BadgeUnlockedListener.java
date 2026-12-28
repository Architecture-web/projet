package com.skillquest.community.messaging;

import com.skillquest.community.service.StudyGroupService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Listener RabbitMQ consommant {@code BadgeUnlockedEvent} depuis {@code community.badge-unlocked.queue}.
 */
@Component
@Profile("!demo")
public class BadgeUnlockedListener {

    private static final Logger log = LoggerFactory.getLogger(BadgeUnlockedListener.class);

    private final StudyGroupService studyGroupService;

    public BadgeUnlockedListener(StudyGroupService studyGroupService) {
        this.studyGroupService = studyGroupService;
    }

    @RabbitListener(queues = "${community.messaging.badge-unlocked-queue}")
    public void onBadgeUnlocked(BadgeUnlockedEvent event) {
        if (event == null || event.userId() == null) {
            throw new AmqpRejectAndDontRequeueException("BadgeUnlockedEvent sans userId");
        }
        String eventKey = event.eventId() != null
                ? event.eventId().toString()
                : "badge-" + event.userId() + "-" + event.badgeCode();
        int promotedCount = studyGroupService.onBadgeUnlocked(eventKey, event.userId().toString(), event.badgeTitle());
        log.info("[RabbitMQ Asynchrone] BadgeUnlockedEvent consommé : userId={} badge='{}' groupesPromus={}",
                event.userId(), event.badgeCode(), promotedCount);
    }
}
