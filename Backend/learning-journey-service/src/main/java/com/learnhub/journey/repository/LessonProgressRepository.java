package com.learnhub.journey.repository;

import com.learnhub.journey.entity.LessonProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Long> {
    boolean existsByEnrollmentIdAndLessonId(Long enrollmentId, Long lessonId);
    long countByEnrollmentIdAndCompletedTrue(Long enrollmentId);
    List<LessonProgress> findByEnrollmentIdAndCompletedTrue(Long enrollmentId);
}
