package com.learnhub.community.client;

import com.learnhub.community.client.dto.LearningJourneyEnrollmentDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "learning-journey-service", fallbackFactory = LearningJourneyClientFallbackFactory.class)
public interface LearningJourneyClient {

    @GetMapping("/api/students/{id}/enrollments")
    List<LearningJourneyEnrollmentDto> enrollments(@PathVariable("id") String studentId);
}
