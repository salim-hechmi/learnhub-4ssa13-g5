package com.learnhub.community.client.dto;

/**
 * DTO de résumé de cours renvoyé par course-service (communication synchrone OpenFeign).
 */
public record CourseSummaryDto(
        String id,
        String title,
        String category,
        boolean degraded,
        String message
) {
    public static CourseSummaryDto degraded(String courseId, Throwable cause) {
        String reason = cause == null ? "service indisponible" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
        return new CourseSummaryDto(
                courseId,
                null,
                null,
                true,
                "Mode dégradé (course-service indisponible) - " + reason
        );
    }
}
