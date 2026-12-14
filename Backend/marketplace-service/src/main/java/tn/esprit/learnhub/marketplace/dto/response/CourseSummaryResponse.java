package tn.esprit.learnhub.marketplace.dto.response;

import java.math.BigDecimal;

/**
 * Contrat (partiel) de GET /api/courses/instructor/{instructorId} exposé par course-service.
 * Les champs non utilisés par le Marketplace sont ignorés à la désérialisation.
 */
public record CourseSummaryResponse(
        Long id,
        String title,
        BigDecimal price,
        String status,
        String instructorId,
        String categoryName
) {
}
