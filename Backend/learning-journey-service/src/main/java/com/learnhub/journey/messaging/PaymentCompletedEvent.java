package com.learnhub.journey.messaging;

import java.time.LocalDateTime;

/** Reçu du marketplace (routing key payment.completed) : un message par cours acheté. */
public record PaymentCompletedEvent(String studentId, Long courseId, Long orderId, LocalDateTime paidAt) {
}
