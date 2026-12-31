package com.learnhub.course.repository;

import com.learnhub.course.model.CourseSalesStats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseSalesStatsRepository extends JpaRepository<CourseSalesStats, Integer> {

    Optional<CourseSalesStats> findByCourseId(Integer courseId);

    List<CourseSalesStats> findByFlaggedForReviewTrue();

    List<CourseSalesStats> findByBestsellerTrueOrderBySalesCountDesc();

    List<CourseSalesStats> findByCourseIdIn(java.util.Collection<Integer> courseIds);
}
