package com.skillquest.notification.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Publie {@link NotificationDispatchedEvent}. Un échec de publication ne fait jamais échouer l'envoi déjà remis. */
@Component
public class NotificationDispatchPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatchPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String routingKey;

    public NotificationDispatchPublisher(RabbitTemplate rabbitTemplate,
                                         @Value("${notification.messaging.exchange}") String exchange,
                                         @Value("${notification.messaging.dispatched-routing-key}") String routingKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.routingKey = routingKey;
    }

    public void publish(NotificationDispatchedEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
        } catch (AmqpException ex) {
            log.warn("NotificationDispatchedEvent {} not published: {}", event.eventId(), ex.getMessage());
        }
    }
}
