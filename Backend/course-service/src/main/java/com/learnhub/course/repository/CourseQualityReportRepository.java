package com.learnhub.course.repository;

import com.learnhub.course.model.CourseQualityReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CourseQualityReportRepository extends JpaRepository<CourseQualityReport, Integer> {

    Optional<CourseQualityReport> findByCourseId(Integer courseId);
}
