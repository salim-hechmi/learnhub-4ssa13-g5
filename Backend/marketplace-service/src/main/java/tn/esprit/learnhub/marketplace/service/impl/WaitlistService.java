package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.dto.event.CoursePublishedEvent;
import tn.esprit.learnhub.marketplace.dto.request.CreateOrderRequest;
import tn.esprit.learnhub.marketplace.dto.request.JoinWaitlistRequest;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.OrderResponse;
import tn.esprit.learnhub.marketplace.dto.response.WaitlistEntryResponse;
import tn.esprit.learnhub.marketplace.entity.WaitlistEntry;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.enums.WaitlistStatus;
import tn.esprit.learnhub.marketplace.exception.BusinessException;
import tn.esprit.learnhub.marketplace.exception.ConflictException;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;
import tn.esprit.learnhub.marketplace.repository.OrderItemRepository;
import tn.esprit.learnhub.marketplace.repository.WaitlistEntryRepository;
import tn.esprit.learnhub.marketplace.service.OrderService;
import tn.esprit.learnhub.marketplace.util.CurrentUser;
import tn.esprit.learnhub.marketplace.exception.AccessDeniedBusinessException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * FONCTION ASYNCHRONE n°1 — liste d'attente convertie en commande à la publication du cours.
 * <p>
 * Un étudiant ne peut pas acheter un cours en DRAFT : il s'inscrit en liste d'attente.
 * Quand course-service publie le cours, il émet course.published sur RabbitMQ ; le Marketplace
 * le consomme et crée, pour chaque étudiant en attente, une commande PENDING au prix RÉEL
 * de publication (relu sur course-service), prête à être payée.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class WaitlistService {

    private static final CurrentUser SYSTEM = CurrentUser.of("system-waitlist", "ADMIN", null);

    private final WaitlistEntryRepository waitlistRepository;
    private final OrderItemRepository orderItemRepository;
    private final CourseClient courseClient;
    private final OrderService orderService;

    // ------------------------------------------------------------- API REST

    public WaitlistEntryResponse join(JoinWaitlistRequest request, CurrentUser user) {
        String studentId = user.isAdmin() && StringUtils.hasText(request.studentId()) ? request.studentId().trim() : user.id();
        Long courseId = request.courseId();

        CoursePricingResponse pricing = courseClient.getCoursePricing(courseId);
        if (pricing.isPurchasable()) {
            throw new ConflictException("Le cours « " + pricing.title()
                    + " » est déjà publié : achetez-le directement (POST /api/orders)");
        }
        if ("ARCHIVED".equalsIgnoreCase(pricing.status())) {
            throw new BusinessException("Le cours « " + pricing.title() + " » est archivé : il ne sera pas publié");
        }
        if (!orderItemRepository.findCourseIdsByStudentAndStatus(studentId, OrderStatus.PAID, Set.of(courseId)).isEmpty()) {
            throw new ConflictException("Cours déjà acheté par cet étudiant : " + courseId);
        }

        WaitlistEntry entry = waitlistRepository.findByStudentIdAndCourseId(studentId, courseId).orElse(null);
        if (entry != null && entry.getStatus() == WaitlistStatus.WAITING) {
            throw new ConflictException("Déjà en liste d'attente pour le cours « " + pricing.title() + " »");
        }
        if (entry == null) {
            entry = WaitlistEntry.builder().studentId(studentId).courseId(courseId).build();
        }
        entry.setCourseTitle(pricing.title());
        entry.setStatus(WaitlistStatus.WAITING);
        entry.setCreatedAt(LocalDateTime.now());
        entry.setProcessedAt(null);
        entry.setOrderId(null);
        entry.setNote("En attente de la publication du cours (statut actuel : " + pricing.status() + ")");
        WaitlistEntry saved = waitlistRepository.save(entry);
        log.info("Étudiant {} en liste d'attente sur le cours {}", studentId, courseId);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WaitlistEntryResponse> mine(CurrentUser user) {
        return waitlistRepository.findByStudentIdOrderByCreatedAtDesc(user.id()).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<WaitlistEntryResponse> byCourse(Long courseId) {
        return waitlistRepository.findByCourseIdAndStatusOrderByCreatedAtAsc(courseId, WaitlistStatus.WAITING).stream()
                .map(this::toResponse).toList();
    }

    public WaitlistEntryResponse cancel(Long id, CurrentUser user) {
        WaitlistEntry entry = waitlistRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inscription en liste d'attente introuvable : id=" + id));
        if (!user.isAdmin() && !entry.getStudentId().equals(user.id())) {
            throw new AccessDeniedBusinessException("Cette inscription appartient à un autre étudiant");
        }
        if (entry.getStatus() != WaitlistStatus.WAITING) {
            throw new ConflictException("Seule une inscription en attente peut être annulée (statut : " + entry.getStatus() + ")");
        }
        entry.setStatus(WaitlistStatus.CANCELLED);
        entry.setProcessedAt(LocalDateTime.now());
        entry.setNote("Annulée par l'étudiant");
        return toResponse(entry);
    }

    // ------------------------------------------------------------- Consommateur RabbitMQ

    /**
     * Appelé par {@code CoursePublishedListener}. Idempotent : seules les entrées encore WAITING sont traitées,
     * un message rejoué ne crée donc jamais deux commandes.
     */
    public int onCoursePublished(CoursePublishedEvent event) {
        List<WaitlistEntry> waiting = waitlistRepository.findByCourseIdAndStatusOrderByCreatedAtAsc(
                event.courseId(), WaitlistStatus.WAITING);
        if (waiting.isEmpty()) {
            log.info("[course.published] cours {} « {} » : aucune liste d'attente", event.courseId(), event.courseTitle());
            return 0;
        }

        // Prix réel au moment de la publication (l'événement ne transporte pas le prix)
        CoursePricingResponse pricing = courseClient.getCoursePricing(event.courseId());
        if (!pricing.isPurchasable()) {
            log.warn("[course.published] cours {} reçu mais statut {} : liste d'attente conservée",
                    event.courseId(), pricing.status());
            return 0;
        }

        int converted = 0;
        for (WaitlistEntry entry : waiting) {
            entry.setProcessedAt(LocalDateTime.now());
            boolean owned = !orderItemRepository.findCourseIdsByStudentAndStatus(
                    entry.getStudentId(), OrderStatus.PAID, Set.of(event.courseId())).isEmpty();
            if (owned) {
                entry.setStatus(WaitlistStatus.CANCELLED);
                entry.setNote("Cours déjà acheté entre-temps : aucune commande créée");
                continue;
            }
            OrderResponse order = orderService.createOrder(
                    new CreateOrderRequest(List.of(event.courseId()), null, entry.getStudentId()), SYSTEM);
            entry.setStatus(WaitlistStatus.CONVERTED);
            entry.setOrderId(order.id());
            entry.setCourseTitle(pricing.title());
            entry.setNote("Cours publié : commande #" + order.id() + " créée au prix de " + order.totalAmount()
                    + " " + order.currency() + ", à payer avant son expiration");
            converted++;
        }
        log.info("[course.published] cours {} « {} » : {} commande(s) créée(s) depuis la liste d'attente",
                event.courseId(), pricing.title(), converted);
        return converted;
    }

    private WaitlistEntryResponse toResponse(WaitlistEntry e) {
        return new WaitlistEntryResponse(e.getId(), e.getStudentId(), e.getCourseId(), e.getCourseTitle(), e.getStatus(),
                e.getCreatedAt(), e.getProcessedAt(), e.getOrderId(), e.getNote());
    }
}
