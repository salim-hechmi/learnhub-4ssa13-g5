package tn.esprit.learnhub.assessment.dto;

import java.time.Instant;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;

public record QuizSummary(Long id, Long courseId, String title, String description, int passScore, int maxAttempts,
                          int timeLimitMinutes, QuizStatus status, Instant createdAt) {

    public static QuizSummary of(Quiz q) {
        return new QuizSummary(q.getId(), q.getCourseId(), q.getTitle(), q.getDescription(), q.getPassScore(),
                q.getMaxAttempts(), q.getTimeLimitMinutes(), q.getStatus(), q.getCreatedAt());
    }
}
