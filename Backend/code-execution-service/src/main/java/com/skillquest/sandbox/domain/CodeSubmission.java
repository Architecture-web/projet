package com.skillquest.sandbox.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Soumission definitive d'un apprenant (POST /api/submissions/submit). */
@Entity
@Table(name = "code_submissions")
public class CodeSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String userId;

    @Column(nullable = false)
    private String exerciseId;

    private String courseId;          // cours qui contient l'exercice (fourni par le Course Service)

    @Enumerated(EnumType.STRING)
    private ProgrammingLanguage language;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    private SubmissionStatus status;

    private Integer totalTests;
    private Integer passedTests;
    private Integer executionTimeMs;
    private Double memoryUsedMb;
    private Integer score;            // points obtenus = maxScore x tests reussis / tests
    private Integer maxScore;         // points de l'exercice (fixes par l'instructeur dans le cours)
    private Instant submittedAt;

    @Embedded
    private ExecutionSandboxPolicy policy;

    // Indice genere par l'assistant IA (mis en cache : un seul appel au modele par soumission)
    @Column(columnDefinition = "TEXT")
    private String aiHint;
    private String aiHintSource;      // "AI" (modele) ou "RULES" (regles, si le modele est indisponible)
    private Instant aiHintAt;

    public CodeSubmission() {
    }

    /** +markPending() du diagramme : la soumission entre dans la file d'attente. */
    public void markPending() {
        this.status = SubmissionStatus.PENDING;
        this.submittedAt = Instant.now();
    }

    /** +completeEvaluation(results) du diagramme : calcule le bilan a partir des resultats. */
    public void completeEvaluation(List<ExecutionResult> results) {
        this.totalTests = results.size();
        this.passedTests = (int) results.stream().filter(ExecutionResult::getPassed).count();
        this.executionTimeMs = results.stream().mapToInt(ExecutionResult::getDurationMs).sum();
        this.memoryUsedMb = results.stream()
                .map(ExecutionResult::getMemoryUsedMb)
                .filter(Objects::nonNull)
                .max(Double::compare)
                .orElse(null);
        this.status = (passedTests.equals(totalTests) && totalTests > 0)
                ? SubmissionStatus.PASSED
                : SubmissionStatus.FAILED;
        // score proportionnel aux tests reussis (tests caches compris)
        if (maxScore != null && totalTests > 0) {
            this.score = Math.round(maxScore * passedTests / (float) totalTests);
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getExerciseId() { return exerciseId; }
    public void setExerciseId(String exerciseId) { this.exerciseId = exerciseId; }

    public ProgrammingLanguage getLanguage() { return language; }
    public void setLanguage(ProgrammingLanguage language) { this.language = language; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public SubmissionStatus getStatus() { return status; }
    public void setStatus(SubmissionStatus status) { this.status = status; }

    public Integer getTotalTests() { return totalTests; }
    public void setTotalTests(Integer totalTests) { this.totalTests = totalTests; }

    public Integer getPassedTests() { return passedTests; }
    public void setPassedTests(Integer passedTests) { this.passedTests = passedTests; }

    public Integer getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(Integer executionTimeMs) { this.executionTimeMs = executionTimeMs; }

    public Double getMemoryUsedMb() { return memoryUsedMb; }
    public void setMemoryUsedMb(Double memoryUsedMb) { this.memoryUsedMb = memoryUsedMb; }

    public String getCourseId() { return courseId; }
    public void setCourseId(String courseId) { this.courseId = courseId; }

    public Integer getScore() { return score; }
    public void setScore(Integer score) { this.score = score; }

    public Integer getMaxScore() { return maxScore; }
    public void setMaxScore(Integer maxScore) { this.maxScore = maxScore; }

    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }

    public ExecutionSandboxPolicy getPolicy() { return policy; }
    public void setPolicy(ExecutionSandboxPolicy policy) { this.policy = policy; }

    public String getAiHint() { return aiHint; }
    public void setAiHint(String aiHint) { this.aiHint = aiHint; }

    public String getAiHintSource() { return aiHintSource; }
    public void setAiHintSource(String aiHintSource) { this.aiHintSource = aiHintSource; }

    public Instant getAiHintAt() { return aiHintAt; }
    public void setAiHintAt(Instant aiHintAt) { this.aiHintAt = aiHintAt; }
}
