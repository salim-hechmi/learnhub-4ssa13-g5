package com.learnhub.course;

import com.learnhub.course.messaging.CourseEventPublisher;
import com.learnhub.course.model.Category;
import com.learnhub.course.model.Chapter;
import com.learnhub.course.model.Course;
import com.learnhub.course.model.Lesson;
import com.learnhub.course.repository.CourseQualityReportRepository;
import com.learnhub.course.repository.CourseRepository;
import com.learnhub.course.service.business.CourseQualityService;
import com.learnhub.course.service.business.CourseQualityService.Evaluation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Règles de l'audit qualité (logique pure, sans base ni broker). */
class QualityEvaluationTest {

    private final CourseQualityService service = new CourseQualityService(
            mock(CourseRepository.class), mock(CourseQualityReportRepository.class), mock(CourseEventPublisher.class));

    private Lesson lesson(int min, boolean free) {
        return Lesson.builder().title("L").durationMin(min).isFreePreview(free).contentUrl("http://x/v.mp4").build();
    }

    private Chapter chapter(Lesson... lessons) {
        Chapter c = Chapter.builder().title("C").lessons(new ArrayList<>(List.of(lessons))).build();
        return c;
    }

    private Course course(BigDecimal price, Chapter... chapters) {
        return Course.builder().title("T").price(price)
                .description("Une description suffisamment longue pour dépasser largement les cinquante caractères requis.")
                .category(Category.builder().name("Cat").build())
                .chapters(new ArrayList<>(List.of(chapters))).build();
    }

    @Test
    void completeCourseGetsGradeA() {
        Evaluation ev = service.evaluate(course(new BigDecimal("50"),
                chapter(lesson(15, true), lesson(15, false), lesson(15, false)),
                chapter(lesson(15, false), lesson(15, false))));
        assertEquals(100, ev.score());
        assertEquals("A", ev.grade());
        assertTrue(ev.issues().isEmpty());
    }

    @Test
    void emptyCourseIsCritical() {
        Evaluation ev = service.evaluate(course(new BigDecimal("50")));
        assertEquals(60, ev.score());
        assertTrue(ev.issues().stream().anyMatch(s -> s.startsWith("CRITIQUE")));
    }

    @Test
    void paidCourseWithoutFreePreviewIsPenalised() {
        Evaluation ev = service.evaluate(course(new BigDecimal("50"),
                chapter(lesson(20, false), lesson(20, false), lesson(20, false)),
                chapter(lesson(20, false), lesson(20, false))));
        assertEquals(90, ev.score());
        assertTrue(ev.issues().get(0).contains("aperçu gratuit"));
    }

    @Test
    void freeCourseWithoutPreviewIsNotPenalised() {
        Evaluation ev = service.evaluate(course(BigDecimal.ZERO,
                chapter(lesson(20, false), lesson(20, false), lesson(20, false)),
                chapter(lesson(20, false), lesson(20, false))));
        assertEquals(100, ev.score());
    }
}
