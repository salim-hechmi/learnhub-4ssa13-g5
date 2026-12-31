package com.learnhub.journey.messaging;

import java.time.LocalDateTime;

/** Publié par ce service (routing key enrollment.completed) quand un cours atteint 100 %. */
public record EnrollmentCompletedEvent(Long enrollmentId, Long studentId, Long courseId, String courseTitle,
                                       LocalDateTime completedAt) {
}
