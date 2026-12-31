package com.learnhub.community.controller;

import com.learnhub.community.model.CourseReview;
import com.learnhub.community.repository.CourseReviewRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Avis par cours", description = "Route exposée pour l'API Gateway (/api/courses/{courseId}/reviews)")
public class CourseReviewsByCourseController {
    private final CourseReviewRepository repository;

    public CourseReviewsByCourseController(CourseReviewRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/courses/{courseId}/reviews")
    @Operation(summary = "Lister les avis d'un cours (route Gateway)")
    public List<CourseReview> byCourse(@PathVariable("courseId") String courseId) {
        return repository.findByCourseId(courseId);
    }
}
