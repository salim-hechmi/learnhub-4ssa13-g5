package com.learnhub.course.service.business;

import com.learnhub.course.client.ExternalCall;
import com.learnhub.course.client.MarketplaceClient;
import com.learnhub.course.client.dto.ExternalDtos.PurchaseCheck;
import com.learnhub.course.dto.ChapterResponseDTO;
import com.learnhub.course.dto.CourseCurriculumDTO;
import com.learnhub.course.dto.LessonResponseDTO;
import com.learnhub.course.dto.business.BusinessDtos.CourseAccessDTO;
import com.learnhub.course.exception.ResourceNotFoundException;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.CourseStatus;
import com.learnhub.course.repository.CourseRepository;
import com.learnhub.course.service.CourseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * SYNCHRONE #1 (course-service -> marketplace-service) : contrôle d'accès au contenu d'un cours.
 * <p>
 * Règles : l'instructeur propriétaire et les cours gratuits ont accès à tout ; pour un cours payant, on
 * interroge le marketplace (OpenFeign) pour savoir si l'étudiant a une commande PAYÉE. Sans achat on ne
 * renvoie que les leçons en "aperçu gratuit" (les autres leçons, et donc leurs URLs, sont masquées).
 * Si le marketplace est injoignable on ne donne JAMAIS l'accès par défaut (fail-closed) : aperçu seulement.
 */
@Service
@RequiredArgsConstructor
public class CourseAccessService {

    private final CourseRepository courseRepository;
    private final CourseService courseService;
    private final MarketplaceClient marketplaceClient;

    @Transactional(readOnly = true)
    public CourseAccessDTO checkAccess(Integer courseId, String studentId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'id: " + courseId));
        CourseCurriculumDTO full = courseService.getCourseCurriculum(courseId);
        boolean owner = studentId.equals(course.getInstructorId());

        if (course.getStatus() != CourseStatus.PUBLISHED && !owner) {
            return denied(course, studentId, "COURSE_NOT_PUBLISHED",
                    "Ce cours n'est pas (ou plus) publié : aucun contenu n'est accessible.", 0, null);
        }
        if (owner) {
            return granted(course, studentId, "INSTRUCTOR_OWNER", "Vous êtes l'instructeur de ce cours.", null, full);
        }
        boolean free = course.getPrice() == null || course.getPrice().compareTo(BigDecimal.ZERO) <= 0;
        if (free) {
            return granted(course, studentId, "FREE_COURSE", "Cours gratuit : accès libre.", null, full);
        }

        Optional<PurchaseCheck> check = ExternalCall.tryCall("marketplace-service",
                () -> marketplaceClient.checkPurchase(studentId, courseId.longValue()));
        if (check.isPresent() && check.get().purchased()) {
            return granted(course, studentId, "PURCHASED", "Cours acheté : accès complet.", check.get(), full);
        }
        CourseCurriculumDTO preview = previewOnly(full);
        int locked = full.getTotalLessons() - preview.getTotalLessons();
        if (check.isEmpty()) {
            return denied(course, studentId, "MARKETPLACE_UNAVAILABLE",
                    "Le service d'achat est momentanément indisponible : seuls les aperçus gratuits sont affichés.",
                    locked, preview);
        }
        return denied(course, studentId, "NOT_PURCHASED",
                "Cours non acheté : achetez-le sur le marketplace pour débloquer " + locked + " leçon(s).",
                locked, preview);
    }

    private CourseAccessDTO granted(Course c, String studentId, String reason, String msg,
                                    PurchaseCheck purchase, CourseCurriculumDTO curriculum) {
        return new CourseAccessDTO(c.getId(), c.getTitle(), studentId, true, reason, msg,
                purchase == null ? null : purchase.orderId(), purchase == null ? null : purchase.paidAt(), 0, curriculum);
    }

    private CourseAccessDTO denied(Course c, String studentId, String reason, String msg,
                                   int locked, CourseCurriculumDTO curriculum) {
        return new CourseAccessDTO(c.getId(), c.getTitle(), studentId, false, reason, msg, null, null, locked, curriculum);
    }

    /** Ne conserve que les leçons en aperçu gratuit (et supprime les chapitres devenus vides). */
    private CourseCurriculumDTO previewOnly(CourseCurriculumDTO full) {
        List<ChapterResponseDTO> chapters = full.getChapters().stream()
                .map(ch -> ChapterResponseDTO.builder()
                        .id(ch.getId()).title(ch.getTitle()).position(ch.getPosition()).courseId(ch.getCourseId())
                        .lessons(ch.getLessons().stream()
                                .filter(l -> Boolean.TRUE.equals(l.getIsFreePreview()))
                                .toList())
                        .build())
                .filter(ch -> !ch.getLessons().isEmpty())
                .toList();
        int lessons = chapters.stream().mapToInt(ch -> ch.getLessons().size()).sum();
        int duration = chapters.stream().flatMap(ch -> ch.getLessons().stream())
                .mapToInt((LessonResponseDTO l) -> l.getDurationMin() == null ? 0 : l.getDurationMin()).sum();
        return CourseCurriculumDTO.builder()
                .courseId(full.getCourseId()).courseTitle(full.getCourseTitle())
                .chapters(chapters).totalLessons(lessons).totalDurationMin(duration).build();
    }
}
