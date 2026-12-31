package com.learnhub.journey.exception;

/** Un microservice appelé est en panne ou trop lent (503). */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
