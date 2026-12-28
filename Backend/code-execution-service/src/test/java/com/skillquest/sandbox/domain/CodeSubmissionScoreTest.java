package com.skillquest.sandbox.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Regle metier : score = points x tests reussis / tests. mvn test */
class CodeSubmissionScoreTest {

    private static ExecutionResult result(boolean passed) {
        ExecutionResult r = new ExecutionResult();
        r.setPassed(passed);
        r.setDurationMs(10);
        return r;
    }

    @Test
    void scoreProportionnelEtStatutFailed() {
        CodeSubmission s = new CodeSubmission();
        s.setMaxScore(100);
        s.completeEvaluation(List.of(result(true), result(false), result(false), result(false)));
        assertEquals(25, s.getScore());
        assertEquals(SubmissionStatus.FAILED, s.getStatus());
        assertEquals(40, s.getExecutionTimeMs());
    }

    @Test
    void tousLesTestsReussis() {
        CodeSubmission s = new CodeSubmission();
        s.setMaxScore(80);
        s.completeEvaluation(List.of(result(true), result(true)));
        assertEquals(80, s.getScore());
        assertEquals(SubmissionStatus.PASSED, s.getStatus());
    }
}
