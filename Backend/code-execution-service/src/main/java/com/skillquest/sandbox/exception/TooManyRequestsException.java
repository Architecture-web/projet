package com.skillquest.sandbox.exception;

/** 429 Too Many Requests : tentatives epuisees ou soumission trop rapprochee. */
public class TooManyRequestsException extends RuntimeException {
    public TooManyRequestsException(String message) {
        super(message);
    }
}
