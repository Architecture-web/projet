package com.skillquest.sandbox.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Publie {@link CodeSolutionPassedEvent}. Si RabbitMQ est arrete, la soumission reste PASSED : on journalise. */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String routingKey;

    public EventPublisher(RabbitTemplate rabbitTemplate,
                          @Value("${sandbox.messaging.exchange}") String exchange,
                          @Value("${sandbox.messaging.code-solution-routing-key}") String routingKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.routingKey = routingKey;
    }

    public void publishSolutionPassed(CodeSolutionPassedEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
            log.info("CodeSolutionPassedEvent user={} exercise={} published", event.userId(), event.exerciseId());
        } catch (AmqpException ex) {
            log.warn("CodeSolutionPassedEvent {} not published: {}", event.eventId(), ex.getMessage());
        }
    }
}
