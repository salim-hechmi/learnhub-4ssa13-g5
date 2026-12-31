package com.learnhub.journey.dto;

import com.learnhub.journey.entity.Enrollment;

import java.util.List;

public record ProgressResponse(
        Long enrollmentId,
        long completedLessons,
        int totalLessons,
        int progressPercent,
        Enrollment.Status status,
        List<Long> completedLessonIds) {
}