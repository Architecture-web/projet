package com.skillquest.course.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Publie les evenements du service. Une panne de RabbitMQ est journalisee : elle ne fait pas echouer la requete. */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String courseCompletedKey;
    private final String exerciseCreatedKey;

    public EventPublisher(RabbitTemplate rabbitTemplate,
                          @Value("${course.messaging.exchange}") String exchange,
                          @Value("${course.messaging.course-completed-routing-key}") String courseCompletedKey,
                          @Value("${course.messaging.exercise-created-routing-key}") String exerciseCreatedKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.courseCompletedKey = courseCompletedKey;
        this.exerciseCreatedKey = exerciseCreatedKey;
    }

    public void publishCourseCompleted(CourseCompletedEvent event) {
        publish(courseCompletedKey, event);
    }

    public void publishExerciseCreated(ExerciseCreatedEvent event) {
        publish(exerciseCreatedKey, event);
    }

    private void publish(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
            log.info("Event published on {} : {}", routingKey, event);
        } catch (AmqpException ex) {
            log.warn("Event {} not published: {}", routingKey, ex.getMessage());
        }
    }
}
