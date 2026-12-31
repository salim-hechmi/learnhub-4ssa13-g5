package com.learnhub.community.client.dto;

public record LearningJourneyEnrollmentDto(
        String id,
        String studentId,
        String courseId,
        String status,
        String enrolledAt
) {}
