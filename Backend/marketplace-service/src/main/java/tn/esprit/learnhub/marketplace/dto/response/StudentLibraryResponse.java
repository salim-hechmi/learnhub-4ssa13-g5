package tn.esprit.learnhub.marketplace.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Bibliothèque de l'étudiant : cours achetés (Marketplace) + programme (course-service)
 * + progression réelle (learning-journey-service).
 */
public record StudentLibraryResponse(
        String studentId,
        Summary summary,
        List<Item> courses,
        List<String> warnings
) {
    public record Summary(
            int coursesOwned,
            int completed,
            int inProgress,
            int notStarted,
            int awaitingActivation,
            BigDecimal totalSpent,
            String currency,
            Integer averageProgress,
            Integer remainingMinutes
    ) {
    }

    /**
     * learningStatus : TERMINE, EN_COURS, NON_COMMENCE,
     * EN_ATTENTE_ACTIVATION (payé mais pas encore inscrit dans learning-journey), INCONNU (service indisponible).
     */
    public record Item(
            Long courseId,
            String courseTitle,
            Long orderId,
            BigDecimal pricePaid,
            LocalDateTime purchasedAt,
            Integer totalLessons,
            Integer totalDurationMin,
            Long enrollmentId,
            Integer progressPercent,
            Integer remainingLessons,
            Integer remainingMinutes,
            String learningStatus
    ) {
    }
}
