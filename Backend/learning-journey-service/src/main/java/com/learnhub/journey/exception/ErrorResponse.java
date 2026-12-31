package com.learnhub.journey.exception;

import java.time.LocalDateTime;

/** Format d'erreur commun aux microservices LearnHub. */
public record ErrorResponse(LocalDateTime timestamp, int status, String error, String message, String path) {
}
