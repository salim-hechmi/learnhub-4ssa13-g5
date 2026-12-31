package tn.esprit.learnhub.assessment.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;

public interface QuizRepository extends JpaRepository<Quiz, Long> {

    @Query("""
            select q from Quiz q
            where (:courseId is null or q.courseId = :courseId)
              and (:status is null or q.status = :status)
            """)
    Page<Quiz> search(@Param("courseId") Long courseId, @Param("status") QuizStatus status, Pageable pageable);
}
