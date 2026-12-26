package com.skillquest.jobboard.exception;

/** Paramètre de requête invalide : 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
