package com.learnhub.course.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Statistiques de vente d'un cours, alimentées ASYNCHRONEMENT par les événements RabbitMQ du marketplace
 * (payment.completed / order.refunded). Aucune FK vers le marketplace : seulement le course_id logique.
 */
@Entity
@Table(name = "course_sales_stats")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseSalesStats {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "course_id", nullable = false, unique = true)
    private Integer courseId;

    @Column(name = "sales_count", nullable = false)
    @Builder.Default
    private int salesCount = 0;

    @Column(name = "refund_count", nullable = false)
    @Builder.Default
    private int refundCount = 0;

    @Column(name = "revenue", precision = 12, scale = 2, nullable = false)
    @Builder.Default
    private BigDecimal revenue = BigDecimal.ZERO;

    @Column(name = "bestseller", nullable = false)
    private boolean bestseller;

    @Column(name = "flagged_for_review", nullable = false)
    private boolean flaggedForReview;

    @Column(name = "flag_reason", length = 300)
    private String flagReason;

    @Column(name = "last_sale_at")
    private LocalDateTime lastSaleAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Ventes nettes = achats - remboursements. */
    @Transient
    public int getNetSales() {
        return Math.max(0, salesCount - refundCount);
    }

    /** Taux de remboursement (0..1). */
    @Transient
    public double getRefundRate() {
        return salesCount == 0 ? 0.0 : (double) refundCount / salesCount;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
