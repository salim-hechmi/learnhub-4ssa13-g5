package tn.esprit.learnhub.marketplace.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.marketplace.client.CourseClient;
import tn.esprit.learnhub.marketplace.dto.response.CourseSummaryResponse;
import tn.esprit.learnhub.marketplace.dto.response.InstructorSalesReportResponse;
import tn.esprit.learnhub.marketplace.dto.response.InstructorSalesReportResponse.CourseSales;
import tn.esprit.learnhub.marketplace.entity.Order;
import tn.esprit.learnhub.marketplace.entity.OrderItem;
import tn.esprit.learnhub.marketplace.enums.OrderStatus;
import tn.esprit.learnhub.marketplace.exception.AccessDeniedBusinessException;
import tn.esprit.learnhub.marketplace.repository.OrderItemRepository;
import tn.esprit.learnhub.marketplace.util.CurrentUser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * FONCTION SYNCHRONE n°2 (1 microservice : course-service) — rapport de ventes d'un formateur.
 * <p>
 * course-service connaît le catalogue du formateur (cours, prix actuel, statut) ; le Marketplace
 * connaît les ventes. Le rapport croise les deux : ventes, remboursements (au prorata du montant
 * réellement rendu), chiffre d'affaires net, part du formateur et commission de la plateforme,
 * prix moyen de vente comparé au prix actuel.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InstructorSalesService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final CourseClient courseClient;
    private final OrderItemRepository orderItemRepository;

    @Value("${marketplace.instructor-share-rate:0.70}")
    private BigDecimal instructorShareRate;

    @Value("${marketplace.currency:TND}")
    private String currency;

    public InstructorSalesReportResponse report(String instructorId, CurrentUser user) {
        if (!user.isAdmin() && !user.id().equals(instructorId)) {
            throw new AccessDeniedBusinessException("Un formateur ne peut consulter que son propre rapport de ventes");
        }

        List<CourseSummaryResponse> catalog = courseClient.getCoursesByInstructor(instructorId);
        Map<Long, List<OrderItem>> soldByCourse = catalog.isEmpty() ? Map.of()
                : orderItemRepository.findSoldItems(
                        catalog.stream().map(CourseSummaryResponse::id).toList(),
                        List.of(OrderStatus.PAID, OrderStatus.REFUNDED)).stream()
                .collect(Collectors.groupingBy(OrderItem::getCourseId));

        List<CourseSales> lines = new ArrayList<>();
        for (CourseSummaryResponse course : catalog) {
            lines.add(salesOf(course, soldByCourse.getOrDefault(course.id(), List.of())));
        }
        lines.sort(Comparator.comparing(CourseSales::netRevenue).reversed().thenComparing(CourseSales::courseId));

        BigDecimal gross = sum(lines, CourseSales::grossRevenue);
        BigDecimal refunded = sum(lines, CourseSales::refundedAmount);
        BigDecimal net = gross.subtract(refunded);
        BigDecimal earnings = sum(lines, CourseSales::instructorEarnings);
        Long bestSeller = lines.stream().filter(l -> l.salesCount() > 0)
                .max(Comparator.comparingLong(CourseSales::salesCount).thenComparing(CourseSales::netRevenue))
                .map(CourseSales::courseId).orElse(null);

        return new InstructorSalesReportResponse(
                instructorId, currency, instructorShareRate, catalog.size(),
                (int) lines.stream().filter(l -> l.salesCount() > 0).count(),
                lines.stream().mapToLong(CourseSales::salesCount).sum(),
                lines.stream().mapToLong(CourseSales::refundsCount).sum(),
                gross, refunded, net, earnings, net.subtract(earnings), bestSeller, lines, LocalDateTime.now());
    }

    private CourseSales salesOf(CourseSummaryResponse course, List<OrderItem> sold) {
        BigDecimal gross = ZERO;
        BigDecimal refunded = ZERO;
        long refunds = 0;
        for (OrderItem item : sold) {
            gross = gross.add(item.getUnitPrice());
            Order order = item.getOrder();
            if (order.getStatus() == OrderStatus.REFUNDED) {
                refunds++;
                refunded = refunded.add(refundedShareOf(item, order));
            }
        }
        BigDecimal net = gross.subtract(refunded);
        BigDecimal earnings = net.multiply(instructorShareRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal average = sold.isEmpty() ? null
                : gross.divide(BigDecimal.valueOf(sold.size()), 2, RoundingMode.HALF_UP);
        double refundRate = sold.isEmpty() ? 0.0 : Math.round(refunds * 1000.0 / sold.size()) / 10.0;
        return new CourseSales(course.id(), course.title(), course.status(), course.price(), sold.size(), refunds,
                refundRate, gross, refunded, net, earnings, average);
    }

    /**
     * Part de CETTE ligne dans le montant rendu : un remboursement partiel (politique de remboursement)
     * est réparti au prorata du prix de chaque ligne. Ancien remboursement sans montant = intégral.
     */
    private static BigDecimal refundedShareOf(OrderItem item, Order order) {
        BigDecimal orderRefund = order.getRefundedAmount() != null ? order.getRefundedAmount() : order.getTotalAmount();
        if (order.getTotalAmount() == null || order.getTotalAmount().signum() == 0) {
            return ZERO;
        }
        return orderRefund.multiply(item.getUnitPrice())
                .divide(order.getTotalAmount(), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal sum(List<CourseSales> lines, java.util.function.Function<CourseSales, BigDecimal> field) {
        return lines.stream().map(field).reduce(ZERO, BigDecimal::add);
    }
}
