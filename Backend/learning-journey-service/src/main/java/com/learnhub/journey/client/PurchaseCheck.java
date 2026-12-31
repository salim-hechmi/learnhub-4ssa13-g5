package com.learnhub.journey.client;

import java.time.LocalDateTime;

/** Réponse de marketplace-service : GET /api/orders/check-purchase. */
public record PurchaseCheck(String studentId, Long courseId, boolean purchased, Long orderId, LocalDateTime paidAt) {
}
