package tn.esprit.learnhub.marketplace.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.learnhub.marketplace.entity.WaitlistEntry;
import tn.esprit.learnhub.marketplace.enums.WaitlistStatus;

import java.util.List;
import java.util.Optional;

public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, Long> {

    List<WaitlistEntry> findByStudentIdOrderByCreatedAtDesc(String studentId);

    Optional<WaitlistEntry> findByStudentIdAndCourseId(String studentId, Long courseId);

    List<WaitlistEntry> findByCourseIdAndStatusOrderByCreatedAtAsc(Long courseId, WaitlistStatus status);
}
