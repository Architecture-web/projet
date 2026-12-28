package com.skillquest.mentorship.messaging;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.skillquest.mentorship.config.MentorshipProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Publie les événements métiers asynchrones de mentorship-service sur {@code skillquest.events}.
 */
@Component
public class MentorshipEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(MentorshipEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final MentorshipProperties props;
    private final List<EventLogEntry> history = new CopyOnWriteArrayList<>();

    public MentorshipEventPublisher(ObjectProvider<RabbitTemplate> rabbitTemplateProvider, MentorshipProperties props) {
        this.rabbitTemplate = rabbitTemplateProvider.getIfAvailable();
        this.props = props;
    }

    public boolean publishMentorVerified(MentorVerifiedEvent event) {
        return send(props.messaging().mentorVerifiedRoutingKey(), event, "MentorVerifiedEvent");
    }

    public boolean publishSessionBooked(MentorshipSessionBookedEvent event) {
        return send(props.messaging().sessionBookedRoutingKey(), event, "MentorshipSessionBookedEvent");
    }

    public boolean publishSessionCompleted(MentorshipSessionCompletedEvent event) {
        return send(props.messaging().sessionCompletedRoutingKey(), event, "MentorshipSessionCompletedEvent");
    }

    public void recordConsumed(String routingKey, String eventName, Object payload) {
        history.add(new EventLogEntry("CONSUMED", props.messaging().exchange(), routingKey, eventName, payload, Instant.now()));
    }

    public List<EventLogEntry> getHistory() {
        return List.copyOf(history);
    }

    private boolean send(String routingKey, Object payload, String label) {
        if (rabbitTemplate == null) {
            history.add(new EventLogEntry("PUBLISHED_LOCAL", props.messaging().exchange(), routingKey, label, payload, Instant.now()));
            log.info("[Asynchrone - Mode Demo] Événement {} enregistré (routingKey='{}')", label, routingKey);
            return true;
        }
        try {
            rabbitTemplate.convertAndSend(props.messaging().exchange(), routingKey, payload);
            history.add(new EventLogEntry("PUBLISHED_RABBITMQ", props.messaging().exchange(), routingKey, label, payload, Instant.now()));
            log.info("[RabbitMQ Asynchrone] Événement {} publié sur exchange='{}' routingKey='{}'",
                    label, props.messaging().exchange(), routingKey);
            return true;
        } catch (AmqpException ex) {
            log.error("[RabbitMQ Asynchrone] Échec d'envoi {} (routingKey='{}') : {}", label, routingKey, ex.getMessage());
            return false;
        }
    }

    public record EventLogEntry(
            String direction,
            String exchange,
            String routingKey,
            String eventName,
            Object payload,
            Instant recordedAt) {
    }
}
