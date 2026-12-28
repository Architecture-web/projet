package com.skillquest.community.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Topologie RabbitMQ : exchange topic partagé {@code skillquest.events}, queue durable
 * {@code community.badge-unlocked.queue} et dead-letter queue pour les messages en erreur.
 */
@Configuration
@Profile("!demo")
public class RabbitConfig {

    private static final String DLX_ARGUMENT = "x-dead-letter-exchange";

    @Bean
    TopicExchange eventsExchange(CommunityProperties props) {
        return new TopicExchange(props.messaging().exchange(), true, false);
    }

    @Bean
    FanoutExchange deadLetterExchange(CommunityProperties props) {
        return new FanoutExchange(props.messaging().deadLetterExchange(), true, false);
    }

    @Bean
    Queue deadLetterQueue(CommunityProperties props) {
        return QueueBuilder.durable(props.messaging().deadLetterQueue()).build();
    }

    @Bean
    Binding deadLetterBinding(Queue deadLetterQueue, FanoutExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange);
    }

    @Bean
    Queue badgeUnlockedQueue(CommunityProperties props) {
        return QueueBuilder.durable(props.messaging().badgeUnlockedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding badgeUnlockedBinding(Queue badgeUnlockedQueue, TopicExchange eventsExchange, CommunityProperties props) {
        return BindingBuilder.bind(badgeUnlockedQueue).to(eventsExchange)
                .with(props.messaging().badgeUnlockedRoutingKey());
    }

    @Bean
    Queue mentorVerifiedQueue(CommunityProperties props) {
        return QueueBuilder.durable(props.messaging().mentorVerifiedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding mentorVerifiedBinding(Queue mentorVerifiedQueue, TopicExchange eventsExchange, CommunityProperties props) {
        return BindingBuilder.bind(mentorVerifiedQueue).to(eventsExchange)
                .with(props.messaging().mentorVerifiedRoutingKey());
    }

    @Bean
    Queue sessionCompletedQueue(CommunityProperties props) {
        return QueueBuilder.durable(props.messaging().sessionCompletedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding sessionCompletedBinding(Queue sessionCompletedQueue, TopicExchange eventsExchange, CommunityProperties props) {
        return BindingBuilder.bind(sessionCompletedQueue).to(eventsExchange)
                .with(props.messaging().sessionCompletedRoutingKey());
    }

    /**
     * Convertisseur JSON basé sur le type du paramètre {@code @RabbitListener} plutôt que sur l'en-tête __TypeId__,
     * car les producteurs sont d'autres microservices indépendants.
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
