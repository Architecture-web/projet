package com.skillquest.sandbox.service;

import com.skillquest.sandbox.client.CourseClient;
import com.skillquest.sandbox.dto.TestCaseRequest;
import com.skillquest.sandbox.exception.ResourceNotFoundException;
import com.skillquest.sandbox.domain.TestCase;
import com.skillquest.sandbox.repository.TestCaseRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * CRUD des cas de test d'un exercice.
 * Avant chaque modification, on demande au Course Service (REST) si l'exercice existe
 * et qui est l'auteur du cours : seul cet auteur (ou un admin) gere ses tests.
 */
@Service
public class TestCaseService {

    private final TestCaseRepository repository;
    private final CourseClient courseClient;

    public TestCaseService(TestCaseRepository repository, CourseClient courseClient) {
        this.repository = repository;
        this.courseClient = courseClient;
    }

    /** L'instructeur voit tous les tests ; l'apprenant ne voit que les tests publics. */
    public List<TestCase> list(String exerciseId, String role) {
        return AccessGuard.isStaff(role)
                ? repository.findByExerciseId(exerciseId)
                : repository.findByExerciseIdAndIsHidden(exerciseId, false);
    }

    public TestCase get(String exerciseId, UUID id, String role) {
        TestCase tc = find(exerciseId, id);
        if (Boolean.TRUE.equals(tc.getIsHidden()) && !AccessGuard.isStaff(role)) {
            // on ne revele meme pas l'existence d'un test cache
            throw new ResourceNotFoundException("Cas de test " + id + " introuvable");
        }
        return tc;
    }

    public TestCase create(String exerciseId, TestCaseRequest req, String userId, String role) {
        requireOwner(exerciseId, userId, role);
        TestCase tc = new TestCase();
        tc.setExerciseId(exerciseId);
        apply(req, tc);
        return repository.save(tc);
    }

    public TestCase update(String exerciseId, UUID id, TestCaseRequest req, String userId, String role) {
        requireOwner(exerciseId, userId, role);
        TestCase tc = find(exerciseId, id);
        apply(req, tc);
        return repository.save(tc);
    }

    public void delete(String exerciseId, UUID id, String userId, String role) {
        requireOwner(exerciseId, userId, role);
        repository.delete(find(exerciseId, id));
    }

    private void requireOwner(String exerciseId, String userId, String role) {
        AccessGuard.requireInstructor(userId, role);
        AccessGuard.requireExerciseOwner(courseClient.getExercise(exerciseId), userId, role);
    }

    private TestCase find(String exerciseId, UUID id) {
        return repository.findById(id)
                .filter(tc -> tc.getExerciseId().equals(exerciseId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cas de test " + id + " introuvable pour l'exercice " + exerciseId));
    }

    private void apply(TestCaseRequest req, TestCase tc) {
        tc.setInputData(req.inputData() == null ? "" : req.inputData());
        tc.setExpectedOutput(req.expectedOutput());
        tc.setIsHidden(req.isHidden() != null && req.isHidden());
        tc.setTimeoutSeconds(req.timeoutSeconds() == null ? 2 : req.timeoutSeconds());
    }
}
