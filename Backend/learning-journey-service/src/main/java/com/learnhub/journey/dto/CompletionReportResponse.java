package com.learnhub.journey.dto;

import com.learnhub.journey.entity.CompletionReport;

import java.time.LocalDateTime;

public record CompletionReportResponse(
        Long enrollmentId,
        LocalDateTime completedAt,
        int lessonsCompleted,
        int durationDays,
        int activeDays,
        double lessonsPerActiveDay,
        Integer totalStudyMinutes,
        String mention,
        LocalDateTime generatedAt) {

    public static CompletionReportResponse from(Long enrollmentId, CompletionReport r) {
        return new CompletionReportResponse(enrollmentId, r.getCompletedAt(), r.getLessonsCompleted(),
                r.getDurationDays(), r.getActiveDays(), r.getLessonsPerActiveDay(), r.getTotalStudyMinutes(),
                r.getMention(), r.getGeneratedAt());
    }
}
