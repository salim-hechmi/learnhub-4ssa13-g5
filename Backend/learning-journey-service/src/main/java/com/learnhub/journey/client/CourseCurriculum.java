package com.learnhub.journey.client;

import java.util.Comparator;
import java.util.List;

/** Réponse de course-service : GET /api/courses/{id}/curriculum. */
public record CourseCurriculum(Long courseId, String courseTitle, List<Chapter> chapters,
                               int totalLessons, int totalDurationMin) {

    public record Chapter(Long id, String title, Integer position, List<Lesson> lessons) {
    }

    public record Lesson(Long id, String title, Integer durationMin, Integer position) {
    }

    /** Toutes les leçons dans l'ordre pédagogique : par chapitre, puis par position. */
    public List<Lesson> orderedLessons() {
        if (chapters == null) {
            return List.of();
        }
        return chapters.stream()
                .sorted(Comparator.comparing(Chapter::position, Comparator.nullsLast(Comparator.naturalOrder())))
                .filter(c -> c.lessons() != null)
                .flatMap(c -> c.lessons().stream()
                        .sorted(Comparator.comparing(Lesson::position, Comparator.nullsLast(Comparator.naturalOrder()))))
                .toList();
    }
}
