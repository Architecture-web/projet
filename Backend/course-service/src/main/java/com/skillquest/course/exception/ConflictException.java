package com.skillquest.course.exception;

/** 409 Conflict : la requete entre en conflit avec l'etat actuel (slug deja pris, cours vide...) */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
