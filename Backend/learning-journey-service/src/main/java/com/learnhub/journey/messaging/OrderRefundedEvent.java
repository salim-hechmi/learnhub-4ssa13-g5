package com.learnhub.journey.messaging;

import java.time.LocalDateTime;
import java.util.List;

/** Reçu du marketplace (routing key order.refunded). */
public record OrderRefundedEvent(String studentId, Long orderId, List<Long> courseIds, LocalDateTime refundedAt) {
}
