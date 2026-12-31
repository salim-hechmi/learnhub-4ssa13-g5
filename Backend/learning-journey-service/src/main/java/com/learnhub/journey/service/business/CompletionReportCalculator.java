package com.learnhub.journey.service.business;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/** Bilan d'un cours terminé : durée, jours réellement travaillés, rythme et mention de régularité. */
public final class CompletionReportCalculator {

    private CompletionReportCalculator() {
    }

    public record Result(int lessonsCompleted, int durationDays, int activeDays, double lessonsPerActiveDay, String mention) {
    }

    public static Result compute(LocalDateTime enrolledAt, LocalDateTime completedAt, List<LocalDateTime> lessonDates) {
        // +1 : un cours commencé et fini le même jour a duré 1 jour, pas 0
        int duration = (int) Math.max(1, ChronoUnit.DAYS.between(enrolledAt.toLocalDate(), completedAt.toLocalDate()) + 1);
        long active = Math.max(1, lessonDates.stream().filter(Objects::nonNull).map(LocalDateTime::toLocalDate)
                .distinct().count());
        double pace = Math.round(10.0 * lessonDates.size() / active) / 10.0;
        double regularity = (double) active / duration;
        String mention = regularity >= 0.5 ? "TRES_REGULIER" : regularity >= 0.2 ? "REGULIER" : "A_SON_RYTHME";
        return new Result(lessonDates.size(), duration, (int) active, pace, mention);
    }
}
