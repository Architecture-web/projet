package com.skillquest.sandbox.service;

import com.skillquest.sandbox.client.CourseClient;
import com.skillquest.sandbox.dto.ExerciseInfo;
import com.skillquest.sandbox.dto.ResultView;
import com.skillquest.sandbox.dto.RunResponse;
import com.skillquest.sandbox.dto.SubmissionRequest;
import com.skillquest.sandbox.dto.SubmissionResponse;
import com.skillquest.sandbox.exception.BadRequestException;
import com.skillquest.sandbox.exception.ForbiddenException;
import com.skillquest.sandbox.exception.ResourceNotFoundException;
import com.skillquest.sandbox.exception.TooManyRequestsException;
import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.ExecutionResult;
import com.skillquest.sandbox.domain.ExecutionSandboxPolicy;
import com.skillquest.sandbox.domain.SubmissionStatus;
import com.skillquest.sandbox.domain.TestCase;
import com.skillquest.sandbox.repository.CodeSubmissionRepository;
import com.skillquest.sandbox.repository.ExecutionResultRepository;
import com.skillquest.sandbox.repository.TestCaseRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Regles metier des soumissions :
 *  - l'exercice doit exister dans un cours (appel REST au Course Service) ;
 *  - un apprenant doit etre inscrit et la lecon deverrouillee ;
 *  - /submit : nombre maximum de tentatives (fixe dans la lecon) et delai minimum entre deux soumissions ;
 *  - /run ne compte pas comme une tentative.
 */
@Service
public class SubmissionService {

    private final CodeSubmissionRepository submissionRepository;
    private final TestCaseRepository testCaseRepository;
    private final ExecutionResultRepository resultRepository;
    private final EvaluationService evaluationService;
    private final EvaluationWorker worker;
    private final CourseClient courseClient;

    @Value("${sandbox.submit-cooldown-seconds:5}")
    private long cooldownSeconds;

    public SubmissionService(CodeSubmissionRepository submissionRepository,
                             TestCaseRepository testCaseRepository,
                             ExecutionResultRepository resultRepository,
                             EvaluationService evaluationService,
                             EvaluationWorker worker,
                             CourseClient courseClient) {
        this.submissionRepository = submissionRepository;
        this.testCaseRepository = testCaseRepository;
        this.resultRepository = resultRepository;
        this.evaluationService = evaluationService;
        this.worker = worker;
        this.courseClient = courseClient;
    }

    /** POST /run : test rapide SYNCHRONE contre les tests PUBLICS, rien n'est enregistre. */
    public RunResponse run(SubmissionRequest req, String userId, String role) {
        AccessGuard.requireUser(userId);
        ExerciseInfo info = courseClient.getExercise(req.exerciseId());
        AccessGuard.requireExerciseAccess(info, role);

        List<TestCase> tests = testCaseRepository.findByExerciseIdAndIsHidden(req.exerciseId(), false);
        if (tests.isEmpty()) {
            throw new BadRequestException("Aucun test public pour l'exercice '" + req.exerciseId() + "'");
        }
        evaluationService.requireDockerAvailable();

        List<ExecutionResult> results = evaluationService.runAll(
                req.language(), req.sourceCode(), tests, evaluationService.defaultPolicy());

        Map<UUID, TestCase> byId = index(tests);
        int passed = (int) results.stream().filter(ExecutionResult::getPassed).count();
        int time = results.stream().mapToInt(ExecutionResult::getDurationMs).sum();
        Double memory = results.stream().map(ExecutionResult::getMemoryUsedMb)
                .filter(Objects::nonNull).max(Double::compare).orElse(null);

        return new RunResponse(req.exerciseId(), req.language(), results.size(), passed,
                passed == results.size(), time, memory,
                results.stream().map(r -> ResultView.of(r, byId.get(r.getTestCaseId()))).toList());
    }

    /** POST /submit : enregistre la soumission (PENDING) et lance l'evaluation en tache de fond. */
    public CodeSubmission submit(SubmissionRequest req, String userId, String role) {
        AccessGuard.requireUser(userId);
        ExerciseInfo info = courseClient.getExercise(req.exerciseId());
        AccessGuard.requireExerciseAccess(info, role);

        if (testCaseRepository.findByExerciseId(req.exerciseId()).isEmpty()) {
            throw new BadRequestException("Aucun cas de test pour l'exercice '" + req.exerciseId() + "'");
        }
        if (!AccessGuard.isStaff(role)) {
            checkAttempts(info, userId);
            checkCooldown(req.exerciseId(), userId);
        }
        evaluationService.requireDockerAvailable();

        CodeSubmission s = new CodeSubmission();
        s.setUserId(userId);
        s.setExerciseId(req.exerciseId());
        s.setCourseId(info.courseId());
        s.setLanguage(req.language());
        s.setSourceCode(req.sourceCode());
        s.setMaxScore(info.points());
        ExecutionSandboxPolicy policy = evaluationService.defaultPolicy();
        s.setPolicy(policy);
        s.markPending();
        CodeSubmission saved = submissionRepository.save(s);

        worker.evaluate(saved.getId());   // @Async : retourne immediatement
        return saved;
    }

    /** GET /{id} : statut + metriques. L'apprenant ne voit que SES soumissions. */
    public SubmissionResponse get(UUID id, String userId, String role) {
        AccessGuard.requireUser(userId);
        CodeSubmission s = submissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Soumission " + id + " introuvable"));
        if (!s.getUserId().equals(userId) && !AccessGuard.isStaff(role)) {
            throw new ForbiddenException("Cette soumission appartient a un autre utilisateur");
        }
        Map<UUID, TestCase> byId = index(testCaseRepository.findByExerciseId(s.getExerciseId()));
        List<ResultView> results = resultRepository.findBySubmissionId(id).stream()
                .map(r -> ResultView.of(r, byId.get(r.getTestCaseId())))
                .toList();
        return SubmissionResponse.of(s, results);
    }

    /** GET /api/submissions : historique de l'utilisateur connecte. */
    public List<SubmissionResponse> history(String exerciseId, String userId) {
        AccessGuard.requireUser(userId);
        List<CodeSubmission> list = (exerciseId == null || exerciseId.isBlank())
                ? submissionRepository.findByUserIdOrderBySubmittedAtDesc(userId)
                : submissionRepository.findByUserIdAndExerciseIdOrderBySubmittedAtDesc(userId, exerciseId);
        return list.stream().map(s -> SubmissionResponse.of(s, List.of())).toList();
    }

    /** Nombre maximum de tentatives, fixe par l'instructeur dans la lecon (null = illimite). */
    private void checkAttempts(ExerciseInfo info, String userId) {
        if (info.maxAttempts() == null) {
            return;
        }
        long used = submissionRepository.countByUserIdAndExerciseIdAndStatusNot(
                userId, info.exerciseId(), SubmissionStatus.ERROR);
        if (used >= info.maxAttempts()) {
            throw new TooManyRequestsException("Nombre maximum de tentatives atteint ("
                    + used + "/" + info.maxAttempts() + ") pour cet exercice");
        }
    }

    /** Delai minimum entre deux soumissions du meme exercice (anti-spam, protege la sandbox). */
    private void checkCooldown(String exerciseId, String userId) {
        submissionRepository.findFirstByUserIdAndExerciseIdOrderBySubmittedAtDesc(userId, exerciseId)
                .ifPresent(last -> {
                    long waited = Duration.between(last.getSubmittedAt(), Instant.now()).getSeconds();
                    if (waited < cooldownSeconds) {
                        throw new TooManyRequestsException("Attends encore " + (cooldownSeconds - waited)
                                + " s avant de soumettre a nouveau");
                    }
                });
    }

    private static Map<UUID, TestCase> index(List<TestCase> tests) {
        return tests.stream().collect(Collectors.toMap(TestCase::getId, Function.identity()));
    }
}
