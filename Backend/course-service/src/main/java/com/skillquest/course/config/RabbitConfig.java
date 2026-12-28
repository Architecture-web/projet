package com.skillquest.course.config;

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
 * Topologie RabbitMQ : exchange topic partage {@code skillquest.events}, la file des exercices reussis
 * et une dead-letter queue propre au service (atteinte par l'exchange par defaut, pour ne pas
 * recopier nos echecs dans la dead-letter queue de gamification-service).
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange eventsExchange(@Value("${course.messaging.exchange}") String exchange) {
        return new TopicExchange(exchange, true, false);
    }

    @Bean
    Queue deadLetterQueue(@Value("${course.messaging.dead-letter-queue}") String queue) {
        return QueueBuilder.durable(queue).build();
    }

    @Bean
    Queue codeSolutionQueue(@Value("${course.messaging.code-solution-queue}") String queue,
            @Value("${course.messaging.dead-letter-queue}") String deadLetterQueue) {
        return QueueBuilder.durable(queue).deadLetterExchange("").deadLetterRoutingKey(deadLetterQueue).build();
    }

    @Bean
    Binding codeSolutionBinding(Queue codeSolutionQueue, TopicExchange eventsExchange,
            @Value("${course.messaging.code-solution-routing-key}") String routingKey) {
        return BindingBuilder.bind(codeSolutionQueue).to(eventsExchange).with(routingKey);
    }

    /** Le type Java est deduit du parametre du listener, pas de {@code __TypeId__} : les producteurs n'ont pas nos classes. */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
