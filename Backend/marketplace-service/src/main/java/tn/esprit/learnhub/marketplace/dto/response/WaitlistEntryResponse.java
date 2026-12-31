package tn.esprit.learnhub.marketplace.dto.response;

import tn.esprit.learnhub.marketplace.enums.WaitlistStatus;

import java.time.LocalDateTime;

public record WaitlistEntryResponse(
        Long id,
        String studentId,
        Long courseId,
        String courseTitle,
        WaitlistStatus status,
        LocalDateTime createdAt,
        LocalDateTime processedAt,
        Long orderId,
        String note
) {
}
