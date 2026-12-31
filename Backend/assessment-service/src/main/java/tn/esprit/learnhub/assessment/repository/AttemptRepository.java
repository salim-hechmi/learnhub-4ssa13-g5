package tn.esprit.learnhub.assessment.repository;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.learnhub.assessment.domain.Attempt;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    int countByQuizIdAndStudentId(Long quizId, String studentId);

    boolean existsByQuizId(Long quizId);

    @EntityGraph(attributePaths = {"quiz", "certificate"})
    List<Attempt> findByStudentIdOrderBySubmittedAtDesc(String studentId);

    @EntityGraph(attributePaths = {"quiz", "certificate"})
    Page<Attempt> findByQuizId(Long quizId, Pageable pageable);

    @Query("""
            select count(a) as attempts, count(distinct a.studentId) as students,
                   coalesce(avg(a.score), 0) as averageScore,
                   coalesce(sum(case when a.passed = true then 1 else 0 end), 0) as passed
            from Attempt a where a.quiz.id = :quizId
            """)
    Totals totals(@Param("quizId") Long quizId);

    @Query("""
            select q.id as questionId, q.text as text, count(x) as answers,
                   sum(case when x.correct = true then 1 else 0 end) as correct
            from AttemptAnswer x join x.question q
            where x.attempt.quiz.id = :quizId
            group by q.id, q.text
            """)
    List<QuestionTotals> questionTotals(@Param("quizId") Long quizId);

    interface Totals {
        long getAttempts();
        long getStudents();
        double getAverageScore();
        long getPassed();
    }

    interface QuestionTotals {
        Long getQuestionId();
        String getText();
        long getAnswers();
        long getCorrect();
    }
}
