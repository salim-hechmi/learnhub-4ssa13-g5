package com.learnhub.course.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDateTime;

/** Contrat de l'événement publié par marketplace-service (routing key payment.completed) — un message par cours acheté. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentCompletedEvent(String studentId, Long courseId, Long orderId, LocalDateTime paidAt) {
}
