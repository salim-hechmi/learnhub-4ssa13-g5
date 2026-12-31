package tn.esprit.learnhub.assessment.dto;

import java.util.List;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;

/** Quiz tel que l'étudiant le voit : la bonne réponse n'existe pas dans ce DTO. */
public record QuizView(Long id, Long courseId, String title, String description, int passScore, int maxAttempts,
                       int timeLimitMinutes, QuizStatus status, List<QuestionView> questions) {

    public record QuestionView(Long id, String text, int points, String topic, boolean multiple, List<ChoiceView> choices) { }

    public record ChoiceView(Long id, String text) { }

    public static QuizView of(Quiz q) {
        List<QuestionView> questions = q.getQuestions().stream()
                .map(x -> new QuestionView(x.getId(), x.getText(), x.getPoints(), x.getTopic(), x.correctChoiceIds().size() > 1,
                        x.getChoices().stream().map(c -> new ChoiceView(c.getId(), c.getText())).toList()))
                .toList();
        return new QuizView(q.getId(), q.getCourseId(), q.getTitle(), q.getDescription(), q.getPassScore(),
                q.getMaxAttempts(), q.getTimeLimitMinutes(), q.getStatus(), questions);
    }
}
