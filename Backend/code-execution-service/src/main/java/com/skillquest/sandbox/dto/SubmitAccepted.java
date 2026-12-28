package com.skillquest.sandbox.dto;

import com.skillquest.sandbox.domain.SubmissionStatus;

import java.util.UUID;

/** Reponse 202 Accepted de POST /api/submissions/submit. */
public record SubmitAccepted(
        UUID id,
        SubmissionStatus status,
        String message
) {
}
