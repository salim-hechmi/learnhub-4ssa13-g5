package tn.esprit.learnhub.marketplace.dto.response;

/**
 * Contrat (partiel) de GET /api/courses/{id}/curriculum exposé par course-service :
 * seuls les totaux sont utiles au Marketplace (bibliothèque de l'étudiant, remboursement au prorata).
 */
public record CourseCurriculumResponse(
        Long courseId,
        String courseTitle,
        int totalLessons,
        int totalDurationMin
) {
}
