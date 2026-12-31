package com.learnhub.community.client;

import com.learnhub.community.client.dto.CourseSummaryDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * Fallback Resilience4j pour CourseCatalogClient.
 */
@Slf4j
@Component
public class CourseCatalogClientFallbackFactory implements FallbackFactory<CourseCatalogClient> {

    @Override
    public CourseCatalogClient create(Throwable cause) {
        return courseId -> {
            log.warn("[OpenFeign/CB] Fallback course-service pour courseId={} : {}",
                    courseId, cause == null ? "inconnue" : cause.getMessage());
            return CourseSummaryDto.degraded(courseId, cause);
        };
    }
}
