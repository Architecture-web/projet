package com.skillquest.sandbox.exception;

/** 503 Service Unavailable : Docker n'est pas joignable */
public class SandboxUnavailableException extends RuntimeException {
    public SandboxUnavailableException(String message) {
        super(message);
    }
}
