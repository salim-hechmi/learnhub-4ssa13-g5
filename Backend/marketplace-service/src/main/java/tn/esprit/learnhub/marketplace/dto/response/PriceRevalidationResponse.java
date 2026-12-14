package tn.esprit.learnhub.marketplace.dto.response;

import tn.esprit.learnhub.marketplace.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Résultat du contrôle des prix d'une commande contre le catalogue RÉEL de course-service.
 * priceChanged : au moins un prix a bougé depuis la création (le snapshot a été mis à jour).
 * payable      : tous les cours sont encore publiés et achetables.
 */
public record PriceRevalidationResponse(
        Long orderId,
        OrderStatus orderStatus,
        BigDecimal previousTotal,
        BigDecimal newTotal,
        BigDecimal difference,
        String currency,
        boolean priceChanged,
        boolean payable,
        String message,
        List<Line> lines,
        LocalDateTime checkedAt
) {
    public record Line(
            Long courseId,
            String courseTitle,
            BigDecimal snapshotPrice,
            BigDecimal currentPrice,
            BigDecimal difference,
            String catalogStatus,
            boolean purchasable,
            String verdict
    ) {
    }
}
