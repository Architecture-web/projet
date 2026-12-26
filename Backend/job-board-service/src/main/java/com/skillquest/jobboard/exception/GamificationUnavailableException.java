package com.skillquest.jobboard.exception;

/** gamification-service est injoignable ou répond en erreur : 503. */
public class GamificationUnavailableException extends RuntimeException {

    public GamificationUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
