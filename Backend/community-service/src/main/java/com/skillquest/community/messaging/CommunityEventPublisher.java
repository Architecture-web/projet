package com.skillquest.community.messaging;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.skillquest.community.config.CommunityProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publie les événements métiers asynchrones de community-service sur l'exchange {@code skillquest.events}.
 * En mode {@code demo} sans RabbitMQ, journalise et diffuse sur le bus Spring local.
 */
@Component
public class CommunityEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(CommunityEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ApplicationEventPublisher localBus;
    private final CommunityProperties props;
    private final List<RecordedEvent> localHistory = new CopyOnWriteArrayList<>();

    public CommunityEventPublisher(
            ObjectProvider<RabbitTemplate> rabbitTemplateProvider,
            ApplicationEventPublisher localBus,
            CommunityProperties props) {
        this.rabbitTemplate = rabbitTemplateProvider.getIfAvailable();
        this.localBus = localBus;
        this.props = props;
    }

    public boolean publishAbuseReported(UserReportedAbuseEvent event) {
        return send(props.messaging().abuseReportedRoutingKey(), event, "UserReportedAbuseEvent");
    }

    public boolean publishCommentUpvoted(HelpfulCommentVotedEvent event) {
        return send(props.messaging().commentUpvotedRoutingKey(), event, "HelpfulCommentVotedEvent");
    }

    public boolean publishSolutionAccepted(SolutionAcceptedEvent event) {
        return send(props.messaging().solutionAcceptedRoutingKey(), event, "SolutionAcceptedEvent");
    }

    public boolean publishResourceShared(GroupResourceSharedEvent event) {
        return send(props.messaging().resourceSharedRoutingKey(), event, "GroupResourceSharedEvent");
    }

    public List<RecordedEvent> getLocalHistory() {
        return List.copyOf(localHistory);
    }

    private boolean send(String routingKey, Object payload, String label) {
        if (rabbitTemplate == null) {
            localHistory.add(new RecordedEvent(props.messaging().exchange(), routingKey, label, payload));
            localBus.publishEvent(payload);
            log.info("[Asynchrone - Mode Demo Local] Événement {} publié sur exchange='{}' routingKey='{}'",
                    label, props.messaging().exchange(), routingKey);
            return true;
        }
        try {
            rabbitTemplate.convertAndSend(props.messaging().exchange(), routingKey, payload);
            localHistory.add(new RecordedEvent(props.messaging().exchange(), routingKey, label, payload));
            log.info("[RabbitMQ Asynchrone] Événement {} publié sur exchange='{}' routingKey='{}'",
                    label, props.messaging().exchange(), routingKey);
            return true;
        } catch (AmqpException ex) {
            log.error("[RabbitMQ Asynchrone] Échec d'envoi {} (routingKey='{}') : {}",
                    label, routingKey, ex.getMessage());
            return false;
        }
    }

    public record RecordedEvent(String exchange, String routingKey, String eventName, Object payload) {
    }
}
