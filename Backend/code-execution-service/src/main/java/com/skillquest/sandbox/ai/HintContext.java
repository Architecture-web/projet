package com.skillquest.sandbox.ai;

import com.skillquest.sandbox.domain.ProgrammingLanguage;
import com.skillquest.sandbox.domain.SubmissionStatus;

/**
 * Ce que l'assistant a le droit de savoir sur une soumission.
 * Pour un test CACHE, on ne transmet ni l'entree ni la sortie attendue
 * (sinon l'IA devoilerait les tests secrets a l'apprenant).
 */
public record HintContext(
        ProgrammingLanguage language,
        String sourceCode,
        SubmissionStatus status,
        int totalTests,
        int passedTests,
        boolean failedTestHidden,   // le premier test echoue est-il cache ?
        String input,               // null si test cache
        String expectedOutput,      // null si test cache
        String actualOutput,        // null si test cache
        String errorLog
) {
    public boolean allPassed() {
        return status == SubmissionStatus.PASSED;
    }
}
