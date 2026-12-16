package tn.esprit.learnhub.marketplace.dto.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Publié (routing key order.created) après la création d'une commande.
 * Il part dans une file d'attente SANS consommateur avec une durée de vie (TTL) :
 * à expiration, RabbitMQ le redirige (dead-letter) vers la file d'expiration des commandes.
 */
public record OrderCreatedEvent(
        Long orderId,
        String studentId,
        BigDecimal totalAmount,
        String currency,
        LocalDateTime createdAt
) {
}
