package com.skillquest.jobboard.exception;

/** Le candidat n'a pas l'XP minimum exigée par l'offre : 422. */
public class EligibilityNotMetException extends RuntimeException {

    public EligibilityNotMetException(String message) {
        super(message);
    }
}
