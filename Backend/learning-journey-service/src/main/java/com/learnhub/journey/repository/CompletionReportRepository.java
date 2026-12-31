package com.learnhub.journey.repository;

import com.learnhub.journey.entity.CompletionReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompletionReportRepository extends JpaRepository<CompletionReport, Long> {
    Optional<CompletionReport> findByEnrollmentId(Long enrollmentId);
}
