package com.learnhub.journey.dto;

import com.learnhub.journey.client.CourseCurriculum;
import com.learnhub.journey.entity.Enrollment;
import com.learnhub.journey.service.business.StudySessionPlanner;

import java.util.List;

/** Séance d'étude proposée pour le temps disponible. */
public record StudySessionResponse(
        Long enrollmentId,
        String courseTitle,
        int availableMinutes,
        int plannedMinutes,
        boolean partialLesson,
        List<CourseCurriculum.Lesson> lessons,
        int remainingLessons,
        int remainingMinutes) {

    public static StudySessionResponse of(Enrollment e, int available, StudySessionPlanner.Plan p) {
        return new StudySessionResponse(e.getId(), e.getCourseTitle(), available, p.plannedMinutes(), p.partial(),
                p.lessons(), p.remainingLessons(), p.remainingMinutes());
    }
}
