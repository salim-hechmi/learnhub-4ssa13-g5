package com.learnhub.journey;

import com.learnhub.journey.client.CourseClient;
import com.learnhub.journey.client.CourseCurriculum;
import com.learnhub.journey.client.CoursePricing;
import com.learnhub.journey.client.MarketplaceClient;
import com.learnhub.journey.client.PurchaseCheck;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.exception.ConflictException;
import com.learnhub.journey.exception.PaymentRequiredException;
import com.learnhub.journey.exception.ServiceUnavailableException;
import com.learnhub.journey.messaging.EnrollmentCompletedEvent;
import com.learnhub.journey.messaging.JourneyEventListeners;
import com.learnhub.journey.messaging.OrderRefundedEvent;
import com.learnhub.journey.messaging.PaymentCompletedEvent;
import com.learnhub.journey.service.CourseAccessService;
import com.learnhub.journey.service.EnrollmentService;
import com.learnhub.journey.service.StudyPlanningService;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Scénarios métier complets sur une base H2 ; les autres microservices et RabbitMQ sont simulés. */
@SpringBootTest
@ActiveProfiles("test")
class LearningJourneyApplicationTests {

    @MockBean private CourseClient courses;
    @MockBean private MarketplaceClient marketplace;
    @MockBean private RabbitTemplate rabbitTemplate;

    @Autowired private CourseAccessService access;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudyPlanningService planning;
    @Autowired private JourneyEventListeners listeners;

    @Test
    void paidCourseRequiresAPurchase() {
        course(10L, "60", 2);
        when(marketplace.checkPurchase("1", 10L)).thenReturn(new PurchaseCheck("1", 10L, false, null, null));
        assertThrows(PaymentRequiredException.class, () -> access.enroll(1L, "Aziz", 10L));

        when(marketplace.checkPurchase("1", 10L)).thenReturn(new PurchaseCheck("1", 10L, true, 5L, LocalDateTime.now()));
        Enrollment e = access.enroll(1L, "Aziz", 10L);
        assertEquals(2, e.getTotalLessons());
        assertThrows(ConflictException.class, () -> access.enroll(1L, "Aziz", 10L));
    }

    @Test
    void paymentThenRefundThenNewPurchase() {
        course(20L, "60", 2);
        listeners.onPaymentCompleted(new PaymentCompletedEvent("2", 20L, 100L, LocalDateTime.now()));
        listeners.onPaymentCompleted(new PaymentCompletedEvent("2", 20L, 100L, LocalDateTime.now()));   // doublon
        assertEquals(1, enrollments.findByStudent(2L).size());
        Long id = enrollments.find(2L, 20L).orElseThrow().getId();
        enrollments.completeLesson(id, 1L);

        listeners.onOrderRefunded(new OrderRefundedEvent("2", 100L, List.of(20L), LocalDateTime.now()));
        assertEquals(Enrollment.Status.PAUSED, enrollments.findById(id).getStatus());
        assertThrows(ConflictException.class, () -> enrollments.completeLesson(id, 2L));

        // L'ancien message de paiement rejoué ne rouvre pas l'accès ; un nouvel achat, oui
        listeners.onPaymentCompleted(new PaymentCompletedEvent("2", 20L, 100L, LocalDateTime.now()));
        assertTrue(enrollments.findById(id).isAccessRevoked());
        listeners.onPaymentCompleted(new PaymentCompletedEvent("2", 20L, 101L, LocalDateTime.now()));
        assertFalse(enrollments.findById(id).isAccessRevoked());
        assertEquals(50, enrollments.findById(id).getProgressPercent());
    }

    @Test
    void completionPublishesAnEventAndBuildsTheReport() {
        course(30L, "0", 1);
        Long id = access.enroll(3L, "Aziz", 30L).getId();
        enrollments.completeLesson(id, 1L);
        verify(rabbitTemplate).convertAndSend(eq("learnhub.journey.exchange"), eq("enrollment.completed"),
                any(EnrollmentCompletedEvent.class));

        listeners.onEnrollmentCompleted(new EnrollmentCompletedEvent(id, 3L, 30L, "Cours 30", LocalDateTime.now()));
        assertEquals(10, enrollments.completionReport(id).getTotalStudyMinutes());
    }

    @Test
    void syncReopensACompletedCourseWhenLessonsAreAdded() {
        course(40L, "0", 1);
        Long id = access.enroll(4L, "Aziz", 40L).getId();
        enrollments.completeLesson(id, 1L);
        course(40L, "0", 4);
        var result = planning.syncCurriculum(id);
        assertTrue(result.reopened());
        assertEquals(25, result.progressAfter());
    }

    @Test
    void insightsStillAnswerWhenOtherServicesAreDown() {
        course(50L, "0", 1);
        access.enroll(5L, "Aziz", 50L);
        when(courses.getCurriculum(50L)).thenThrow(new ServiceUnavailableException("panne"));
        when(marketplace.checkPurchase("5", 50L)).thenThrow(new ServiceUnavailableException("panne"));
        var insight = planning.insights(5L).get(0);
        assertNull(insight.remainingMinutes());
        assertEquals(2, insight.warnings().size());
    }

    private void course(Long id, String price, int lessonCount) {
        when(courses.getPricing(id)).thenReturn(new CoursePricing(id, "Cours " + id, new BigDecimal(price), "PUBLISHED"));
        List<CourseCurriculum.Lesson> lessons = IntStream.rangeClosed(1, lessonCount)
                .mapToObj(i -> new CourseCurriculum.Lesson((long) i, "Leçon " + i, 10, i)).toList();
        when(courses.getCurriculum(id)).thenReturn(new CourseCurriculum(id, "Cours " + id,
                List.of(new CourseCurriculum.Chapter(1L, "Chapitre 1", 1, lessons)), lessonCount, lessonCount * 10));
    }
}
