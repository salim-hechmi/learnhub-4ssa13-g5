package tn.esprit.learnhub.marketplace.dto.response;

import java.time.LocalDateTime;

/**
 * Contrat de GET /api/enrollments/me (en-tête X-Student-Id) exposé par learning-journey-service (Aziz).
 * progressPercent : 0 à 100, status : ACTIVE / PAUSED / COMPLETED.
 */
public record EnrollmentSnapshot(
        Long id,
        Long studentId,
        Long courseId,
        String courseTitle,
        int totalLessons,
        int progressPercent,
        String status,
        LocalDateTime enrolledAt,
        LocalDateTime lastAccessAt
) {
}
