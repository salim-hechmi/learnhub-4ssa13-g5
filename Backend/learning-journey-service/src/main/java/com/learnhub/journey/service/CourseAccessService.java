package com.learnhub.journey.service;

import com.learnhub.journey.client.CourseClient;
import com.learnhub.journey.client.CourseCurriculum;
import com.learnhub.journey.client.CoursePricing;
import com.learnhub.journey.client.MarketplaceClient;
import com.learnhub.journey.client.PurchaseCheck;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.exception.ConflictException;
import com.learnhub.journey.exception.NotFoundException;
import com.learnhub.journey.exception.PaymentRequiredException;
import com.learnhub.journey.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Ouverture et retrait de l'accès aux cours, en lien avec course-service et marketplace-service. */
@Slf4j
@Service
@RequiredArgsConstructor
public class CourseAccessService {

    private final CourseClient courses;
    private final MarketplaceClient marketplace;
    private final EnrollmentService enrollments;

    /**
     * SYNCHRONE n°3 (course-service + marketplace-service) : inscription contrôlée.
     * Le cours doit être publié ; s'il est payant, il doit avoir été acheté. Le titre et le nombre
     * de leçons viennent de course-service, pas du client.
     */
    public Enrollment enroll(Long studentId, String studentName, Long courseId) {
        Optional<Enrollment> existing = enrollments.find(studentId, courseId);
        if (existing.isPresent() && !existing.get().isAccessRevoked()) {
            throw new ConflictException("Étudiant déjà inscrit à ce cours");
        }
        CoursePricing pricing = courses.getPricing(courseId);
        Long orderId = requireRightToEnroll(studentId, pricing);
        CourseCurriculum curriculum = courses.getCurriculum(courseId);
        int lessons = curriculum.orderedLessons().size();
        if (existing.isPresent()) {   // accès retiré après remboursement, puis cours racheté
            EnrollmentService.PaymentOutcome outcome =
                    enrollments.activateAfterPayment(studentId, courseId, orderId, pricing.title(), lessons);
            if (outcome == EnrollmentService.PaymentOutcome.REPLAYED_AFTER_REFUND) {
                throw new ConflictException("Accès suspendu : la commande de ce cours a été remboursée");
            }
            return enrollments.findById(existing.get().getId());
        }
        return enrollments.open(studentId, studentName, courseId, pricing.title(), lessons, orderId);
    }

    /** Inscription manuelle demandée par un étudiant : mêmes conditions que l'inscription contrôlée. */
    public void requireRightToEnroll(Long studentId, Long courseId) {
        requireRightToEnroll(studentId, courses.getPricing(courseId));
    }

    /** @return la commande payée, ou null si le cours est gratuit */
    private Long requireRightToEnroll(Long studentId, CoursePricing pricing) {
        if (!pricing.isPublished()) {
            throw new ConflictException("Le cours « " + pricing.title() + " » n'est pas publié");
        }
        if (pricing.isFree()) {
            return null;
        }
        PurchaseCheck purchase = marketplace.checkPurchase(String.valueOf(studentId), pricing.id());
        if (!purchase.purchased()) {
            throw new PaymentRequiredException("Le cours « " + pricing.title() + " » est payant : achetez-le d'abord");
        }
        return purchase.orderId();
    }

    /**
     * ASYNCHRONE n°1 : un paiement vient d'être accepté. Si course-service est en panne, l'étudiant est
     * quand même inscrit (il a payé) ; le programme sera complété par la synchronisation.
     */
    public EnrollmentService.PaymentOutcome onPaymentCompleted(Long studentId, Long courseId, Long orderId) {
        String title = "Cours #" + courseId;
        int lessons = 0;
        try {
            CourseCurriculum curriculum = courses.getCurriculum(courseId);
            title = curriculum.courseTitle();
            lessons = curriculum.orderedLessons().size();
        } catch (ServiceUnavailableException | NotFoundException e) {
            log.warn("Inscription sans programme (étudiant {}, cours {}) : {}", studentId, courseId, e.getMessage());
        }
        return enrollments.activateAfterPayment(studentId, courseId, orderId, title, lessons);
    }
}
