package com.learnhub.course.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Appel synchrone course-service -> learning-journey-service (inscriptions d'un étudiant).
 */
@FeignClient(name = "learning-journey-service", contextId = "learningJourneyClient")
public interface LearningJourneyClient {

    @GetMapping("/api/students/{studentId}/enrollments")
    JsonNode getEnrollments(@PathVariable("studentId") String studentId);
}
