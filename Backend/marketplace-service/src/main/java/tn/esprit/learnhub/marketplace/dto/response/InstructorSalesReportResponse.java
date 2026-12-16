package tn.esprit.learnhub.marketplace.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Rapport de ventes d'un formateur : son catalogue (course-service) croisé avec les ventes,
 * remboursements et la répartition formateur / plateforme (Marketplace).
 */
public record InstructorSalesReportResponse(
        String instructorId,
        String currency,
        BigDecimal instructorShareRate,
        int coursesInCatalog,
        int coursesWithSales,
        long totalSales,
        long totalRefunds,
        BigDecimal grossRevenue,
        BigDecimal refundedAmount,
        BigDecimal netRevenue,
        BigDecimal instructorEarnings,
        BigDecimal platformCommission,
        Long bestSellerCourseId,
        List<CourseSales> courses,
        LocalDateTime generatedAt
) {
    public record CourseSales(
            Long courseId,
            String courseTitle,
            String catalogStatus,
            BigDecimal currentPrice,
            long salesCount,
            long refundsCount,
            double refundRate,
            BigDecimal grossRevenue,
            BigDecimal refundedAmount,
            BigDecimal netRevenue,
            BigDecimal instructorEarnings,
            BigDecimal averageSellingPrice
    ) {
    }
}
