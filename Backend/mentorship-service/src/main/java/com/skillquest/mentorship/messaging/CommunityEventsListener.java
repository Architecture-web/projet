package com.skillquest.mentorship.messaging;

import java.util.UUID;

import com.skillquest.mentorship.service.MentorshipService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Listeners RabbitMQ consommant les événements émis par community-service :
 * <ul>
 *   <li>{@code community.comment.upvoted} -> +5 points de réputation communautaire</li>
 *   <li>{@code community.solution.accepted} -> +20 points de réputation &amp; +1 solution acceptée</li>
 *   <li>{@code community.user.reported} -> suspension automatique du profil mentor signalé</li>
 * </ul>
 */
@Component
@Profile("!demo")
public class CommunityEventsListener {

    private static final Logger log = LoggerFactory.getLogger(CommunityEventsListener.class);

    private final MentorshipService mentorshipService;
    private final MentorshipEventPublisher eventPublisher;

    public CommunityEventsListener(MentorshipService mentorshipService, MentorshipEventPublisher eventPublisher) {
        this.mentorshipService = mentorshipService;
        this.eventPublisher = eventPublisher;
    }

    @RabbitListener(queues = "${mentorship.messaging.comment-upvoted-queue}")
    public void onCommentUpvoted(HelpfulCommentVotedEvent event) {
        if (event == null || event.authorId() == null || event.authorId().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("HelpfulCommentVotedEvent sans authorId");
        }
        String eventId = event.eventId() != null ? event.eventId() : "vote-" + UUID.randomUUID();
        boolean applied = mentorshipService.onHelpfulCommentVoted(eventId, event.authorId());
        eventPublisher.recordConsumed("community.comment.upvoted", "HelpfulCommentVotedEvent", event);
        log.info("[RabbitMQ Asynchrone] HelpfulCommentVotedEvent consommé : authorId={} applied={}",
                event.authorId(), applied);
    }

    @RabbitListener(queues = "${mentorship.messaging.solution-accepted-queue}")
    public void onSolutionAccepted(SolutionAcceptedEvent event) {
        if (event == null || event.authorId() == null || event.authorId().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("SolutionAcceptedEvent sans authorId");
        }
        String eventId = event.eventId() != null ? event.eventId() : "sol-" + UUID.randomUUID();
        boolean applied = mentorshipService.onSolutionAccepted(eventId, event.authorId());
        eventPublisher.recordConsumed("community.solution.accepted", "SolutionAcceptedEvent", event);
        log.info("[RabbitMQ Asynchrone] SolutionAcceptedEvent consommé : authorId={} threadId={} applied={}",
                event.authorId(), event.threadId(), applied);
    }

    @RabbitListener(queues = "${mentorship.messaging.abuse-reported-queue}")
    public void onAbuseReported(UserReportedAbuseEvent event) {
        if (event == null || event.targetUserId() == null || event.targetUserId().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("UserReportedAbuseEvent sans targetUserId");
        }
        String eventId = event.eventId() != null ? event.eventId() : "abuse-" + UUID.randomUUID();
        boolean suspended = mentorshipService.onUserReportedAbuse(eventId, event.targetUserId(), event.reason());
        eventPublisher.recordConsumed("community.user.reported", "UserReportedAbuseEvent", event);
        log.info("[RabbitMQ Asynchrone] UserReportedAbuseEvent consommé : targetUserId={} mentorSuspendu={}",
                event.targetUserId(), suspended);
    }
}
