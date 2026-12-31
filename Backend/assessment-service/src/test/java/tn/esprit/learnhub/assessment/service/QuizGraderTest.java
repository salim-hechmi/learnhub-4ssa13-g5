package tn.esprit.learnhub.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tn.esprit.learnhub.assessment.domain.Choice;
import tn.esprit.learnhub.assessment.domain.Question;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.dto.AttemptRequest;
import tn.esprit.learnhub.assessment.exception.BusinessException;

class QuizGraderTest {

    private final QuizGrader grader = new QuizGrader();
    private Quiz quiz;

    @BeforeEach
    void setUp() {
        quiz = new Quiz("formateur");
        quiz.describe(1L, "Quiz", null, 80, 3, 10);
        // question 1 : choix 11 correct, 12 faux ; question 2 : choix 21 et 22 corrects, 23 faux
        quiz.replaceQuestions(List.of(
                question(1, 8, choice(11, true), choice(12, false)),
                question(2, 2, choice(21, true), choice(22, true), choice(23, false))));
    }

    @Test
    void toutesLesBonnesReponsesDonnentCent() {
        QuizGrader.Result result = grader.grade(quiz, answers(Map.of(1L, Set.of(11L), 2L, Set.of(21L, 22L))));
        assertThat(result.score()).isEqualTo(100);
        assertThat(result.passed()).isTrue();
    }

    @Test
    void leSeuilExactEstReussi() {
        QuizGrader.Result result = grader.grade(quiz, answers(Map.of(1L, Set.of(11L))));
        assertThat(result.score()).isEqualTo(80);
        assertThat(result.passed()).isTrue();
    }

    @Test
    void uneReponsePartielleNeDonneAucunPoint() {
        QuizGrader.Result result = grader.grade(quiz, answers(Map.of(1L, Set.of(12L), 2L, Set.of(21L))));
        assertThat(result.score()).isZero();
        assertThat(result.passed()).isFalse();
    }

    @Test
    void refuseUnChoixOuUneQuestionInconnus() {
        assertThatThrownBy(() -> grader.grade(quiz, answers(Map.of(1L, Set.of(21L))))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> grader.grade(quiz, answers(Map.of(7L, Set.of(11L))))).isInstanceOf(BusinessException.class);
    }

    private static AttemptRequest answers(Map<Long, Set<Long>> map) {
        return new AttemptRequest(map.entrySet().stream().map(e -> new AttemptRequest.Answer(e.getKey(), e.getValue())).toList());
    }

    private static Question question(long id, int points, Choice... choices) {
        Question question = new Question("Question " + id, points, "Thème", List.of(choices));
        ReflectionTestUtils.setField(question, "id", id);
        return question;
    }

    private static Choice choice(long id, boolean correct) {
        Choice choice = new Choice("Choix " + id, correct);
        ReflectionTestUtils.setField(choice, "id", id);
        return choice;
    }
}
