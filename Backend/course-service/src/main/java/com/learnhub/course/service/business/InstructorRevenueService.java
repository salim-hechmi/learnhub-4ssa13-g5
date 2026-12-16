package com.learnhub.course.service.business;

import com.learnhub.course.client.ExternalCall;
import com.learnhub.course.client.MarketplaceClient;
import com.learnhub.course.client.ServiceTokenProvider;
import com.learnhub.course.client.dto.ExternalDtos;
import com.learnhub.course.dto.business.BusinessDtos.CourseRevenueLine;
import com.learnhub.course.dto.business.BusinessDtos.InstructorRevenueReportDTO;
import com.learnhub.course.exception.ResourceNotFoundException;
import com.learnhub.course.model.Course;
import com.learnhub.course.repository.CourseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * SYNCHRONE #2 (course-service -> marketplace-service) : rapport de revenus d'un instructeur.
 * <p>
 * Pour chacun de ses cours, interroge le marketplace (commandes PAYÉES puis REMBOURSÉES, toutes les pages
 * parcourues) et calcule CA net, commission de la plateforme et gains de l'instructeur.
 * Résultat partiel si le marketplace échoue pour certains cours (champ "complete" + warnings).
 */
@Service
@RequiredArgsConstructor
public class InstructorRevenueService {

    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;

    private final CourseRepository courseRepository;
    private final MarketplaceClient marketplaceClient;
    private final ServiceTokenProvider serviceTokenProvider;

    @Value("${course.business.platform-commission:0.20}")
    private BigDecimal commission;

    private record Totals(int orders, BigDecimal amount) {
    }

    private record Raw(Course course, Optional<Totals> paid, Optional<Totals> refunded) {
    }

    @Transactional(readOnly = true)
    public InstructorRevenueReportDTO report(String instructorId) {
        List<Course> courses = courseRepository.findByInstructorId(instructorId);
        if (courses.isEmpty()) {
            throw new ResourceNotFoundException("Aucun cours trouvé pour l'instructeur " + instructorId);
        }
        List<Raw> raws = new ArrayList<>();
        BigDecimal totalNet = BigDecimal.ZERO;
        for (Course c : courses) {
            Raw raw = new Raw(c, sum(c.getId(), "PAID"), sum(c.getId(), "REFUNDED"));
            raws.add(raw);
            if (raw.paid().isPresent()) {
                totalNet = totalNet.add(raw.paid().get().amount());
            }
        }

        List<String> warnings = new ArrayList<>();
        List<CourseRevenueLine> lines = new ArrayList<>();
        int totalPaid = 0;
        int totalRefunded = 0;
        for (Raw r : raws) {
            Course c = r.course();
            boolean ok = r.paid().isPresent() && r.refunded().isPresent();
            if (!ok) {
                warnings.add("Données marketplace indisponibles pour le cours " + c.getId() + " (« " + c.getTitle() + " »)");
            }
            Totals paid = r.paid().orElse(new Totals(0, BigDecimal.ZERO));
            Totals refunded = r.refunded().orElse(new Totals(0, BigDecimal.ZERO));
            BigDecimal fee = paid.amount().multiply(commission).setScale(2, RoundingMode.HALF_UP);
            double share = totalNet.signum() == 0 ? 0.0
                    : paid.amount().divide(totalNet, 4, RoundingMode.HALF_UP).doubleValue() * 100;
            totalPaid += paid.orders();
            totalRefunded += refunded.orders();
            lines.add(new CourseRevenueLine(c.getId(), c.getTitle(), c.getStatus().name(), c.getPrice(),
                    paid.orders(), refunded.orders(), paid.amount().add(refunded.amount()), refunded.amount(),
                    paid.amount(), fee, paid.amount().subtract(fee), Math.round(share * 10) / 10.0, ok));
        }
        lines.sort(Comparator.comparing(CourseRevenueLine::netRevenue).reversed());
        BigDecimal fee = totalNet.multiply(commission).setScale(2, RoundingMode.HALF_UP);
        String best = lines.stream().filter(l -> l.netRevenue().signum() > 0)
                .map(CourseRevenueLine::title).findFirst().orElse(null);

        return new InstructorRevenueReportDTO(instructorId, courses.size(), totalPaid, totalRefunded,
                totalNet, fee, totalNet.subtract(fee), commission, best, warnings.isEmpty(), warnings, lines);
    }

    /** (nb de commandes, montant des lignes du cours) sur toutes les pages. Empty si le marketplace échoue. */
    private Optional<Totals> sum(Integer courseId, String status) {
        int orders = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (int page = 0; page < MAX_PAGES; page++) {
            final int p = page;
            Optional<ExternalDtos.Page<ExternalDtos.Order>> res = ExternalCall.tryCall("marketplace-service",
                    () -> marketplaceClient.searchOrders(courseId.longValue(), status, p, PAGE_SIZE, serviceTokenProvider.authorizationHeader(),
                            MarketplaceClient.INTERNAL_ID, MarketplaceClient.INTERNAL_ROLES));
            if (res.isEmpty()) {
                return Optional.empty();
            }
            for (ExternalDtos.Order o : res.get().content()) {
                if (o.items() == null) {
                    continue;
                }
                BigDecimal lineSum = o.items().stream()
                        .filter(i -> i.courseId() != null && i.courseId().longValue() == courseId.longValue())
                        .map(i -> i.unitPrice() == null ? BigDecimal.ZERO : i.unitPrice())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                orders++;
                amount = amount.add(lineSum);
            }
            if (res.get().last() || res.get().content().isEmpty()) {
                break;
            }
        }
        return Optional.of(new Totals(orders, amount));
    }
}
