package com.skillquest.sandbox.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Reponse de POST /api/submissions/{id}/hint.
 * source = "AI" (genere par le modele) ou "RULES" (regles, si le modele est indisponible).
 */
public record HintResponse(
        UUID submissionId,
        String source,
        String model,
        String hint,
        Instant generatedAt,
        boolean cached
) {
}
