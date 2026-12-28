package com.skillquest.sandbox.sandbox;

/** Ce qu'a produit UNE execution dans un conteneur. */
public record SandboxOutcome(
        String stdout,
        String stderr,
        int exitCode,
        boolean timedOut,
        int durationMs,
        Double memoryUsedMb
) {
    /** 137 = conteneur tue par Docker (limite memoire atteinte). */
    public boolean outOfMemory() {
        return exitCode == 137 && !timedOut;
    }
}
