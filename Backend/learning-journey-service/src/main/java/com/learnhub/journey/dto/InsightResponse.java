package com.learnhub.journey.dto;

import com.learnhub.journey.service.business.DropoutRiskCalculator;

import java.util.List;

/** Suivi d'un cours en cours. Un champ null signifie « inconnu », expliqué dans warnings. */
public record InsightResponse(
        Long enrollmentId,
        Long courseId,
        String courseTitle,
        int progressPercent,
        long daysInactive,
        Integer remainingMinutes,
        Integer recommendedMinutesPerDay,
        Long refundDaysLeft,
        int riskScore,
        DropoutRiskCalculator.Level riskLevel,
        List<String> warnings) {
}
