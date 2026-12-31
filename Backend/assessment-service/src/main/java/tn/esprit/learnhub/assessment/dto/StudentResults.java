package tn.esprit.learnhub.assessment.dto;

import java.util.List;

/** Résumé consommé par AI Coach pour construire un plan d'étude. */
public record StudentResults(String studentId, int attempts, int passedQuizzes, double averageScore, List<QuizResult> quizzes) {

    public record QuizResult(Long quizId, Long courseId, String title, int bestScore, boolean passed, List<String> topicsToReview) { }
}
