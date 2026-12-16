package com.learnhub.course.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Appel synchrone course-service -> learning-journey-service (inscriptions d'un étudiant).
 * Le service learning-journey identifie l'étudiant par l'en-tête X-Student-Id (identifiant numérique) ;
 * le jeton de l'utilisateur est en plus propagé par {@code FeignAuthConfig}.
 */
@FeignClient(name = "learning-journey-service", contextId = "learningJourneyClient")
public interface LearningJourneyClient {

    @GetMapping("/api/enrollments/me")
    JsonNode getEnrollments(@RequestHeader("X-Student-Id") String studentId);
}
