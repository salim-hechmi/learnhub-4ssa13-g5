package com.learnhub.course.service.business;

import com.learnhub.course.dto.business.BusinessDtos.QualityReportDTO;
import com.learnhub.course.exception.ResourceNotFoundException;
import com.learnhub.course.messaging.CourseEventPublisher;
import com.learnhub.course.model.Chapter;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.CourseQualityReport;
import com.learnhub.course.model.Lesson;
import com.learnhub.course.repository.CourseQualityReportRepository;
import com.learnhub.course.repository.CourseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Audit qualité du contenu pédagogique d'un cours.
 * Les règles sont pures (méthode {@link #evaluate}) : réutilisées par l'audit asynchrone (RabbitMQ)
 * et par le rapport de santé synchrone.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CourseQualityService {

    private final CourseRepository courseRepository;
    private final CourseQualityReportRepository reportRepository;
    private final CourseEventPublisher eventPublisher;

    @Value("${course.business.quality-warning-score:60}")
    private int warningScore;

    /** Résultat brut d'une évaluation. */
    public record Evaluation(int score, String grade, int chaptersCount, int lessonsCount,
                             int totalDurationMin, int freePreviewCount, List<String> issues) {
    }

    /** Calcule le score (0-100) et les problèmes détectés. À appeler dans une transaction (collections LAZY). */
    @Transactional(readOnly = true)
    public Evaluation evaluate(Course course) {
        List<String> issues = new ArrayList<>();
        int score = 100;

        List<Chapter> chapters = course.getChapters();
        int lessonsCount = 0;
        int duration = 0;
        int freePreview = 0;
        int missingUrl = 0;
        int emptyChapters = 0;
        for (Chapter chapter : chapters) {
            List<Lesson> lessons = chapter.getLessons();
            if (lessons.isEmpty()) {
                emptyChapters++;
            }
            for (Lesson lesson : lessons) {
                lessonsCount++;
                duration += lesson.getDurationMin() == null ? 0 : lesson.getDurationMin();
                if (Boolean.TRUE.equals(lesson.getIsFreePreview())) {
                    freePreview++;
                }
                if (lesson.getContentUrl() == null || lesson.getContentUrl().isBlank()) {
                    missingUrl++;
                }
            }
        }

        if (course.getDescription() == null || course.getDescription().trim().length() < 50) {
            score -= 10;
            issues.add("Description trop courte (moins de 50 caractères)");
        }
        if (course.getCategory() == null) {
            score -= 5;
            issues.add("Aucune catégorie : le cours est difficile à trouver dans le catalogue");
        }
        if (chapters.isEmpty()) {
            score -= 40;
            issues.add("CRITIQUE : le cours ne contient aucun chapitre");
        } else if (chapters.size() < 2) {
            score -= 20;
            issues.add("Un seul chapitre : structurer le cours en au moins 2 chapitres");
        }
        if (emptyChapters > 0) {
            score -= Math.min(30, emptyChapters * 10);
            issues.add(emptyChapters + " chapitre(s) sans aucune leçon");
        }
        if (!chapters.isEmpty() && lessonsCount < 5) {
            score -= 15;
            issues.add("Seulement " + lessonsCount + " leçon(s) : un cours devrait en proposer au moins 5");
        }
        boolean paid = course.getPrice() != null && course.getPrice().compareTo(BigDecimal.ZERO) > 0;
        if (paid && lessonsCount > 0 && freePreview == 0) {
            score -= 10;
            issues.add("Cours payant sans leçon en aperçu gratuit : les étudiants ne peuvent pas tester le contenu");
        }
        if (lessonsCount > 0 && duration < 30) {
            score -= 10;
            issues.add("Durée totale de " + duration + " min : contenu jugé trop léger (minimum 30 min)");
        }
        if (missingUrl > 0) {
            score -= Math.min(20, missingUrl * 5);
            issues.add(missingUrl + " leçon(s) sans URL de contenu");
        }

        score = Math.max(0, score);
        String grade = score >= 85 ? "A" : score >= 70 ? "B" : score >= 55 ? "C" : "D";
        return new Evaluation(score, grade, chapters.size(), lessonsCount, duration, freePreview, issues);
    }

    /** Audit complet : évalue, enregistre (upsert) et émet un événement d'avertissement si le score est bas. */
    @Transactional
    public QualityReportDTO audit(Integer courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable avec l'id: " + courseId));
        Evaluation ev = evaluate(course);

        CourseQualityReport report = reportRepository.findByCourseId(courseId)
                .orElseGet(() -> CourseQualityReport.builder().courseId(courseId).build());
        report.setScore(ev.score());
        report.setGrade(ev.grade());
        report.setChaptersCount(ev.chaptersCount());
        report.setLessonsCount(ev.lessonsCount());
        report.setTotalDurationMin(ev.totalDurationMin());
        report.setFreePreviewCount(ev.freePreviewCount());
        report.getIssues().clear();
        report.getIssues().addAll(ev.issues());
        report.setGeneratedAt(LocalDateTime.now());
        reportRepository.save(report);

        log.info("Audit qualité du cours {} : score={} grade={} ({} problème(s))",
                courseId, ev.score(), ev.grade(), ev.issues().size());

        if (ev.score() < warningScore) {
            eventPublisher.publishEvent("course.quality.warning", "CourseQualityWarning", Map.of(
                    "courseId", courseId,
                    "courseTitle", course.getTitle(),
                    "instructorId", course.getInstructorId() == null ? "" : course.getInstructorId(),
                    "score", ev.score(),
                    "issues", ev.issues()));
        }
        return toDto(report);
    }

    @Transactional(readOnly = true)
    public QualityReportDTO getReport(Integer courseId) {
        return reportRepository.findByCourseId(courseId)
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucun rapport qualité pour le cours " + courseId
                                + " (le cours n'a pas encore été publié, ou l'audit asynchrone est en attente)"));
    }

    private QualityReportDTO toDto(CourseQualityReport r) {
        return new QualityReportDTO(r.getCourseId(), r.getScore(), r.getGrade(), r.getChaptersCount(),
                r.getLessonsCount(), r.getTotalDurationMin(), r.getFreePreviewCount(),
                List.copyOf(r.getIssues()), r.getGeneratedAt());
    }
}
