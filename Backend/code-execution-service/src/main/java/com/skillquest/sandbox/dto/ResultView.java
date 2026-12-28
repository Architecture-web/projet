package com.skillquest.sandbox.dto;

import com.skillquest.sandbox.domain.ExecutionResult;
import com.skillquest.sandbox.domain.TestCase;

import java.util.UUID;

/**
 * Resultat d'un test tel que vu par l'apprenant.
 * Pour un test cache : on dit seulement s'il passe, sans montrer l'entree ni la sortie attendue.
 */
public record ResultView(
        UUID testCaseId,
        boolean hidden,
        Boolean passed,
        String inputData,
        String expectedOutput,
        String actualOutput,
        String errorLog,
        Integer durationMs
) {
    public static ResultView of(ExecutionResult r, TestCase tc) {
        boolean hidden = tc != null && Boolean.TRUE.equals(tc.getIsHidden());
        if (hidden) {
            return new ResultView(r.getTestCaseId(), true, r.getPassed(), null, null, null,
                    r.getPassed() ? null : "Test cache echoue", r.getDurationMs());
        }
        return new ResultView(r.getTestCaseId(), false, r.getPassed(),
                tc != null ? tc.getInputData() : null,
                tc != null ? tc.getExpectedOutput() : null,
                r.getActualOutput(), r.getErrorLog(), r.getDurationMs());
    }
}
