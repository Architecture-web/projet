package com.skillquest.sandbox.exception;

/** 401 Unauthorized (jeton JWT absent) */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
