package tn.esprit.learnhub.assessment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import tn.esprit.learnhub.assessment.domain.Attempt;
import tn.esprit.learnhub.assessment.domain.Quiz;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AttemptResponse(Long id, Long quizId, Long courseId, String quizTitle, String studentId, String studentName,
                              int attemptNumber, int score, int passScore, boolean passed, Instant submittedAt,
                              CertificateResponse certificate, List<Correction> corrections, List<String> topicsToReview) {

    public record Correction(Long questionId, String question, boolean correct) { }

    /** Version courte pour les listes. */
    public static AttemptResponse summary(Attempt a) {
        return build(a, null, null);
    }

    /** Version détaillée : dit quelles questions sont fausses, sans donner la bonne réponse. */
    public static AttemptResponse detailed(Attempt a) {
        List<Correction> corrections = a.getAnswers().stream()
                .map(x -> new Correction(x.getQuestion().getId(), x.getQuestion().getText(), x.isCorrect())).toList();
        List<String> topics = a.getAnswers().stream().filter(x -> !x.isCorrect())
                .map(x -> x.getQuestion().getTopic()).filter(t -> t != null && !t.isBlank()).distinct().toList();
        return build(a, corrections, topics);
    }

    private static AttemptResponse build(Attempt a, List<Correction> corrections, List<String> topics) {
        Quiz q = a.getQuiz();
        return new AttemptResponse(a.getId(), q.getId(), q.getCourseId(), q.getTitle(), a.getStudentId(), a.getStudentName(),
                a.getAttemptNumber(), a.getScore(), q.getPassScore(), a.isPassed(), a.getSubmittedAt(),
                a.getCertificate() == null ? null : CertificateResponse.of(a.getCertificate()), corrections, topics);
    }
}
