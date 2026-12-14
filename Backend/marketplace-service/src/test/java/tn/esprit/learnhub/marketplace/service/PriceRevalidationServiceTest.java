package tn.esprit.learnhub.marketplace.service;

import org.junit.jupiter.api.Test;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.PriceRevalidationResponse;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.repository.OrderRepository;
import tn.esprit.learnhub.marketplace.service.impl.PriceRevalidationService;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Garde-prix : le snapshot de la commande suit le catalogue réel de course-service. */
class PriceRevalidationServiceTest {

    private final CourseClient courses = mock(CourseClient.class);
    private final PriceRevalidationService service = new PriceRevalidationService(mock(OrderRepository.class), courses);

    @Test
    void priceIncreaseUpdatesTheSnapshotAndTheTotal() {
        Order order = order(item(1, "50.00"), item(2, "30.00"));
        when(courses.getCoursePricing(1L)).thenReturn(new CoursePricingResponse(1L, "Cours 1", new BigDecimal("65.00"), "PUBLISHED"));
        when(courses.getCoursePricing(2L)).thenReturn(new CoursePricingResponse(2L, "Cours 2", new BigDecimal("30.00"), "PUBLISHED"));

        PriceRevalidationResponse result = service.revalidate(order);

        assertThat(result.priceChanged()).isTrue();
        assertThat(result.payable()).isTrue();
        assertThat(result.previousTotal()).isEqualByComparingTo("80.00");
        assertThat(result.newTotal()).isEqualByComparingTo("95.00");
        assertThat(result.difference()).isEqualByComparingTo("15.00");
        assertThat(order.getTotalAmount()).isEqualByComparingTo("95.00");
    }

    @Test
    void unpublishedCourseMakesTheOrderUnpayable() {
        Order order = order(item(1, "50.00"));
        when(courses.getCoursePricing(1L)).thenReturn(new CoursePricingResponse(1L, "Cours 1", new BigDecimal("50.00"), "ARCHIVED"));

        PriceRevalidationResponse result = service.revalidate(order);

        assertThat(result.priceChanged()).isFalse();
        assertThat(result.payable()).isFalse();
        assertThat(result.lines().get(0).purchasable()).isFalse();
    }

    private static Order order(OrderItem... items) {
        Order order = Order.builder().id(9L).studentId("s").status(OrderStatus.PENDING).currency("TND").build();
        for (OrderItem item : items) {
            order.addItem(item);
        }
        order.recalculateTotal();
        return order;
    }

    private static OrderItem item(long courseId, String price) {
        return OrderItem.builder().courseId(courseId).courseTitle("Cours " + courseId).unitPrice(new BigDecimal(price)).build();
    }
}
