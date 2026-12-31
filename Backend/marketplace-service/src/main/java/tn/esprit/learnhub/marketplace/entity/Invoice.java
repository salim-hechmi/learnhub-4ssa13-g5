package tn.esprit.learnhub.marketplace.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tn.esprit.learnhub.marketplace.enums.InvoiceEmailStatus;

import java.time.LocalDateTime;

/**
 * Facture officielle : une seule facture par commande payée (relation 1-1).
 * L'envoi par e-mail est ASYNCHRONE (file RabbitMQ marketplace.invoice-mail.queue) :
 * emailStatus suit son avancement sans jamais ralentir ni bloquer le paiement.
 */
@Entity
@Table(name = "invoices")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_invoice_order"))
    private Order order;

    @Column(name = "invoice_number", nullable = false, unique = true, length = 30)
    private String invoiceNumber;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    /** Adresse de facturation (checkout.billingEmail, sinon en-tête X-User-Email de la Gateway). */
    @Column(name = "billing_email", length = 120)
    private String billingEmail;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "email_status", length = 20)
    private InvoiceEmailStatus emailStatus;

    @Column(name = "emailed_at")
    private LocalDateTime emailedAt;
}
