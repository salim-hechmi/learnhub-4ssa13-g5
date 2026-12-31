package com.learnhub.community.service;

import com.learnhub.community.client.CourseCatalogClient;
import com.learnhub.community.client.LearningJourneyClient;
import com.learnhub.community.client.dto.CourseSummaryDto;
import com.learnhub.community.client.dto.EnrollmentCheckDto;
import com.learnhub.community.client.dto.LearningJourneyEnrollmentDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Orchestration des appels synchrones OpenFeign (protégés par Circuit Breaker Resilience4j).
 * Appelle learning-journey-service via Eureka pour alimenter CourseReview.verifiedEnrollment.
 */
@Slf4j
@Service
public class EnrollmentVerificationService {

    private final LearningJourneyClient learningJourneyClient;
    private final CourseCatalogClient courseCatalogClient;

    public EnrollmentVerificationService(LearningJourneyClient learningJourneyClient,
                                         CourseCatalogClient courseCatalogClient) {
        this.learningJourneyClient = learningJourneyClient;
        this.courseCatalogClient = courseCatalogClient;
    }

    public EnrollmentCheckDto verifyEnrollment(String userId, String courseId) {
        log.debug("Vérification synchrone (OpenFeign -> learning-journey-service) de l'inscription userId={}, courseId={}",
                userId, courseId);
        List<LearningJourneyEnrollmentDto> enrollments = learningJourneyClient.enrollments(userId);
        boolean enrolled = enrollments != null && enrollments.stream().anyMatch(enrollment ->
                userId.equals(enrollment.studentId())
                        && courseId.equals(enrollment.courseId())
                        && "ACTIVE".equalsIgnoreCase(enrollment.status()));
        return new EnrollmentCheckDto(userId, courseId, enrolled, false,
                enrolled ? "Inscription ACTIVE vérifiée" : "Aucune inscription ACTIVE correspondante");
    }

    public CourseSummaryDto fetchCourseSummary(String courseId) {
        log.debug("Récupération synchrone (OpenFeign -> course-service) du cours courseId={}", courseId);
        return courseCatalogClient.getCourse(courseId);
    }
}
