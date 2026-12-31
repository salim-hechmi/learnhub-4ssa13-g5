package com.learnhub.community.controller;

import com.learnhub.community.client.dto.EnrollmentCheckDto;
import com.learnhub.community.exception.NotFoundException;
import com.learnhub.community.messaging.CommunityEventProducer;
import com.learnhub.community.model.CourseReview;
import com.learnhub.community.model.ModerationStatus;
import com.learnhub.community.repository.CourseReviewRepository;
import com.learnhub.community.service.EnrollmentVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;

/** Contrôleur principal : /api/reviews (entité principale CourseReview). */
@RestController
@RequestMapping("/api/reviews")
@Tag(name = "Avis (Reviews)", description = "Gestion des avis sur les cours (OpenFeign synchrone + RabbitMQ asynchrone)")
public class CommunityFeedbackController extends BaseCrudController<CourseReview> {

    private final CourseReviewRepository repository;
    private final EnrollmentVerificationService enrollmentVerificationService;
    private final CommunityEventProducer eventProducer;

    public CommunityFeedbackController(CourseReviewRepository repository,
                                       EnrollmentVerificationService enrollmentVerificationService,
                                       CommunityEventProducer eventProducer) {
        this.repository = repository;
        this.enrollmentVerificationService = enrollmentVerificationService;
        this.eventProducer = eventProducer;
    }

    @Override protected JpaRepository<CourseReview, String> repo() { return repository; }
    @Override protected void setId(CourseReview e, String id) { e.setId(id); }
    @Override protected String label() { return "Avis"; }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un avis",
            description = "Vérifie l'inscription en synchrone via OpenFeign (journey-service + CircuitBreaker), sauvegarde dans MySQL, puis publie un événement asynchrone dans RabbitMQ.")
    @ApiResponse(responseCode = "201", description = "Avis créé")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    public CourseReview create(@Valid @RequestBody CourseReview body) {
        setId(body, null);
        // 1. Appel synchrone OpenFeign vers journey-service (protégé par CircuitBreaker + fallback)
        EnrollmentCheckDto check = enrollmentVerificationService.verifyEnrollment(body.getUserId(), body.getCourseId());
        if (!check.degraded()) {
            body.setVerifiedEnrollment(check.enrolled());
        }
        // 2. Sauvegarde dans MySQL
        CourseReview saved = repository.save(body);
        // 3. Publication asynchrone dans RabbitMQ (non bloquante si le broker est arrêté)
        String enrollmentLabel = saved.isVerifiedEnrollment() ? "inscription vérifiée" : "non vérifiée";
        String message = "Nouvel avis créé par " + saved.getAuthorName()
                + " sur le cours : " + saved.getCourseTitle()
                + " (" + saved.getRating() + "/5, " + enrollmentLabel + ")";
        eventProducer.envoyerNotification(message);
        return saved;
    }

    /** GET /api/reviews/search?q=docker&status=PENDING */
    @GetMapping("/search")
    @Operation(summary = "Rechercher des avis par mot-clé et statut de modération")
    public List<CourseReview> search(@RequestParam(required = false) String q,
                                     @RequestParam(required = false) ModerationStatus status) {
        String needle = q == null ? "" : q.toLowerCase(Locale.ROOT);
        return repository.findAll().stream()
                .filter(r -> status == null || r.getModerationStatus() == status)
                .filter(r -> needle.isEmpty()
                        || r.getAuthorName().toLowerCase(Locale.ROOT).contains(needle)
                        || r.getCourseTitle().toLowerCase(Locale.ROOT).contains(needle)
                        || r.getComment().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    @GetMapping("/course/{courseId}")
    @Operation(summary = "Lister les avis d'un cours")
    public List<CourseReview> byCourse(@PathVariable("courseId") String courseId) {
        return repository.findByCourseId(courseId);
    }

    /** PATCH /api/reviews/{id}/moderate?status=APPROVED */
    @PatchMapping("/{id}/moderate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modérer un avis (rôle ADMIN requis, publie une notification RabbitMQ)")
    @ApiResponse(responseCode = "200", description = "Avis modéré")
    @ApiResponse(responseCode = "403", description = "Accès refusé (rôle ADMIN requis)")
    @ApiResponse(responseCode = "404", description = "Avis introuvable")
    public CourseReview moderate(@PathVariable("id") String id, @RequestParam("status") ModerationStatus status) {
        CourseReview r = repository.findById(id).orElseThrow(() -> new NotFoundException("Avis introuvable : " + id));
        r.setModerationStatus(status);
        CourseReview saved = repository.save(r);
        eventProducer.envoyerNotification("Avis modéré (" + status + ") pour le cours : " + saved.getCourseTitle());
        return saved;
    }
}
