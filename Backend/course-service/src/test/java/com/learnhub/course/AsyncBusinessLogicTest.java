package com.learnhub.course;

import com.learnhub.course.config.RabbitMQConfig;
import com.learnhub.course.messaging.CourseEventPublisher;
import com.learnhub.course.messaging.event.OrderRefundedEvent;
import com.learnhub.course.messaging.event.PaymentCompletedEvent;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.CourseSalesStats;
import com.learnhub.course.model.CourseStatus;
import com.learnhub.course.model.ProcessedEvent;
import com.learnhub.course.repository.CourseRepository;
import com.learnhub.course.repository.CourseSalesStatsRepository;
import com.learnhub.course.repository.ProcessedEventRepository;
import com.learnhub.course.service.business.CourseStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Teste sans broker RabbitMQ :
 *  1. la désérialisation des messages tels que le marketplace les publie (en-tête __TypeId__ étranger),
 *  2. la logique métier asynchrone (ventes, idempotence, BESTSELLER, remboursements, signalement).
 */
class AsyncBusinessLogicTest {

    private CourseSalesStatsRepository statsRepo;
    private ProcessedEventRepository processedRepo;
    private CourseRepository courseRepo;
    private CourseEventPublisher publisher;
    private CourseStatsService service;

    private final Set<String> processed = new HashSet<>();
    private CourseSalesStats stored;

    @BeforeEach
    void setUp() {
        statsRepo = mock(CourseSalesStatsRepository.class);
        processedRepo = mock(ProcessedEventRepository.class);
        courseRepo = mock(CourseRepository.class);
        publisher = mock(CourseEventPublisher.class);
        service = new CourseStatsService(statsRepo, processedRepo, courseRepo, publisher);
        ReflectionTestUtils.setField(service, "bestsellerThreshold", 3);
        ReflectionTestUtils.setField(service, "refundFlagMinSales", 3);
        ReflectionTestUtils.setField(service, "refundFlagRate", 0.30);

        Course course = Course.builder().id(7).title("Cours test").price(new BigDecimal("50.00"))
                .status(CourseStatus.PUBLISHED).instructorId("instr-1").build();
        when(courseRepo.findById(7)).thenReturn(Optional.of(course));

        stored = null;
        when(statsRepo.findByCourseId(7)).thenAnswer(i -> Optional.ofNullable(stored));
        when(statsRepo.save(any())).thenAnswer(i -> {
            stored = i.getArgument(0);
            return stored;
        });
        when(processedRepo.existsByEventKey(any())).thenAnswer(i -> processed.contains(i.<String>getArgument(0)));
        when(processedRepo.save(any())).thenAnswer(i -> {
            processed.add(i.<ProcessedEvent>getArgument(0).getEventKey());
            return i.getArgument(0);
        });
    }

    private PaymentCompletedEvent pay(long orderId) {
        return new PaymentCompletedEvent("stu-" + orderId, 7L, orderId, LocalDateTime.now());
    }

    @Test
    void messageFromMarketplaceIsDeserializedDespiteForeignTypeIdHeader() {
        MessageConverter converter = new RabbitMQConfig().jacksonMessageConverter();
        String json = "{\"studentId\":\"s1\",\"courseId\":7,\"orderId\":42,\"paidAt\":\"2026-12-09T10:15:30.123456\",\"extra\":1}";
        MessageProperties props = new MessageProperties();
        props.setContentType("application/json");
        props.setHeader("__TypeId__", "tn.esprit.learnhub.marketplace.dto.event.PaymentCompletedEvent");
        props.setInferredArgumentType(PaymentCompletedEvent.class);
        Object payload = converter.fromMessage(new Message(json.getBytes(StandardCharsets.UTF_8), props));

        assertInstanceOf(PaymentCompletedEvent.class, payload);
        PaymentCompletedEvent e = (PaymentCompletedEvent) payload;
        assertEquals(7L, e.courseId());
        assertEquals(42L, e.orderId());
        assertEquals("s1", e.studentId());
        assertNotNull(e.paidAt());
    }

    @Test
    void refundMessageIsDeserialized() {
        MessageConverter converter = new RabbitMQConfig().jacksonMessageConverter();
        String json = "{\"studentId\":\"s1\",\"orderId\":9,\"courseIds\":[7,8],\"refundedAt\":\"2026-12-09T10:15:30\"}";
        MessageProperties props = new MessageProperties();
        props.setContentType("application/json");
        props.setHeader("__TypeId__", "tn.esprit.learnhub.marketplace.dto.event.OrderRefundedEvent");
        props.setInferredArgumentType(OrderRefundedEvent.class);
        OrderRefundedEvent e = (OrderRefundedEvent) converter.fromMessage(new Message(json.getBytes(StandardCharsets.UTF_8), props));
        assertEquals(List.of(7L, 8L), e.courseIds());
    }

    @Test
    void saleIsCountedOnceEvenIfRedelivered() {
        service.onPaymentCompleted(pay(1));
        service.onPaymentCompleted(pay(1)); // redélivrance du même message
        assertEquals(1, stored.getSalesCount());
        assertEquals(0, new BigDecimal("50.00").compareTo(stored.getRevenue()));
    }

    @Test
    void bestsellerBadgeAwardedAtThresholdAndEventPublishedOnce() {
        for (long i = 1; i <= 4; i++) {
            service.onPaymentCompleted(pay(i));
        }
        assertTrue(stored.isBestseller());
        assertEquals(4, stored.getSalesCount());
        verify(publisher, times(1)).publishEvent(eq("course.bestseller"), eq("CourseBecameBestseller"), any(Map.class));
    }

    @Test
    void refundRemovesBestsellerBadge() {
        for (long i = 1; i <= 3; i++) {
            service.onPaymentCompleted(pay(i));
        }
        assertTrue(stored.isBestseller());

        service.onOrderRefunded(new OrderRefundedEvent("stu-1", 1L, List.of(7L), LocalDateTime.now()));
        assertFalse(stored.isBestseller(), "ventes nettes 2 < seuil 3");
    }

    @Test
    void refundBelowThresholdDoesNotFlag() {
        for (long i = 1; i <= 10; i++) {
            service.onPaymentCompleted(pay(i));
        }
        service.onOrderRefunded(new OrderRefundedEvent("stu-1", 1L, List.of(7L), LocalDateTime.now()));
        assertFalse(stored.isFlaggedForReview(), "1/10 = 10 % < 30 %");
        assertTrue(stored.isBestseller(), "9 ventes nettes >= seuil 3");
    }

    @Test
    void courseFlaggedWhenRefundRateTooHigh() {
        for (long i = 1; i <= 3; i++) {
            service.onPaymentCompleted(pay(i));
        }
        service.onOrderRefunded(new OrderRefundedEvent("stu-1", 1L, List.of(7L), LocalDateTime.now()));
        // 1 remboursement / 3 ventes = 33 % >= 30 % avec >= 3 ventes -> signalé
        assertTrue(stored.isFlaggedForReview());
        assertNotNull(stored.getFlagReason());
        assertEquals(0, new BigDecimal("100.00").compareTo(stored.getRevenue()));

        ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.forClass(Map.class);
        verify(publisher).publishEvent(eq("course.flagged"), eq("CourseFlaggedForReview"), data.capture());
        assertEquals(7, data.getValue().get("courseId"));

        // redélivrance du même remboursement : sans effet
        service.onOrderRefunded(new OrderRefundedEvent("stu-1", 1L, List.of(7L), LocalDateTime.now()));
        assertEquals(1, stored.getRefundCount());
    }

    @Test
    void unknownCourseIsIgnoredWithoutFailing() {
        service.onPaymentCompleted(new PaymentCompletedEvent("s", 999L, 5L, LocalDateTime.now()));
        verify(statsRepo, never()).save(any());
        assertTrue(processed.isEmpty());
    }
}
