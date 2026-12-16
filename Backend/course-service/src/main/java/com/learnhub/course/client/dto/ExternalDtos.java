package com.learnhub.course.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs "consommateur" des réponses des autres microservices (contrats copiés, pas de dépendance de code).
 * Toutes les classes ignorent les champs inconnus : si un autre service ajoute un champ, course-service ne casse pas.
 */
public final class ExternalDtos {

    private ExternalDtos() {
    }

    /** marketplace-service : GET /api/orders/check-purchase */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PurchaseCheck(String studentId, Long courseId, boolean purchased, Long orderId, LocalDateTime paidAt) {
    }

    /** marketplace-service : ligne de commande. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OrderItem(Long courseId, String courseTitle, BigDecimal unitPrice) {
    }

    /** marketplace-service : commande (status = PENDING / PAID / FAILED / REFUNDED). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Order(Long id, String studentId, String status, BigDecimal totalAmount,
                        LocalDateTime createdAt, LocalDateTime paidAt, List<OrderItem> items) {
    }

    /** marketplace-service : enveloppe de pagination. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page<T>(List<T> content, int page, int size, long totalElements, int totalPages, boolean last) {
    }
}
