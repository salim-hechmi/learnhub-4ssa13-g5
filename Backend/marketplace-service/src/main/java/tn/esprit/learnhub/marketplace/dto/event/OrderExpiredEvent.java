package tn.esprit.learnhub.marketplace.dto.event;

import java.time.LocalDateTime;
import java.util.List;

/** Publié (routing key order.expired) quand une commande non payée à temps passe à EXPIRED. */
public record OrderExpiredEvent(
        Long orderId,
        String studentId,
        List<Long> courseIds,
        LocalDateTime expiredAt
) {
}
