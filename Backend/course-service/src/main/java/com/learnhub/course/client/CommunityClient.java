package com.learnhub.course.client;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Appel synchrone course-service -> community-service (avis des étudiants).
 * Réponse lue en JsonNode : tolérant au format (tableau d'avis ou objet vide pendant la phase de stub).
 */
@FeignClient(name = "community-service", contextId = "communityClient")
public interface CommunityClient {

    @GetMapping("/api/courses/{courseId}/reviews")
    JsonNode getReviews(@PathVariable("courseId") Integer courseId);
}
