package com.learnhub.journey.exception;

/** Le cours est payant et l'étudiant ne l'a pas acheté (402). */
public class PaymentRequiredException extends RuntimeException {
    public PaymentRequiredException(String message) {
        super(message);
    }
}
