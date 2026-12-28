package com.skillquest.course.exception;

/** 401 Unauthorized : utilisateur non authentifie (jeton JWT absent) */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
