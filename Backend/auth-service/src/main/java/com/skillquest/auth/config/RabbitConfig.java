package com.skillquest.auth.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Topologie RabbitMQ : exchange partagé, file des signalements et file des messages inexploitables. */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "skillquest.events";
    public static final String USER_REGISTERED_KEY = "auth.user.registered";
    public static final String TOKEN_REVOKED_KEY = "auth.token.revoked";
    public static final String ABUSE_QUEUE = "auth.abuse_reported.queue";
    public static final String ABUSE_KEY = "community.user.reported";
    public static final String DEAD_LETTER_QUEUE = "auth.dead-letter.queue";

    @Bean
    TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue abuseQueue() {
        // Exchange par défaut + nom de la file : pas besoin d'un exchange dédié aux messages rejetés
        return QueueBuilder.durable(ABUSE_QUEUE).deadLetterExchange("").deadLetterRoutingKey(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding abuseBinding(Queue abuseQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(abuseQueue).to(eventsExchange).with(ABUSE_KEY);
    }

    /** Le type est déduit du paramètre du listener : le producteur n'a pas nos classes Java. */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
