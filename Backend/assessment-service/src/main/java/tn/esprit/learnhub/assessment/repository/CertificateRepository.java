package tn.esprit.learnhub.assessment.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.learnhub.assessment.domain.Certificate;

public interface CertificateRepository extends JpaRepository<Certificate, Long> {

    Optional<Certificate> findByCode(String code);

    boolean existsByStudentIdAndQuizId(String studentId, Long quizId);

    List<Certificate> findByStudentIdOrderByIssuedAtDesc(String studentId);
}
