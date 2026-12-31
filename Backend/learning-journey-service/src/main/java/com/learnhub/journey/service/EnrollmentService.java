package com.learnhub.journey.service;

import com.learnhub.journey.dto.EnrollmentRequest;
import com.learnhub.journey.dto.ProgressResponse;
import com.learnhub.journey.dto.SyncResponse;
import com.learnhub.journey.entity.CompletionReport;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.entity.LessonProgress;
import com.learnhub.journey.exception.ConflictException;
import com.learnhub.journey.exception.NotFoundException;
import com.learnhub.journey.messaging.EnrollmentCompletedEvent;
import com.learnhub.journey.repository.CompletionReportRepository;
import com.learnhub.journey.repository.EnrollmentRepository;
import com.learnhub.journey.repository.LessonProgressRepository;
import com.learnhub.journey.service.business.CompletionReportCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Règles métier et accès à la base. Cette classe n'appelle jamais un autre microservice :
 * une transaction SQL ne doit pas rester ouverte pendant un appel réseau
 * (voir {@link CourseAccessService} et {@link StudyPlanningService}).
 */
@Service
@RequiredArgsConstructor
public class EnrollmentService {

    public enum PaymentOutcome { CREATED, REACTIVATED, ALREADY_ENROLLED, REPLAYED_AFTER_REFUND }

    private final EnrollmentRepository repo;
    private final LessonProgressRepository lessonRepo;
    private final CompletionReportRepository reportRepo;
    private final ApplicationEventPublisher events;

    // ---------- CRUD ----------

    @Transactional
    public Enrollment create(EnrollmentRequest r) {
        Optional<Enrollment> existing = repo.findByStudentIdAndCourseId(r.studentId(), r.courseId());
        if (existing.isPresent()) {
            Enrollment e = existing.get();
            // Inscription créée automatiquement au paiement, mais encore sans programme : on la complète
            boolean awaitingProgram = !e.isAccessRevoked() && e.getOrderId() != null
                    && e.getTotalLessons() == 0 && r.totalLessons() > 0;
            if (!awaitingProgram) {
                throw new ConflictException("Étudiant déjà inscrit à ce cours");
            }
            e.setTotalLessons(r.totalLessons());
            if (r.courseTitle() != null) e.setCourseTitle(r.courseTitle());
            if (r.studentName() != null) e.setStudentName(r.studentName());
            return repo.save(e);
        }
        Enrollment e = new Enrollment();
        e.setStudentId(r.studentId());
        e.setCourseId(r.courseId());
        e.setTotalLessons(r.totalLessons());
        e.setStudentName(r.studentName());
        e.setCourseTitle(r.courseTitle());
        return repo.save(e);   // statut initial toujours ACTIVE : un client ne peut pas se déclarer COMPLETED
    }

    @Transactional(readOnly = true)
    public List<Enrollment> findAll(Enrollment.Status status) {
        return status == null ? repo.findAll() : repo.findByStatus(status);
    }

    @Transactional(readOnly = true)
    public List<Enrollment> findByStudent(Long studentId) {
        return repo.findByStudentId(studentId);
    }

    @Transactional(readOnly = true)
    public Enrollment findById(Long id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("Inscription " + id + " introuvable"));
    }

    @Transactional(readOnly = true)
    public Optional<Enrollment> find(Long studentId, Long courseId) {
        return repo.findByStudentIdAndCourseId(studentId, courseId);
    }

    @Transactional
    public Enrollment update(Long id, EnrollmentRequest r) {
        Enrollment e = findById(id);
        requireAccess(e);
        e.setTotalLessons(r.totalLessons());
        e.setStudentName(r.studentName());
        e.setCourseTitle(r.courseTitle());
        if (r.status() != null) e.setStatus(r.status());
        recompute(e);
        e.setLastAccessAt(LocalDateTime.now());
        return repo.save(e);
    }

    @Transactional
    public void delete(Long id) {
        Enrollment e = findById(id);
        reportRepo.findByEnrollmentId(id).ifPresent(reportRepo::delete);
        reportRepo.flush();   // le bilan référence l'inscription : il doit être supprimé avant elle
        repo.delete(e);
    }

    // ---------- Progression ----------

    @Transactional(readOnly = true)
    public ProgressResponse progress(Long id) {
        Enrollment e = findById(id);
        long done = lessonRepo.countByEnrollmentIdAndCompletedTrue(id);
        return new ProgressResponse(e.getId(), done, e.getTotalLessons(), e.getProgressPercent(), e.getStatus(),
                completedLessonIds(id).stream().sorted().toList());
    }

    @Transactional(readOnly = true)
    public Set<Long> completedLessonIds(Long id) {
        return lessonRepo.findByEnrollmentIdAndCompletedTrue(id).stream()
                .map(LessonProgress::getLessonId).collect(Collectors.toSet());
    }

    @Transactional
    public Enrollment completeLesson(Long id, Long lessonId) {
        Enrollment e = findById(id);
        requireAccess(e);
        if (lessonRepo.existsByEnrollmentIdAndLessonId(id, lessonId)) {
            throw new ConflictException("Leçon déjà validée");
        }
        LessonProgress lp = new LessonProgress();
        lp.setEnrollment(e);
        lp.setLessonId(lessonId);
        lp.setCompleted(true);
        lp.setCompletedAt(LocalDateTime.now());
        lessonRepo.save(lp);
        e.setLastAccessAt(LocalDateTime.now());
        recompute(e);
        return repo.save(e);
    }

    @Transactional(readOnly = true)
    public void check(Long studentId, Long courseId) {
        if (!repo.existsByStudentIdAndCourseIdAndSuspensionReasonIsNull(studentId, courseId)) {
            throw new NotFoundException("Aucune inscription active");
        }
    }

    /**
     * Réaligne l'inscription sur le programme actuel du cours. Les validations de leçons supprimées
     * par le formateur sont retirées ; un cours terminé est rouvert si des leçons ont été ajoutées.
     */
    @Transactional
    public SyncResponse applyCurriculum(Long id, String title, Set<Long> curriculumLessonIds) {
        Enrollment e = findById(id);
        requireAccess(e);
        int before = e.getTotalLessons();
        int percentBefore = e.getProgressPercent();
        boolean wasCompleted = e.getStatus() == Enrollment.Status.COMPLETED;

        List<LessonProgress> obsolete = lessonRepo.findByEnrollmentIdAndCompletedTrue(id).stream()
                .filter(lp -> !curriculumLessonIds.contains(lp.getLessonId())).toList();
        lessonRepo.deleteAll(obsolete);
        lessonRepo.flush();

        e.setCourseTitle(title);
        e.setTotalLessons(curriculumLessonIds.size());
        recompute(e);
        repo.save(e);
        return new SyncResponse(e.getId(), before, e.getTotalLessons(), obsolete.size(), percentBefore,
                e.getProgressPercent(), wasCompleted && e.getStatus() == Enrollment.Status.ACTIVE, e.getStatus());
    }

    // ---------- Accès accordé / retiré selon les achats ----------

    /** Ouvre l'accès après un achat. Rejouable sans effet : RabbitMQ peut livrer deux fois le même message. */
    @Transactional
    public PaymentOutcome activateAfterPayment(Long studentId, Long courseId, Long orderId, String title, int totalLessons) {
        Optional<Enrollment> existing = repo.findByStudentIdAndCourseId(studentId, courseId);
        if (existing.isEmpty()) {
            open(studentId, null, courseId, title, totalLessons, orderId);
            return PaymentOutcome.CREATED;
        }
        Enrollment e = existing.get();
        if (!e.isAccessRevoked()) {
            if (e.getOrderId() == null) e.setOrderId(orderId);
            if (e.getTotalLessons() == 0) e.setTotalLessons(totalLessons);
            repo.save(e);
            return PaymentOutcome.ALREADY_ENROLLED;
        }
        if (orderId != null && orderId.equals(e.getOrderId())) {
            return PaymentOutcome.REPLAYED_AFTER_REFUND;   // vieux message : cette commande a été remboursée
        }
        e.setSuspensionReason(null);
        e.setOrderId(orderId);
        e.setStatus(Enrollment.Status.ACTIVE);
        recompute(e);
        repo.save(e);
        return PaymentOutcome.REACTIVATED;
    }

    @Transactional
    public Enrollment open(Long studentId, String studentName, Long courseId, String title, int totalLessons, Long orderId) {
        Enrollment e = new Enrollment();
        e.setStudentId(studentId);
        e.setStudentName(studentName);
        e.setCourseId(courseId);
        e.setCourseTitle(title);
        e.setTotalLessons(totalLessons);
        e.setOrderId(orderId);
        return repo.save(e);
    }

    /** Retire l'accès après un remboursement. La progression est gardée en cas de rachat. */
    @Transactional
    public boolean suspendAfterRefund(Long studentId, Long courseId, Long orderId) {
        Optional<Enrollment> existing = repo.findByStudentIdAndCourseId(studentId, courseId);
        if (existing.isEmpty()) {
            return false;
        }
        Enrollment e = existing.get();
        boolean otherOrder = e.getOrderId() != null && !e.getOrderId().equals(orderId);
        if (e.isAccessRevoked() || otherOrder) {
            return false;
        }
        e.setOrderId(orderId);
        e.setSuspensionReason(Enrollment.REFUNDED);
        e.setStatus(Enrollment.Status.PAUSED);
        repo.save(e);
        return true;
    }

    // ---------- Bilan de fin de parcours ----------

    @Transactional
    public CompletionReport saveCompletionReport(Long enrollmentId, Integer totalStudyMinutes) {
        Enrollment e = findById(enrollmentId);
        List<LocalDateTime> dates = lessonRepo.findByEnrollmentIdAndCompletedTrue(enrollmentId).stream()
                .map(LessonProgress::getCompletedAt).toList();
        LocalDateTime completedAt = e.getCompletedAt() == null ? LocalDateTime.now() : e.getCompletedAt();
        CompletionReportCalculator.Result r = CompletionReportCalculator.compute(e.getEnrolledAt(), completedAt, dates);

        CompletionReport report = reportRepo.findByEnrollmentId(enrollmentId).orElseGet(CompletionReport::new);
        report.setEnrollment(e);
        report.setCompletedAt(completedAt);
        report.setLessonsCompleted(r.lessonsCompleted());
        report.setDurationDays(r.durationDays());
        report.setActiveDays(r.activeDays());
        report.setLessonsPerActiveDay(r.lessonsPerActiveDay());
        report.setTotalStudyMinutes(totalStudyMinutes);
        report.setMention(r.mention());
        report.setGeneratedAt(LocalDateTime.now());
        return reportRepo.save(report);
    }

    @Transactional(readOnly = true)
    public CompletionReport completionReport(Long enrollmentId) {
        return reportRepo.findByEnrollmentId(enrollmentId).orElseThrow(() -> new NotFoundException(
                "Pas encore de bilan : le cours n'est pas terminé, ou le bilan est en cours de calcul"));
    }

    // ---------- Règles internes ----------

    private static void requireAccess(Enrollment e) {
        if (e.isAccessRevoked()) {
            throw new ConflictException("Accès suspendu : la commande de ce cours a été remboursée");
        }
    }

    private void recompute(Enrollment e) {
        long done = lessonRepo.countByEnrollmentIdAndCompletedTrue(e.getId());
        int total = e.getTotalLessons();
        int percent = total == 0 ? 0 : (int) Math.min(100, done * 100 / total);
        e.setProgressPercent(percent);
        if (percent == 100) {
            boolean justCompleted = e.getCompletedAt() == null;
            e.setStatus(Enrollment.Status.COMPLETED);
            if (justCompleted) {
                e.setCompletedAt(LocalDateTime.now());
                // Envoyé à RabbitMQ seulement après le COMMIT (voir JourneyEventPublisher)
                events.publishEvent(new EnrollmentCompletedEvent(e.getId(), e.getStudentId(), e.getCourseId(),
                        e.getCourseTitle(), e.getCompletedAt()));
            }
        } else {
            e.setCompletedAt(null);
            if (total > 0 && e.getStatus() == Enrollment.Status.COMPLETED) {
                e.setStatus(Enrollment.Status.ACTIVE);
            }
        }
    }
}
