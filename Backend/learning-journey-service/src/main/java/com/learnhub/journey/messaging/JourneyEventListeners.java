package com.learnhub.journey.messaging;

import com.learnhub.journey.client.CourseClient;
import com.learnhub.journey.config.RabbitMQConfig;
import com.learnhub.journey.exception.NotFoundException;
import com.learnhub.journey.exception.ServiceUnavailableException;
import com.learnhub.journey.service.CourseAccessService;
import com.learnhub.journey.service.EnrollmentService;
import com.learnhub.journey.service.business.StudySessionPlanner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Les trois fonctions ASYNCHRONES du service : chaque méthode est déclenchée par un message RabbitMQ. */
@Slf4j
@Component
@RequiredArgsConstructor
public class JourneyEventListeners {

    private final CourseAccessService access;
    private final EnrollmentService enrollments;
    private final CourseClient courses;

    /** ASYNCHRONE n°1 : cours payé -> inscription automatique (ou réactivation après un rachat). */
    @RabbitListener(queues = RabbitMQConfig.PAYMENT_COMPLETED_QUEUE)
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("<- payment.completed : {}", event);
        parseStudentId(event.studentId()).ifPresent(studentId -> log.info("Étudiant {}, cours {} : {}", studentId,
                event.courseId(), access.onPaymentCompleted(studentId, event.courseId(), event.orderId())));
    }

    /** ASYNCHRONE n°2 : commande remboursée -> accès suspendu, progression conservée. */
    @RabbitListener(queues = RabbitMQConfig.ORDER_REFUNDED_QUEUE)
    public void onOrderRefunded(OrderRefundedEvent event) {
        log.info("<- order.refunded : {}", event);
        parseStudentId(event.studentId()).ifPresent(studentId -> event.courseIds().forEach(courseId ->
                log.info("Étudiant {}, cours {} : accès suspendu = {}", studentId, courseId,
                        enrollments.suspendAfterRefund(studentId, courseId, event.orderId()))));
    }

    /** ASYNCHRONE n°3 : cours terminé -> calcul du bilan de fin de parcours en arrière-plan. */
    @RabbitListener(queues = RabbitMQConfig.COMPLETION_REPORT_QUEUE)
    public void onEnrollmentCompleted(EnrollmentCompletedEvent event) {
        log.info("<- enrollment.completed : {}", event);
        Integer minutes = null;
        try {
            minutes = StudySessionPlanner.minutes(courses.getCurriculum(event.courseId()).orderedLessons());
        } catch (ServiceUnavailableException | NotFoundException e) {
            log.warn("Bilan sans durée d'étude : {}", e.getMessage());
        }
        log.info("Bilan de l'inscription {} : mention {}", event.enrollmentId(),
                enrollments.saveCompletionReport(event.enrollmentId(), minutes).getMention());
    }

    /** Le marketplace accepte des identifiants texte (UUID) ; ce service ne connaît que des numéros. */
    private static Optional<Long> parseStudentId(String studentId) {
        try {
            return Optional.of(Long.valueOf(studentId));
        } catch (NumberFormatException e) {
            log.warn("Message ignoré : identifiant étudiant non numérique ({})", studentId);
            return Optional.empty();
        }
    }
}
