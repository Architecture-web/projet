package com.skillquest.course.messaging;

import com.skillquest.course.service.ProgressService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Consomme {@code CodeSolutionPassedEvent} : la lecon EXERCISE est marquee terminee pour l'apprenant. */
@Component
public class CodeSolutionListener {

    private static final Logger log = LoggerFactory.getLogger(CodeSolutionListener.class);

    private final ProgressService progressService;

    public CodeSolutionListener(ProgressService progressService) {
        this.progressService = progressService;
    }

    @RabbitListener(queues = "${course.messaging.code-solution-queue}")
    public void onCodeSolutionPassed(CodeSolutionPassedEvent event) {
        if (event == null || event.userId() == null || event.exerciseId() == null) {
            throw new AmqpRejectAndDontRequeueException("CodeSolutionPassedEvent without userId/exerciseId");
        }
        progressService.completeExerciseFromEvent(event.userId().toString(), event.exerciseId());
        log.info("CodeSolutionPassedEvent user={} exercise={} processed", event.userId(), event.exerciseId());
    }
}
