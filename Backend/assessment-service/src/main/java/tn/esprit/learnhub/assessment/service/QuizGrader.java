package tn.esprit.learnhub.assessment.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.domain.Question;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.dto.AttemptRequest;
import tn.esprit.learnhub.assessment.exception.BusinessException;

/** Calcul du score, sans base ni réseau : facile à tester. */
@Component
public class QuizGrader {

    public record Result(int score, boolean passed, Map<Question, Boolean> corrections) { }

    public Result grade(Quiz quiz, AttemptRequest request) {
        Map<Long, Set<Long>> answers = new LinkedHashMap<>();
        for (AttemptRequest.Answer a : request.answers()) {
            if (answers.put(a.questionId(), a.choiceIds()) != null) {
                throw BusinessException.badRequest("La question " + a.questionId() + " a été envoyée deux fois.");
            }
        }

        Map<Question, Boolean> corrections = new LinkedHashMap<>();
        int earned = 0;
        int total = 0;
        for (Question question : quiz.getQuestions()) {
            // Une question sans réponse vaut zéro point
            Set<Long> chosen = answers.containsKey(question.getId()) ? answers.remove(question.getId()) : Set.of();
            if (!question.choiceIds().containsAll(chosen)) {
                throw BusinessException.badRequest("Un choix envoyé n'appartient pas à la question " + question.getId() + ".");
            }
            // Tout ou rien : exactement les bonnes réponses
            boolean correct = question.correctChoiceIds().equals(chosen);
            corrections.put(question, correct);
            total += question.getPoints();
            earned += correct ? question.getPoints() : 0;
        }
        if (!answers.isEmpty()) {
            throw BusinessException.badRequest("Ces questions n'appartiennent pas au quiz : " + answers.keySet());
        }
        // Division entière : 79,9 % donne 79 et ne passe pas un seuil de 80
        int score = total == 0 ? 0 : earned * 100 / total;
        return new Result(score, score >= quiz.getPassScore(), corrections);
    }
}
