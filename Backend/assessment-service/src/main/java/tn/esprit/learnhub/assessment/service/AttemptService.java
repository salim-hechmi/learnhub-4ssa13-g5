package tn.esprit.learnhub.assessment.service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.client.JourneyClient;
import tn.esprit.learnhub.assessment.config.CorrelationIdFilter;
import tn.esprit.learnhub.assessment.domain.Attempt;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;
import tn.esprit.learnhub.assessment.dto.AttemptRequest;
import tn.esprit.learnhub.assessment.dto.AttemptResponse;
import tn.esprit.learnhub.assessment.dto.QuizView;
import tn.esprit.learnhub.assessment.dto.StudentResults;
import tn.esprit.learnhub.assessment.exception.BusinessException;
import tn.esprit.learnhub.assessment.repository.AttemptRepository;
import tn.esprit.learnhub.assessment.security.CurrentUser;

@Service
public class AttemptService {

    private final QuizService quizService;
    private final JourneyClient journey;
    private final AttemptRecorder recorder;
    private final AttemptRepository attempts;

    public AttemptService(QuizService quizService, JourneyClient journey, AttemptRecorder recorder, AttemptRepository attempts) {
        this.quizService = quizService;
        this.journey = journey;
        this.recorder = recorder;
        this.attempts = attempts;
    }

    /**
     * L'appel à Journey se fait HORS transaction : s'il dure 2 s, aucune connexion MySQL n'est bloquée.
     * La transaction commence seulement dans AttemptRecorder.
     */
    public AttemptResponse submit(Long quizId, AttemptRequest request, CurrentUser user) {
        QuizView quiz = quizService.get(quizId, user);
        if (quiz.status() != QuizStatus.PUBLISHED) {
            throw BusinessException.conflict("Ce quiz n'est pas ouvert aux tentatives.");
        }
        String correlationId = Optional.ofNullable(MDC.get(CorrelationIdFilter.MDC_KEY)).orElse("-");
        if (!journey.check(user.bearerToken(), correlationId, user.id(), quiz.courseId()).isEnrolled()) {
            throw BusinessException.forbidden("Vous n'êtes pas inscrit au cours " + quiz.courseId() + ".");
        }
        return recorder.record(quizId, request, user);
    }

    @Transactional(readOnly = true)
    public List<AttemptResponse> mine(CurrentUser user) {
        return attempts.findByStudentIdOrderBySubmittedAtDesc(user.id()).stream().map(AttemptResponse::summary).toList();
    }

    @Transactional(readOnly = true)
    public AttemptResponse get(Long id, CurrentUser user) {
        return attempts.findById(id)
                .filter(a -> a.getStudentId().equals(user.id()) || user.canManage(a.getQuiz()))
                .map(AttemptResponse::detailed)
                .orElseThrow(() -> BusinessException.notFound("Aucune tentative avec l'identifiant " + id + "."));
    }

    /** Résumé pour AI Coach : meilleur score et thèmes à revoir par quiz. */
    @Transactional(readOnly = true)
    public StudentResults results(String studentId, CurrentUser user) {
        if (!user.isStaff() && !studentId.equals(user.id())) {
            throw BusinessException.forbidden("Vous ne pouvez consulter que vos propres résultats.");
        }
        List<Attempt> all = attempts.findByStudentIdOrderBySubmittedAtDesc(studentId);
        Map<Long, List<Attempt>> byQuiz = all.stream()
                .collect(Collectors.groupingBy(a -> a.getQuiz().getId(), LinkedHashMap::new, Collectors.toList()));
        List<StudentResults.QuizResult> quizzes = byQuiz.values().stream().map(list -> {
            Attempt best = list.stream().max(Comparator.comparingInt(Attempt::getScore)).orElseThrow();
            Quiz quiz = best.getQuiz();
            return new StudentResults.QuizResult(quiz.getId(), quiz.getCourseId(), quiz.getTitle(), best.getScore(),
                    best.isPassed(), AttemptResponse.detailed(best).topicsToReview());
        }).toList();
        double average = all.stream().mapToInt(Attempt::getScore).average().orElse(0);
        return new StudentResults(studentId, all.size(), (int) quizzes.stream().filter(StudentResults.QuizResult::passed).count(),
                Math.round(average * 10) / 10.0, quizzes);
    }
}
