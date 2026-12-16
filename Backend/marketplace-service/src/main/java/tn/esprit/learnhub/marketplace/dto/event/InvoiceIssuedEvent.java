package tn.esprit.learnhub.marketplace.dto.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Publié (routing key invoice.issued) après un paiement accepté : déclenche l'envoi de la facture par e-mail. */
public record InvoiceIssuedEvent(
        Long invoiceId,
        String invoiceNumber,
        Long orderId,
        String studentId,
        String billingEmail,
        BigDecimal totalAmount,
        String currency,
        LocalDateTime issuedAt
) {
}
