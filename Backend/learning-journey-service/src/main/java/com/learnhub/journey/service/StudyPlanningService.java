package com.learnhub.journey.service;

import com.learnhub.journey.client.CourseClient;
import com.learnhub.journey.client.CourseCurriculum;
import com.learnhub.journey.client.MarketplaceClient;
import com.learnhub.journey.client.PurchaseCheck;
import com.learnhub.journey.dto.InsightResponse;
import com.learnhub.journey.dto.StudySessionResponse;
import com.learnhub.journey.dto.SyncResponse;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.exception.ConflictException;
import com.learnhub.journey.exception.NotFoundException;
import com.learnhub.journey.exception.ServiceUnavailableException;
import com.learnhub.journey.service.business.DropoutRiskCalculator;
import com.learnhub.journey.service.business.StudySessionPlanner;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Aide à l'étude : croise la progression locale avec le programme réel et les achats. */
@Service
@RequiredArgsConstructor
public class StudyPlanningService {

    private final CourseClient courses;
    private final MarketplaceClient marketplace;
    private final EnrollmentService enrollments;

    @Value("${journey.refund-window-days:14}")
    private int refundWindowDays;

    @Value("${journey.target-days:14}")
    private int targetDays;

    /** SYNCHRONE n°1 (course-service) : réaligne la progression sur le programme actuel du cours. */
    public SyncResponse syncCurriculum(Long enrollmentId) {
        Enrollment e = enrollments.findById(enrollmentId);
        CourseCurriculum curriculum = courses.getCurriculum(e.getCourseId());
        Set<Long> ids = curriculum.orderedLessons().stream().map(CourseCurriculum.Lesson::id).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            throw new ConflictException("Le cours n'a encore aucune leçon : la progression n'est pas modifiée");
        }
        return enrollments.applyCurriculum(enrollmentId, curriculum.courseTitle(), ids);
    }

    /** SYNCHRONE n°2 (course-service) : les prochaines leçons qui tiennent dans le temps disponible. */
    public StudySessionResponse studySession(Long enrollmentId, int minutes) {
        if (minutes < 5 || minutes > 480) {
            throw new IllegalArgumentException("Le temps disponible doit être compris entre 5 et 480 minutes");
        }
        Enrollment e = enrollments.findById(enrollmentId);
        if (e.isAccessRevoked()) {
            throw new ConflictException("Accès suspendu : la commande de ce cours a été remboursée");
        }
        CourseCurriculum curriculum = courses.getCurriculum(e.getCourseId());
        StudySessionPlanner.Plan plan = StudySessionPlanner.plan(curriculum.orderedLessons(),
                enrollments.completedLessonIds(enrollmentId), minutes);
        return StudySessionResponse.of(e, minutes, plan);
    }

    /**
     * SYNCHRONE n°4 (course-service + marketplace-service) : risque d'abandon et rythme conseillé
     * pour chaque cours en cours, du plus urgent au moins urgent. Si un service est en panne, on répond
     * avec ce qu'on sait et un avertissement.
     */
    public List<InsightResponse> insights(Long studentId) {
        return enrollments.findByStudent(studentId).stream()
                .filter(e -> e.getStatus() == Enrollment.Status.ACTIVE)
                .map(this::insight)
                .sorted(Comparator.comparingInt(InsightResponse::riskScore).reversed())
                .toList();
    }

    private InsightResponse insight(Enrollment e) {
        LocalDateTime now = LocalDateTime.now();
        List<String> warnings = new ArrayList<>();

        Integer remainingMinutes = null;
        try {
            List<CourseCurriculum.Lesson> lessons = courses.getCurriculum(e.getCourseId()).orderedLessons();
            Set<Long> done = enrollments.completedLessonIds(e.getId());
            remainingMinutes = StudySessionPlanner.minutes(lessons.stream().filter(l -> !done.contains(l.id())).toList());
        } catch (ServiceUnavailableException | NotFoundException ex) {
            warnings.add("Temps restant inconnu : " + ex.getMessage());
        }

        Long refundDaysLeft = null;
        try {
            PurchaseCheck purchase = marketplace.checkPurchase(String.valueOf(e.getStudentId()), e.getCourseId());
            if (purchase.purchased() && purchase.paidAt() != null) {
                refundDaysLeft = Math.max(0, refundWindowDays - ChronoUnit.DAYS.between(purchase.paidAt(), now));
            }
        } catch (ServiceUnavailableException ex) {
            warnings.add("Achat non vérifié : " + ex.getMessage());
        }

        long inactive = days(e.getLastAccessAt(), now);
        DropoutRiskCalculator.Risk risk = DropoutRiskCalculator.evaluate(inactive, days(e.getEnrolledAt(), now),
                e.getProgressPercent(), refundDaysLeft != null && refundDaysLeft > 0);
        Integer daily = remainingMinutes == null ? null : DropoutRiskCalculator.dailyMinutes(remainingMinutes, targetDays);
        return new InsightResponse(e.getId(), e.getCourseId(), e.getCourseTitle(), e.getProgressPercent(), inactive,
                remainingMinutes, daily, refundDaysLeft, risk.score(), risk.level(), warnings);
    }

    private static long days(LocalDateTime from, LocalDateTime to) {
        return from == null ? 0 : ChronoUnit.DAYS.between(from, to);
    }
}
