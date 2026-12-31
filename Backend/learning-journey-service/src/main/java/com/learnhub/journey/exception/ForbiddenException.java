package com.learnhub.journey.exception;

/** L'utilisateur est authentifié mais n'a pas le droit d'agir sur cette ressource (403). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
