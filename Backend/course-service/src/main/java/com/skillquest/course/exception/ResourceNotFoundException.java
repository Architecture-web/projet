package com.skillquest.course.exception;

/** 404 Not Found : la ressource demandee n'existe pas */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
