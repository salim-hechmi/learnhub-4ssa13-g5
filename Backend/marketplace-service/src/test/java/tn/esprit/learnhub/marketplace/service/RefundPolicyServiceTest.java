package tn.esprit.learnhub.marketplace.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.client.LearningJourneyClient;
import tn.esprit.learnhub.marketplace.dto.event.OrderRefundedEvent;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.EnrollmentSnapshot;
import tn.esprit.learnhub.marketplace.dto.response.RefundQuoteResponse;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.exception.ConflictException;
import tn.esprit.learnhub.marketplace.exception.ExternalServiceUnavailableException;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;
import tn.esprit.learnhub.marketplace.repository.OrderRepository;
import tn.esprit.learnhub.marketplace.service.impl.RefundPolicyService;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Politique de remboursement : croisement course-service (statut) × learning-journey (progression) × délai. */
class RefundPolicyServiceTest {

    private static final CurrentUser STUDENT = CurrentUser.of("42", "STUDENT", null);

    private final OrderRepository orders = mock(OrderRepository.class);
    private final CourseClient courses = mock(CourseClient.class);
    private final LearningJourneyClient journey = mock(LearningJourneyClient.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private RefundPolicyService service;

    @BeforeEach
    void setUp() {
        service = new RefundPolicyService(orders, courses, journey, events);
        ReflectionTestUtils.setField(service, "windowDays", 14);
        ReflectionTestUtils.setField(service, "fullRefundMaxProgress", 20);
        ReflectionTestUtils.setField(service, "partialRefundMaxProgress", 50);
        ReflectionTestUtils.setField(service, "partialRefundPercent", 50);
    }

    @Test
    void refundRateDependsOnProgressAndCatalogStatus() {
        Order order = paidOrder(3, item(1, "100.00"), item(2, "60.00"), item(3, "40.00"), item(4, "20.00"));
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(courses.getCoursePricing(1L)).thenReturn(pricing(1, "PUBLISHED"));
        when(courses.getCoursePricing(2L)).thenReturn(pricing(2, "PUBLISHED"));
        when(courses.getCoursePricing(3L)).thenReturn(pricing(3, "PUBLISHED"));
        when(courses.getCoursePricing(4L)).thenReturn(pricing(4, "ARCHIVED"));
        when(journey.getEnrollmentsOfStudent(42L)).thenReturn(List.of(
                enrollment(1, 10), enrollment(2, 40), enrollment(3, 80), enrollment(4, 95)));

        RefundQuoteResponse quote = service.quote(1L, STUDENT);

        assertThat(quote.lines()).extracting(RefundQuoteResponse.Line::refundRatePercent).containsExactly(100, 50, 0, 100);
        // 100 + 30 + 0 + 20 (cours archivé : intégral malgré 95 %)
        assertThat(quote.refundableAmount()).isEqualByComparingTo("150.00");
        assertThat(quote.refundable()).isTrue();
        verifyNoInteractions(events);
    }

    @Test
    void nothingIsRefundableAfterTheWindowUnlessTheCourseWasWithdrawn() {
        Order order = paidOrder(20, item(1, "100.00"), item(2, "50.00"));
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(courses.getCoursePricing(1L)).thenReturn(pricing(1, "PUBLISHED"));
        when(courses.getCoursePricing(2L)).thenThrow(new ResourceNotFoundException("supprimé"));
        when(journey.getEnrollmentsOfStudent(42L)).thenReturn(List.of());

        RefundQuoteResponse quote = service.quote(1L, STUDENT);

        assertThat(quote.lines().get(0).refundAmount()).isEqualByComparingTo("0.00");
        assertThat(quote.lines().get(1).catalogStatus()).isEqualTo("SUPPRIME");
        assertThat(quote.refundableAmount()).isEqualByComparingTo("50.00");
    }

    @Test
    void requestAppliesThePartialRefundAndPublishesTheEvent() {
        Order order = paidOrder(1, item(1, "80.00"));
        when(orders.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(courses.getCoursePricing(1L)).thenReturn(pricing(1, "PUBLISHED"));
        when(journey.getEnrollmentsOfStudent(42L)).thenReturn(List.of(enrollment(1, 30)));

        RefundQuoteResponse result = service.request(1L, "trop difficile", STUDENT);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(order.getRefundedAmount()).isEqualByComparingTo("40.00");
        assertThat(result.executed()).isTrue();
        verify(events).publishEvent(any(OrderRefundedEvent.class));
    }

    @Test
    void requestIsRefusedWhenNothingIsRefundable() {
        Order order = paidOrder(1, item(1, "80.00"));
        when(orders.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(courses.getCoursePricing(1L)).thenReturn(pricing(1, "PUBLISHED"));
        when(journey.getEnrollmentsOfStudent(42L)).thenReturn(List.of(enrollment(1, 75)));

        assertThatThrownBy(() -> service.request(1L, null, STUDENT)).isInstanceOf(ConflictException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        verifyNoInteractions(events);
    }

    @Test
    void noDecisionWithoutLearningJourney() {
        Order order = paidOrder(1, item(1, "80.00"));
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(journey.getEnrollmentsOfStudent(42L)).thenThrow(new ExternalServiceUnavailableException("panne"));

        assertThatThrownBy(() -> service.quote(1L, STUDENT)).isInstanceOf(ExternalServiceUnavailableException.class);
    }

    // ------------------------------------------------------------------ helpers

    private static Order paidOrder(int daysAgo, OrderItem... items) {
        Order order = Order.builder().id(1L).studentId("42").status(OrderStatus.PAID).currency("TND")
                .createdAt(LocalDateTime.now().minusDays(daysAgo)).paidAt(LocalDateTime.now().minusDays(daysAgo)).build();
        for (OrderItem item : items) {
            order.addItem(item);
        }
        order.recalculateTotal();
        return order;
    }

    private static OrderItem item(long courseId, String price) {
        return OrderItem.builder().courseId(courseId).courseTitle("Cours " + courseId).unitPrice(new BigDecimal(price)).build();
    }

    private static CoursePricingResponse pricing(long id, String status) {
        return new CoursePricingResponse(id, "Cours " + id, new BigDecimal("10.00"), status);
    }

    private static EnrollmentSnapshot enrollment(long courseId, int progress) {
        return new EnrollmentSnapshot(courseId * 10, 42L, courseId, null, 10, progress, "ACTIVE", null, null);
    }
}
