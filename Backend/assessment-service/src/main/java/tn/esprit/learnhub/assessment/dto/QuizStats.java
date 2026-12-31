package tn.esprit.learnhub.assessment.dto;

import java.util.List;

public record QuizStats(Long quizId, String title, long attempts, long students, double averageScore, double passRate,
                        List<QuestionStat> questions) {

    /** Taux de réussite par question, de la plus difficile à la plus facile. */
    public record QuestionStat(Long questionId, String text, long answers, double successRate) { }
}
