package com.skillquest.sandbox.dto;

import com.skillquest.sandbox.domain.ProgrammingLanguage;

import java.util.List;

/** Reponse de POST /api/submissions/run (test rapide, rien n'est enregistre). */
public record RunResponse(
        String exerciseId,
        ProgrammingLanguage language,
        int totalTests,
        int passedTests,
        boolean allPassed,
        int executionTimeMs,
        Double memoryUsedMb,
        List<ResultView> results
) {
}
