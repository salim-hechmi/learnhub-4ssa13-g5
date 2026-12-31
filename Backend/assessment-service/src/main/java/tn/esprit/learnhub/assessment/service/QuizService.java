package tn.esprit.learnhub.assessment.service;

import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.domain.Choice;
import tn.esprit.learnhub.assessment.domain.Question;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;
import tn.esprit.learnhub.assessment.dto.AttemptResponse;
import tn.esprit.learnhub.assessment.dto.PageResponse;
import tn.esprit.learnhub.assessment.dto.QuizEditionView;
import tn.esprit.learnhub.assessment.dto.QuizRequest;
import tn.esprit.learnhub.assessment.dto.QuizStats;
import tn.esprit.learnhub.assessment.dto.QuizSummary;
import tn.esprit.learnhub.assessment.dto.QuizView;
import tn.esprit.learnhub.assessment.exception.BusinessException;
import tn.esprit.learnhub.assessment.repository.AttemptRepository;
import tn.esprit.learnhub.assessment.repository.QuizRepository;
import tn.esprit.learnhub.assessment.security.CurrentUser;

@Service
@Transactional(readOnly = true)
public class QuizService {

    private final QuizRepository quizzes;
    private final AttemptRepository attempts;

    public QuizService(QuizRepository quizzes, AttemptRepository attempts) {
        this.quizzes = quizzes;
        this.attempts = attempts;
    }

    /** Un étudiant ne voit que les quiz publiés, quel que soit le filtre demandé. */
    public PageResponse<QuizSummary> search(Long courseId, QuizStatus status, int page, int size, CurrentUser user) {
        QuizStatus filter = user.isStaff() ? status : QuizStatus.PUBLISHED;
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").descending());
        return PageResponse.of(quizzes.search(courseId, filter, pageable), QuizSummary::of);
    }

    public QuizView get(Long id, CurrentUser user) {
        Quiz quiz = find(id);
        if (!quiz.isPublished() && !user.canManage(quiz)) {
            throw notFound(id);
        }
        return QuizView.of(quiz);
    }

    public QuizEditionView getForEdition(Long id, CurrentUser user) {
        return QuizEditionView.of(findManaged(id, user));
    }

    @Transactional
    public QuizEditionView create(QuizRequest request, CurrentUser user) {
        Quiz quiz = new Quiz(user.id());
        apply(quiz, request);
        return QuizEditionView.of(quizzes.save(quiz));
    }

    @Transactional
    public QuizEditionView update(Long id, QuizRequest request, CurrentUser user) {
        Quiz quiz = findManaged(id, user);
        requireNoAttempt(id, "modifier");
        apply(quiz, request);
        // saveAndFlush attribue les identifiants des nouvelles questions avant de construire la réponse
        return QuizEditionView.of(quizzes.saveAndFlush(quiz));
    }

    @Transactional
    public QuizSummary changeStatus(Long id, QuizStatus status, CurrentUser user) {
        Quiz quiz = findManaged(id, user);
        if (status == QuizStatus.DRAFT) {
            requireNoAttempt(id, "remettre en brouillon");
        }
        quiz.changeStatus(status);
        return QuizSummary.of(quiz);
    }

    @Transactional
    public void delete(Long id, CurrentUser user) {
        Quiz quiz = findManaged(id, user);
        requireNoAttempt(id, "supprimer");
        quizzes.delete(quiz);
    }

    public QuizStats stats(Long id, CurrentUser user) {
        Quiz quiz = findManaged(id, user);
        AttemptRepository.Totals t = attempts.totals(id);
        List<QuizStats.QuestionStat> questions = attempts.questionTotals(id).stream()
                .map(q -> new QuizStats.QuestionStat(q.getQuestionId(), q.getText(), q.getAnswers(), percent(q.getCorrect(), q.getAnswers())))
                .sorted(Comparator.comparingDouble(QuizStats.QuestionStat::successRate))
                .toList();
        return new QuizStats(id, quiz.getTitle(), t.getAttempts(), t.getStudents(), round(t.getAverageScore()),
                percent(t.getPassed(), t.getAttempts()), questions);
    }

    public PageResponse<AttemptResponse> attempts(Long id, int page, int size, CurrentUser user) {
        findManaged(id, user);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").descending());
        return PageResponse.of(attempts.findByQuizId(id, pageable), AttemptResponse::summary);
    }

    private void apply(Quiz quiz, QuizRequest r) {
        r.questions().forEach(q -> {
            if (q.choices().stream().noneMatch(QuizRequest.ChoiceRequest::correct)) {
                throw BusinessException.badRequest("La question \"" + q.text() + "\" doit avoir au moins une bonne réponse.");
            }
        });
        quiz.describe(r.courseId(), r.title(), r.description(), r.passScore(), r.maxAttempts(), r.timeLimitMinutes());
        quiz.replaceQuestions(r.questions().stream()
                .map(q -> new Question(q.text(), q.points(), q.topic(),
                        q.choices().stream().map(c -> new Choice(c.text(), c.correct())).toList()))
                .toList());
    }

    private void requireNoAttempt(Long id, String action) {
        if (attempts.existsByQuizId(id)) {
            throw BusinessException.conflict("Impossible de " + action + " ce quiz : des tentatives existent. Archivez-le et créez-en un nouveau.");
        }
    }

    private Quiz findManaged(Long id, CurrentUser user) {
        Quiz quiz = find(id);
        if (!user.canManage(quiz)) {
            throw BusinessException.forbidden("Ce quiz appartient à un autre formateur.");
        }
        return quiz;
    }

    private Quiz find(Long id) {
        return quizzes.findById(id).orElseThrow(() -> notFound(id));
    }

    private static BusinessException notFound(Long id) {
        return BusinessException.notFound("Aucun quiz avec l'identifiant " + id + ".");
    }

    private static double percent(long part, long total) {
        return total == 0 ? 0 : round(100.0 * part / total);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
