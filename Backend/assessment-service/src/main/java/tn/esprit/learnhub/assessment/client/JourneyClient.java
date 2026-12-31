package tn.esprit.learnhub.assessment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/** Appel synchrone vers Journey, retrouvé par son nom dans Eureka : aucune URL en dur. */
@FeignClient(name = "${learnhub.journey.service-name}", contextId = "journey", fallbackFactory = JourneyClientFallback.class)
public interface JourneyClient {

    /**
     * Le jeton et l'identifiant de corrélation sont passés en paramètres, car le Circuit Breaker
     * exécute l'appel dans un autre thread, où le contexte de la requête n'existe plus.
     */
    @GetMapping("${learnhub.journey.check-path}")
    EnrollmentStatus check(@RequestHeader(HttpHeaders.AUTHORIZATION) String bearerToken,
                           @RequestHeader("X-Correlation-Id") String correlationId,
                           @RequestParam("studentId") String studentId,
                           @RequestParam("courseId") Long courseId);
}
