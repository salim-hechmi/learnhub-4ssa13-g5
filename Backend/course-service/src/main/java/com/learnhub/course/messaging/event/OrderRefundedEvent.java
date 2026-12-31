package com.learnhub.course.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;
import java.util.List;

/** Contrat de l'événement publié par marketplace-service (routing key order.refunded). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderRefundedEvent(String studentId, Long orderId, List<Long> courseIds, LocalDateTime refundedAt) {
}
