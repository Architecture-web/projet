package com.skillquest.sandbox.messaging;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.skillquest.sandbox.domain.CodeSubmission;
import com.skillquest.sandbox.domain.ProgrammingLanguage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeSolutionPassedEventTest {

    private static CodeSubmission submission(String userId, String exerciseId) {
        CodeSubmission s = new CodeSubmission();
        s.setId(UUID.randomUUID());
        s.setUserId(userId);
        s.setExerciseId(exerciseId);
        s.setLanguage(ProgrammingLanguage.JAVA);
        return s;
    }

    @Test
    void payloadHasTheFieldsReadByGamificationAndCourse() {
        String user = UUID.randomUUID().toString();
        JsonNode json = new ObjectMapper().registerModule(new JavaTimeModule())
                .valueToTree(CodeSolutionPassedEvent.of(submission(user, "ex-1")));
        assertEquals(user, json.get("userId").asText());
        assertEquals("ex-1", json.get("challengeId").asText());
        assertEquals("ex-1", json.get("exerciseId").asText());
        assertTrue(json.hasNonNull("eventId") && json.hasNonNull("occurredAt"));
    }

    @Test
    void resubmittingTheSameExerciseKeepsTheSameEventId() {
        String user = UUID.randomUUID().toString();
        UUID first = CodeSolutionPassedEvent.of(submission(user, "ex-1")).eventId();
        assertEquals(first, CodeSolutionPassedEvent.of(submission(user, "ex-1")).eventId());
        assertNotEquals(first, CodeSolutionPassedEvent.of(submission(user, "ex-2")).eventId());
        assertNotEquals(first, CodeSolutionPassedEvent.of(submission(UUID.randomUUID().toString(), "ex-1")).eventId());
    }
}
