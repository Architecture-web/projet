package com.skillquest.sandbox.exception;

/** 503 Service Unavailable : le Course Service ne repond pas (arrete). */
public class CourseServiceUnavailableException extends RuntimeException {
    public CourseServiceUnavailableException(String message) {
        super(message);
    }
}
