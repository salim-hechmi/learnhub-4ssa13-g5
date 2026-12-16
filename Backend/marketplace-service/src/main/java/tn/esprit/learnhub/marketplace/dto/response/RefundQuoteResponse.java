package tn.esprit.learnhub.marketplace.dto.response;

import tn.esprit.learnhub.marketplace.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Décision de remboursement calculée ligne par ligne :
 * statut du cours (course-service) + progression de l'étudiant (learning-journey-service)
 * + délai depuis le paiement (Marketplace).
 * executed = true quand la demande a réellement été appliquée (commande REFUNDED).
 */
public record RefundQuoteResponse(
        Long orderId,
        String studentId,
        OrderStatus orderStatus,
        LocalDateTime paidAt,
        long daysSincePayment,
        int refundWindowDays,
        BigDecimal orderTotal,
        BigDecimal refundableAmount,
        String currency,
        boolean refundable,
        boolean executed,
        String decision,
        List<Line> lines,
        List<String> warnings
) {
    public record Line(
            Long courseId,
            String courseTitle,
            BigDecimal pricePaid,
            String catalogStatus,
            Integer progressPercent,
            int refundRatePercent,
            BigDecimal refundAmount,
            String reason
    ) {
    }
}
