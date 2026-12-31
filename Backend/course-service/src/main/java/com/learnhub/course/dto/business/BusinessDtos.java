package com.learnhub.course.dto.business;

import com.learnhub.course.dto.CourseCurriculumDTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** DTOs des fonctionnalités métier inter-services de course-service. */
public final class BusinessDtos {

    private BusinessDtos() {
    }

    // ---------------------------------------------------------------- S1 : accès au contenu
    public record CourseAccessDTO(
            Integer courseId,
            String courseTitle,
            String studentId,
            boolean accessGranted,
            /** FREE_COURSE | INSTRUCTOR_OWNER | PURCHASED | NOT_PURCHASED | MARKETPLACE_UNAVAILABLE | COURSE_NOT_PUBLISHED */
            String reason,
            String message,
            Long orderId,
            LocalDateTime paidAt,
            int lockedLessons,
            CourseCurriculumDTO curriculum
    ) {
    }

    // ---------------------------------------------------------------- S2 : rapport de revenus instructeur
    public record CourseRevenueLine(
            Integer courseId,
            String title,
            String status,
            BigDecimal price,
            int paidOrders,
            int refundedOrders,
            BigDecimal billedRevenue,
            BigDecimal refundedAmount,
            BigDecimal netRevenue,
            BigDecimal platformFee,
            BigDecimal instructorEarnings,
            double shareOfInstructorRevenue,
            boolean marketplaceDataAvailable
    ) {
    }

    public record InstructorRevenueReportDTO(
            String instructorId,
            int coursesCount,
            int totalPaidOrders,
            int totalRefundedOrders,
            BigDecimal netRevenue,
            BigDecimal platformFee,
            BigDecimal instructorEarnings,
            BigDecimal platformCommissionRate,
            String bestCourseTitle,
            boolean complete,
            List<String> warnings,
            List<CourseRevenueLine> courses
    ) {
    }

    // ---------------------------------------------------------------- T1 : santé d'un cours (marketplace + community)
    public record CourseHealthReportDTO(
            Integer courseId,
            String title,
            int healthScore,
            /** THRIVING | STABLE | NEEDS_ATTENTION | AT_RISK */
            String verdict,
            int paidSales,
            int refunds,
            double refundRate,
            BigDecimal netRevenue,
            Double averageRating,
            int reviewsCount,
            int contentQualityScore,
            boolean marketplaceDataAvailable,
            boolean communityDataAvailable,
            List<String> recommendations
    ) {
    }

    // ---------------------------------------------------------------- T2 : recommandations (marketplace + learning-journey)
    public record RecommendedCourseDTO(
            Integer courseId,
            String title,
            String categoryName,
            String level,
            BigDecimal price,
            int score,
            boolean bestseller,
            String reason
    ) {
    }

    public record StudentRecommendationsDTO(
            String studentId,
            int ownedCoursesCount,
            List<String> preferredCategories,
            boolean marketplaceDataAvailable,
            boolean learningJourneyDataAvailable,
            List<RecommendedCourseDTO> recommendations
    ) {
    }

    // ---------------------------------------------------------------- Async : lecture des résultats
    public record CourseStatsDTO(
            Integer courseId,
            String title,
            int salesCount,
            int refundCount,
            int netSales,
            double refundRate,
            BigDecimal revenue,
            boolean bestseller,
            boolean flaggedForReview,
            String flagReason,
            LocalDateTime lastSaleAt,
            LocalDateTime updatedAt
    ) {
    }

    public record QualityReportDTO(
            Integer courseId,
            int score,
            String grade,
            int chaptersCount,
            int lessonsCount,
            int totalDurationMin,
            int freePreviewCount,
            List<String> issues,
            LocalDateTime generatedAt
    ) {
    }
}
