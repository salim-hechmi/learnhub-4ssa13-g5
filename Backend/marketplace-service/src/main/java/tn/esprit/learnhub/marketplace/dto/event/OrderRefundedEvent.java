package tn.esprit.learnhub.marketplace.dto.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Événement publié lorsqu'une commande est remboursée (routing key order.refunded).
 * learning-journey-service peut s'y abonner pour retirer l'accès aux cours.
 */
public record OrderRefundedEvent(
        String studentId,
        Long orderId,
        List<Long> courseIds,
        BigDecimal refundedAmount,
        String reason,
        LocalDateTime refundedAt
) {
}
