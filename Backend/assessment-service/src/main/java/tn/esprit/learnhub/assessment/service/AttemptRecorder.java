package tn.esprit.learnhub.assessment.service;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.domain.Attempt;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.dto.AttemptRequest;
import tn.esprit.learnhub.assessment.dto.AttemptResponse;
import tn.esprit.learnhub.assessment.exception.BusinessException;
import tn.esprit.learnhub.assessment.repository.AttemptRepository;
import tn.esprit.learnhub.assessment.repository.CertificateRepository;
import tn.esprit.learnhub.assessment.repository.QuizRepository;
import tn.esprit.learnhub.assessment.security.CurrentUser;

/** Tentative, certificat et événement sont enregistrés ensemble : tout réussit ou rien n'est gardé. */
@Service
public class AttemptRecorder {

    private final QuizRepository quizzes;
    private final AttemptRepository attempts;
    private final CertificateRepository certificates;
    private final QuizGrader grader;
    private final CertificateIssuer issuer;

    public AttemptRecorder(QuizRepository quizzes, AttemptRepository attempts, CertificateRepository certificates,
                           QuizGrader grader, CertificateIssuer issuer) {
        this.quizzes = quizzes;
        this.attempts = attempts;
        this.certificates = certificates;
        this.grader = grader;
        this.issuer = issuer;
    }

    @Transactional
    public AttemptResponse record(Long quizId, AttemptRequest request, CurrentUser user) {
        Quiz quiz = quizzes.findById(quizId).orElseThrow(() -> BusinessException.notFound("Quiz introuvable."));
        if (certificates.existsByStudentIdAndQuizId(user.id(), quizId)) {
            throw BusinessException.conflict("Vous avez déjà obtenu le certificat de ce quiz.");
        }
        int previous = attempts.countByQuizIdAndStudentId(quizId, user.id());
        if (previous >= quiz.getMaxAttempts()) {
            throw BusinessException.conflict("Nombre maximum de tentatives atteint (" + quiz.getMaxAttempts() + ").");
        }

        QuizGrader.Result result = grader.grade(quiz, request);
        Attempt attempt = new Attempt(quiz, user.id(), user.name(), previous + 1, result.score(), result.passed(), Instant.now());
        result.corrections().forEach(attempt::addAnswer);
        attempts.save(attempt);
        if (result.passed()) {
            issuer.issue(attempt);
        }
        return AttemptResponse.detailed(attempt);
    }
}
