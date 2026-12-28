package com.skillquest.sandbox.dto;

import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.ExecutionSandboxPolicy;
import com.skillquest.sandbox.domain.ProgrammingLanguage;
import com.skillquest.sandbox.domain.SubmissionStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Reponse de GET /api/submissions/{id} : statut, metriques CPU/RAM et resultats. */
public record SubmissionResponse(
        UUID id,
        String userId,
        String exerciseId,
        String courseId,
        ProgrammingLanguage language,
        SubmissionStatus status,
        Integer totalTests,
        Integer passedTests,
        Integer executionTimeMs,
        Double memoryUsedMb,
        Integer score,
        Integer maxScore,
        Instant submittedAt,
        ExecutionSandboxPolicy policy,
        String sourceCode,
        List<ResultView> results
) {
    public static SubmissionResponse of(CodeSubmission s, List<ResultView> results) {
        return new SubmissionResponse(s.getId(), s.getUserId(), s.getExerciseId(), s.getCourseId(), s.getLanguage(),
                s.getStatus(), s.getTotalTests(), s.getPassedTests(), s.getExecutionTimeMs(),
                s.getMemoryUsedMb(), s.getScore(), s.getMaxScore(), s.getSubmittedAt(), s.getPolicy(),
                s.getSourceCode(), results);
    }
}
