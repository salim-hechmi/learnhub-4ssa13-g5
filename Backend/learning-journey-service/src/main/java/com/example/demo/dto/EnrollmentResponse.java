package com.example.demo.dto;

import com.example.demo.entity.Enrollment;
import java.time.LocalDateTime;

public record EnrollmentResponse(
        Long id,
        Long studentId,
        String studentName,
        Long courseId,
        String courseTitle,
        int totalLessons,
        int progressPercent,
        Enrollment.Status status,
        LocalDateTime enrolledAt,
        LocalDateTime lastAccessAt) {

    public static EnrollmentResponse from(Enrollment e) {
        return new EnrollmentResponse(e.getId(), e.getStudentId(), e.getStudentName(),
                e.getCourseId(), e.getCourseTitle(), e.getTotalLessons(),
                e.getProgressPercent(), e.getStatus(), e.getEnrolledAt(), e.getLastAccessAt());
    }
}