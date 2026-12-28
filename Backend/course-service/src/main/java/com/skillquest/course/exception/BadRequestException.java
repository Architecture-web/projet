package com.skillquest.course.exception;

/** 400 Bad Request : donnees invalides */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
