package com.learnhub.course.service.business;

import com.learnhub.course.dto.business.BusinessDtos.CourseStatsDTO;
import com.learnhub.course.exception.ResourceNotFoundException;
import com.learnhub.course.messaging.CourseEventPublisher;
import com.learnhub.course.messaging.event.OrderRefundedEvent;
import com.learnhub.course.messaging.event.PaymentCompletedEvent;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.CourseSalesStats;
import com.learnhub.course.model.ProcessedEvent;
import com.learnhub.course.repository.CourseRepository;
import com.learnhub.course.repository.CourseSalesStatsRepository;
import com.learnhub.course.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Logique métier des statistiques de vente, alimentée par les événements RabbitMQ du marketplace.
 * <ul>
 *   <li>payment.completed : +1 vente, +CA, attribution du badge BESTSELLER au seuil</li>
 *   <li>order.refunded    : +1 remboursement, -CA, retrait du badge, signalement du cours si le taux de
 *       remboursement dépasse le seuil (qualité douteuse)</li>
 * </ul>
 * Idempotent : un même événement redélivré n'est jamais compté deux fois.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CourseStatsService {

    private final CourseSalesStatsRepository statsRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final CourseRepository courseRepository;
    private final CourseEventPublisher eventPublisher;

    @Value("${course.business.bestseller-threshold:10}")
    private int bestsellerThreshold;
    @Value("${course.business.refund-flag-min-sales:3}")
    private int refundFlagMinSales;
    @Value("${course.business.refund-flag-rate:0.30}")
    private double refundFlagRate;

    // ------------------------------------------------------------------ ASYNC #1 : vente
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        if (event.courseId() == null || event.orderId() == null) {
            log.warn("payment.completed ignoré (courseId/orderId manquant) : {}", event);
            return;
        }
        String key = "PAYMENT:" + event.orderId() + ":" + event.courseId();
        if (processedEventRepository.existsByEventKey(key)) {
            log.info("payment.completed déjà traité ({}), ignoré", key);
            return;
        }
        Integer courseId = event.courseId().intValue();
        Optional<Course> course = courseRepository.findById(courseId);
        if (course.isEmpty()) {
            // Cours inconnu de ce service : pas de statistiques possibles, on ne bloque pas la file.
            log.warn("payment.completed pour un cours inexistant (id={}), ignoré", courseId);
            return;
        }

        CourseSalesStats stats = statsRepository.findByCourseId(courseId)
                .orElseGet(() -> CourseSalesStats.builder().courseId(courseId).build());
        BigDecimal price = course.get().getPrice() == null ? BigDecimal.ZERO : course.get().getPrice();
        stats.setSalesCount(stats.getSalesCount() + 1);
        stats.setRevenue(stats.getRevenue().add(price));
        stats.setLastSaleAt(event.paidAt() != null ? event.paidAt() : LocalDateTime.now());

        if (!stats.isBestseller() && stats.getNetSales() >= bestsellerThreshold) {
            stats.setBestseller(true);
            log.info("Cours {} : badge BESTSELLER attribué ({} ventes nettes)", courseId, stats.getNetSales());
            eventPublisher.publishEvent("course.bestseller", "CourseBecameBestseller", Map.of(
                    "courseId", courseId,
                    "courseTitle", course.get().getTitle(),
                    "instructorId", course.get().getInstructorId() == null ? "" : course.get().getInstructorId(),
                    "netSales", stats.getNetSales()));
        }
        statsRepository.save(stats);
        processedEventRepository.save(ProcessedEvent.builder().eventKey(key).build());
        log.info("Vente enregistrée : cours={} commande={} total ventes={}", courseId, event.orderId(), stats.getSalesCount());
    }

    // ------------------------------------------------------------------ ASYNC #2 : remboursement
    @Transactional
    public void onOrderRefunded(OrderRefundedEvent event) {
        if (event.orderId() == null || event.courseIds() == null) {
            log.warn("order.refunded ignoré (orderId/courseIds manquant) : {}", event);
            return;
        }
        for (Long cid : event.courseIds()) {
            String key = "REFUND:" + event.orderId() + ":" + cid;
            if (processedEventRepository.existsByEventKey(key)) {
                continue;
            }
            Integer courseId = cid.intValue();
            Optional<CourseSalesStats> found = statsRepository.findByCourseId(courseId);
            Optional<Course> course = courseRepository.findById(courseId);
            if (found.isEmpty() || course.isEmpty()) {
                log.warn("order.refunded pour le cours {} sans vente connue, ignoré", courseId);
                continue;
            }
            CourseSalesStats stats = found.get();
            BigDecimal price = course.get().getPrice() == null ? BigDecimal.ZERO : course.get().getPrice();
            stats.setRefundCount(stats.getRefundCount() + 1);
            stats.setRevenue(stats.getRevenue().subtract(price).max(BigDecimal.ZERO));

            // Le badge BESTSELLER se perd si les ventes nettes repassent sous le seuil
            if (stats.isBestseller() && stats.getNetSales() < bestsellerThreshold) {
                stats.setBestseller(false);
                log.info("Cours {} : badge BESTSELLER retiré après remboursement", courseId);
            }
            // Signalement qualité : trop de remboursements
            if (!stats.isFlaggedForReview()
                    && stats.getSalesCount() >= refundFlagMinSales
                    && stats.getRefundRate() >= refundFlagRate) {
                String reason = String.format("Taux de remboursement de %.0f%% (%d remboursement(s) pour %d vente(s))",
                        stats.getRefundRate() * 100, stats.getRefundCount(), stats.getSalesCount());
                stats.setFlaggedForReview(true);
                stats.setFlagReason(reason);
                log.warn("Cours {} signalé pour révision : {}", courseId, reason);
                eventPublisher.publishEvent("course.flagged", "CourseFlaggedForReview", Map.of(
                        "courseId", courseId,
                        "courseTitle", course.get().getTitle(),
                        "instructorId", course.get().getInstructorId() == null ? "" : course.get().getInstructorId(),
                        "reason", reason));
            }
            statsRepository.save(stats);
            processedEventRepository.save(ProcessedEvent.builder().eventKey(key).build());
        }
    }

    // ------------------------------------------------------------------ lecture
    @Transactional(readOnly = true)
    public CourseStatsDTO getStats(Integer courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'id: " + courseId));
        return statsRepository.findByCourseId(courseId)
                .map(s -> toDto(s, course.getTitle()))
                .orElseGet(() -> new CourseStatsDTO(courseId, course.getTitle(), 0, 0, 0, 0.0,
                        BigDecimal.ZERO, false, false, null, null, null));
    }

    @Transactional(readOnly = true)
    public List<CourseStatsDTO> getFlagged() {
        return statsRepository.findByFlaggedForReviewTrue().stream().map(s -> toDto(s, titleOf(s))).toList();
    }

    @Transactional(readOnly = true)
    public List<CourseStatsDTO> getBestsellers() {
        return statsRepository.findByBestsellerTrueOrderBySalesCountDesc().stream()
                .map(s -> toDto(s, titleOf(s))).toList();
    }

    private String titleOf(CourseSalesStats s) {
        return courseRepository.findById(s.getCourseId()).map(Course::getTitle).orElse("(cours supprimé)");
    }

    private CourseStatsDTO toDto(CourseSalesStats s, String title) {
        return new CourseStatsDTO(s.getCourseId(), title, s.getSalesCount(), s.getRefundCount(), s.getNetSales(),
                s.getRefundRate(), s.getRevenue(), s.isBestseller(), s.isFlaggedForReview(), s.getFlagReason(),
                s.getLastSaleAt(), s.getUpdatedAt());
    }
}
