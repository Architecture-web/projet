package com.skillquest.course.exception;

/** 403 Forbidden : authentifie mais sans le droit */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
