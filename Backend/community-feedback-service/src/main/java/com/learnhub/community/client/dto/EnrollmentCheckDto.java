package com.learnhub.community.client.dto;

/**
 * DTO de vérification d'inscription renvoyé par journey-service (communication synchrone OpenFeign).
 * Utilisation d'un record Java : on ne partage jamais d'entités JPA entre microservices.
 */
public record EnrollmentCheckDto(
        String userId,
        String courseId,
        boolean enrolled,
        boolean degraded,
        String message
) {
    public static EnrollmentCheckDto degraded(String userId, String courseId, Throwable cause) {
        String reason = cause == null ? "service indisponible" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
        return new EnrollmentCheckDto(
                userId,
                courseId,
                false,
                true,
                "Mode dégradé (journey-service indisponible) - " + reason
        );
    }
}
