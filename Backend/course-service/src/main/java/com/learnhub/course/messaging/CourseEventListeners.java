package com.learnhub.course.messaging;

import com.learnhub.course.messaging.event.CoursePublishedEvent;
import com.learnhub.course.messaging.event.OrderRefundedEvent;
import com.learnhub.course.messaging.event.PaymentCompletedEvent;
import com.learnhub.course.service.business.CourseQualityService;
import com.learnhub.course.service.business.CourseStatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consommateurs RabbitMQ du course-service (fonctionnalités ASYNCHRONES).
 * <ol>
 *   <li>payment.completed (marketplace) -> statistiques de vente + badge BESTSELLER</li>
 *   <li>order.refunded    (marketplace) -> remboursements + signalement qualité</li>
 *   <li>course.published  (course-service) -> audit qualité automatique du contenu</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CourseEventListeners {

    private final CourseStatsService statsService;
    private final CourseQualityService qualityService;

    @RabbitListener(queues = "${rabbitmq.queue.payment-completed}")
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        log.info("<- payment.completed reçu : {}", event);
        statsService.onPaymentCompleted(event);
    }

    @RabbitListener(queues = "${rabbitmq.queue.order-refunded}")
    public void handleOrderRefunded(OrderRefundedEvent event) {
        log.info("<- order.refunded reçu : {}", event);
        statsService.onOrderRefunded(event);
    }

    @RabbitListener(queues = "${rabbitmq.queue.quality-audit}")
    public void handleCoursePublished(CoursePublishedEvent event) {
        log.info("<- course.published reçu : {}", event);
        if (event.courseId() != null) {
            qualityService.audit(event.courseId());
        }
    }
}
