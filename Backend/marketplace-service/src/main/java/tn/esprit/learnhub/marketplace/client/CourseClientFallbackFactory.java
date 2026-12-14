package tn.esprit.learnhub.marketplace.client;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.marketplace.dto.response.CourseCurriculumResponse;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.dto.response.CourseSummaryResponse;
import tn.esprit.learnhub.marketplace.exception.ExternalServiceUnavailableException;
import tn.esprit.learnhub.marketplace.exception.ResourceNotFoundException;

import java.util.List;

/**
 * Fallback du circuit breaker.
 * On ne renvoie JAMAIS un faux prix : un achat ne doit pas se faire sur une donnée inventée.
 * - 404 de course-service  -> ResourceNotFoundException (cours / formateur inexistant)
 * - panne / timeout / circuit ouvert -> 503 Service Unavailable
 */
@Slf4j
@Component
public class CourseClientFallbackFactory implements FallbackFactory<CourseClient> {

    @Override
    public CourseClient create(Throwable cause) {
        return new CourseClient() {
            @Override
            public CoursePricingResponse getCoursePricing(Long courseId) {
                throw translate("cours id=" + courseId, cause);
            }

            @Override
            public List<CourseSummaryResponse> getCoursesByInstructor(String instructorId) {
                throw translate("formateur " + instructorId, cause);
            }

            @Override
            public CourseCurriculumResponse getCurriculum(Long courseId) {
                throw translate("programme du cours id=" + courseId, cause);
            }
        };
    }

    private RuntimeException translate(String what, Throwable cause) {
        if (cause instanceof FeignException.NotFound) {
            return new ResourceNotFoundException("Introuvable dans le catalogue (course-service) : " + what);
        }
        log.warn("Fallback course-service ({}) : {}", what, cause.toString());
        return new ExternalServiceUnavailableException(
                "Le catalogue des cours (course-service) est momentanément indisponible. Réessayez plus tard.");
    }
}
