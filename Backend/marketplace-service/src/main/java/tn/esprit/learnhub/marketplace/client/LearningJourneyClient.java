package tn.esprit.learnhub.marketplace.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import tn.esprit.learnhub.marketplace.dto.response.EnrollmentSnapshot;

import java.util.List;

/**
 * Appel synchrone vers learning-journey-service (Mohamed Aziz Ben Mami), découvert via Eureka.
 * Sert à connaître l'inscription et la progression réelles de l'étudiant sur les cours achetés.
 */
@FeignClient(name = "learning-journey-service", fallbackFactory = LearningJourneyClientFallbackFactory.class, primary = false)
public interface LearningJourneyClient {

    /** Inscriptions de l'étudiant (learning-journey identifie l'étudiant par un id numérique). */
    @GetMapping("/api/enrollments/me")
    List<EnrollmentSnapshot> getEnrollmentsOfStudent(@RequestHeader("X-Student-Id") Long studentId);
}
