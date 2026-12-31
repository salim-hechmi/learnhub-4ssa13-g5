package com.learnhub.community.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@Tag(name = "Index API", description = "Point d'entrée descriptif du microservice")
public class HomeController {

    @GetMapping("/api")
    @Operation(summary = "Index des endpoints disponibles")
    public Map<String, Object> home() {
        Map<String, String> endpoints = new LinkedHashMap<>();
        endpoints.put("health", "/actuator/health");
        endpoints.put("info", "/actuator/info");
        endpoints.put("metrics", "/actuator/metrics");
        endpoints.put("circuitBreakers", "/actuator/circuitbreakers");
        endpoints.put("swaggerUi", "/swagger-ui.html");
        endpoints.put("openApiJson", "/v3/api-docs");
        endpoints.put("reviews", "/api/reviews");
        endpoints.put("threads", "/api/threads");
        endpoints.put("badges", "/api/badges");
        endpoints.put("userBadges", "/api/user-badges");
        endpoints.put("integrationStatus", "/api/integration/status");
        endpoints.put("verifyEnrollmentFeign", "/api/integration/verify-enrollment?userId=usr_1&courseId=crs_1");
        endpoints.put("courseSummaryFeign", "/api/integration/course/crs_1");
        endpoints.put("rabbitPublish", "POST /api/integration/rabbit/publish?message=Hello");
        endpoints.put("rabbitCertificate", "POST /api/integration/rabbit/certificate-issued?userId=usr_2&badgeCode=AWD_ARCHITECT");
        endpoints.put("rabbitNotifications", "/api/integration/notifications");

        return Map.of(
                "service", "LearnHub Community & Feedback API",
                "status", "UP",
                "endpoints", endpoints
        );
    }
}
