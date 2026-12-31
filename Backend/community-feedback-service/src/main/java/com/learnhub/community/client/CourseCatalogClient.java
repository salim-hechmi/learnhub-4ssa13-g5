package com.learnhub.community.client;

import com.learnhub.community.client.dto.CourseSummaryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign déclaratif vers course-service (résolu via Eureka + Spring Cloud LoadBalancer).
 */
@FeignClient(
        name = "${clients.course.name:course-service}",
        fallbackFactory = CourseCatalogClientFallbackFactory.class
)
public interface CourseCatalogClient {

    @GetMapping("/api/courses/{courseId}")
    CourseSummaryDto getCourse(@PathVariable("courseId") String courseId);
}
