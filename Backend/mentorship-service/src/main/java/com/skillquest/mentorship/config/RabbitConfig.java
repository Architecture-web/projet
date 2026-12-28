package com.skillquest.mentorship.config;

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
 * Topologie RabbitMQ pour mentorship-service sur l'exchange topic partagé {@code skillquest.events}.
 * Consomme les événements de community-service (votes utiles, solutions acceptées, signalements d'abus)
 * avec queues durables et Dead-Letter Queue (DLQ).
 */
@Configuration
@Profile("!demo")
public class RabbitConfig {

    private static final String DLX_ARGUMENT = "x-dead-letter-exchange";

    @Bean
    TopicExchange eventsExchange(MentorshipProperties props) {
        return new TopicExchange(props.messaging().exchange(), true, false);
    }

    @Bean
    FanoutExchange deadLetterExchange(MentorshipProperties props) {
        return new FanoutExchange(props.messaging().deadLetterExchange(), true, false);
    }

    @Bean
    Queue deadLetterQueue(MentorshipProperties props) {
        return QueueBuilder.durable(props.messaging().deadLetterQueue()).build();
    }

    @Bean
    Binding deadLetterBinding(Queue deadLetterQueue, FanoutExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange);
    }

    @Bean
    Queue commentUpvotedQueue(MentorshipProperties props) {
        return QueueBuilder.durable(props.messaging().commentUpvotedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding commentUpvotedBinding(Queue commentUpvotedQueue, TopicExchange eventsExchange, MentorshipProperties props) {
        return BindingBuilder.bind(commentUpvotedQueue).to(eventsExchange)
                .with(props.messaging().commentUpvotedRoutingKey());
    }

    @Bean
    Queue solutionAcceptedQueue(MentorshipProperties props) {
        return QueueBuilder.durable(props.messaging().solutionAcceptedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding solutionAcceptedBinding(Queue solutionAcceptedQueue, TopicExchange eventsExchange, MentorshipProperties props) {
        return BindingBuilder.bind(solutionAcceptedQueue).to(eventsExchange)
                .with(props.messaging().solutionAcceptedRoutingKey());
    }

    @Bean
    Queue abuseReportedQueue(MentorshipProperties props) {
        return QueueBuilder.durable(props.messaging().abuseReportedQueue())
                .withArgument(DLX_ARGUMENT, props.messaging().deadLetterExchange())
                .build();
    }

    @Bean
    Binding abuseReportedBinding(Queue abuseReportedQueue, TopicExchange eventsExchange, MentorshipProperties props) {
        return BindingBuilder.bind(abuseReportedQueue).to(eventsExchange)
                .with(props.messaging().abuseReportedRoutingKey());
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
