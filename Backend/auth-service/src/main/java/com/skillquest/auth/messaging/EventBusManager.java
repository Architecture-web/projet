package com.skillquest.auth.messaging;

import com.skillquest.auth.config.RabbitConfig;
import com.skillquest.auth.event.TokenRevokedEvent;
import com.skillquest.auth.event.UserRegisteredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Publie les événements d'auth-service sur RabbitMQ (exchange skillquest.events) et attend l'accusé du broker. */
@Component
public class EventBusManager {

    private static final Logger log = LoggerFactory.getLogger(EventBusManager.class);
    private static final long CONFIRM_TIMEOUT_MS = 2000;

    private final RabbitTemplate rabbitTemplate;

    public EventBusManager(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** @return vrai si RabbitMQ a confirmé la réception ; sinon l'appelant réessaie plus tard */
    public boolean publishUserRegistered(UserRegisteredEvent event) {
        return publish(RabbitConfig.USER_REGISTERED_KEY, event);
    }

    public boolean publishTokenRevoked(TokenRevokedEvent event) {
        return publish(RabbitConfig.TOKEN_REVOKED_KEY, event);
    }

    private boolean publish(String routingKey, Object event) {
        try {
            rabbitTemplate.invoke(operations -> {
                operations.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event);
                operations.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
                return true;
            });
            log.info("[RabbitMQ] Événement publié : {}", routingKey);
            return true;
        } catch (AmqpException ex) {
            log.warn("[RabbitMQ] Publication impossible ({}) : {}", routingKey, ex.getMessage());
            return false;
        }
    }
}
