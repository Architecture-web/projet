package com.skillquest.sandbox.service;

import com.skillquest.sandbox.messaging.CodeSolutionPassedEvent;
import com.skillquest.sandbox.messaging.EventPublisher;
import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.ExecutionResult;
import com.skillquest.sandbox.domain.SubmissionStatus;
import com.skillquest.sandbox.domain.TestCase;
import com.skillquest.sandbox.repository.CodeSubmissionRepository;
import com.skillquest.sandbox.repository.ExecutionResultRepository;
import com.skillquest.sandbox.repository.TestCaseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Evaluation en TACHE DE FOND des soumissions definitives (POST /submit -> 202 Accepted).
 * @Async : la methode s'execute dans un autre thread ; le client n'attend pas.
 * Les soumissions attendent leur tour dans une file FIFO (spring.task.execution.*).
 * Quand tous les tests passent : publication de CodeSolutionPassedEvent (RabbitMQ) ->
 * le Course Service marque la lecon terminee dans la progression de l'apprenant.
 * (Evolution possible : remplacer cette file en memoire par Redis, comme prevu au blueprint.)
 */
@Component
public class EvaluationWorker {

    private static final Logger log = LoggerFactory.getLogger(EvaluationWorker.class);

    private final CodeSubmissionRepository submissionRepository;
    private final TestCaseRepository testCaseRepository;
    private final ExecutionResultRepository resultRepository;
    private final EvaluationService evaluationService;
    private final EventPublisher eventPublisher;

    public EvaluationWorker(CodeSubmissionRepository submissionRepository,
                            TestCaseRepository testCaseRepository,
                            ExecutionResultRepository resultRepository,
                            EvaluationService evaluationService,
                            EventPublisher eventPublisher) {
        this.submissionRepository = submissionRepository;
        this.testCaseRepository = testCaseRepository;
        this.resultRepository = resultRepository;
        this.evaluationService = evaluationService;
        this.eventPublisher = eventPublisher;
    }

    @Async
    public void evaluate(UUID submissionId) {
        CodeSubmission submission = submissionRepository.findById(submissionId).orElse(null);
        if (submission == null) {
            return;
        }
        submission.setStatus(SubmissionStatus.RUNNING);
        submissionRepository.save(submission);

        try {
            List<TestCase> tests = testCaseRepository.findByExerciseId(submission.getExerciseId());
            List<ExecutionResult> results = evaluationService.runAll(
                    submission.getLanguage(), submission.getSourceCode(), tests, submission.getPolicy());
            results.forEach(r -> r.setSubmissionId(submissionId));
            resultRepository.saveAll(results);
            submission.completeEvaluation(results);
            log.info("Soumission {} evaluee : {} ({}/{}, score {}/{})", submissionId, submission.getStatus(),
                    submission.getPassedTests(), submission.getTotalTests(),
                    submission.getScore(), submission.getMaxScore());
        } catch (RuntimeException e) {
            log.error("Echec de l'evaluation de la soumission {}", submissionId, e);
            submission.setStatus(SubmissionStatus.ERROR);
        }
        submissionRepository.save(submission);

        // communication ASYNCHRONE : on annonce la reussite, sans attendre les autres services
        if (submission.getStatus() == SubmissionStatus.PASSED) {
            eventPublisher.publishSolutionPassed(CodeSolutionPassedEvent.of(submission));
        }
    }
}
