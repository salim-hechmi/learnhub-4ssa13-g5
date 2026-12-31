package com.learnhub.journey.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Appels synchrones vers course-service (Nawres), trouvé dans Eureka par son nom. */
@FeignClient(name = "course-service", fallbackFactory = CourseClientFallbackFactory.class)
public interface CourseClient {

    /** Titre, prix et statut (DRAFT / PUBLISHED / ARCHIVED). */
    @GetMapping("/api/courses/{id}/pricing")
    CoursePricing getPricing(@PathVariable("id") Long courseId);

    /** Programme complet : chapitres et leçons avec leur durée. */
    @GetMapping("/api/courses/{id}/curriculum")
    CourseCurriculum getCurriculum(@PathVariable("id") Long courseId);
}
