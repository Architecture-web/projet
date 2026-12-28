package com.skillquest.sandbox.messaging;

import com.skillquest.sandbox.sandbox.DockerSandbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Consomme {@code ExerciseCreatedEvent} : telecharge a l'avance les images Docker (sinon le 1er essai expire). */
@Component
public class ExerciseCreatedListener {

    private static final Logger log = LoggerFactory.getLogger(ExerciseCreatedListener.class);

    private final DockerSandbox sandbox;

    public ExerciseCreatedListener(DockerSandbox sandbox) {
        this.sandbox = sandbox;
    }

    @RabbitListener(queues = "${sandbox.messaging.exercise-created-queue}")
    public void onExerciseCreated(ExerciseCreatedEvent event) {
        log.info("ExerciseCreatedEvent exercise={} : preparing sandbox images", event.exerciseId());
        sandbox.prepareImages();
    }
}
