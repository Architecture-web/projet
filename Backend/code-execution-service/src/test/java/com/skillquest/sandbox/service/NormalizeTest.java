package com.skillquest.sandbox.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Test unitaire de la comparaison des sorties (sans Docker ni PostgreSQL). mvn test */
class NormalizeTest {

    @Test
    void ignoreFinsDeLigneWindowsEtEspacesFinaux() {
        assertEquals(EvaluationService.normalize("5"), EvaluationService.normalize("5  \r\n"));
    }

    @Test
    void ignoreLignesVidesFinales() {
        assertEquals(EvaluationService.normalize("1\n2"), EvaluationService.normalize("1\n2\n\n"));
    }

    @Test
    void detecteUneSortieDifferente() {
        assertNotEquals(EvaluationService.normalize("5"), EvaluationService.normalize("6"));
    }
}
