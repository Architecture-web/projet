package com.skillquest.jobboard.exception;

/** Conflit d'état (déjà postulé, offre fermée) : 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
