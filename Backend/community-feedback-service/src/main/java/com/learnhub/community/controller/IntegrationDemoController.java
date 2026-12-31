package com.learnhub.community.controller;

import com.learnhub.community.client.dto.CourseSummaryDto;
import com.learnhub.community.client.dto.EnrollmentCheckDto;
import com.learnhub.community.config.RabbitMQConfig;
import com.learnhub.community.messaging.CommunityEventConsumer;
import com.learnhub.community.messaging.CommunityEventProducer;
import com.learnhub.community.service.EnrollmentVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Contrôleur de démonstration & diagnostic des intégrations AWD :
 * - Communication synchrone : OpenFeign + Eureka + LoadBalancer + Circuit Breaker (Resilience4j)
 * - Communication asynchrone : RabbitMQ (publication, événement CertificateIssued, historique consommé)
 */
@RestController
@RequestMapping("/api/integration")
@Tag(name = "Intégrations AWD (Démo)", description = "Tests directs OpenFeign/CircuitBreaker (synchrone) et RabbitMQ (asynchrone)")
public class IntegrationDemoController {

    private final EnrollmentVerificationService verificationService;
    private final CommunityEventProducer eventProducer;
    private final CommunityEventConsumer eventConsumer;

    @Value("${eureka.client.service-url.defaultZone}")
    private String eurekaUrl;

    @Value("${spring.rabbitmq.host}:${spring.rabbitmq.port}")
    private String rabbitBroker;

    @Value("${loadbalancer.user.strategy:random}")
    private String userLbStrategy;

    public IntegrationDemoController(EnrollmentVerificationService verificationService,
                                     CommunityEventProducer eventProducer,
                                     CommunityEventConsumer eventConsumer) {
        this.verificationService = verificationService;
        this.eventProducer = eventProducer;
        this.eventConsumer = eventConsumer;
    }

    @GetMapping("/status")
    @Operation(summary = "Afficher l'état de configuration Eureka, OpenFeign, LoadBalancer et RabbitMQ")
    public Map<String, Object> status() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "community-service");
        info.put("eurekaUrl", eurekaUrl);
        info.put("rabbitBroker", rabbitBroker);
        info.put("queues", List.of(
                RabbitMQConfig.COMMUNITY_QUEUE,
                RabbitMQConfig.JOB_QUEUE,
                RabbitMQConfig.CERTIFICATE_QUEUE
        ));
        info.put("openFeignClients", List.of("user-service", "course-service"));
        info.put("userLoadBalancerStrategy", userLbStrategy);
        info.put("courseLoadBalancerStrategy", "round-robin (default)");
        info.put("circuitBreaker", "Resilience4j (fallbackFactory actif, timelimiter=5s)");
        return info;
    }

    @GetMapping("/verify-enrollment")
    @Operation(summary = "Tester l'appel synchrone OpenFeign vers user-service (avec CircuitBreaker)")
    public EnrollmentCheckDto verifyEnrollment(@RequestParam("userId") String userId,
                                               @RequestParam("courseId") String courseId) {
        return verificationService.verifyEnrollment(userId, courseId);
    }

    @GetMapping("/course/{courseId}")
    @Operation(summary = "Tester l'appel synchrone OpenFeign vers course-service (avec CircuitBreaker)")
    public CourseSummaryDto getCourse(@PathVariable("courseId") String courseId) {
        return verificationService.fetchCourseSummary(courseId);
    }

    @PostMapping("/rabbit/publish")
    @Operation(summary = "Publier un message texte dans RabbitMQ (communityQueue ou jobQueue)")
    public Map<String, Object> publishMessage(@RequestParam("message") String message,
                                              @RequestParam(value = "queue", defaultValue = RabbitMQConfig.COMMUNITY_QUEUE) String queue) {
        boolean sent = eventProducer.envoyerNotificationVersQueue(queue, message);
        return Map.of(
                "published", sent,
                "queue", queue,
                "message", message
        );
    }

    @PostMapping("/rabbit/certificate-issued")
    @Operation(summary = "Simuler l'événement asynchrone CertificateIssued (attribue automatiquement un badge)")
    public Map<String, Object> certificateIssued(@RequestParam("userId") String userId,
                                                 @RequestParam(value = "badgeCode", defaultValue = "AWD_ARCHITECT") String badgeCode) {
        boolean sent = eventProducer.envoyerCertificatEmis(userId, badgeCode);
        return Map.of(
                "published", sent,
                "queue", RabbitMQConfig.CERTIFICATE_QUEUE,
                "payload", userId + ":" + badgeCode
        );
    }

    @GetMapping("/notifications")
    @Operation(summary = "Lister les dernières notifications consommées par @RabbitListener")
    public List<Map<String, String>> notifications() {
        return eventConsumer.getRecentNotifications();
    }
}
