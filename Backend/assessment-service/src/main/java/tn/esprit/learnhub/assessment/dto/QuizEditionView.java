package tn.esprit.learnhub.assessment.dto;

import java.util.List;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;

/** Quiz complet avec les bonnes réponses, réservé au formateur. */
public record QuizEditionView(Long id, Long courseId, String title, String description, int passScore, int maxAttempts,
                              int timeLimitMinutes, QuizStatus status, List<QuestionEdition> questions) {

    public record QuestionEdition(Long id, String text, int points, String topic, List<ChoiceEdition> choices) { }

    public record ChoiceEdition(Long id, String text, boolean correct) { }

    public static QuizEditionView of(Quiz q) {
        List<QuestionEdition> questions = q.getQuestions().stream()
                .map(x -> new QuestionEdition(x.getId(), x.getText(), x.getPoints(), x.getTopic(),
                        x.getChoices().stream().map(c -> new ChoiceEdition(c.getId(), c.getText(), c.isCorrect())).toList()))
                .toList();
        return new QuizEditionView(q.getId(), q.getCourseId(), q.getTitle(), q.getDescription(), q.getPassScore(),
                q.getMaxAttempts(), q.getTimeLimitMinutes(), q.getStatus(), questions);
    }
}
