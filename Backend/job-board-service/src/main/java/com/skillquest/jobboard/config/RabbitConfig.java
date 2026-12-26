package com.skillquest.jobboard.config;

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

/**
 * Topologie RabbitMQ : exchange topic partagé {@code skillquest.events} et la queue
 * {@code job_board.badge_unlocked.queue} liée à la clé {@code gamification.badge.unlocked}.
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange eventsExchange(JobBoardProperties props) {
        return new TopicExchange(props.messaging().exchange(), true, false);
    }

    @Bean
    Queue badgeUnlockedQueue(JobBoardProperties props) {
        return QueueBuilder.durable(props.messaging().badgeUnlockedQueue()).build();
    }

    @Bean
    Binding badgeUnlockedBinding(Queue badgeUnlockedQueue, TopicExchange eventsExchange, JobBoardProperties props) {
        return BindingBuilder.bind(badgeUnlockedQueue).to(eventsExchange)
                .with(props.messaging().badgeUnlockedRoutingKey());
    }

    /**
     * Convertisseur JSON. Le type cible est déduit du paramètre de la méthode {@code @RabbitListener}
     * (et non de l'en-tête {@code __TypeId__}), car les producteurs sont d'autres microservices
     * dont les classes Java n'existent pas ici.
     */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
