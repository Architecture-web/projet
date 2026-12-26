package com.skillquest.jobboard.exception;

/** course-service est injoignable ou répond en erreur. */
public class CourseServiceUnavailableException extends RuntimeException {

    public CourseServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
