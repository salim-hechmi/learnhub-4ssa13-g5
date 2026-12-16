package com.learnhub.course.service.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.learnhub.course.client.CommunityClient;
import com.learnhub.course.client.ExternalCall;
import com.learnhub.course.client.MarketplaceClient;
import com.learnhub.course.client.ServiceTokenProvider;
import com.learnhub.course.client.dto.ExternalDtos;
import com.learnhub.course.dto.business.BusinessDtos.CourseHealthReportDTO;
import com.learnhub.course.exception.ResourceNotFoundException;
import com.learnhub.course.model.Course;
import com.learnhub.course.repository.CourseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SYNCHRONE #3 (course-service -> marketplace-service + community-service) : tableau de bord "santé" d'un cours.
 * <p>
 * Croise trois sources : ventes/remboursements (marketplace), notes des avis (community) et qualité du contenu
 * (calculée localement). Score sur 100 :
 * ventes (35) + satisfaction (30) + contenu (25) + faible taux de remboursement (10).
 * Si une source est absente le score utilise une valeur neutre et la source est marquée indisponible.
 */
@Service
@RequiredArgsConstructor
public class CourseHealthService {

    private final CourseRepository courseRepository;
    private final CourseQualityService qualityService;
    private final MarketplaceClient marketplaceClient;
    private final ServiceTokenProvider serviceTokenProvider;
    private final CommunityClient communityClient;

    @Transactional(readOnly = true)
    public CourseHealthReportDTO healthReport(Integer courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'id: " + courseId));
        int content = qualityService.evaluate(course).score();

        // --- Marketplace : commandes payées + remboursées contenant ce cours
        Optional<Integer> paid = countOrders(courseId, "PAID");
        Optional<Integer> refunded = countOrders(courseId, "REFUNDED");
        boolean marketOk = paid.isPresent() && refunded.isPresent();
        int refunds = refunded.orElse(0);
        int sales = paid.orElse(0) + refunds;                 // achats bruts
        double refundRate = sales == 0 ? 0.0 : (double) refunds / sales;
        BigDecimal net = course.getPrice() == null ? BigDecimal.ZERO
                : course.getPrice().multiply(BigDecimal.valueOf(paid.orElse(0)));

        // --- Community : avis
        Optional<JsonNode> reviews = ExternalCall.tryCall("community-service", () -> communityClient.getReviews(courseId));
        List<Double> ratings = new ArrayList<>();
        int reviewsCount = 0;
        if (reviews.isPresent() && reviews.get().isArray()) {
            reviewsCount = reviews.get().size();
            for (JsonNode r : reviews.get()) {
                if (r.hasNonNull("rating") && r.get("rating").isNumber()) {
                    ratings.add(r.get("rating").asDouble());
                }
            }
        }
        boolean communityOk = reviews.isPresent();
        Double avg = ratings.isEmpty() ? null
                : Math.round(ratings.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 10) / 10.0;

        // --- Score
        double salesPts = Math.max(0, Math.min(35, (sales - refunds) * 3.5));
        double satisfactionPts = avg == null ? 15 : (avg / 5.0) * 30;     // neutre (15) sans avis
        double contentPts = content / 100.0 * 25;
        double refundPts = 10 - Math.min(10, refundRate * 40);
        int score = (int) Math.round(salesPts + satisfactionPts + contentPts + refundPts);
        score = Math.max(0, Math.min(100, score));
        String verdict = score >= 75 ? "THRIVING" : score >= 50 ? "STABLE" : score >= 30 ? "NEEDS_ATTENTION" : "AT_RISK";

        // --- Recommandations actionnables
        List<String> reco = new ArrayList<>();
        if (!marketOk) {
            reco.add("Données de vente indisponibles (marketplace-service injoignable) : score partiel.");
        } else if (sales == 0) {
            reco.add("Aucune vente : revoyez le prix, la description et ajoutez des leçons en aperçu gratuit.");
        }
        if (refundRate >= 0.3 && sales >= 3) {
            reco.add("Taux de remboursement élevé (" + Math.round(refundRate * 100)
                    + "%) : vérifiez la cohérence entre la promesse et le contenu.");
        }
        if (avg != null && avg < 3.5) {
            reco.add("Note moyenne faible (" + avg + "/5) : lisez les avis et corrigez les points de friction.");
        }
        if (!communityOk) {
            reco.add("Avis indisponibles (community-service injoignable) : satisfaction estimée de façon neutre.");
        } else if (reviewsCount == 0) {
            reco.add("Aucun avis : encouragez vos étudiants à noter le cours.");
        }
        if (content < 70) {
            reco.add("Qualité du contenu à améliorer (score " + content + "/100) : voir GET /api/courses/"
                    + courseId + "/quality-report.");
        }
        if (reco.isEmpty()) {
            reco.add("Aucune action nécessaire : le cours se porte bien.");
        }
        return new CourseHealthReportDTO(courseId, course.getTitle(), score, verdict, sales - refunds, refunds,
                Math.round(refundRate * 1000) / 1000.0, net, avg, reviewsCount, content, marketOk, communityOk, reco);
    }

    /** Nombre de commandes d'un statut donné qui contiennent ce cours. */
    private Optional<Integer> countOrders(Integer courseId, String status) {
        int count = 0;
        for (int page = 0; page < 10; page++) {
            final int p = page;
            Optional<ExternalDtos.Page<ExternalDtos.Order>> res = ExternalCall.tryCall("marketplace-service",
                    () -> marketplaceClient.searchOrders(courseId.longValue(), status, p, 100, serviceTokenProvider.authorizationHeader(),
                            MarketplaceClient.INTERNAL_ID, MarketplaceClient.INTERNAL_ROLES));
            if (res.isEmpty()) {
                return Optional.empty();
            }
            for (ExternalDtos.Order o : res.get().content()) {
                if (o.items() != null && o.items().stream()
                        .anyMatch(i -> i.courseId() != null && i.courseId().longValue() == courseId.longValue())) {
                    count++;
                }
            }
            if (res.get().last() || res.get().content().isEmpty()) {
                break;
            }
        }
        return Optional.of(count);
    }
}
