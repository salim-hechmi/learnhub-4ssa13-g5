package com.learnhub.course.controller;

import com.learnhub.course.dto.business.BusinessDtos.*;
import com.learnhub.course.service.business.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Fonctionnalités métier inter-services de course-service.
 * <ul>
 *   <li>SYNCHRONE (1 service)  : /access (marketplace), /instructor/{id}/revenue-report (marketplace)</li>
 *   <li>SYNCHRONE (2 services) : /health-report (marketplace + community), /recommendations/{studentId} (marketplace + learning-journey)</li>
 *   <li>ASYNCHRONE (RabbitMQ)  : résultats consultables via /stats, /quality-report, /analytics/flagged, /analytics/bestsellers</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
@Tag(name = "Cours - Logique métier inter-services",
        description = "Fonctionnalités synchrones (OpenFeign) et résultats des traitements asynchrones (RabbitMQ)")
public class CourseInsightController {

    private final CourseAccessService accessService;
    private final InstructorRevenueService revenueService;
    private final CourseHealthService healthService;
    private final StudentRecommendationService recommendationService;
    private final CourseStatsService statsService;
    private final CourseQualityService qualityService;

    // ============================ SYNCHRONE - 1 microservice ============================

    @GetMapping("/{id}/access")
    @Operation(summary = "[SYNC -> marketplace] Accès d'un étudiant au contenu du cours",
            description = "Instructeur propriétaire / cours gratuit : accès total. Cours payant : appelle le marketplace "
                    + "(OpenFeign) pour vérifier l'achat ; sans achat seules les leçons en aperçu gratuit sont renvoyées.")
    @ApiResponse(responseCode = "200", description = "Décision d'accès + curriculum filtré")
    @ApiResponse(responseCode = "404", description = "Cours introuvable")
    public ResponseEntity<CourseAccessDTO> checkAccess(
            @PathVariable Integer id,
            @Parameter(description = "Identifiant de l'étudiant (UUID Keycloak)", example = "a1b2c3d4-0000-4000-8000-000000000001")
            @RequestParam String studentId) {
        return ResponseEntity.ok(accessService.checkAccess(id, studentId));
    }

    @GetMapping("/instructor/{instructorId}/revenue-report")
    @Operation(summary = "[SYNC -> marketplace] Rapport de revenus d'un instructeur",
            description = "Agrège pour chaque cours de l'instructeur les commandes payées/remboursées du marketplace : "
                    + "CA net, commission de la plateforme, gains de l'instructeur, cours le plus rentable.")
    @ApiResponse(responseCode = "200", description = "Rapport (éventuellement partiel : champ complete=false)")
    @ApiResponse(responseCode = "404", description = "Aucun cours pour cet instructeur")
    public ResponseEntity<InstructorRevenueReportDTO> revenueReport(@PathVariable String instructorId) {
        return ResponseEntity.ok(revenueService.report(instructorId));
    }

    // ============================ SYNCHRONE - 2 microservices ============================

    @GetMapping("/{id}/health-report")
    @Operation(summary = "[SYNC -> marketplace + community] Santé globale d'un cours",
            description = "Croise ventes/remboursements (marketplace), notes des avis (community) et qualité du contenu "
                    + "pour produire un score /100, un verdict et des recommandations. Dégradation gracieuse si un service est absent.")
    @ApiResponse(responseCode = "200", description = "Rapport de santé")
    @ApiResponse(responseCode = "404", description = "Cours introuvable")
    public ResponseEntity<CourseHealthReportDTO> healthReport(@PathVariable Integer id) {
        return ResponseEntity.ok(healthService.healthReport(id));
    }

    @GetMapping("/recommendations/{studentId}")
    @Operation(summary = "[SYNC -> marketplace + learning-journey] Cours recommandés à un étudiant",
            description = "Exclut les cours déjà achetés (marketplace) ou suivis (learning-journey), déduit catégories "
                    + "et niveau de l'étudiant, puis classe les cours publiés par pertinence.")
    @ApiResponse(responseCode = "200", description = "Recommandations classées")
    public ResponseEntity<StudentRecommendationsDTO> recommendations(
            @PathVariable String studentId,
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(recommendationService.recommend(studentId, limit));
    }

    // ============================ ASYNCHRONE - consultation des résultats ============================

    @GetMapping("/{id}/stats")
    @Operation(summary = "[ASYNC <- RabbitMQ] Statistiques de vente d'un cours",
            description = "Alimentées par les événements payment.completed et order.refunded du marketplace "
                    + "(ventes, CA, badge BESTSELLER, signalement pour taux de remboursement élevé).")
    public ResponseEntity<CourseStatsDTO> stats(@PathVariable Integer id) {
        return ResponseEntity.ok(statsService.getStats(id));
    }

    @GetMapping("/{id}/quality-report")
    @Operation(summary = "[ASYNC <- RabbitMQ] Rapport d'audit qualité du contenu",
            description = "Généré automatiquement à la publication du cours (événement course.published).")
    @ApiResponse(responseCode = "404", description = "Pas encore d'audit (cours jamais publié)")
    public ResponseEntity<QualityReportDTO> qualityReport(@PathVariable Integer id) {
        return ResponseEntity.ok(qualityService.getReport(id));
    }

    @GetMapping("/analytics/flagged")
    @Operation(summary = "[ASYNC <- RabbitMQ] Cours signalés pour révision (remboursements élevés)")
    public ResponseEntity<List<CourseStatsDTO>> flagged() {
        return ResponseEntity.ok(statsService.getFlagged());
    }

    @GetMapping("/analytics/bestsellers")
    @Operation(summary = "[ASYNC <- RabbitMQ] Cours ayant le badge BESTSELLER")
    public ResponseEntity<List<CourseStatsDTO>> bestsellers() {
        return ResponseEntity.ok(statsService.getBestsellers());
    }
}
