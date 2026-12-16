package com.learnhub.course.service.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.learnhub.course.client.ExternalCall;
import com.learnhub.course.client.LearningJourneyClient;
import com.learnhub.course.client.MarketplaceClient;
import com.learnhub.course.client.dto.ExternalDtos;
import com.learnhub.course.dto.business.BusinessDtos.RecommendedCourseDTO;
import com.learnhub.course.dto.business.BusinessDtos.StudentRecommendationsDTO;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.CourseSalesStats;
import com.learnhub.course.model.CourseStatus;
import com.learnhub.course.repository.CourseRepository;
import com.learnhub.course.repository.CourseSalesStatsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * SYNCHRONE #4 (course-service -> marketplace-service + learning-journey-service) : recommandations personnalisées.
 * <p>
 * Cours déjà possédés = achats PAYÉS (marketplace) ∪ inscriptions (learning-journey). On en déduit les catégories
 * préférées et le niveau atteint, puis on classe les autres cours publiés :
 * catégorie préférée (+30) · niveau suivant (+20) / même niveau (+10) · gratuit (+5) · popularité (jusqu'à +15) · bestseller (+10).
 * Sans historique ("cold start") on obtient simplement les cours les plus populaires, gratuits en premier.
 */
@Service
@RequiredArgsConstructor
public class StudentRecommendationService {

    private final CourseRepository courseRepository;
    private final CourseSalesStatsRepository statsRepository;
    private final MarketplaceClient marketplaceClient;
    private final LearningJourneyClient learningJourneyClient;

    @Transactional(readOnly = true)
    public StudentRecommendationsDTO recommend(String studentId, int limit) {
        // ---- Source 1 : achats (marketplace)
        Optional<List<ExternalDtos.Order>> orders = ExternalCall.tryCall("marketplace-service",
                () -> marketplaceClient.myOrders(studentId, "STUDENT"));
        Set<Integer> owned = new HashSet<>();
        orders.ifPresent(list -> list.stream()
                .filter(o -> "PAID".equals(o.status()) && o.items() != null)
                .flatMap(o -> o.items().stream())
                .filter(i -> i.courseId() != null)
                .forEach(i -> owned.add(i.courseId().intValue())));

        // ---- Source 2 : inscriptions (learning-journey)
        Optional<JsonNode> enrollments = ExternalCall.tryCall("learning-journey-service",
                () -> learningJourneyClient.getEnrollments(studentId));
        enrollments.ifPresent(node -> collectCourseIds(node, owned));

        // ---- Profil d'apprentissage
        Map<String, Integer> categoryWeight = new HashMap<>();
        int maxLevel = -1;
        for (Course c : courseRepository.findAllById(owned)) {
            if (c.getCategory() != null) {
                categoryWeight.merge(c.getCategory().getName(), 1, Integer::sum);
            }
            if (c.getLevel() != null) {
                maxLevel = Math.max(maxLevel, c.getLevel().ordinal());
            }
        }
        List<String> preferred = categoryWeight.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey).toList();

        // ---- Candidats
        List<Course> candidates = courseRepository.findByStatus(CourseStatus.PUBLISHED, PageRequest.of(0, 500))
                .getContent().stream().filter(c -> !owned.contains(c.getId())).toList();
        Map<Integer, CourseSalesStats> stats = statsRepository
                .findByCourseIdIn(candidates.stream().map(Course::getId).toList())
                .stream().collect(Collectors.toMap(CourseSalesStats::getCourseId, s -> s));

        final int studentLevel = maxLevel;
        List<RecommendedCourseDTO> ranked = candidates.stream().map(c -> {
            int score = 0;
            List<String> why = new ArrayList<>();
            String cat = c.getCategory() == null ? null : c.getCategory().getName();
            if (cat != null && categoryWeight.containsKey(cat)) {
                score += 30;
                why.add("même catégorie que vos cours (" + cat + ")");
            }
            if (studentLevel >= 0 && c.getLevel() != null) {
                if (c.getLevel().ordinal() == studentLevel + 1) {
                    score += 20;
                    why.add("niveau supérieur " + c.getLevel() + " pour progresser");
                } else if (c.getLevel().ordinal() == studentLevel) {
                    score += 10;
                    why.add("consolide votre niveau " + c.getLevel());
                }
            }
            if (c.getPrice() == null || c.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                score += 5;
                why.add("gratuit");
            }
            CourseSalesStats s = stats.get(c.getId());
            boolean best = s != null && s.isBestseller();
            if (s != null) {
                score += Math.min(15, s.getNetSales());
                if (s.getNetSales() > 0) {
                    why.add(s.getNetSales() + " vente(s)");
                }
            }
            if (best) {
                score += 10;
                why.add("BESTSELLER");
            }
            if (why.isEmpty()) {
                why.add("cours publié du catalogue");
            }
            return new RecommendedCourseDTO(c.getId(), c.getTitle(), cat,
                    c.getLevel() == null ? null : c.getLevel().name(), c.getPrice(), score, best,
                    String.join(", ", why));
        }).sorted(Comparator.comparingInt(RecommendedCourseDTO::score).reversed()
                .thenComparing(RecommendedCourseDTO::courseId)).limit(Math.max(1, limit)).toList();

        return new StudentRecommendationsDTO(studentId, owned.size(), preferred, orders.isPresent(),
                enrollments.isPresent(), ranked);
    }

    /** Extrait récursivement tous les champs "courseId" d'une réponse JSON (tolérant au format du service distant). */
    private void collectCourseIds(JsonNode node, Set<Integer> out) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            if (node.hasNonNull("courseId") && node.get("courseId").canConvertToInt()) {
                out.add(node.get("courseId").asInt());
            }
            node.elements().forEachRemaining(n -> collectCourseIds(n, out));
        } else if (node.isArray()) {
            node.elements().forEachRemaining(n -> collectCourseIds(n, out));
        }
    }
}
