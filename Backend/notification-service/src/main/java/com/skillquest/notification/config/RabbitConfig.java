package com.skillquest.notification.config;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ côté notifications : l'exchange partagé {@code skillquest.events} et la file
 * qui reçoit les rappels de quiz. Le type Java est déduit du paramètre du listener, pas de {@code __TypeId__},
 * car le producteur (gamification-service) n'a pas nos classes.
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange eventsExchange(@Value("${notification.messaging.exchange}") String exchange) {
        return new TopicExchange(exchange, true, false);
    }

    @Bean
    Queue quizReminderQueue(@Value("${notification.messaging.quiz-reminder-queue}") String queue) {
        return QueueBuilder.durable(queue).build();
    }

    @Bean
    Binding quizReminderBinding(Queue quizReminderQueue, TopicExchange eventsExchange,
                                @Value("${notification.messaging.quiz-reminder-routing-key}") String routingKey) {
        return BindingBuilder.bind(quizReminderQueue).to(eventsExchange).with(routingKey);
    }

    @Bean
    Queue quizPublishedQueue(@Value("${notification.messaging.quiz-published-queue}") String queue) {
        return QueueBuilder.durable(queue).build();
    }

    @Bean
    Binding quizPublishedBinding(Queue quizPublishedQueue, TopicExchange eventsExchange,
                                 @Value("${notification.messaging.quiz-published-routing-key}") String routingKey) {
        return BindingBuilder.bind(quizPublishedQueue).to(eventsExchange).with(routingKey);
    }

    @Bean
    Queue badgeUnlockedQueue(@Value("${notification.messaging.badge-unlocked-queue}") String queue) {
        return QueueBuilder.durable(queue).build();
    }

    @Bean
    Binding badgeUnlockedBinding(Queue badgeUnlockedQueue, TopicExchange eventsExchange,
                                 @Value("${notification.messaging.badge-unlocked-routing-key}") String routingKey) {
        return BindingBuilder.bind(badgeUnlockedQueue).to(eventsExchange).with(routingKey);
    }

    @Bean
    Queue userRegisteredQueue(@Value("${notification.messaging.user-registered-queue}") String queue,
                              @Value("${notification.messaging.dead-letter-queue}") String deadLetterQueue) {
        return QueueBuilder.durable(queue).deadLetterExchange("").deadLetterRoutingKey(deadLetterQueue).build();
    }

    @Bean
    Queue deadLetterQueue(@Value("${notification.messaging.dead-letter-queue}") String queue) {
        return QueueBuilder.durable(queue).build();
    }

    @Bean
    Binding userRegisteredBinding(Queue userRegisteredQueue, TopicExchange eventsExchange,
                                  @Value("${notification.messaging.user-registered-routing-key}") String routingKey) {
        return BindingBuilder.bind(userRegisteredQueue).to(eventsExchange).with(routingKey);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
