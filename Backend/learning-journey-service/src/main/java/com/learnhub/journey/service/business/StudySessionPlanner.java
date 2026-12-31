package com.learnhub.journey.service.business;

import com.learnhub.journey.client.CourseCurriculum.Lesson;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Compose une séance d'étude : les prochaines leçons non terminées qui tiennent dans le temps disponible.
 * L'ordre pédagogique est respecté : on s'arrête à la première leçon trop longue, sans la sauter.
 */
public final class StudySessionPlanner {

    /** Durée supposée d'une leçon dont le formateur n'a pas renseigné la durée. */
    public static final int DEFAULT_MINUTES = 10;

    private StudySessionPlanner() {
    }

    /**
     * @param partial vrai si même la première leçon dépasse le temps disponible : elle est à commencer seulement
     */
    public record Plan(List<Lesson> lessons, int plannedMinutes, boolean partial,
                       int remainingLessons, int remainingMinutes) {
    }

    public static Plan plan(List<Lesson> curriculum, Set<Long> completedIds, int availableMinutes) {
        List<Lesson> remaining = curriculum.stream().filter(l -> !completedIds.contains(l.id())).toList();
        int remainingMinutes = minutes(remaining);
        List<Lesson> selected = new ArrayList<>();
        int used = 0;
        for (Lesson lesson : remaining) {
            if (used + minutes(lesson) > availableMinutes) {
                break;
            }
            selected.add(lesson);
            used += minutes(lesson);
        }
        if (selected.isEmpty() && !remaining.isEmpty()) {
            return new Plan(List.of(remaining.get(0)), availableMinutes, true, remaining.size(), remainingMinutes);
        }
        return new Plan(List.copyOf(selected), used, false, remaining.size(), remainingMinutes);
    }

    public static int minutes(List<Lesson> lessons) {
        return lessons.stream().mapToInt(StudySessionPlanner::minutes).sum();
    }

    private static int minutes(Lesson lesson) {
        return lesson.durationMin() == null || lesson.durationMin() <= 0 ? DEFAULT_MINUTES : lesson.durationMin();
    }
}
