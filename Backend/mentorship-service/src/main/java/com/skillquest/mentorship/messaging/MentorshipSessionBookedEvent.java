package com.skillquest.mentorship.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur {@code skillquest.events} (routing key {@code mentorship.session.booked})
 * lorsqu'un créneau de mentorat est réservé.
 */
public record MentorshipSessionBookedEvent(
        String eventId,
        String eventType,
        String sessionId,
        String mentorUserId,
        String menteeUserId,
        String topic,
        String studyGroupId,
        String meetingLink,
        Instant scheduledAt,
        Instant timestamp) {

    public static MentorshipSessionBookedEvent create(
            UUID sessionId,
            String mentorUserId,
            String menteeUserId,
            String topic,
            String studyGroupId,
            String meetingLink,
            Instant scheduledAt) {
        return new MentorshipSessionBookedEvent(
                "evt_book_" + UUID.randomUUID().toString().substring(0, 8),
                "MENTORSHIP_SESSION_BOOKED",
                sessionId.toString(),
                mentorUserId,
                menteeUserId,
                topic,
                studyGroupId,
                meetingLink,
                scheduledAt,
                Instant.now());
    }
}
