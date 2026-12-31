package com.learnhub.journey.service.business;

import com.learnhub.journey.client.CourseCurriculum.Lesson;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Calculs métier purs : aucun contexte Spring, aucune base. */
class BusinessRulesTest {

    private static final List<Lesson> LESSONS = List.of(
            new Lesson(1L, "Intro", 10, 1), new Lesson(2L, "Eureka", 20, 2),
            new Lesson(3L, "Gateway", 40, 3), new Lesson(4L, "Sans durée", null, 4));

    @Test
    void sessionSkipsCompletedLessonsAndKeepsTheTeachingOrder() {
        var plan = StudySessionPlanner.plan(LESSONS, Set.of(1L), 35);
        assertEquals(List.of(2L), plan.lessons().stream().map(Lesson::id).toList());   // 3 trop longue, 4 non avancée
        assertEquals(20, plan.plannedMinutes());
        assertEquals(3, plan.remainingLessons());
        assertEquals(70, plan.remainingMinutes());
        assertFalse(plan.partial());
    }

    @Test
    void sessionProposesToStartALessonLongerThanTheAvailableTime() {
        var plan = StudySessionPlanner.plan(LESSONS, Set.of(1L, 2L), 15);
        assertTrue(plan.partial());
        assertEquals(3L, plan.lessons().get(0).id());
        assertEquals(15, plan.plannedMinutes());
    }

    @Test
    void sessionIsEmptyWhenTheCourseIsFinished() {
        var plan = StudySessionPlanner.plan(LESSONS, Set.of(1L, 2L, 3L, 4L), 60);
        assertTrue(plan.lessons().isEmpty());
        assertFalse(plan.partial());
    }

    @Test
    void riskGrowsWithInactivityAndLowProgress() {
        assertEquals(DropoutRiskCalculator.Level.FAIBLE, DropoutRiskCalculator.evaluate(1, 5, 50, false).level());
        assertEquals(15, DropoutRiskCalculator.evaluate(0, 1, 0, true).score());
        var high = DropoutRiskCalculator.evaluate(30, 40, 5, false);
        assertEquals(85, high.score());
        assertEquals(DropoutRiskCalculator.Level.ELEVE, high.level());
        assertEquals(8, DropoutRiskCalculator.dailyMinutes(100, 14));
    }

    @Test
    void reportCountsDistinctStudyDays() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 9, 0);
        var r = CompletionReportCalculator.compute(start, start.plusDays(3),
                List.of(start, start.plusHours(1), start.plusDays(3)));
        assertEquals(4, r.durationDays());
        assertEquals(2, r.activeDays());
        assertEquals(1.5, r.lessonsPerActiveDay());
        assertEquals("TRES_REGULIER", r.mention());
    }
}
