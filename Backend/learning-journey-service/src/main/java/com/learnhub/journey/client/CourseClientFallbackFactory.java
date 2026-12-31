package com.learnhub.journey.client;

import com.learnhub.journey.exception.NotFoundException;
import com.learnhub.journey.exception.ServiceUnavailableException;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * Exécuté quand l'appel à course-service échoue (404, panne, délai dépassé, circuit ouvert).
 * On n'invente jamais une donnée : 404 si le cours n'existe pas, sinon 503.
 */
@Slf4j
@Component
public class CourseClientFallbackFactory implements FallbackFactory<CourseClient> {

    @Override
    public CourseClient create(Throwable cause) {
        return new CourseClient() {
            @Override
            public CoursePricing getPricing(Long courseId) {
                throw translate(courseId, cause);
            }

            @Override
            public CourseCurriculum getCurriculum(Long courseId) {
                throw translate(courseId, cause);
            }
        };
    }

    private static RuntimeException translate(Long courseId, Throwable cause) {
        if (cause instanceof FeignException.NotFound) {
            return new NotFoundException("Cours " + courseId + " introuvable dans course-service");
        }
        log.warn("course-service indisponible (cours {}) : {}", courseId, String.valueOf(cause));
        return new ServiceUnavailableException("Le catalogue des cours est momentanément indisponible");
    }
}
