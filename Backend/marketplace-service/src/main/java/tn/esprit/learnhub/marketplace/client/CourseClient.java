package tn.esprit.learnhub.marketplace.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.learnhub.marketplace.dto.response.CourseCurriculumResponse;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.CourseSummaryResponse;

import java.util.List;

/**
 * Appels synchrones vers course-service (Nawres Soua), découvert via Eureka (lb://course-service).
 * Protégés par un circuit breaker Resilience4j (fallbackFactory).
 */
@FeignClient(name = "course-service", fallbackFactory = CourseClientFallbackFactory.class, primary = false)
public interface CourseClient {

    /** Existence, titre, prix RÉEL et statut (DRAFT / PUBLISHED / ARCHIVED) d'un cours. */
    @GetMapping("/api/courses/{id}/pricing")
    CoursePricingResponse getCoursePricing(@PathVariable("id") Long courseId);

    /** Catalogue d'un formateur (rapport de ventes formateur). */
    @GetMapping("/api/courses/instructor/{instructorId}")
    List<CourseSummaryResponse> getCoursesByInstructor(@PathVariable("instructorId") String instructorId);

    /** Programme du cours : nombre de leçons et durée totale (bibliothèque, remboursement). */
    @GetMapping("/api/courses/{id}/curriculum")
    CourseCurriculumResponse getCurriculum(@PathVariable("id") Long courseId);
}
