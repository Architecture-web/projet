package com.skillquest.community.messaging;

import java.util.UUID;

import com.skillquest.community.service.StudyGroupService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Listeners RabbitMQ consommant les événements publiés par {@code mentorship-service} :
 * <ul>
 *   <li>{@code mentorship.mentor.verified} -> promeut le mentor dans ses groupes d'étude</li>
 *   <li>{@code mentorship.session.completed} -> publie automatiquement le résumé en ressource partagée</li>
 * </ul>
 */
@Component
@Profile("!demo")
public class MentorshipEventsListener {

    private static final Logger log = LoggerFactory.getLogger(MentorshipEventsListener.class);

    private final StudyGroupService studyGroupService;

    public MentorshipEventsListener(StudyGroupService studyGroupService) {
        this.studyGroupService = studyGroupService;
    }

    @RabbitListener(queues = "${community.messaging.mentor-verified-queue}")
    public void onMentorVerified(MentorVerifiedEvent event) {
        if (event == null || event.userId() == null || event.userId().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("MentorVerifiedEvent sans userId");
        }
        String eventKey = event.eventId() != null ? event.eventId() : "mentor-" + UUID.randomUUID();
        int promoted = studyGroupService.onMentorVerified(eventKey, event.userId(), event.displayName());
        log.info("[RabbitMQ Asynchrone] MentorVerifiedEvent consommé : userId={} groupesPromus={}",
                event.userId(), promoted);
    }

    @RabbitListener(queues = "${community.messaging.session-completed-queue}")
    public void onSessionCompleted(MentorshipSessionCompletedEvent event) {
        if (event == null || event.sessionId() == null) {
            throw new AmqpRejectAndDontRequeueException("MentorshipSessionCompletedEvent sans sessionId");
        }
        String eventKey = event.eventId() != null ? event.eventId() : "sess-" + event.sessionId();
        boolean archived = studyGroupService.onMentorshipSessionCompleted(
                eventKey,
                event.studyGroupId(),
                event.mentorUserId(),
                event.mentorName(),
                event.topic(),
                event.summaryMarkdown());
        log.info("[RabbitMQ Asynchrone] MentorshipSessionCompletedEvent consommé : sessionId={} ficheCreee={}",
                event.sessionId(), archived);
    }
}
