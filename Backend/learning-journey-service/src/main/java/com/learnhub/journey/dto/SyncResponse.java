package com.learnhub.journey.dto;

import com.learnhub.journey.entity.Enrollment;

/** Résultat de la synchronisation avec le programme du cours. */
public record SyncResponse(
        Long enrollmentId,
        int lessonsBefore,
        int lessonsAfter,
        int obsoleteCompletionsRemoved,
        int progressBefore,
        int progressAfter,
        boolean reopened,
        Enrollment.Status status) {
}
