package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;
import tn.esprit.learnhub.marketplace.repository.OrderRepository;
import tn.esprit.learnhub.marketplace.util.CurrentUser;
import tn.esprit.learnhub.marketplace.util.JourneyStudentId;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * FONCTION SYNCHRONE n°4 (2 microservices : course-service + learning-journey-service) —
 * demande de remboursement soumise à la politique commerciale de LearnHub.
 * <p>
 * Pour chaque cours de la commande :
 * <ul>
 *   <li>cours ARCHIVÉ ou supprimé par le formateur (course-service) -> remboursement intégral, sans délai ;</li>
 *   <li>délai de {@code refund-window-days} jours dépassé -> aucun remboursement ;</li>
 *   <li>progression (learning-journey) &le; 20 % -> 100 %, &le; 50 % -> 50 %, au-delà -> 0 %.</li>
 * </ul>
 * Sans réponse de learning-journey, la progression est inconnue : on refuse de décider (503)
 * plutôt que de rembourser un cours peut-être déjà suivi.
 * <p>
 * Les seuils viennent du Config Server (config-repo/marketplace-service.yml). Avec {@code @RefreshScope},
 * un {@code POST /actuator/refresh} recrée ce service avec les nouvelles valeurs, sans redémarrage.
 */
@Slf4j
@Service
@RefreshScope
@RequiredArgsConstructor
@Transactional
public class RefundPolicyService {

    private final OrderRepository orderRepository;
    private final CourseClient courseClient;
    private final LearningJourneyClient learningJourneyClient;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${marketplace.refund.window-days:14}")
    private int windowDays;

    @Value("${marketplace.refund.full-refund-max-progress:20}")
    private int fullRefundMaxProgress;

    @Value("${marketplace.refund.partial-refund-max-progress:50}")
    private int partialRefundMaxProgress;

    @Value("${marketplace.refund.partial-refund-percent:50}")
    private int partialRefundPercent;

    /** Simulation : calcule la décision sans rien modifier. */
    @Transactional(readOnly = true)
    public RefundQuoteResponse quote(Long orderId, CurrentUser user) {
        Order order = loadPaidOrder(orderId, user, false);
        return evaluate(order, false);
    }

    /** Applique la décision : commande REFUNDED + montant rendu + événement order.refunded (après commit). */
    public RefundQuoteResponse request(Long orderId, String reason, CurrentUser user) {
        Order order = loadPaidOrder(orderId, user, true);
        RefundQuoteResponse quote = evaluate(order, false);
        if (!quote.refundable()) {
            throw new ConflictException("Remboursement refusé : " + quote.decision());
        }
        LocalDateTime now = LocalDateTime.now();
        order.setStatus(OrderStatus.REFUNDED);
        order.setRefundedAmount(quote.refundableAmount());
        order.setRefundedAt(now);
        String motive = reason == null || reason.isBlank() ? "Demande de l'étudiant" : reason.trim();
        eventPublisher.publishEvent(new OrderRefundedEvent(order.getStudentId(), order.getId(),
                order.getItems().stream().map(OrderItem::getCourseId).toList(),
                quote.refundableAmount(), motive, now));
        log.info("Commande #{} remboursée selon la politique : {} {} ({})", order.getId(),
                quote.refundableAmount(), order.getCurrency(), motive);
        return evaluate(order, true);
    }

    private Order loadPaidOrder(Long orderId, CurrentUser user, boolean lock) {
        Order order = (lock ? orderRepository.findByIdForUpdate(orderId) : orderRepository.findById(orderId))
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable : id=" + orderId));
        AccessGuard.checkOwnerOrAdmin(order, user);
        if (order.getStatus() != OrderStatus.PAID && !(order.getStatus() == OrderStatus.REFUNDED && !lock)) {
            throw new ConflictException("Seule une commande payée peut être remboursée (commande #" + orderId
                    + " " + order.getStatus().label() + ")");
        }
        if (lock && order.getStatus() == OrderStatus.REFUNDED) {
            throw new ConflictException("La commande #" + orderId + " a déjà été remboursée");
        }
        return order;
    }

    private RefundQuoteResponse evaluate(Order order, boolean executed) {
        List<String> warnings = new ArrayList<>();
        LocalDateTime paidAt = order.getPaidAt() != null ? order.getPaidAt() : order.getCreatedAt();
        long days = Math.max(0, Duration.between(paidAt, LocalDateTime.now()).toDays());
        boolean withinWindow = days <= windowDays;

        // learning-journey-service : progression réelle (une panne remonte en 503 : pas de décision à l'aveugle)
        Map<Long, EnrollmentSnapshot> enrollments = Map.of();
        Optional<Long> journeyId = JourneyStudentId.parse(order.getStudentId());
        if (journeyId.isPresent()) {
            enrollments = learningJourneyClient.getEnrollmentsOfStudent(journeyId.get()).stream()
                    .collect(Collectors.toMap(EnrollmentSnapshot::courseId, Function.identity(), (a, b) -> a));
        } else {
            warnings.add(JourneyStudentId.NOT_NUMERIC_WARNING);
        }

        List<RefundQuoteResponse.Line> lines = new ArrayList<>();
        for (OrderItem item : order.getItems().stream().sorted(Comparator.comparing(OrderItem::getCourseId)).toList()) {
            // course-service : le cours est-il toujours proposé par le formateur ?
            String catalogStatus;
            try {
                CoursePricingResponse pricing = courseClient.getCoursePricing(item.getCourseId());
                catalogStatus = pricing.status();
            } catch (ResourceNotFoundException removed) {
                catalogStatus = "SUPPRIME";
            }
            boolean withdrawn = "ARCHIVED".equalsIgnoreCase(catalogStatus) || "SUPPRIME".equals(catalogStatus);
            EnrollmentSnapshot enrollment = enrollments.get(item.getCourseId());
            int progress = enrollment != null ? enrollment.progressPercent() : 0;

            int rate;
            String reason;
            if (withdrawn) {
                rate = 100;
                reason = "Cours retiré du catalogue par le formateur : remboursement intégral";
            } else if (!withinWindow) {
                rate = 0;
                reason = "Délai de " + windowDays + " jours dépassé (" + days + " jours depuis le paiement)";
            } else if (progress <= fullRefundMaxProgress) {
                rate = 100;
                reason = "Progression " + progress + " % ≤ " + fullRefundMaxProgress + " % : remboursement intégral";
            } else if (progress <= partialRefundMaxProgress) {
                rate = partialRefundPercent;
                reason = "Progression " + progress + " % ≤ " + partialRefundMaxProgress + " % : remboursement de "
                        + partialRefundPercent + " %";
            } else {
                rate = 0;
                reason = "Progression " + progress + " % > " + partialRefundMaxProgress + " % : cours largement suivi, non remboursable";
            }
            BigDecimal amount = item.getUnitPrice().multiply(BigDecimal.valueOf(rate))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            lines.add(new RefundQuoteResponse.Line(item.getCourseId(), item.getCourseTitle(), item.getUnitPrice(),
                    catalogStatus, enrollment != null ? progress : null, rate, amount, reason));
        }

        BigDecimal refundable = lines.stream().map(RefundQuoteResponse.Line::refundAmount)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        boolean isRefundable = refundable.signum() > 0;
        String decision = executed
                ? "Remboursement effectué : " + order.getRefundedAmount() + " " + order.getCurrency() + " rendus à l'étudiant"
                : !isRefundable ? "aucun cours de la commande n'est remboursable selon la politique"
                : refundable.compareTo(order.getTotalAmount()) == 0
                ? "remboursement intégral possible (" + refundable + " " + order.getCurrency() + ")"
                : "remboursement partiel possible (" + refundable + " " + order.getCurrency() + " sur "
                + order.getTotalAmount() + ")";

        return new RefundQuoteResponse(order.getId(), order.getStudentId(), order.getStatus(), paidAt, days,
                windowDays, order.getTotalAmount(), executed ? order.getRefundedAmount() : refundable,
                order.getCurrency(), isRefundable, executed, decision, lines, warnings);
    }
}
